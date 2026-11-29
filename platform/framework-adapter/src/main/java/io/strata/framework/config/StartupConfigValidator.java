package io.strata.framework.config;

import java.util.List;
import java.util.Map;

/**
 * Validates required external dependency settings before startup.
 *
 * @author Caspian
 */
public final class StartupConfigValidator {

  private static final List<String> REQUIRED_FIELDS =
      List.of(
          "STRATA_MODEL_BASE_URL",
          "STRATA_MODEL_NAME",
          "STRATA_MODEL_API_KEY",
          "STRATA_DATABASE_URL",
          "STRATA_REDIS_URL");

  private StartupConfigValidator() {}

  /**
   * Rejects missing or blank required environment fields.
   *
   * @param environment external environment values
   * @return validated immutable configuration
   * @throws ConfigurationException when any required field is absent or blank
   */
  public static ValidatedConfig validate(Map<String, String> environment) {
    var missing =
        REQUIRED_FIELDS.stream()
            .filter(field -> environment.getOrDefault(field, "").isBlank())
            .toList();
    if (!missing.isEmpty()) {
      throw new ConfigurationException("Missing required environment fields: " + missing);
    }
    return new ValidatedConfig(Map.copyOf(environment));
  }

  /**
   * Immutable validated environment.
   *
   * @param fields external configuration values
   */
  public record ValidatedConfig(Map<String, String> fields) {
    /** Creates an immutable configuration snapshot. */
    public ValidatedConfig {
      fields = Map.copyOf(fields);
    }
  }
}
