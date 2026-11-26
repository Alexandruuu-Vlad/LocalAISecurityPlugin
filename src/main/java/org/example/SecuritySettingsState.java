package org.example;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.util.xmlb.XmlSerializerUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@State(
        name = "org.example.SecuritySettingsState",
        storages = @Storage("LocalAiSecuritySettings.xml")
)
public class SecuritySettingsState implements PersistentStateComponent<SecuritySettingsState> {

    public String ollamaUrl = "http://localhost:11434";
    public String modelName = "qwen2.5-coder:7b";

    public String systemPrompt = "You are an expert Java security engineer. " +
            "Analyze the provided Java code for security vulnerabilities. " +
            "Provide a brief analysis of the vulnerabilities found. " +
            "Then, provide the complete refactored code inside a ```java ... ``` block. " +
            "STRICT RULES FOR CODE GENERATION:\n" +
            "1. KEEP THE EXACT SAME package declaration and class name as in the original source code.\n" +
            "2. KEEP ALL existing methods, parameters, and class members in place.\n" +
            "3. Only modify the internal logic of vulnerable lines/methods to make them secure.\n" +
            "4. Ensure the returned code in the ```java block is fully compilable and ready to replace the file.";

    public static SecuritySettingsState getInstance() {
        return ApplicationManager.getApplication().getService(SecuritySettingsState.class);
    }

    @Override
    public @Nullable SecuritySettingsState getState() {
        return this;
    }

    @Override
    public void loadState(@NotNull SecuritySettingsState state) {
        XmlSerializerUtil.copyBean(state, this);
    }
}