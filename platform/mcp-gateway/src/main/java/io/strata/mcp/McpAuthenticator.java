package io.strata.mcp;

import java.util.Optional;

/**
 * Trusted authentication boundary for MCP callers.
 *
 * <p>Subclasses validate an external credential and resolve it to configured caller policy. Raw
 * caller identifiers are never authentication credentials. The final authentication method is the
 * only issuance point for {@link VerifiedCaller} capabilities.
 *
 * @author Caspian
 */
public abstract class McpAuthenticator {

  /** Creates a trusted authentication boundary. */
  protected McpAuthenticator() {}

  /**
   * Authenticates an opaque caller credential.
   *
   * @param credential credential supplied by the trusted authentication edge
   * @return verified principal, or empty when the credential is invalid
   */
  public final Optional<VerifiedCaller> authenticate(String credential) {
    if (credential == null || credential.isBlank()) {
      return Optional.empty();
    }
    return findCaller(credential)
        .map(caller -> new VerifiedCaller(this, caller.callerId(), caller.scopes()));
  }

  /**
   * Resolves a validated credential to server-authoritative caller policy.
   *
   * @param credential credential to validate
   * @return configured caller, or empty when authentication fails
   */
  protected abstract Optional<ConfiguredCaller> findCaller(String credential);
}
