package io.strata.framework.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ModelProviderSelectorTest {

  private final ModelProviderSelector selector = new ModelProviderSelector();

  @Test
  void defaultsToOfflineStubWithoutCredentials() {
    var provider = selector.select(Map.of());

    assertThat(provider).isInstanceOf(StubModelProvider.class);
    var response = provider.chat(new ChatRequest("stub-model", null, "hello", null, null));
    assertThat(response.content()).contains("hello");
    assertThat(response.provider()).isEqualTo("stub");
  }

  @Test
  void rejectsMissingSpringAiConfiguration() {
    assertThatThrownBy(() -> selector.select(Map.of("STRATA_MODEL_PROVIDER", "spring-ai")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("STRATA_MODEL_BASE_URL");
  }

  @Test
  void switchesProviderFromConfiguration() {
    var stub = selector.select(Map.of("STRATA_MODEL_PROVIDER", "stub"));
    var springAi =
        selector.select(
            Map.of(
                "STRATA_MODEL_PROVIDER", "spring-ai",
                "STRATA_MODEL_BASE_URL", "http://127.0.0.1:1/v1",
                "STRATA_MODEL_NAME", "test-model",
                "STRATA_MODEL_API_KEY", "test-key"));

    assertThat(stub).isInstanceOf(StubModelProvider.class);
    assertThat(springAi).isInstanceOf(SpringAiModelProvider.class);
  }
}
