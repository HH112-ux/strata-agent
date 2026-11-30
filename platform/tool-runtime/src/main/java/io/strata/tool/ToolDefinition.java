package io.strata.tool;

import java.time.Duration;
import java.util.Map;
import java.util.Set;

/**
 * Registered tool metadata and execution policy.
 *
 * @param name unique tool name
 * @param description human-readable purpose
 * @param inputSchema JSON schema for arguments
 * @param scopes scopes required by the tool
 * @param timeout execution timeout
 * @param maxOutputBytes maximum UTF-8 output bytes
 * @param maxConcurrency maximum concurrent invocations
 * @author Caspian
 */
public record ToolDefinition(
    String name,
    String description,
    Map<String, Object> inputSchema,
    Set<String> scopes,
    Duration timeout,
    long maxOutputBytes,
    int maxConcurrency) {

  /** Creates a validated tool definition. */
  public ToolDefinition {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("name must not be blank");
    }
    if (timeout == null || timeout.isNegative() || timeout.isZero()) {
      throw new IllegalArgumentException("timeout must be positive");
    }
    if (maxOutputBytes <= 0) {
      throw new IllegalArgumentException("maxOutputBytes must be positive");
    }
    if (maxConcurrency <= 0) {
      throw new IllegalArgumentException("maxConcurrency must be positive");
    }
    inputSchema = Map.copyOf(inputSchema);
    scopes = Set.copyOf(scopes);
  }
}
