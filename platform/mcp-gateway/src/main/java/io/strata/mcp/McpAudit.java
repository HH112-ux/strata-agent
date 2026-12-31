package io.strata.mcp;

/**
 * Sink for MCP gateway audit records.
 *
 * @author Caspian
 */
public interface McpAudit {

  /**
   * Records one completed gateway invocation.
   *
   * @param record audit record
   */
  void record(McpAuditRecord record);
}
