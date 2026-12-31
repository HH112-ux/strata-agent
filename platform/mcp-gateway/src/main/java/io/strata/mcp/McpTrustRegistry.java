package io.strata.mcp;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry and validator for approved MCP server versions, scopes, and consent.
 *
 * @author Caspian
 */
public final class McpTrustRegistry {

  private final Map<String, McpServerTrust> servers = new ConcurrentHashMap<>();

  /** Creates an empty MCP trust registry. */
  public McpTrustRegistry() {}

  /**
   * Registers or replaces a server trust policy.
   *
   * @param trust trust policy
   * @return this registry
   */
  public McpTrustRegistry register(McpServerTrust trust) {
    servers.put(trust.serverName(), trust);
    return this;
  }

  /**
   * Finds a registered server policy.
   *
   * @param serverName server name
   * @return trust policy, or empty when unregistered
   */
  public Optional<McpServerTrust> find(String serverName) {
    return Optional.ofNullable(servers.get(serverName));
  }

  /**
   * Validates server registration, registered version, tool scopes, and per-caller consent.
   *
   * @param serverName server name
   * @param registeredVersion version bound to the transport registration
   * @param requiredScopes scopes required by the tool
   * @param caller verified caller principal
   * @return validation decision
   */
  public Decision validate(
      String serverName,
      String registeredVersion,
      Set<String> requiredScopes,
      VerifiedCaller caller) {
    if (caller == null) {
      return Decision.reject(McpErrorCode.PERMISSION_DENIED, "caller is not authenticated");
    }
    var trust = servers.get(serverName);
    if (trust == null) {
      return Decision.reject(McpErrorCode.TRUST_DENIED, "server is not registered");
    }
    return validate(trust, registeredVersion, requiredScopes, caller);
  }

  Decision validate(
      McpServerTrust trust,
      String registeredVersion,
      Set<String> requiredScopes,
      VerifiedCaller caller) {
    if (caller == null) {
      return Decision.reject(McpErrorCode.PERMISSION_DENIED, "caller is not authenticated");
    }
    if (!trust.pinnedVersion().equals(registeredVersion)) {
      return Decision.reject(
          McpErrorCode.VERSION_MISMATCH, "server version differs from pinned version");
    }
    if (!trust.allowedScopes().containsAll(requiredScopes)) {
      return Decision.reject(
          McpErrorCode.SCOPE_DENIED, "tool scopes exceed registered server scopes");
    }
    var consentedScopes = trust.clientConsents().get(caller.callerId());
    if (consentedScopes == null) {
      return Decision.reject(McpErrorCode.CONSENT_REQUIRED, "caller consent is missing");
    }
    if (!consentedScopes.containsAll(requiredScopes)) {
      return Decision.reject(
          McpErrorCode.CONSENT_REQUIRED, "caller consent does not cover tool scopes");
    }
    return Decision.allow();
  }

  /**
   * Trust validation outcome.
   *
   * @param allowed whether validation succeeded
   * @param errorCode failure code, or null when allowed
   * @param reason non-sensitive explanation
   * @author Caspian
   */
  public record Decision(boolean allowed, McpErrorCode errorCode, String reason) {

    private static Decision allow() {
      return new Decision(true, null, "allowed");
    }

    private static Decision reject(McpErrorCode errorCode, String reason) {
      return new Decision(false, errorCode, reason);
    }
  }
}
