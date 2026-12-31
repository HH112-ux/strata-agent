package io.strata.collab;

import java.util.Set;

/**
 * Trusted policy boundary used to disqualify routed agent outputs before ranking.
 *
 * @author Caspian
 */
@FunctionalInterface
public interface PolicyEvaluator {

  /**
   * Evaluates hard policy constraints for one authenticated routing output.
   *
   * @param source authenticated routing record
   * @return immutable set of violations; an empty set means the output is compliant
   */
  Set<PolicyViolation> evaluate(RoutingRecord source);
}
