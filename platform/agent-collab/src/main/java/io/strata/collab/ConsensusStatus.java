package io.strata.collab;

/**
 * Terminal consensus states.
 *
 * @author Caspian
 */
public enum ConsensusStatus {
  /** A unique highest-ranked compliant conclusion is available. */
  COMPLETED,
  /** No unique compliant conclusion is available and human review is required. */
  PENDING_HUMAN
}
