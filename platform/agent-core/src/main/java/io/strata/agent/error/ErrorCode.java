package io.strata.agent.error;

/**
 * Domain-prefixed error codes shared by all platform capabilities.
 *
 * @author Caspian
 */
public enum ErrorCode {

  /** Model invocation failure. */
  MODEL_CALL_FAILED("E-MODEL-CALL_FAILED"),
  /** Tool invocation rejected by policy. */
  TOOL_NOT_ALLOWED("E-TOOL-PERMISSION_DENIED"),
  /** Tool execution exceeded its timeout. */
  TOOL_TIMEOUT("E-TOOL-TIMEOUT"),
  /** Tool output exceeded its registered limit. */
  TOOL_OUTPUT_LIMIT("E-TOOL-OUTPUT_LIMIT"),
  /** Tool concurrency limit was reached. */
  TOOL_CONCURRENCY_LIMIT("E-TOOL-CONCURRENCY_LIMIT"),
  /** Tool handler failed. */
  TOOL_EXECUTION_FAILED("E-TOOL-EXECUTION_FAILED"),
  /** Workflow execution rejected. */
  WORKFLOW_REJECTED("E-WORKFLOW-REJECTED"),
  /** Permission denied. */
  PERMISSION_DENIED("E-PERM-DENIED"),
  /** Evaluation failed. */
  EVAL_FAILED("E-EVAL-FAILED"),
  /** Startup configuration is invalid. */
  CONFIG_INVALID("E-CONFIG-INVALID");

  private final String code;

  ErrorCode(String code) {
    this.code = code;
  }

  /**
   * Returns the stable serialized code.
   *
   * @return error code including domain prefix
   */
  public String getCode() {
    return code;
  }
}
