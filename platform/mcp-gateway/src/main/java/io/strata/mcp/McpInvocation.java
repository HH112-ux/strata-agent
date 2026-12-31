package io.strata.mcp;

import java.util.Map;

/**
 * One authenticated MCP tool invocation request.
 *
 * <p>Identity is carried as a verified capability. Server version is deliberately absent because
 * the gateway binds and verifies it from transport registration.
 *
 * @param caller verified principal issued by the configured authenticator
 * @param serverName MCP server name
 * @param toolName registered MCP tool name
 * @param arguments tool arguments
 * @param traceId trace identifier
 * @author Caspian
 */
public record McpInvocation(
    VerifiedCaller caller,
    String serverName,
    String toolName,
    Map<String, Object> arguments,
    String traceId) {

  /** Creates an immutable validated invocation. */
  public McpInvocation {
    if (caller == null
        || serverName == null
        || serverName.isBlank()
        || toolName == null
        || toolName.isBlank()
        || traceId == null
        || traceId.isBlank()) {
      throw new IllegalArgumentException("invocation identifiers must not be blank");
    }
    arguments = Map.copyOf(arguments);
  }
}
