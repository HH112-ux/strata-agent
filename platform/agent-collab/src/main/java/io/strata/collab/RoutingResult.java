package io.strata.collab;

import io.strata.agent.loop.AgentStatus;
import java.util.List;

/**
 * Final routing outcome with trace, degradation, and authenticated opinion metadata.
 *
 * @param status terminal agent status
 * @param output final agent output when available
 * @param traceId trace identifier
 * @param recipientId originally addressed role
 * @param executedBy role that produced the final outcome
 * @param terminationReason machine-readable routing or agent reason
 * @param attempts number of handler invocations
 * @param confidence authenticated confidence from the successful output, when available
 * @param evidence authenticated evidence from the successful output, when available
 * @author Caspian
 */
public record RoutingResult(
    AgentStatus status,
    String output,
    String traceId,
    String recipientId,
    String executedBy,
    String terminationReason,
    int attempts,
    Double confidence,
    List<Evidence> evidence) {

  /** Creates an immutable routing outcome. */
  public RoutingResult {
    evidence = evidence == null ? List.of() : List.copyOf(evidence);
  }

  /**
   * Creates a routing outcome without consensus metadata.
   *
   * @param status terminal agent status
   * @param output final agent output when available
   * @param traceId trace identifier
   * @param recipientId originally addressed role
   * @param executedBy role that produced the final outcome
   * @param terminationReason machine-readable routing or agent reason
   * @param attempts number of handler invocations
   */
  public RoutingResult(
      AgentStatus status,
      String output,
      String traceId,
      String recipientId,
      String executedBy,
      String terminationReason,
      int attempts) {
    this(
        status,
        output,
        traceId,
        recipientId,
        executedBy,
        terminationReason,
        attempts,
        null,
        List.of());
  }
}
