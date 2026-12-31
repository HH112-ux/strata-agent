package io.strata.mcp;

/**
 * Stable error codes returned by the MCP gateway.
 *
 * @author Caspian
 */
public enum McpErrorCode {
  /** Caller is unknown or lacks a required scope. */
  PERMISSION_DENIED("E-PERM-DENIED"),
  /** Caller exceeded the fixed-window invocation limit. */
  RATE_LIMITED("E-MCP-RATE_LIMITED"),
  /** Call attempted to escape a registered resource or network boundary. */
  SANDBOX_VIOLATION("E-MCP-SANDBOX_VIOLATION"),
  /** MCP server is not present in the trust registry. */
  TRUST_DENIED("E-MCP-TRUST_DENIED"),
  /** MCP server version differs from the pinned version. */
  VERSION_MISMATCH("E-MCP-VERSION_MISMATCH"),
  /** Tool requests scopes not granted to the trusted server. */
  SCOPE_DENIED("E-MCP-SCOPE_DENIED"),
  /** Caller has not consented to the required server scopes. */
  CONSENT_REQUIRED("E-MCP-CONSENT_REQUIRED"),
  /** Tool is not registered for the trusted server. */
  TOOL_NOT_FOUND("E-MCP-TOOL_NOT_FOUND"),
  /** MCP transport failed. */
  CALL_FAILED("E-MCP-CALL_FAILED"),
  /** MCP transport exceeded its timeout. */
  TIMEOUT("E-MCP-TIMEOUT");

  private final String code;

  McpErrorCode(String code) {
    this.code = code;
  }

  /**
   * Returns the serialized domain-prefixed error code.
   *
   * @return stable error code
   */
  public String getCode() {
    return code;
  }
}
