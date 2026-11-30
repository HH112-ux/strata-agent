package io.strata.observability;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class StructuredLoggerTest {

  @Test
  void includesTraceIdAndRedactsSensitiveFields() {
    var logger = (Logger) LoggerFactory.getLogger(StructuredLoggerTest.class);
    var appender = new ListAppender<ILoggingEvent>();
    appender.start();
    logger.addAppender(appender);

    try (var ignored = TraceContext.create("trace-log-1").activate()) {
      new StructuredLogger(StructuredLoggerTest.class)
          .info("tool.invoke", Map.of("api_key", "secret-value", "tool", "lookup"));
    } finally {
      logger.detachAppender(appender);
      appender.stop();
    }

    assertThat(appender.list).hasSize(1);
    assertThat(appender.list.getFirst().getFormattedMessage())
        .contains("traceId=trace-log-1")
        .contains("event=tool.invoke")
        .contains("tool=lookup")
        .doesNotContain("secret-value");
  }
}
