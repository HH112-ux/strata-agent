package io.strata.mcp;

import java.net.URI;
import java.nio.file.Path;
import java.util.Map;

/**
 * Capability guard that trusted transports must use before resource or network access.
 *
 * <p>This is a cooperative check, not operating-system isolation.
 *
 * @author Caspian
 */
public final class McpSandboxSession {

  private final McpSandboxPolicy policy;
  private final Map<Path, Path> pinnedRoots;

  McpSandboxSession(McpSandboxPolicy policy, Map<Path, Path> pinnedRoots) {
    this.policy = policy;
    this.pinnedRoots = pinnedRoots;
  }

  /**
   * Requires an exact registered network endpoint.
   *
   * @param endpoint endpoint to access
   * @throws McpSandboxException when the endpoint is outside the policy
   */
  public void requireNetwork(URI endpoint) {
    if (endpoint == null || !policy.allowedEndpoints().contains(endpoint.normalize())) {
      throw new McpSandboxException("network endpoint is outside the registered boundary");
    }
  }
}
