package org.example;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class OllamaService {

    public static class AnalysisResult {
        public final String severity;
        public final String vulnerabilityType;
        public final String explanation;
        public final String fixedCode;

        public AnalysisResult(String severity, String vulnerabilityType, String explanation, String fixedCode) {
            this.severity = (severity == null || severity.isBlank()) ? "INFO" : severity.trim().toUpperCase();
            this.vulnerabilityType = (vulnerabilityType == null || vulnerabilityType.isBlank()) ? "Analiză Securitate" : vulnerabilityType.trim();
            this.explanation = explanation == null ? "" : explanation.trim();
            this.fixedCode = fixedCode == null ? "" : fixedCode.trim();
        }
    }

    private static String getCleanBaseUrl(String rawUrl) {
        String url = (rawUrl == null || rawUrl.isBlank()) ? "http://localhost:11434" : rawUrl.trim();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    public static String testConnection(String rawUrl) {
        String endpoint = getCleanBaseUrl(rawUrl) + "/api/tags";
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                List<String> models = parseModelNames(response.body());
                return "✅ Conectat! (" + models.size() + " modele găsite)";
            }
            return "❌ Eroare HTTP: " + response.statusCode();
        } catch (Exception e) {
            return "❌ Server indisponibil (" + e.getMessage() + ")";
        }
    }

    public static List<String> fetchAvailableModels(String rawUrl) {
        String endpoint = getCleanBaseUrl(rawUrl) + "/api/tags";
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                return parseModelNames(response.body());
            }
        } catch (Exception ignored) {
        }
        return new ArrayList<>();
    }

    private static List<String> parseModelNames(String json) {
        List<String> models = new ArrayList<>();
        Matcher matcher = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        while (matcher.find()) {
            models.add(matcher.group(1));
        }
        return models;
    }

    public static AnalysisResult analyzeStructured(String codeSnippet, boolean isPartialSnippet) {
        return analyzeStructured(codeSnippet, isPartialSnippet, "Java");
    }

    public static AnalysisResult analyzeStructured(String codeSnippet, boolean isPartialSnippet, String language) {
        return executeAnalysis(codeSnippet, isPartialSnippet, language, false);
    }

    public static AnalysisResult analyzeForGate(String codeSnippet, String language) {
        return executeAnalysis(codeSnippet, false, language, true);
    }

    private static AnalysisResult executeAnalysis(String codeSnippet, boolean isPartialSnippet, String language, boolean fastGateMode) {
        SecuritySettingsState settings = SecuritySettingsState.getInstance();

        String endpoint = getCleanBaseUrl(settings.ollamaUrl) + "/api/generate";
        String model = settings.modelName;
        String lang = (language == null || language.isBlank()) ? "Source Code" : language;

        String scopeRules;
        if (fastGateMode) {
            scopeRules = "You are a fast CI/CD security gate. Quickly scan this " + lang + " file for CRITICAL or HIGH security vulnerabilities " +
                    "(SQL Injection, Command Injection, Hardcoded Secrets, Path Traversal, Buffer Overflow, Insecure Deserialization). " +
                    "Set 'fixedCode' to an empty string \"\" and keep 'explanation' to 1 short sentence.";
        } else if (isPartialSnippet) {
            scopeRules = "Analyze ONLY this exact " + lang + " code snippet. " +
                    "In 'fixedCode', return ONLY the replacement for these exact lines — do NOT include surrounding functions, classes, headers, or imports.";
        } else {
            scopeRules = "You are a senior application security engineer. Analyze the following " + lang + " file for security vulnerabilities " +
                    "(such as SQL Injection, Command Injection, Buffer Overflow, Memory Leaks, Use-After-Free, Path Traversal, Weak Cryptography, Insecure Deserialization, Hardcoded Secrets). " +
                    "In 'fixedCode', return the complete compilable " + lang + " file preserving the exact structure, headers/imports, and all existing functions/methods.";
        }

        String jsonSchemaInstruction =
                "You MUST respond ONLY with a valid JSON object containing exactly these 4 string keys:\n" +
                        "{\n" +
                        "  \"severity\": \"CRITICAL\" | \"HIGH\" | \"MEDIUM\" | \"LOW\" | \"SAFE\",\n" +
                        "  \"vulnerabilityType\": \"Short title of the main issue (or 'No Vulnerabilities Found')\",\n" +
                        "  \"explanation\": \"Clear explanation in Romanian or English of the vulnerabilities found.\",\n" +
                        "  \"fixedCode\": \"" + (fastGateMode ? "" : "The raw refactored " + lang + " code without markdown backticks (or empty string if code is already SAFE)") + "\"\n" +
                        "}\n\n" +
                        "Instructions: " + scopeRules + "\n\nCode to analyze:\n" + codeSnippet;

        String escapedPrompt = escapeJson(jsonSchemaInstruction);

        String jsonPayload = String.format(
                "{\"model\": \"%s\", \"prompt\": \"%s\", \"format\": \"json\", \"stream\": false}",
                escapeJson(model), escapedPrompt
        );

        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(fastGateMode ? 30 : 90))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                String innerJson = extractJsonStringValue(response.body(), "response");
                if (innerJson == null || innerJson.isBlank()) {
                    return new AnalysisResult("ERROR", "Răspuns gol", "Modelul nu a returnat niciun conținut.", "");
                }

                String severity = extractJsonStringValue(innerJson, "severity");
                String vulnType = extractJsonStringValue(innerJson, "vulnerabilityType");
                String explanation = extractJsonStringValue(innerJson, "explanation");
                String fixedCode = fastGateMode ? "" : extractJsonStringValue(innerJson, "fixedCode");

                if (fixedCode != null) {
                    fixedCode = stripMarkdownFences(fixedCode);
                }

                if (explanation == null && fixedCode == null) {
                    return new AnalysisResult("MEDIUM", "Rezultat Analiză", innerJson, "");
                }

                return new AnalysisResult(severity, vulnType, explanation, fixedCode);
            } else {
                return new AnalysisResult(
                        "ERROR",
                        "Eroare Server Ollama (" + response.statusCode() + ")",
                        response.body(),
                        ""
                );
            }

        } catch (Exception e) {
            return new AnalysisResult(
                    "ERROR",
                    "Eroare Conexiune / Timeout Ollama",
                    "Nu s-a primit răspuns de la Ollama la: " + endpoint + " (" + e.getMessage() + ")",
                    ""
            );
        }
    }

    public static String analyzeCode(String codeSnippet, boolean isPartialSnippet) {
        AnalysisResult res = analyzeStructured(codeSnippet, isPartialSnippet, "Java");
        return "[" + res.severity + "] " + res.vulnerabilityType + "\n\n" + res.explanation;
    }

    public static String analyzeCode(String codeSnippet) {
        return analyzeCode(codeSnippet, false);
    }

    private static String stripMarkdownFences(String code) {
        String trimmed = code.trim();
        if (trimmed.startsWith("```")) {
            int firstNewLine = trimmed.indexOf('\n');
            if (firstNewLine != -1) {
                trimmed = trimmed.substring(firstNewLine + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    private static String escapeJson(String text) {
        return text
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "")
                .replace("\t", "\\t");
    }

    private static String extractJsonStringValue(String json, String keyName) {
        if (json == null) return null;
        Pattern keyPattern = Pattern.compile("\"" + Pattern.quote(keyName) + "\"\\s*:\\s*\"");
        Matcher matcher = keyPattern.matcher(json);
        if (!matcher.find()) {
            return null;
        }

        int startIndex = matcher.end();
        StringBuilder sb = new StringBuilder();
        boolean isEscaped = false;

        for (int i = startIndex; i < json.length(); i++) {
            char c = json.charAt(i);

            if (isEscaped) {
                switch (c) {
                    case 'n': sb.append('\n'); break;
                    case 't': sb.append('\t'); break;
                    case 'r': sb.append('\r'); break;
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'u':
                        if (i + 4 < json.length()) {
                            String hex = json.substring(i + 1, i + 5);
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                                i += 4;
                            } catch (NumberFormatException ex) {
                                sb.append("\\u").append(hex);
                                i += 4;
                            }
                        }
                        break;
                    default: sb.append(c); break;
                }
                isEscaped = false;
            } else if (c == '\\') {
                isEscaped = true;
            } else if (c == '"') {
                return sb.toString();
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}