package io.strata.agent.loop;

/**
 * Terminal task states.
 *
 * @author Caspian
 */
public enum AgentStatus {
  /** Task completed with a final answer. */
  COMPLETED,
  /** Task requires human intervention. */
  PENDING_HUMAN,
  /** Task failed because a hard limit or execution error was reached. */
  FAILED
}
