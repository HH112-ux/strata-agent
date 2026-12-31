package io.strata.example.provider;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.framework.model.ChatRequest;
import io.strata.framework.model.ModelProvider;
import io.strata.framework.model.SpringAiModelProvider;
import io.strata.framework.model.StubModelProvider;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ProviderSwitchExampleTest {

  private final ProviderSwitchExample example = new ProviderSwitchExample();

  @Test
  void runsMainForAc11WithoutRemoteCalls() {
    org.assertj.core.api.Assertions.assertThatCode(() -> ProviderSwitchExample.main(new String[0]))
        .doesNotThrowAnyException();
  }

  @Test
  void switchesProviderForAc14WithoutRealCredentials() {
    ModelProvider stub = example.select(Map.of());
    ModelProvider springAi =
        example.select(
            Map.of(
                "STRATA_MODEL_PROVIDER", "spring-ai",
                "STRATA_MODEL_BASE_URL", "http://127.0.0.1:1/v1",
                "STRATA_MODEL_NAME", "demo-model",
                "STRATA_MODEL_API_KEY", "demo-key"));

    assertThat(stub).isInstanceOf(StubModelProvider.class);
    assertThat(springAi).isInstanceOf(SpringAiModelProvider.class);
    var response = stub.chat(new ChatRequest("demo-model", null, "hello", null, null));
    assertThat(response.provider()).isEqualTo("stub");
    assertThat(response.content()).contains("hello");
  }
}
