package io.strata.mcp;

import io.strata.agent.tool.ToolResult;

/**
 * MCP transport port for trusted, cooperatively sandboxed integrations.
 *
 * <p>This interface does not provide operating-system isolation. Implementations must call the
 * supplied {@link McpSandboxSession} guard before every resource or network access they perform. A
 * transport that bypasses the guard can escape the configured boundary.
 *
 * @author Caspian
 */
public interface McpTransport {

  /**
   * Returns the server version attested by the registered transport.
   *
   * <p>The gateway calls this before every tool execution and compares it with the version bound to
   * the transport registration. Implementations must return a locally cached value and must not
   * perform remote I/O or derive this value from tool arguments.
   *
   * @return attested server version
   */
  String serverVersion();

  /**
   * Invokes one remote MCP tool.
   *
   * <p>Implementations must use {@code call.sandbox()} before resource or network access.
   * Cancellation is cooperative: an implementation may ignore interrupts, and the gateway retains
   * its concurrency permit until this method actually returns or throws.
   *
   * @param call transport call context
   * @return tool result
   * @throws Exception when the remote invocation fails
   */
  ToolResult invoke(McpTransportCall call) throws Exception;
}
