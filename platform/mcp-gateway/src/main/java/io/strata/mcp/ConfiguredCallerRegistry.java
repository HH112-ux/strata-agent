package io.strata.mcp;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Authenticates configured credentials and resolves server-authoritative caller scopes.
 *
 * @author Caspian
 */
public final class ConfiguredCallerRegistry extends McpAuthenticator {

  private final Map<String, ConfiguredCaller> callersByCredential = new ConcurrentHashMap<>();

  /**
   * Creates a registry from credentials mapped to configured callers.
   *
   * @param configuredCallers caller policies keyed by opaque credential
   */
  public ConfiguredCallerRegistry(Map<String, ConfiguredCaller> configuredCallers) {
    configuredCallers.forEach(
        (credential, caller) -> {
          if (credential == null || credential.isBlank() || caller == null) {
            throw new IllegalArgumentException("credentials and configured callers are required");
          }
          callersByCredential.put(credential, caller);
        });
  }

  /**
   * Resolves a configured credential after validation by this registry.
   *
   * @param credential credential supplied by the trusted authentication edge
   * @return configured caller, or empty when the credential is invalid
   */
  @Override
  protected Optional<ConfiguredCaller> findCaller(String credential) {
    return Optional.ofNullable(callersByCredential.get(credential));
  }
}
