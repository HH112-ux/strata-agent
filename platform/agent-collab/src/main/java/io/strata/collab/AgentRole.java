package io.strata.collab;

import java.time.Duration;
import java.util.Set;

/**
 * Role metadata used for routing, timeout, and degradation decisions.
 *
 * @param id unique role identifier
 * @param description human-readable purpose
 * @param allowedRecipients role identifiers that may receive messages from this role
 * @param timeout maximum handler execution time
 * @param workEffect side-effect classification used after failures
 * @param fallbackRoleId optional alternate role used for one safe retry
 * @author Caspian
 */
public record AgentRole(
    String id,
    String description,
    Set<String> allowedRecipients,
    Duration timeout,
    WorkEffect workEffect,
    String fallbackRoleId) {

  /** Creates a validated role definition. */
  public AgentRole {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("id must not be blank");
    }
    if (description == null || description.isBlank()) {
      throw new IllegalArgumentException("description must not be blank");
    }
    if (timeout == null || timeout.isNegative() || timeout.isZero()) {
      throw new IllegalArgumentException("timeout must be positive");
    }
    if (workEffect == null) {
      throw new IllegalArgumentException("workEffect must not be null");
    }
    allowedRecipients = Set.copyOf(allowedRecipients);
    if (fallbackRoleId != null && fallbackRoleId.isBlank()) {
      throw new IllegalArgumentException("fallbackRoleId must not be blank");
    }
    if (id.equals(fallbackRoleId)) {
      throw new IllegalArgumentException("fallbackRoleId must differ from id");
    }
  }
}
