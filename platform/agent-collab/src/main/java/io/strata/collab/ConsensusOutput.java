package io.strata.collab;

import java.util.List;

/**
 * Auditable consensus output containing every opinion and arbitration value.
 *
 * @param traceId trace identifier
 * @param status terminal consensus status
 * @param winner unique winning opinion, or {@code null} when pending human
 * @param reason machine-readable arbitration reason
 * @param rankedOpinions compliant opinions in deterministic rank order
 * @param exclusions excluded opinions in deterministic role order
 * @author Caspian
 */
public record ConsensusOutput(
    String traceId,
    ConsensusStatus status,
    AgentOpinion winner,
    String reason,
    List<RankedOpinion> rankedOpinions,
    List<ExcludedOpinion> exclusions) {

  /** Creates an immutable consensus output. */
  public ConsensusOutput {
    rankedOpinions = List.copyOf(rankedOpinions);
    exclusions = List.copyOf(exclusions);
  }
}
