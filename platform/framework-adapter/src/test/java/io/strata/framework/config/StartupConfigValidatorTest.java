package io.strata.framework.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

class StartupConfigValidatorTest {

  @Test
  void reportsEveryMissingFieldWithoutLeakingValues() {
    Map<String, String> environment = Map.of("STRATA_MODEL_API_KEY", "sensitive-value");

    assertThatThrownBy(() -> StartupConfigValidator.validate(environment))
        .isInstanceOf(ConfigurationException.class)
        .hasMessageContaining("STRATA_MODEL_BASE_URL")
        .hasMessageContaining("STRATA_MODEL_NAME")
        .hasMessageContaining("STRATA_DATABASE_URL")
        .hasMessageContaining("STRATA_REDIS_URL")
        .hasMessageNotContaining("sensitive-value");
  }

  @Test
  void rejectsBlankRequiredValues() {
    Map<String, String> environment = new java.util.HashMap<>(validEnvironment());
    environment.put("STRATA_MODEL_NAME", "  ");
    assertThatThrownBy(() -> StartupConfigValidator.validate(environment))
        .isInstanceOf(ConfigurationException.class)
        .hasMessageContaining("STRATA_MODEL_NAME");
  }

  @Test
  void acceptsCompleteConfiguration() {
    assertThat(StartupConfigValidator.validate(validEnvironment()).fields()).hasSize(5);
  }

  private Map<String, String> validEnvironment() {
    return Map.of(
        "STRATA_MODEL_BASE_URL", "https://placeholder.invalid/v1",
        "STRATA_MODEL_NAME", "stub-model",
        "STRATA_MODEL_API_KEY", "placeholder",
        "STRATA_DATABASE_URL", "jdbc:postgresql://placeholder.invalid/strata",
        "STRATA_REDIS_URL", "redis://placeholder.invalid:6379");
  }
}
