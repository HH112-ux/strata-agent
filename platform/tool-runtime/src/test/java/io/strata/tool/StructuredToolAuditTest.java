package io.strata.tool;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class StructuredToolAuditTest {

  @Test
  void logsTraceIdFromAuditRecord() {
    var logger = (Logger) LoggerFactory.getLogger(StructuredToolAudit.class);
    var appender = new ListAppender<ILoggingEvent>();
    appender.start();
    logger.addAppender(appender);

    try {
      new StructuredToolAudit()
          .record(new ToolAuditRecord("trace-audit", "lookup", "ok", 12, "[q]", null));
    } finally {
      logger.detachAppender(appender);
      appender.stop();
    }

    assertThat(appender.list).hasSize(1);
    assertThat(appender.list.getFirst().getFormattedMessage())
        .contains("traceId=trace-audit")
        .contains("event=tool.audit")
        .contains("tool=lookup");
  }
}
