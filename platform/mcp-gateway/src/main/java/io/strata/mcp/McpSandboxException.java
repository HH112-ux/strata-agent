package io.strata.mcp;

/**
 * Signals a denied MCP resource or network access attempt.
 *
 * @author Caspian
 */
public final class McpSandboxException extends RuntimeException {

  /** Audit-safe denial reason. */
  private final String reason;

  /**
   * Creates a sandbox violation with a restricted, audit-safe reason.
   *
   * @param reason non-sensitive denial reason
   */
  public McpSandboxException(String reason) {
    super(sanitize(reason));
    this.reason = sanitize(reason);
  }

  /**
   * Returns the audit-safe denial reason.
   *
   * @return denial reason
   */
  public String getReason() {
    return reason;
  }

  private static String sanitize(String reason) {
    if (reason != null && reason.contains("network")) {
      return "network endpoint is outside the registered boundary";
    }
    if (reason != null && reason.contains("resource")) {
      return "resource path is outside the registered boundary";
    }
    if (reason != null && reason.contains("policy")) {
      return "sandbox policy is not registered for server";
    }
    return "resource or network access is outside the registered boundary";
  }
}
