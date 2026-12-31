package io.strata.framework.model;

import java.time.Duration;
import java.util.Map;

/**
 * Selects a model provider from environment configuration.
 *
 * @author Caspian
 */
public final class ModelProviderSelector {

  /**
   * Selects a provider, defaulting to the offline stub.
   *
   * @param environment environment values
   * @return configured provider
   */
  public ModelProvider select(Map<String, String> environment) {
    var type = environment.getOrDefault("STRATA_MODEL_PROVIDER", "stub");
    if ("stub".equalsIgnoreCase(type)) {
      return new StubModelProvider();
    }
    if (!"spring-ai".equalsIgnoreCase(type)) {
      throw new IllegalArgumentException("Unsupported STRATA_MODEL_PROVIDER: " + type);
    }
    var config =
        new OpenAiCompatibleConfig(
            required(environment, "STRATA_MODEL_BASE_URL"),
            required(environment, "STRATA_MODEL_API_KEY"),
            required(environment, "STRATA_MODEL_NAME"),
            Duration.ofSeconds(30),
            2);
    return new SpringAiModelProviderFactory().create(config);
  }

  private static String required(Map<String, String> environment, String key) {
    var value = environment.get(key);
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("Missing required environment field: " + key);
    }
    return value;
  }
}
