package io.strata.mcp;

import java.net.URI;
import java.util.Map;

/**
 * Transport-level MCP call with a cooperative sandbox capability guard.
 *
 * <p>The guard is not operating-system isolation. The transport must invoke it before every
 * resource or network access; bypassing it bypasses the sandbox boundary.
 *
 * @param serverName server name
 * @param serverVersion approved version bound to the transport registration
 * @param toolName tool name
 * @param arguments tool arguments
 * @param endpoint registered transport endpoint
 * @param sandbox capability guard for resource and network access
 * @author Caspian
 */
public record McpTransportCall(
    String serverName,
    String serverVersion,
    String toolName,
    Map<String, Object> arguments,
    URI endpoint,
    McpSandboxSession sandbox) {

  /** Creates an immutable transport call. */
  public McpTransportCall {
    arguments = Map.copyOf(arguments);
  }
}
