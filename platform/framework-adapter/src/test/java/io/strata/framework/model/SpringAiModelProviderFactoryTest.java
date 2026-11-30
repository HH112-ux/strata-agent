package io.strata.framework.model;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class SpringAiModelProviderFactoryTest {

  private final SpringAiModelProviderFactory factory = new SpringAiModelProviderFactory();

  @Test
  void rejectsBlankOpenAiCompatibleSettings() {
    assertThatThrownBy(
            () ->
                factory.create(
                    new OpenAiCompatibleConfig(
                        "", "test-key", "test-model", Duration.ofSeconds(5), 1)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("baseUrl");
  }

  @Test
  void buildsProviderWithoutCallingRemoteEndpoint() {
    assertThatCode(
            () ->
                factory.create(
                    new OpenAiCompatibleConfig(
                        "http://127.0.0.1:1/v1",
                        "test-key",
                        "test-model",
                        Duration.ofSeconds(5),
                        1)))
        .doesNotThrowAnyException();
  }
}
