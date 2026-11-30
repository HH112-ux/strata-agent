package io.strata.collab;

import io.strata.agent.loop.AgentResult;
import java.util.List;

/**
 * Agent execution output together with authenticated confidence and evidence fields.
 *
 * <p>Handlers that participate in consensus return this record so the router can retain the scoring
 * metadata as part of the authenticated routing record.
 *
 * @param result agent execution result
 * @param confidence confidence in the conclusion, or {@code null} when unavailable
 * @param evidence supporting evidence references
 * @author Caspian
 */
public record AgentOutput(AgentResult result, Double confidence, List<Evidence> evidence) {

  /** Creates an immutable agent output. */
  public AgentOutput {
    if (result == null) {
      throw new IllegalArgumentException("result must not be null");
    }
    evidence = evidence == null ? List.of() : List.copyOf(evidence);
  }

  /**
   * Wraps an agent result that does not provide consensus metadata.
   *
   * @param result agent execution result
   * @return output without confidence or evidence
   */
  public static AgentOutput from(AgentResult result) {
    return new AgentOutput(result, null, List.of());
  }
}
