package org.example;

import com.intellij.openapi.options.Configurable;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;

public class SecuritySettingsConfigurable implements Configurable {

    private SecuritySettingsComponent settingsComponent;

    @Nls(capitalization = Nls.Capitalization.Title)
    @Override
    public String getDisplayName() {
        return "Local AI Security";
    }

    @Override
    public JComponent getPreferredFocusedComponent() {
        return settingsComponent.getPreferredFocusedComponent();
    }

    @Nullable
    @Override
    public JComponent createComponent() {
        settingsComponent = new SecuritySettingsComponent();
        return settingsComponent.getPanel();
    }

    @Override
    public boolean isModified() {
        SecuritySettingsState settings = SecuritySettingsState.getInstance();
        boolean modified = !settingsComponent.getOllamaUrl().equals(settings.ollamaUrl);
        modified |= !settingsComponent.getModelName().equals(settings.modelName);
        modified |= !settingsComponent.getSystemPrompt().equals(settings.systemPrompt);
        return modified;
    }

    @Override
    public void apply() {
        SecuritySettingsState settings = SecuritySettingsState.getInstance();
        settings.ollamaUrl = settingsComponent.getOllamaUrl();
        settings.modelName = settingsComponent.getModelName();
        settings.systemPrompt = settingsComponent.getSystemPrompt();
    }

    @Override
    public void reset() {
        SecuritySettingsState settings = SecuritySettingsState.getInstance();
        settingsComponent.setOllamaUrl(settings.ollamaUrl);
        settingsComponent.refreshModelsList();
        settingsComponent.setModelName(settings.modelName);
        settingsComponent.setSystemPrompt(settings.systemPrompt);
    }

    @Override
    public void disposeUIResources() {
        settingsComponent = null;
    }
}