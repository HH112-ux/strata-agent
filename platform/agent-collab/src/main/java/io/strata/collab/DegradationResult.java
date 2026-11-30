package io.strata.collab;

import io.strata.agent.loop.AgentResult;
import java.util.List;

/**
 * Outcome of one bounded failure-degradation decision.
 *
 * @param result final agent result
 * @param attempts number of agent invocations
 * @param fallbackUsed whether the alternate agent was invoked
 * @param confidence authenticated confidence from the successful output, when available
 * @param evidence authenticated evidence from the successful output, when available
 * @author Caspian
 */
public record DegradationResult(
    AgentResult result,
    int attempts,
    boolean fallbackUsed,
    Double confidence,
    List<Evidence> evidence) {

  /** Creates an immutable degradation outcome. */
  public DegradationResult {
    evidence = evidence == null ? List.of() : List.copyOf(evidence);
  }

  /**
   * Creates a degradation outcome without consensus metadata.
   *
   * @param result final agent result
   * @param attempts number of agent invocations
   * @param fallbackUsed whether the alternate agent was invoked
   */
  public DegradationResult(AgentResult result, int attempts, boolean fallbackUsed) {
    this(result, attempts, fallbackUsed, null, List.of());
  }
}
