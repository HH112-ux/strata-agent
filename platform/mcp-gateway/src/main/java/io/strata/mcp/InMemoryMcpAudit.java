package io.strata.mcp;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

/**
 * Thread-safe in-memory MCP audit sink for prototype deployments.
 *
 * @author Caspian
 */
public final class InMemoryMcpAudit implements McpAudit {

  private final List<McpAuditRecord> records = new CopyOnWriteArrayList<>();

  /** Creates an empty in-memory audit sink. */
  public InMemoryMcpAudit() {}

  @Override
  public void record(McpAuditRecord record) {
    records.add(record);
  }

  /**
   * Returns an immutable snapshot of all records.
   *
   * @return audit records
   */
  public List<McpAuditRecord> records() {
    return List.copyOf(records);
  }

  /**
   * Queries records by trace identifier.
   *
   * @param traceId trace identifier
   * @return matching records
   */
  public List<McpAuditRecord> findByTraceId(String traceId) {
    return records.stream()
        .filter(record -> record.traceId().equals(traceId))
        .collect(Collectors.toList());
  }

  /**
   * Queries records by caller identifier.
   *
   * @param callerId caller identifier
   * @return matching records
   */
  public List<McpAuditRecord> findByCallerId(String callerId) {
    return records.stream()
        .filter(record -> record.callerId().equals(callerId))
        .collect(Collectors.toList());
  }
}
