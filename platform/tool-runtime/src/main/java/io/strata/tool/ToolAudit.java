package io.strata.tool;

/**
 * Persists or emits tool audit records.
 *
 * @author Caspian
 */
public interface ToolAudit {

  /**
   * Records one invocation.
   *
   * @param record audit record
   */
  void record(ToolAuditRecord record);
}
