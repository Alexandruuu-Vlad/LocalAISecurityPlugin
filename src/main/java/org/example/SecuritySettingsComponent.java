package org.example;

import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBTextArea;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.FormBuilder;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.util.List;

public class SecuritySettingsComponent {

    private final JPanel mainPanel;
    private final JBTextField ollamaUrlText = new JBTextField();
    private final ComboBox<String> modelNameCombo = new ComboBox<>();
    private final JBTextArea systemPromptText = new JBTextArea(5, 30);
    private final JBLabel statusLabel = new JBLabel(" ");

    public SecuritySettingsComponent() {
        systemPromptText.setLineWrap(true);
        systemPromptText.setWrapStyleWord(true);
        modelNameCombo.setEditable(true);

        JButton testConnBtn = new JButton("🔌 Test Connection");
        JButton refreshModelsBtn = new JButton("🔄 Refresh Models");

        JPanel urlActionPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        urlActionPanel.add(testConnBtn);
        urlActionPanel.add(refreshModelsBtn);
        urlActionPanel.add(statusLabel);

        testConnBtn.addActionListener(e -> {
            statusLabel.setText("Se verifică...");
            String result = OllamaService.testConnection(ollamaUrlText.getText());
            statusLabel.setText(result);
        });

        refreshModelsBtn.addActionListener(e -> refreshModelsList());

        mainPanel = FormBuilder.createFormBuilder()
                .addLabeledComponent(new JBLabel("Ollama Server URL: "), ollamaUrlText, 1, false)
                .addLabeledComponent(new JBLabel("Conexiune: "), urlActionPanel, 1, false)
                .addLabeledComponent(new JBLabel("Model Name: "), modelNameCombo, 1, false)
                .addLabeledComponent(new JBLabel("System Prompt (Full File): "), new JScrollPane(systemPromptText), 1, false)
                .addComponentFillVertically(new JPanel(), 0)
                .getPanel();
    }

    public void refreshModelsList() {
        String currentSelection = getModelName();
        List<String> models = OllamaService.fetchAvailableModels(ollamaUrlText.getText());
        modelNameCombo.removeAllItems();
        for (String m : models) {
            modelNameCombo.addItem(m);
        }
        if (!currentSelection.isBlank()) {
            modelNameCombo.setSelectedItem(currentSelection);
        }
        if (!models.isEmpty()) {
            statusLabel.setText("✅ " + models.size() + " modele încărcate");
        }
    }

    public JPanel getPanel() {
        return mainPanel;
    }

    public JComponent getPreferredFocusedComponent() {
        return ollamaUrlText;
    }

    @NotNull
    public String getOllamaUrl() {
        return ollamaUrlText.getText();
    }

    public void setOllamaUrl(@NotNull String newText) {
        ollamaUrlText.setText(newText);
    }

    @NotNull
    public String getModelName() {
        Object item = modelNameCombo.getEditor().getItem();
        return item != null ? item.toString().trim() : "";
    }

    public void setModelName(@NotNull String newText) {
        modelNameCombo.setSelectedItem(newText);
    }

    @NotNull
    public String getSystemPrompt() {
        return systemPromptText.getText();
    }

    public void setSystemPrompt(@NotNull String newText) {
        systemPromptText.setText(newText);
    }
}