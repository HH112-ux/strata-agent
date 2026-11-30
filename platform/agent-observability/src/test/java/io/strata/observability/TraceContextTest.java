package io.strata.observability;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class TraceContextTest {

  @Test
  void scopesTraceIdAndRestoresPreviousValue() {
    MDC.clear();
    var context = TraceContext.create("trace-123");

    try (var ignored = context.activate()) {
      assertThat(MDC.get("traceId")).isEqualTo("trace-123");
      assertThat(TraceContext.current()).contains("trace-123");
    }

    assertThat(MDC.get("traceId")).isNull();
    assertThat(TraceContext.current()).isEmpty();
  }
}
