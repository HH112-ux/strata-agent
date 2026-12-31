package io.strata.collab;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry of collaboration roles, handlers, and per-role authentication keys.
 *
 * @author Caspian
 */
public final class RoleRegistry {

  private final Map<String, RegisteredRole> roles = new ConcurrentHashMap<>();
  private final Map<String, byte[]> authenticationKeys = new ConcurrentHashMap<>();
  private final Map<String, OpinionHandler> opinionHandlers = new ConcurrentHashMap<>();

  /** Creates an empty role registry. */
  public RoleRegistry() {}

  /**
   * Registers a role, its handler, and its private authentication key.
   *
   * @param role role policy
   * @param handler role implementation
   * @param authenticationKey HMAC key of at least 32 bytes
   */
  public void register(AgentRole role, AgentHandler handler, byte[] authenticationKey) {
    if (handler == null) {
      throw new IllegalArgumentException("handler must not be null");
    }
    if (authenticationKey == null || authenticationKey.length < 32) {
      throw new IllegalArgumentException("authenticationKey must contain at least 32 bytes");
    }
    var registered = new RegisteredRole(role, handler);
    if (roles.putIfAbsent(role.id(), registered) != null) {
      throw new IllegalArgumentException("role already registered: " + role.id());
    }
    authenticationKeys.put(role.id(), authenticationKey.clone());
  }

  /**
   * Registers a role whose handler returns authenticated consensus metadata.
   *
   * @param role role policy
   * @param handler role implementation
   * @param authenticationKey HMAC key of at least 32 bytes
   */
  public void registerOpinionHandler(
      AgentRole role, OpinionHandler handler, byte[] authenticationKey) {
    if (handler == null) {
      throw new IllegalArgumentException("handler must not be null");
    }
    register(
        role,
        message -> {
          var output = handler.handle(message);
          return output == null ? null : output.result();
        },
        authenticationKey);
    opinionHandlers.put(role.id(), handler);
  }

  /**
   * Finds a registered role.
   *
   * @param roleId role identifier
   * @return registered role or {@code null}
   */
  public RegisteredRole find(String roleId) {
    return roles.get(roleId);
  }

  /**
   * Lists registered roles in deterministic identifier order.
   *
   * @return immutable role list
   */
  public List<RegisteredRole> roles() {
    return roles.values().stream()
        .sorted((left, right) -> left.role().id().compareTo(right.role().id()))
        .toList();
  }

  byte[] authenticationKey(String roleId) {
    var key = authenticationKeys.get(roleId);
    return key == null ? null : key.clone();
  }

  OpinionHandler opinionHandler(String roleId) {
    return opinionHandlers.get(roleId);
  }

  /**
   * Registered role policy and handler.
   *
   * @param role role policy
   * @param handler role implementation
   * @author Caspian
   */
  public record RegisteredRole(AgentRole role, AgentHandler handler) {}
}
