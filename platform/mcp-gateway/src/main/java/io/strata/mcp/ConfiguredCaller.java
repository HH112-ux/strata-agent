package io.strata.mcp;

import java.util.Set;

/**
 * Configured caller identity and its server-authoritative scopes.
 *
 * @param callerId configured caller identifier
 * @param scopes scopes granted by configuration
 * @author Caspian
 */
public record ConfiguredCaller(String callerId, Set<String> scopes) {

  /** Creates an immutable validated caller identity. */
  public ConfiguredCaller {
    if (callerId == null || callerId.isBlank()) {
      throw new IllegalArgumentException("callerId must not be blank");
    }
    scopes = Set.copyOf(scopes);
  }
}
