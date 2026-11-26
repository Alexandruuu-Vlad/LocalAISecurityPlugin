package org.example;

import java.util.Map;

public class LanguageUtils {

    private static final Map<String, String> EXTENSION_TO_LANGUAGE = Map.ofEntries(
            Map.entry("java", "Java"),
            Map.entry("cpp", "C++"),
            Map.entry("cc", "C++"),
            Map.entry("cxx", "C++"),
            Map.entry("c", "C"),
            Map.entry("h", "C/C++ Header"),
            Map.entry("hpp", "C++ Header"),
            Map.entry("py", "Python"),
            Map.entry("cs", "C#"),
            Map.entry("js", "JavaScript"),
            Map.entry("ts", "TypeScript"),
            Map.entry("go", "Go"),
            Map.entry("rs", "Rust"),
            Map.entry("php", "PHP"),
            Map.entry("sql", "SQL")
    );

    public static boolean isSupportedFile(String fileName) {
        if (fileName == null || !fileName.contains(".")) return false;
        String ext = fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase();
        return EXTENSION_TO_LANGUAGE.containsKey(ext);
    }

    public static String detectLanguage(String fileName) {
        if (fileName == null || !fileName.contains(".")) return "Source Code";
        String ext = fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase();
        return EXTENSION_TO_LANGUAGE.getOrDefault(ext, "Source Code");
    }
}