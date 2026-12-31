package io.strata.agent.tool;

/**
 * Normalized tool execution outcome.
 *
 * @param success whether the tool completed successfully
 * @param output tool output
 * @param errorCode stable error code when unsuccessful
 * @author Caspian
 */
public record ToolResult(boolean success, String output, String errorCode) {

  /**
   * Creates a successful result.
   *
   * @param output tool output
   * @return successful result
   */
  public static ToolResult success(String output) {
    return new ToolResult(true, output, null);
  }

  /**
   * Creates a failed result.
   *
   * @param errorCode stable domain error code
   * @return failed result
   */
  public static ToolResult failure(String errorCode) {
    return new ToolResult(false, null, errorCode);
  }
}
