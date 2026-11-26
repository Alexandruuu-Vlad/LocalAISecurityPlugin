package org.example;

import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.SelectionModel;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.ui.JBColor;
import org.jetbrains.annotations.NotNull;

import java.awt.*;

public class ScanSecurityAction extends AnAction {

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        Editor editor = e.getData(CommonDataKeys.EDITOR);
        if (project == null || editor == null) return;

        SelectionModel selectionModel = editor.getSelectionModel();
        if (selectionModel.hasSelection()) {
            runScanForRange(
                    project,
                    editor,
                    selectionModel.getSelectionStart(),
                    selectionModel.getSelectionEnd(),
                    "Selecție din editor"
            );
        } else {
            runScan(project, editor);
        }
    }

    public static void runScan(Project project, Editor editor) {
        if (project == null || editor == null) return;
        runScanForRange(project, editor, 0, editor.getDocument().getTextLength(), null);
    }

    public static void runScanForRange(Project project, Editor editor, int startOffset, int endOffset, String targetLabel) {
        if (project == null || editor == null) return;

        String fullDocumentText = editor.getDocument().getText();
        int safeStart = Math.max(0, Math.min(startOffset, fullDocumentText.length()));
        int safeEnd = Math.max(safeStart, Math.min(endOffset, fullDocumentText.length()));

        boolean isPartial = (targetLabel != null) && (safeStart > 0 || safeEnd < fullDocumentText.length());
        String codeToAnalyze = fullDocumentText.substring(safeStart, safeEnd);

        VirtualFile vf = FileDocumentManager.getInstance().getFile(editor.getDocument());
        String fileName = vf != null ? vf.getName() : "Unknown.java";
        String detectedLanguage = LanguageUtils.detectLanguage(fileName);
        String fileExt = (vf != null && vf.getExtension() != null) ? vf.getExtension().toLowerCase() : "";

        String taskTitle = isPartial
                ? "Analiză punctuală AI (" + detectedLanguage + "): " + targetLabel + "..."
                : "Analiză de securitate AI (" + fileName + ")...";

        ProgressManager.getInstance().run(new Task.Backgroundable(project, taskTitle, false) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(true);

                OllamaService.AnalysisResult result = OllamaService.analyzeStructured(codeToAnalyze, isPartial, detectedLanguage);

                ApplicationManager.getApplication().invokeLater(() -> {
                    String scopeText = isPartial ? fileName + " -> " + targetLabel : fileName;
                    String htmlReport = buildHtmlReport(scopeText, result);
                    String markdownReport = buildMarkdownReport(scopeText, fileExt, result);

                    String currentDocNow = editor.getDocument().getText();
                    String fullSuggestedFix = null;

                    if (result.fixedCode != null && !result.fixedCode.isBlank()) {
                        if (isPartial) {
                            String cleanedSnippet = cleanPartialSnippet(result.fixedCode);
                            if (safeEnd <= currentDocNow.length()) {
                                fullSuggestedFix = currentDocNow.substring(0, safeStart)
                                        + cleanedSnippet
                                        + currentDocNow.substring(safeEnd);
                            }
                        } else {
                            fullSuggestedFix = result.fixedCode;
                        }
                    }

                    // Evidențiem exact liniile care urmează să fie înlocuite
                    editor.getMarkupModel().removeAllHighlighters();
                    if (!"SAFE".equals(result.severity) && !"ERROR".equals(result.severity)) {
                        if (fullSuggestedFix != null && !fullSuggestedFix.equals(currentDocNow)) {
                            highlightReplacedLines(editor, currentDocNow, fullSuggestedFix);
                        } else if (isPartial) {
                            highlightRange(editor, safeStart, safeEnd);
                        }
                    }

                    ToolWindow toolWindow = ToolWindowManager.getInstance(project).getToolWindow("Security AI");
                    if (toolWindow != null) {
                        toolWindow.show();
                    }

                    SecurityToolWindowFactory.updateReport(htmlReport, markdownReport, fullSuggestedFix, editor);
                });
            }
        });
    }

    private static void highlightReplacedLines(Editor editor, String originalText, String suggestedText) {
        Document doc = editor.getDocument();
        String[] origLines = originalText.split("\n", -1);
        String[] newLines = suggestedText.split("\n", -1);

        int firstDiff = 0;
        while (firstDiff < origLines.length && firstDiff < newLines.length
                && origLines[firstDiff].equals(newLines[firstDiff])) {
            firstDiff++;
        }

        int lastOrig = origLines.length - 1;
        int lastNew = newLines.length - 1;
        while (lastOrig >= firstDiff && lastNew >= firstDiff
                && origLines[lastOrig].equals(newLines[lastNew])) {
            lastOrig--;
            lastNew--;
        }

        TextAttributes attributes = new TextAttributes();
        attributes.setBackgroundColor(new JBColor(new Color(255, 210, 210), new Color(115, 38, 38)));
        attributes.setErrorStripeColor(JBColor.RED);

        int maxLine = doc.getLineCount() - 1;
        int startLine = Math.max(0, Math.min(firstDiff, maxLine));
        int endLine = Math.max(startLine, Math.min(lastOrig, maxLine));

        for (int line = startLine; line <= endLine; line++) {
            int lineStart = doc.getLineStartOffset(line);
            int lineEnd = doc.getLineEndOffset(line);
            if (lineStart < lineEnd) {
                editor.getMarkupModel().addRangeHighlighter(
                        lineStart,
                        lineEnd,
                        HighlighterLayer.SELECTION - 1,
                        attributes,
                        HighlighterTargetArea.EXACT_RANGE
                );
            }
        }

        doc.addDocumentListener(new DocumentListener() {
            @Override
            public void documentChanged(@NotNull DocumentEvent event) {
                if (!editor.isDisposed()) {
                    editor.getMarkupModel().removeAllHighlighters();
                }
                doc.removeDocumentListener(this);
            }
        });
    }

    private static void highlightRange(Editor editor, int startOffset, int endOffset) {
        Document doc = editor.getDocument();
        int docLength = doc.getTextLength();
        if (docLength == 0 || startOffset >= endOffset) return;

        TextAttributes attributes = new TextAttributes();
        attributes.setBackgroundColor(new JBColor(new Color(255, 210, 210), new Color(115, 38, 38)));
        attributes.setErrorStripeColor(JBColor.RED);

        editor.getMarkupModel().addRangeHighlighter(
                Math.max(0, startOffset),
                Math.min(docLength, endOffset),
                HighlighterLayer.SELECTION - 1,
                attributes,
                HighlighterTargetArea.EXACT_RANGE
        );

        doc.addDocumentListener(new DocumentListener() {
            @Override
            public void documentChanged(@NotNull DocumentEvent event) {
                if (!editor.isDisposed()) {
                    editor.getMarkupModel().removeAllHighlighters();
                }
                doc.removeDocumentListener(this);
            }
        });
    }

    public static String getSeverityBadgeHtml(String severity) {
        String bgColor;
        switch (severity) {
            case "CRITICAL":
                bgColor = "#8B0000";
                break;
            case "HIGH":
                bgColor = "#D32F2F";
                break;
            case "MEDIUM":
                bgColor = "#F57C00";
                break;
            case "LOW":
                bgColor = "#1976D2";
                break;
            case "SAFE":
                bgColor = "#2E7D32";
                break;
            default:
                bgColor = "#546E7A";
                break;
        }
        return "<span style='background-color:" + bgColor + "; color:#FFFFFF; padding:3px 8px; border-radius:4px; font-weight:bold; font-size:11px;'>"
                + escapeHtml(severity) + "</span>";
    }

    private static String buildHtmlReport(String scope, OllamaService.AnalysisResult result) {
        String badge = getSeverityBadgeHtml(result.severity);
        String formattedExplanation = escapeHtml(result.explanation)
                .replace("\n", "<br/>")
                .replaceAll("\\*\\*(.*?)\\*\\*", "<b>$1</b>");

        return "<html><body style='font-family:sans-serif; padding:10px;'>"
                + "<div style='margin-bottom:8px;'>"
                + badge + " <b style='font-size:14px; margin-left:6px;'>" + escapeHtml(result.vulnerabilityType) + "</b>"
                + " <span style='color:#888888; font-size:12px;'>(" + escapeHtml(scope) + ")</span>"
                + "</div>"
                + "<div style='line-height:1.5;'>" + formattedExplanation + "</div>"
                + "</body></html>";
    }

    private static String buildMarkdownReport(String scope, String codeFenceLang, OllamaService.AnalysisResult result) {
        StringBuilder md = new StringBuilder();
        md.append("# Security AI Audit Report\n\n");
        md.append("- **Target:** `").append(scope).append("`\n");
        md.append("- **Severity:** **").append(result.severity).append("**\n");
        md.append("- **Issue:** ").append(result.vulnerabilityType).append("\n\n");
        md.append("## Analysis\n\n").append(result.explanation).append("\n\n");
        if (result.fixedCode != null && !result.fixedCode.isBlank()) {
            md.append("## Suggested Fix\n\n```").append(codeFenceLang).append("\n").append(result.fixedCode).append("\n```\n");
        }
        return md.toString();
    }

    private static String cleanPartialSnippet(String snippet) {
        String result = snippet.trim();
        result = result.replaceAll("(?m)^\\s*(package|import)\\s+[^;]+;\\s*\\n?", "");

        if (result.matches("(?s)^\\s*(public\\s+)?class\\s+\\w+\\s*\\{.*\\}\\s*$")) {
            int firstBrace = result.indexOf('{');
            int lastBrace = result.lastIndexOf('}');
            if (firstBrace != -1 && lastBrace > firstBrace) {
                result = result.substring(firstBrace + 1, lastBrace).trim();
            }
        }

        long openBraces = result.chars().filter(ch -> ch == '{').count();
        long closeBraces = result.chars().filter(ch -> ch == '}').count();
        while (closeBraces > openBraces && result.endsWith("}")) {
            result = result.substring(0, result.length() - 1).trim();
            closeBraces--;
        }

        return result;
    }

    public static String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}