package io.strata.mcp;

/**
 * Normalized MCP gateway outcome.
 *
 * @param success whether the tool completed successfully
 * @param output tool output, or null on failure
 * @param errorCode stable error code, or null on success
 * @param status terminal gateway status
 * @param retryAfterSeconds rate-limit retry hint in seconds
 * @param message non-sensitive result message
 * @param traceId trace identifier
 * @author Caspian
 */
public record McpInvocationResult(
    boolean success,
    String output,
    String errorCode,
    String status,
    long retryAfterSeconds,
    String message,
    String traceId) {

  /**
   * Creates a successful result.
   *
   * @param output tool output
   * @param traceId trace identifier
   * @return successful result
   */
  public static McpInvocationResult success(String output, String traceId) {
    return new McpInvocationResult(true, output, null, "ok", 0, null, traceId);
  }

  /**
   * Creates a failed result.
   *
   * @param errorCode stable error code
   * @param status terminal status
   * @param retryAfterSeconds retry hint in seconds
   * @param message non-sensitive message
   * @param traceId trace identifier
   * @return failed result
   */
  public static McpInvocationResult failure(
      String errorCode, String status, long retryAfterSeconds, String message, String traceId) {
    return new McpInvocationResult(
        false, null, errorCode, status, retryAfterSeconds, message, traceId);
  }
}
