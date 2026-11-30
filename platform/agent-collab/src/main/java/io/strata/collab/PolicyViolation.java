package io.strata.collab;

/**
 * Hard policy constraints that disqualify an agent opinion.
 *
 * @author Caspian
 */
public enum PolicyViolation {
  /** The conclusion exceeds the agent's granted authority. */
  PERMISSION,
  /** The conclusion violates a security hard constraint. */
  SECURITY
}
