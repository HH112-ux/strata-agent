package io.strata.collab;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Evaluates role provenance and configured output policies for authenticated routing records.
 *
 * @author Caspian
 */
public final class RolePolicyEvaluator implements PolicyEvaluator {

  private final RoleRegistry registry;
  private final List<Rule> rules;

  /**
   * Creates an evaluator that enforces role provenance without additional output rules.
   *
   * @param registry source of trusted role definitions
   */
  public RolePolicyEvaluator(RoleRegistry registry) {
    this(registry, List.of());
  }

  /**
   * Creates an evaluator with additional trusted output rules.
   *
   * @param registry source of trusted role definitions
   * @param rules ordered policy rules
   */
  public RolePolicyEvaluator(RoleRegistry registry, List<Rule> rules) {
    if (registry == null || rules == null) {
      throw new IllegalArgumentException("registry and rules must not be null");
    }
    this.registry = registry;
    this.rules = List.copyOf(rules);
  }

  /**
   * Rejects outputs from unknown or unrelated roles and applies configured policy rules.
   *
   * @param source authenticated routing record
   * @return immutable policy violations
   */
  @Override
  public Set<PolicyViolation> evaluate(RoutingRecord source) {
    if (source == null) {
      throw new IllegalArgumentException("source must not be null");
    }
    var recipient = registry.find(source.message().recipientId());
    var executed = registry.find(source.result().executedBy());
    if (recipient == null || executed == null) {
      return Set.of(PolicyViolation.PERMISSION);
    }
    var primaryRole = executed.role().id().equals(recipient.role().id());
    var fallbackRole =
        recipient.role().fallbackRoleId() != null
            && executed.role().id().equals(recipient.role().fallbackRoleId());
    if (!primaryRole && !fallbackRole) {
      return Set.of(PolicyViolation.PERMISSION);
    }
    var violations = EnumSet.noneOf(PolicyViolation.class);
    for (var rule : rules) {
      violations.addAll(rule.evaluate(executed.role(), source.result().output()));
    }
    return Set.copyOf(violations);
  }

  /**
   * Trusted output policy evaluated with the executing role definition.
   *
   * @author Caspian
   */
  @FunctionalInterface
  public interface Rule {

    /**
     * Evaluates one routed output.
     *
     * @param role executing role definition
     * @param conclusion authenticated output
     * @return policy violations for this output
     */
    Set<PolicyViolation> evaluate(AgentRole role, String conclusion);
  }
}
