package org.example;

import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vcs.CheckinProjectPanel;
import com.intellij.openapi.vcs.changes.CommitContext;
import com.intellij.openapi.vcs.checkin.CheckinHandler;
import com.intellij.openapi.vcs.checkin.CheckinHandlerFactory;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class SecurityCheckinHandlerFactory extends CheckinHandlerFactory {

    @Override
    public @NotNull CheckinHandler createHandler(@NotNull CheckinProjectPanel panel, @NotNull CommitContext commitContext) {
        return new CheckinHandler() {
            @Override
            public ReturnResult beforeCheckin() {
                Project project = panel.getProject();
                Collection<VirtualFile> selectedFiles = panel.getVirtualFiles();

                List<VirtualFile> filesToScan = new ArrayList<>();
                for (VirtualFile vf : selectedFiles) {
                    if (vf != null && !vf.isDirectory() && LanguageUtils.isSupportedFile(vf.getName())) {
                        filesToScan.add(vf);
                    }
                }

                if (filesToScan.isEmpty()) {
                    return ReturnResult.COMMIT;
                }

                List<String> criticalFindings = new ArrayList<>();
                AtomicBoolean wasCanceled = new AtomicBoolean(false);

                boolean completed = ProgressManager.getInstance().runProcessWithProgressSynchronously(() -> {
                    ProgressIndicator indicator = ProgressManager.getInstance().getProgressIndicator();
                    int total = filesToScan.size();

                    for (int i = 0; i < total; i++) {
                        if (indicator != null) {
                            if (indicator.isCanceled()) {
                                wasCanceled.set(true);
                                return;
                            }
                            VirtualFile current = filesToScan.get(i);
                            indicator.setText("Verificare Git Commit: " + current.getName() + " (" + (i + 1) + "/" + total + ")");
                            indicator.setFraction((double) i / total);
                        }

                        VirtualFile vf = filesToScan.get(i);
                        String content = ReadAction.compute(() -> {
                            try {
                                return VfsUtilCore.loadText(vf);
                            } catch (IOException e) {
                                return "";
                            }
                        });

                        if (content.isBlank()) continue;

                        String lang = LanguageUtils.detectLanguage(vf.getName());
                        OllamaService.AnalysisResult result = OllamaService.analyzeForGate(content, lang);

                        if (indicator != null && indicator.isCanceled()) {
                            wasCanceled.set(true);
                            return;
                        }

                        if ("CRITICAL".equals(result.severity) || "HIGH".equals(result.severity)) {
                            criticalFindings.add("• [" + result.severity + "] " + vf.getName() + " — " + result.vulnerabilityType);
                        }
                    }
                }, "Pre-Commit AI Security Scan (Ollama)...", true, project);

                if (!completed || wasCanceled.get()) {
                    return ReturnResult.CANCEL;
                }

                if (!criticalFindings.isEmpty()) {
                    String message = "S-au detectat vulnerabilități severe în fișierele pregătite pentru Git Commit:\n\n"
                            + String.join("\n", criticalFindings)
                            + "\n\nDorești să anulezi commit-ul pentru a remedia problemele?";

                    int choice = Messages.showYesNoDialog(
                            project,
                            message,
                            "🚨 DevSecOps Pre-Commit Gate — Vulnerabilități Detectate",
                            "Anulează Commit (Recomandat)",
                            "Ignoră și Fă Commit",
                            Messages.getWarningIcon()
                    );

                    if (choice == Messages.YES) {
                        return ReturnResult.CANCEL;
                    }
                }

                return ReturnResult.COMMIT;
            }
        };
    }
}