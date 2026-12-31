package io.strata.tool;

import io.strata.observability.StructuredLogger;
import java.util.Map;

/**
 * Emits tool audit records through structured logging.
 *
 * @author Caspian
 */
public final class StructuredToolAudit implements ToolAudit {

  private final StructuredLogger logger;

  /** Creates a structured audit sink. */
  public StructuredToolAudit() {
    logger = new StructuredLogger(StructuredToolAudit.class);
  }

  @Override
  public void record(ToolAuditRecord record) {
    logger.info(
        "tool.audit",
        Map.of(
            "traceId", record.traceId(),
            "tool", record.tool(),
            "status", record.status(),
            "duration_ms", record.durationMillis(),
            "argument_keys", record.argumentSummary(),
            "error_code", record.errorCode() == null ? "none" : record.errorCode()));
  }
}
