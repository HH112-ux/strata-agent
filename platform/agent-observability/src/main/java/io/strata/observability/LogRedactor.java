package io.strata.observability;

import java.util.regex.Pattern;

/**
 * Redacts credentials, prompts, and common personal fields from logs.
 *
 * @author Caspian
 */
public final class LogRedactor {

  private static final Pattern CREDENTIAL =
      Pattern.compile("(?i)(api[_-]?key|token|password|secret)\\s*[=:]\\s*[^\\s,;]+");
  private static final Pattern PROMPT = Pattern.compile("(?i)prompt\\s*[=:]\\s*[^,;]+");
  private static final Pattern EMAIL =
      Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
  private static final Pattern PHONE = Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");

  /**
   * Redacts sensitive values from free-form text.
   *
   * @param value raw log value
   * @return redacted value
   */
  public String redact(String value) {
    if (value == null || value.isBlank()) {
      return value;
    }
    return EMAIL
        .matcher(
            PHONE
                .matcher(
                    PROMPT
                        .matcher(CREDENTIAL.matcher(value).replaceAll("[REDACTED]"))
                        .replaceAll("[REDACTED]"))
                .replaceAll("[REDACTED]"))
        .replaceAll("[REDACTED]");
  }
}
