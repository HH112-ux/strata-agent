package io.strata.example.provider;

import io.strata.framework.model.ModelProvider;
import io.strata.framework.model.ModelProviderSelector;
import java.util.Map;

/**
 * Demonstrates configuration-based model provider switching.
 *
 * @author Caspian
 */
public final class ProviderSwitchExample {

  private final ModelProviderSelector selector = new ModelProviderSelector();

  /**
   * Selects a provider from environment values.
   *
   * @param environment provider configuration
   * @return selected provider
   */
  public ModelProvider select(Map<String, String> environment) {
    return selector.select(environment);
  }

  /**
   * Runs the provider switching example without remote calls.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    var example = new ProviderSwitchExample();
    System.out.println("default=" + example.select(Map.of()).getClass().getSimpleName());
    System.out.println(
        "spring-ai="
            + example
                .select(
                    Map.of(
                        "STRATA_MODEL_PROVIDER", "spring-ai",
                        "STRATA_MODEL_BASE_URL", "http://127.0.0.1:1/v1",
                        "STRATA_MODEL_NAME", "demo-model",
                        "STRATA_MODEL_API_KEY", "demo-key"))
                .getClass()
                .getSimpleName());
  }
}
