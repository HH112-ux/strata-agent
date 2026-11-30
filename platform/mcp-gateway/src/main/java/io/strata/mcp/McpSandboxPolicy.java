package io.strata.mcp;

import java.nio.file.Path;
import java.util.Set;

/**
 * Resource and network boundaries registered for one MCP server.
 *
 * @param serverName server name
 * @param allowedEndpoints exact network endpoints the transport may use
 * @param resourceRoots filesystem roots the transport may read
 * @author Caspian
 */
public record McpSandboxPolicy(
    String serverName, Set<java.net.URI> allowedEndpoints, Set<Path> resourceRoots) {

  /** Creates an immutable normalized sandbox policy. */
  public McpSandboxPolicy {
    if (serverName == null || serverName.isBlank()) {
      throw new IllegalArgumentException("serverName must not be blank");
    }
    allowedEndpoints = Set.copyOf(allowedEndpoints.stream().map(java.net.URI::normalize).toList());
    resourceRoots =
        Set.copyOf(resourceRoots.stream().map(path -> path.toAbsolutePath().normalize()).toList());
  }
}
