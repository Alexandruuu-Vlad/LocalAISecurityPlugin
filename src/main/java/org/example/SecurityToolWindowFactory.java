package org.example;

import com.intellij.diff.DiffContentFactory;
import com.intellij.diff.DiffManager;
import com.intellij.diff.requests.SimpleDiffRequest;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.fileChooser.FileChooserFactory;
import com.intellij.openapi.fileChooser.FileSaverDescriptor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.fileEditor.FileEditorManagerListener;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileWrapper;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.content.ContentFactory;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class SecurityToolWindowFactory implements ToolWindowFactory {

    private static class ScanHistoryEntry {
        final String label, htmlReport, markdownReport;
        String suggestedFix;
        final Editor editor;
        ScanHistoryEntry(String l, String h, String m, String f, Editor e) { label = l; htmlReport = h; markdownReport = m; suggestedFix = f; editor = e; }
        @Override public String toString() { return label; }
    }

    private static final List<ScanHistoryEntry> scanHistory = new ArrayList<>();
    private static JComboBox<ScanHistoryEntry> historyComboBox;
    private static JButton clearHistoryButton, applyDirectButton, previewFixButton, exportReportButton;
    private static JEditorPane reportPane;
    private static boolean isUpdatingHistory = false;
    private static String pendingFixCode, latestHtmlReport, latestMarkdownReport;
    private static Editor currentEditor;
    private static Project currentProject;

    @Override
    public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow toolWindow) {
        currentProject = project;
        JPanel mainPanel = new JPanel(new BorderLayout());

        JPanel northPanel = new JPanel(new BorderLayout(6, 4));
        northPanel.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        historyComboBox = new JComboBox<>();
        historyComboBox.setEnabled(false);
        historyComboBox.addActionListener(e -> {
            if (!isUpdatingHistory && historyComboBox.getSelectedItem() instanceof ScanHistoryEntry)
                restoreHistoryEntry((ScanHistoryEntry) historyComboBox.getSelectedItem());
        });
        clearHistoryButton = new JButton("🗑️");
        clearHistoryButton.setEnabled(false);
        clearHistoryButton.addActionListener(e -> clearHistory());
        northPanel.add(new JLabel("📜 Istoric:"), BorderLayout.WEST);
        northPanel.add(historyComboBox, BorderLayout.CENTER);
        northPanel.add(clearHistoryButton, BorderLayout.EAST);

        reportPane = new JEditorPane("text/html", "<html><body style='font-family:sans-serif;padding:10px;'><i>Rulează o scanare pentru raport.</i></body></html>");
        reportPane.setEditable(false);

        exportReportButton = new JButton("💾 Exportă Raport");
        exportReportButton.setEnabled(false);
        exportReportButton.addActionListener(e -> exportReportToDisk());

        applyDirectButton = new JButton("⚡ Aplică Direct");
        applyDirectButton.setEnabled(false);
        applyDirectButton.addActionListener(e -> applyFixDirectly());

        previewFixButton = new JButton("🔍 Previzualizează Diff");
        previewFixButton.setEnabled(false);
        previewFixButton.addActionListener(e -> showDiffAndOptionallyApply());

        JPanel southPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 5));
        southPanel.add(exportReportButton);
        southPanel.add(applyDirectButton);
        southPanel.add(previewFixButton);

        mainPanel.add(northPanel, BorderLayout.NORTH);
        mainPanel.add(new JBScrollPane(reportPane), BorderLayout.CENTER);
        mainPanel.add(southPanel, BorderLayout.SOUTH);
        toolWindow.getContentManager().addContent(ContentFactory.getInstance().createContent(mainPanel, "", false));
    }

    private static void applyFixDirectly() {
        if (currentProject == null) return;
        if (currentEditor == null || currentEditor.isDisposed()) currentEditor = FileEditorManager.getInstance(currentProject).getSelectedTextEditor();
        if (pendingFixCode == null || pendingFixCode.isBlank() || currentEditor == null) return;
        final Editor ed = currentEditor;
        final String code = pendingFixCode;
        WriteCommandAction.runWriteCommandAction(currentProject, "AI Security Fix", null, () -> {
            ed.getMarkupModel().removeAllHighlighters();
            ed.getDocument().setText(code);
        });
        markCurrentFixAsApplied();
        VirtualFile vf = FileDocumentManager.getInstance().getFile(ed.getDocument());
        if (vf != null && vf.isValid()) FileEditorManager.getInstance(currentProject).openFile(vf, true);
    }

    private static void markCurrentFixAsApplied() {
        pendingFixCode = null;
        applyDirectButton.setEnabled(false);
        previewFixButton.setEnabled(false);
        if (historyComboBox != null && historyComboBox.getSelectedItem() instanceof ScanHistoryEntry)
            ((ScanHistoryEntry) historyComboBox.getSelectedItem()).suggestedFix = null;
    }

    private static void restoreHistoryEntry(ScanHistoryEntry entry) {
        latestHtmlReport = entry.htmlReport;
        latestMarkdownReport = entry.markdownReport;
        pendingFixCode = entry.suggestedFix;
        currentEditor = (entry.editor != null && !entry.editor.isDisposed()) ? entry.editor : null;
        if (reportPane != null) { reportPane.setText(entry.htmlReport); reportPane.setCaretPosition(0); }
        boolean hasFix = entry.suggestedFix != null && !entry.suggestedFix.isBlank();
        exportReportButton.setEnabled(entry.htmlReport != null && !entry.htmlReport.isBlank());
        applyDirectButton.setEnabled(hasFix);
        previewFixButton.setEnabled(hasFix);
    }

    private static void clearHistory() {
        scanHistory.clear();
        isUpdatingHistory = true;
        if (historyComboBox != null) { historyComboBox.removeAllItems(); historyComboBox.setEnabled(false); }
        if (clearHistoryButton != null) clearHistoryButton.setEnabled(false);
        isUpdatingHistory = false;
        pendingFixCode = latestHtmlReport = latestMarkdownReport = null;
        if (reportPane != null) reportPane.setText("<html><body style='font-family:sans-serif;padding:10px;'><i>Istoric șters.</i></body></html>");
        exportReportButton.setEnabled(false);
        applyDirectButton.setEnabled(false);
        previewFixButton.setEnabled(false);
    }

    private static void exportReportToDisk() {
        if (currentProject == null || latestHtmlReport == null || latestHtmlReport.isBlank()) return;
        FileSaverDescriptor desc = new FileSaverDescriptor("Exportă Raport", "Salvează .html sau .md", "html", "md");
        String name = "security-report-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".html";
        VirtualFileWrapper wrapper = FileChooserFactory.getInstance().createSaveFileDialog(desc, currentProject).save((VirtualFile) null, name);
        if (wrapper != null) {
            try {
                File f = wrapper.getFile();
                String out = f.getName().toLowerCase().endsWith(".md") && latestMarkdownReport != null ? latestMarkdownReport : latestHtmlReport;
                Files.writeString(f.toPath(), out, StandardCharsets.UTF_8);
                Messages.showInfoMessage(currentProject, "Salvat în:\n" + f.getAbsolutePath(), "Export Reușit");
            } catch (Exception ex) { Messages.showErrorDialog(currentProject, "Eroare: " + ex.getMessage(), "Eroare Export"); }
        }
    }

    private static void showDiffAndOptionallyApply() {
        if (currentProject == null) return;
        if (currentEditor == null || currentEditor.isDisposed()) currentEditor = FileEditorManager.getInstance(currentProject).getSelectedTextEditor();
        if (pendingFixCode == null || pendingFixCode.isBlank() || currentEditor == null) return;
        currentEditor.getMarkupModel().removeAllHighlighters();
        final Project project = currentProject;
        final VirtualFile targetFile = FileDocumentManager.getInstance().getFile(currentEditor.getDocument());
        final String expected = pendingFixCode.trim();
        Disposable disp = Disposer.newDisposable("SecurityAiDiff");
        currentEditor.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void documentChanged(@NotNull DocumentEvent event) {
                if (event.getDocument().getText().trim().equals(expected)) {
                    Disposer.dispose(disp);
                    ApplicationManager.getApplication().invokeLater(() -> {
                        if (project.isDisposed()) return;
                        FileEditorManager fem = FileEditorManager.getInstance(project);
                        for (VirtualFile f : fem.getOpenFiles()) {
                            if ((targetFile == null || !f.equals(targetFile)) && (f.getName().contains("Comparație") || f.getClass().getSimpleName().contains("Diff"))) fem.closeFile(f);
                        }
                        if (targetFile != null && targetFile.isValid()) fem.openFile(targetFile, true);
                        markCurrentFixAsApplied();
                    });
                }
            }
        }, disp);
        project.getMessageBus().connect(disp).subscribe(FileEditorManagerListener.FILE_EDITOR_MANAGER, new FileEditorManagerListener() {
            @Override public void fileClosed(@NotNull FileEditorManager source, @NotNull VirtualFile file) {
                if (file.getName().contains("Comparație") || file.getClass().getSimpleName().contains("Diff")) Disposer.dispose(disp);
            }
        });
        DiffContentFactory dcf = DiffContentFactory.getInstance();
        String title = targetFile != null ? "Comparație Cod Securizat - " + targetFile.getName() : "Comparație AI Fix";
        DiffManager.getInstance().showDiff(project, new SimpleDiffRequest(title, dcf.create(project, currentEditor.getDocument()), dcf.create(project, pendingFixCode), "Cod Curent", "Propunere AI"));
    }

    public static void updateReport(String htmlReport, String markdownReport, String suggestedFix, Editor editor) {
        if (reportPane == null) return;
        String plain = htmlReport == null ? "" : htmlReport.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
        if (plain.length() > 65) plain = plain.substring(0, 62) + "...";
        String label = "[" + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "] " + (plain.isEmpty() ? "Scanare" : plain);
        ScanHistoryEntry entry = new ScanHistoryEntry(label, htmlReport, markdownReport, suggestedFix, editor);
        scanHistory.add(0, entry);
        if (scanHistory.size() > 10) scanHistory.remove(scanHistory.size() - 1);
        isUpdatingHistory = true;
        if (historyComboBox != null) {
            historyComboBox.removeAllItems();
            for (ScanHistoryEntry item : scanHistory) historyComboBox.addItem(item);
            historyComboBox.setSelectedIndex(0);
            historyComboBox.setEnabled(true);
        }
        if (clearHistoryButton != null) clearHistoryButton.setEnabled(true);
        isUpdatingHistory = false;
        restoreHistoryEntry(entry);
    }

    public static void updateReport(String htmlReport, String suggestedFix, Editor editor) { updateReport(htmlReport, null, suggestedFix, editor); }
}