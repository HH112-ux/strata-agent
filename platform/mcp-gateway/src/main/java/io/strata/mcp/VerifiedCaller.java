package io.strata.mcp;

import java.util.Set;

/**
 * Immutable principal issued by a trusted MCP authenticator.
 *
 * <p>The caller identifier and scopes are copied from authenticated configuration. Callers cannot
 * construct this capability directly or supply a different identifier to the gateway.
 *
 * @author Caspian
 */
public final class VerifiedCaller {

  private final McpAuthenticator issuer;
  private final String callerId;
  private final Set<String> scopes;

  VerifiedCaller(McpAuthenticator issuer, String callerId, Set<String> scopes) {
    if (issuer == null || callerId == null || callerId.isBlank() || scopes == null) {
      throw new IllegalArgumentException("issuer, callerId, and scopes are required");
    }
    this.issuer = issuer;
    this.callerId = callerId;
    this.scopes = Set.copyOf(scopes);
  }

  /**
   * Returns the authenticated caller identifier used for consent and audit.
   *
   * @return verified caller identifier
   */
  public String callerId() {
    return callerId;
  }

  /**
   * Returns the immutable scopes granted by the authenticator.
   *
   * @return verified scopes
   */
  public Set<String> scopes() {
    return scopes;
  }

  boolean isIssuedBy(McpAuthenticator authenticator) {
    return issuer == authenticator;
  }
}
