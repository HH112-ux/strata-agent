package io.strata.agent.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class StrataExceptionTest {

  @Test
  void exposesStableErrorCodeAndContext() {
    StrataException failure =
        new StrataException(ErrorCode.TOOL_NOT_ALLOWED, "Tool rejected", Map.of("tool", "shell"));

    assertThat(failure.getCode()).isEqualTo("E-TOOL-PERMISSION_DENIED");
    assertThat(failure.getDetails()).containsEntry("tool", "shell");
    assertThat(failure.getMessage()).contains("E-TOOL-PERMISSION_DENIED");
  }

  @Test
  void configurationFailureIsAPlatformFailure() {
    ConfigurationException failure = new ConfigurationException("Missing STRATA_MODEL_NAME");

    assertThat(failure).isInstanceOf(StrataException.class);
    assertThat(failure.getErrorCode()).isEqualTo(ErrorCode.CONFIG_INVALID);
  }
}
