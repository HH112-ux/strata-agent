package io.strata.collab;

/**
 * Classifies whether a failed agent invocation may be retried safely.
 *
 * @author Caspian
 */
public enum WorkEffect {
  /** The work has no side effects. */
  READ_ONLY,
  /** The work is safe to repeat because it is idempotent. */
  IDEMPOTENT,
  /** The work may have side effects and must not be retried automatically. */
  WRITE
}
