package io.strata.mcp;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Registered trust policy for one MCP server.
 *
 * @param serverName registered server name
 * @param pinnedVersion exact approved server version
 * @param allowedScopes scopes the server may expose
 * @param clientConsents scopes explicitly consented to by each caller
 * @author Caspian
 */
public record McpServerTrust(
    String serverName,
    String pinnedVersion,
    Set<String> allowedScopes,
    Map<String, Set<String>> clientConsents) {

  /** Creates an immutable validated trust policy. */
  public McpServerTrust {
    if (serverName == null
        || serverName.isBlank()
        || pinnedVersion == null
        || pinnedVersion.isBlank()) {
      throw new IllegalArgumentException("serverName and pinnedVersion must not be blank");
    }
    allowedScopes = Set.copyOf(allowedScopes);
    clientConsents =
        Map.copyOf(
            clientConsents.entrySet().stream()
                .collect(
                    Collectors.toMap(Map.Entry::getKey, entry -> Set.copyOf(entry.getValue()))));
  }
}
