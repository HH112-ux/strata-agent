package io.strata.mcp;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry of per-server resource and network sandbox policies.
 *
 * @author Caspian
 */
public final class McpSandbox {

  private final Map<String, RegisteredPolicy> policies = new ConcurrentHashMap<>();

  /** Creates an empty sandbox policy registry. */
  public McpSandbox() {}

  /**
   * Registers or replaces a server sandbox policy.
   *
   * @param policy sandbox policy
   */
  public void registerPolicy(McpSandboxPolicy policy) {
    var pinnedRoots = new LinkedHashMap<Path, Path>();
    for (Path root : policy.resourceRoots()) {
      try {
        pinnedRoots.put(root, root.toRealPath());
      } catch (IOException e) {
        throw new IllegalArgumentException("resource root cannot be resolved", e);
      }
    }
    policies.put(policy.serverName(), new RegisteredPolicy(policy, Map.copyOf(pinnedRoots)));
  }

  /**
   * Opens a capability guard for a registered server.
   *
   * @param serverName server name
   * @return sandbox session
   * @throws McpSandboxException when no policy is registered
   */
  public McpSandboxSession open(String serverName) {
    var registration = policies.get(serverName);
    if (registration == null) {
      throw new McpSandboxException("sandbox policy is not registered for server");
    }
    return new McpSandboxSession(registration.policy(), registration.pinnedRoots());
  }

  /**
   * Validates a transport endpoint against the server's network policy.
   *
   * @param serverName server name
   * @param endpoint transport endpoint
   * @throws McpSandboxException when the endpoint is outside the policy
   */
  public void validateEndpoint(String serverName, URI endpoint) {
    open(serverName).requireNetwork(endpoint);
  }

  private record RegisteredPolicy(McpSandboxPolicy policy, Map<Path, Path> pinnedRoots) {}
}
