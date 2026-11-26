package org.example;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileVisitor;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import org.jetbrains.annotations.NotNull;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class ScanFolderSecurityAction extends AnAction {

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        VirtualFile[] selectedFiles = e.getData(CommonDataKeys.VIRTUAL_FILE_ARRAY);

        if (project == null || selectedFiles == null || selectedFiles.length == 0) {
            return;
        }

        List<VirtualFile> sourceFiles = new ArrayList<>();
        for (VirtualFile file : selectedFiles) {
            VfsUtilCore.visitChildrenRecursively(file, new VirtualFileVisitor<Void>() {
                @Override
                public boolean visitFile(@NotNull VirtualFile f) {
                    if (!f.isDirectory() && LanguageUtils.isSupportedFile(f.getName())) {
                        sourceFiles.add(f);
                    }
                    return true;
                }
            });
        }

        if (sourceFiles.isEmpty()) {
            return;
        }

        Editor currentEditor = e.getData(CommonDataKeys.EDITOR);

        ProgressManager.getInstance().run(new Task.Backgroundable(project, "Scanare Proiect AI (Ollama)...", false) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                StringBuilder htmlReport = new StringBuilder();
                htmlReport.append("<html><body style='font-family:sans-serif; padding:10px;'>");
                htmlReport.append("<h2>Raport Scanare Proiect (").append(sourceFiles.size()).append(" fișiere analizate)</h2><hr/>");

                StringBuilder mdReport = new StringBuilder();
                mdReport.append("# Raport Scanare Proiect (").append(sourceFiles.size()).append(" fișiere)\n\n");

                String extractedFix = null;
                int current = 0;

                for (VirtualFile sourceFile : sourceFiles) {
                    current++;
                    indicator.setFraction((double) current / sourceFiles.size());
                    indicator.setText("Scanare: " + sourceFile.getName() + " (" + current + "/" + sourceFiles.size() + ")");

                    try {
                        String sourceCode = new String(sourceFile.contentsToByteArray(), StandardCharsets.UTF_8);
                        String lang = LanguageUtils.detectLanguage(sourceFile.getName());
                        OllamaService.AnalysisResult result = OllamaService.analyzeStructured(sourceCode, false, lang);

                        if (extractedFix == null && result.fixedCode != null && !result.fixedCode.isBlank()) {
                            extractedFix = result.fixedCode;
                        }

                        String badge = ScanSecurityAction.getSeverityBadgeHtml(result.severity);
                        String formattedExp = ScanSecurityAction.escapeHtml(result.explanation)
                                .replace("\n", "<br/>")
                                .replaceAll("\\*\\*(.*?)\\*\\*", "<b>$1</b>");

                        htmlReport.append("<div style='margin-bottom:12px;'>")
                                .append("<h3>📄 ").append(ScanSecurityAction.escapeHtml(sourceFile.getName())).append(" — ")
                                .append(badge).append(" ").append(ScanSecurityAction.escapeHtml(result.vulnerabilityType))
                                .append("</h3>")
                                .append("<div style='line-height:1.5;'>").append(formattedExp).append("</div>")
                                .append("</div><hr/>");

                        mdReport.append("## 📄 ").append(sourceFile.getName()).append("\n")
                                .append("- **Severity:** **").append(result.severity).append("**\n")
                                .append("- **Issue:** ").append(result.vulnerabilityType).append("\n\n")
                                .append(result.explanation).append("\n\n---\n\n");

                    } catch (Exception ex) {
                        htmlReport.append("<p style='color:red;'>Eroare la citirea fișierului ")
                                .append(ScanSecurityAction.escapeHtml(sourceFile.getName())).append(": ")
                                .append(ScanSecurityAction.escapeHtml(ex.getMessage())).append("</p>");
                    }
                }

                htmlReport.append("</body></html>");
                final String finalFix = extractedFix;

                ApplicationManager.getApplication().invokeLater(() -> {
                    ToolWindow toolWindow = ToolWindowManager.getInstance(project).getToolWindow("Security AI");
                    if (toolWindow != null) {
                        toolWindow.show();
                    }

                    Editor activeEditor = currentEditor != null ? currentEditor : FileEditorManager.getInstance(project).getSelectedTextEditor();
                    SecurityToolWindowFactory.updateReport(htmlReport.toString(), mdReport.toString(), finalFix, activeEditor);
                });
            }
        });
    }
}