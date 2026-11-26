package org.example;

import com.intellij.codeInspection.LocalInspectionTool;
import com.intellij.codeInspection.ProblemsHolder;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElementVisitor;
import com.intellij.psi.PsiFile;
import org.jetbrains.annotations.NotNull;

import java.util.regex.Pattern;

public class SecurityInspection extends LocalInspectionTool {

    private static final Pattern SECRET_PATTERN = Pattern.compile(
            "(?i)\\b\\w*(PASSWORD|PASS|PASSWD|SECRET|API_KEY|SECRET_KEY|TOKEN|AUTH_TOKEN)\\w*\\s*=\\s*[\"'][^\"']+[\"']"
    );

    private static final Pattern SQL_KEYWORD_PATTERN = Pattern.compile(
            "(?i)\\b(SELECT|INSERT|UPDATE|DELETE)\\b.*\\b(FROM|INTO|SET|WHERE)\\b"
    );

    private static final Pattern CMD_INJECTION_PATTERN = Pattern.compile(
            "(Runtime\\.getRuntime\\(\\)\\.exec\\s*\\(|\\bos\\.system\\s*\\(|\\bsubprocess\\.(Popen|call|run)\\s*\\(.*shell\\s*=\\s*True|\\bProcess\\.Start\\s*\\(|\\b(system|popen)\\s*\\()"
    );

    private static final Pattern CPP_UNSAFE_FUNC_PATTERN = Pattern.compile(
            "\\b(strcpy|strcat|sprintf|gets)\\s*\\("
    );

    private static final Pattern WEAK_CRYPTO_PATTERN = Pattern.compile(
            "(?i)(MessageDigest\\.getInstance\\s*\\(\\s*\"(MD5|SHA-?1)\"|\\bhashlib\\.(md5|sha1)\\s*\\(|\\b(MD5|SHA1)\\.Create\\s*\\()"
    );

    private static final Pattern DESERIALIZATION_PATTERN = Pattern.compile(
            "(\\bpickle\\.loads?\\s*\\(|\\byaml\\.load\\s*\\(|\\bObjectInputStream\\b|\\bBinaryFormatter\\b)"
    );

    private static final Pattern PATH_TRAVERSAL_PATTERN = Pattern.compile(
            "(\\bnew\\s+File\\s*\\([^)]*\\+|\\bopen\\s*\\([^)]*\\+|\\bFile\\.ReadAll(Text|Bytes)\\s*\\()"
    );

    @Override
    public @NotNull PsiElementVisitor buildVisitor(@NotNull ProblemsHolder holder, boolean isOnTheFly) {
        return new PsiElementVisitor() {
            @Override
            public void visitFile(@NotNull PsiFile file) {
                super.visitFile(file);

                if (!LanguageUtils.isSupportedFile(file.getName())) {
                    return;
                }

                String text = file.getText();
                if (text == null || text.isEmpty()) {
                    return;
                }

                int offset = 0;
                String[] lines = text.split("\n", -1);

                for (String line : lines) {
                    String trimmed = line.trim();

                    if (!trimmed.isEmpty()
                            && !trimmed.startsWith("//")
                            && !trimmed.startsWith("#")
                            && !trimmed.startsWith("/*")
                            && !trimmed.startsWith("*")) {

                        int leadingSpaces = line.indexOf(trimmed);
                        int start = offset + Math.max(0, leadingSpaces);
                        int end = offset + line.length();
                        TextRange lineRange = new TextRange(start, end);

                        if (SECRET_PATTERN.matcher(trimmed).find()) {
                            holder.registerProblem(
                                    file,
                                    lineRange,
                                    "⚠️ Posibil secret sau parolă hardcoded. Folosește variabile de mediu!",
                                    new SecurityQuickFix()
                            );
                        }

                        if (SQL_KEYWORD_PATTERN.matcher(trimmed).find()
                                && (trimmed.contains("+") || trimmed.contains("f\"") || trimmed.contains("f'") || trimmed.contains("$\"") || trimmed.contains(".format("))) {
                            holder.registerProblem(
                                    file,
                                    lineRange,
                                    "⚠️ Construire dinamică de interogare SQL. Risc de SQL Injection!",
                                    new SecurityQuickFix()
                            );
                        } else if ((trimmed.contains(".executeQuery(") || trimmed.contains(".executeUpdate("))
                                && !trimmed.contains("pstmt") && !trimmed.contains("prepared")) {
                            holder.registerProblem(
                                    file,
                                    lineRange,
                                    "⚠️ Executare SQL brută detectată. Folosește interogări parametrizate!",
                                    new SecurityQuickFix()
                            );
                        }

                        if (CMD_INJECTION_PATTERN.matcher(trimmed).find()) {
                            holder.registerProblem(
                                    file,
                                    lineRange,
                                    "⚠️ Executare comandă OS detectată. Risc de Command Injection!",
                                    new SecurityQuickFix()
                            );
                        }

                        if (CPP_UNSAFE_FUNC_PATTERN.matcher(trimmed).find()) {
                            holder.registerProblem(
                                    file,
                                    lineRange,
                                    "⚠️ Funcție C/C++ nesigură (fără verificare de limită). Risc de Buffer Overflow!",
                                    new SecurityQuickFix()
                            );
                        }

                        if (WEAK_CRYPTO_PATTERN.matcher(trimmed).find()) {
                            holder.registerProblem(
                                    file,
                                    lineRange,
                                    "⚠️ Algoritm criptografic slab (MD5/SHA-1). Folosește SHA-256 sau bcrypt/Argon2.",
                                    new SecurityQuickFix()
                            );
                        }

                        if (DESERIALIZATION_PATTERN.matcher(trimmed).find()) {
                            holder.registerProblem(
                                    file,
                                    lineRange,
                                    "⚠️ Deserializare nesigură detectată. Risc de execuție arbitrară de cod!",
                                    new SecurityQuickFix()
                            );
                        }

                        if (PATH_TRAVERSAL_PATTERN.matcher(trimmed).find()) {
                            holder.registerProblem(
                                    file,
                                    lineRange,
                                    "⚠️ Construire dinamică de cale fișier. Risc de Path Traversal!",
                                    new SecurityQuickFix()
                            );
                        }
                    }

                    offset += line.length() + 1;
                }
            }
        };
    }
}