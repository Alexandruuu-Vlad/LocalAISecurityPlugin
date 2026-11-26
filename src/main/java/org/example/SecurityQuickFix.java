package org.example;

import com.intellij.codeInsight.intention.preview.IntentionPreviewInfo;
import com.intellij.codeInspection.LocalQuickFix;
import com.intellij.codeInspection.ProblemDescriptor;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.TextRange;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;

import java.util.regex.Pattern;

public class SecurityQuickFix implements LocalQuickFix {

    private static final Pattern BRACE_FUNC_HEADER = Pattern.compile(
            "^\\s*(public|private|protected|internal|static|final|virtual|override|async|inline|extern|const|[\\w<>\\[\\]*&:]+\\s+)+[\\w~]+\\s*\\([^;]*\\)\\s*(throws\\s+[\\w.,\\s]+)?\\s*\\{?\\s*$"
    );

    @Override
    public @NotNull String getFamilyName() {
        return "Remediază funcția cu Local AI (Ollama)";
    }

    @Override
    public boolean startInWriteAction() {
        return false;
    }

    @Override
    public @NotNull IntentionPreviewInfo generatePreview(@NotNull Project project, @NotNull ProblemDescriptor previewDescriptor) {
        return IntentionPreviewInfo.EMPTY;
    }

    @Override
    public void applyFix(@NotNull Project project, @NotNull ProblemDescriptor descriptor) {
        Editor editor = FileEditorManager.getInstance(project).getSelectedTextEditor();
        if (editor == null) return;

        TextRange problemRange = descriptor.getTextRangeInElement();
        if (problemRange == null || problemRange.getLength() == 0) {
            ScanSecurityAction.runScan(project, editor);
            return;
        }

        Document doc = editor.getDocument();
        VirtualFile vf = FileDocumentManager.getInstance().getFile(doc);
        String fileName = vf != null ? vf.getName() : "";
        int targetLine = doc.getLineNumber(problemRange.getStartOffset());

        TextRange functionRange = findEnclosingFunctionRange(doc, targetLine, fileName);

        if (functionRange != null && functionRange.getLength() > problemRange.getLength()) {
            int startLine = doc.getLineNumber(functionRange.getStartOffset()) + 1;
            int endLine = doc.getLineNumber(functionRange.getEndOffset()) + 1;
            ScanSecurityAction.runScanForRange(
                    project,
                    editor,
                    functionRange.getStartOffset(),
                    functionRange.getEndOffset(),
                    "Funcția (liniile " + startLine + "-" + endLine + ")"
            );
        } else {
            int lineNum = targetLine + 1;
            ScanSecurityAction.runScanForRange(
                    project,
                    editor,
                    problemRange.getStartOffset(),
                    problemRange.getEndOffset(),
                    "Linia " + lineNum
            );
        }
    }

    private TextRange findEnclosingFunctionRange(Document doc, int targetLine, String fileName) {
        if (fileName.toLowerCase().endsWith(".py")) {
            return findPythonFunctionRange(doc, targetLine);
        }
        return findBraceFunctionRange(doc, targetLine);
    }

    private TextRange findPythonFunctionRange(Document doc, int targetLine) {
        int totalLines = doc.getLineCount();
        int defLine = -1;
        int defIndent = -1;

        for (int i = targetLine; i >= 0; i--) {
            String lineText = getLineText(doc, i);
            String trimmed = lineText.trim();
            if (trimmed.startsWith("def ") || trimmed.startsWith("async def ")) {
                int indent = getIndentation(lineText);
                if (i == targetLine || getIndentation(getLineText(doc, targetLine)) > indent) {
                    defLine = i;
                    defIndent = indent;
                    break;
                }
            }
        }

        if (defLine == -1) return null;

        int endLine = defLine;
        for (int i = defLine + 1; i < totalLines; i++) {
            String lineText = getLineText(doc, i);
            String trimmed = lineText.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            if (getIndentation(lineText) <= defIndent) {
                break;
            }
            endLine = i;
        }

        return new TextRange(doc.getLineStartOffset(defLine), doc.getLineEndOffset(endLine));
    }

    private TextRange findBraceFunctionRange(Document doc, int targetLine) {
        int totalLines = doc.getLineCount();
        int braceBalance = 0;
        int openBraceLine = -1;

        for (int i = targetLine; i >= 0; i--) {
            String line = getLineText(doc, i);
            for (int c = line.length() - 1; c >= 0; c--) {
                char ch = line.charAt(c);
                if (ch == '}') braceBalance++;
                else if (ch == '{') {
                    if (braceBalance == 0) {
                        openBraceLine = i;
                        break;
                    }
                    braceBalance--;
                }
            }
            if (openBraceLine != -1) break;
        }

        if (openBraceLine == -1) return null;

        int headerLine = openBraceLine;
        String openLineTrimmed = getLineText(doc, openBraceLine).trim();
        if (openLineTrimmed.equals("{") && openBraceLine > 0) {
            headerLine = openBraceLine - 1;
        }

        String headerText = getLineText(doc, headerLine).trim();
        if (headerText.contains("class ") || headerText.contains("namespace ")
                || headerText.startsWith("if") || headerText.startsWith("for")
                || headerText.startsWith("while") || headerText.startsWith("switch")
                || !BRACE_FUNC_HEADER.matcher(headerText).matches()) {
            return null;
        }

        int depth = 0;
        int closeBraceLine = -1;
        for (int i = openBraceLine; i < totalLines; i++) {
            String line = getLineText(doc, i);
            for (int c = 0; c < line.length(); c++) {
                char ch = line.charAt(c);
                if (ch == '{') depth++;
                else if (ch == '}') {
                    depth--;
                    if (depth == 0) {
                        closeBraceLine = i;
                        break;
                    }
                }
            }
            if (closeBraceLine != -1) break;
        }

        if (closeBraceLine == -1 || closeBraceLine < targetLine) return null;

        return new TextRange(doc.getLineStartOffset(headerLine), doc.getLineEndOffset(closeBraceLine));
    }

    private String getLineText(Document doc, int line) {
        return doc.getText(new TextRange(doc.getLineStartOffset(line), doc.getLineEndOffset(line)));
    }

    private int getIndentation(String line) {
        int count = 0;
        while (count < line.length() && Character.isWhitespace(line.charAt(count))) {
            count++;
        }
        return count;
    }
}