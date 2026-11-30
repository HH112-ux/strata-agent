package io.strata.collab;

import io.strata.agent.loop.AgentStatus;
import java.util.List;
import java.util.Objects;

/**
 * One agent conclusion bound to an authenticated routing output.
 *
 * <p>Confidence and evidence are read only from the router-issued source record. Callers cannot
 * declare the originating role, conclusion, policy violations, confidence, or evidence.
 *
 * @author Caspian
 */
public final class AgentOpinion {

  private final RoutingRecord source;
  private final Double confidence;
  private final List<Evidence> evidence;

  private AgentOpinion(RoutingRecord source) {
    if (source == null) {
      throw new IllegalArgumentException("source must not be null");
    }
    if (source.result().status() != AgentStatus.COMPLETED
        || source.result().output() == null
        || source.result().output().isBlank()) {
      throw new IllegalArgumentException("source must contain a completed agent output");
    }
    if (source.result().executedBy() == null || source.result().executedBy().isBlank()) {
      throw new IllegalArgumentException("source must identify the executing role");
    }
    this.source = source;
    this.confidence = source.result().confidence();
    this.evidence = List.copyOf(source.result().evidence());
  }

  /**
   * Creates an opinion from a completed authenticated routing output.
   *
   * @param source authenticated routing record
   * @return provenance-bound opinion
   */
  public static AgentOpinion fromAuthenticatedOutput(RoutingRecord source) {
    return new AgentOpinion(source);
  }

  /**
   * Returns the authenticated routing record that produced this opinion.
   *
   * @return router-issued source record
   */
  public RoutingRecord source() {
    return source;
  }

  /**
   * Returns the authenticated confidence from the source output.
   *
   * @return confidence, or {@code null} when unavailable
   */
  public Double confidence() {
    return confidence;
  }

  /**
   * Returns the authenticated evidence from the source output.
   *
   * @return immutable evidence list
   */
  public List<Evidence> evidence() {
    return evidence;
  }

  /**
   * Returns the role that produced the authenticated output.
   *
   * @return authenticated executing role
   */
  public String roleId() {
    return source.result().executedBy();
  }

  /**
   * Returns the exact authenticated agent output used as the conclusion.
   *
   * @return routed output
   */
  public String conclusion() {
    return source.result().output();
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof AgentOpinion opinion
        && source.equals(opinion.source)
        && Objects.equals(confidence, opinion.confidence)
        && evidence.equals(opinion.evidence);
  }

  @Override
  public int hashCode() {
    return Objects.hash(source, confidence, evidence);
  }

  @Override
  public String toString() {
    return "AgentOpinion[source="
        + source
        + ", confidence="
        + confidence
        + ", evidence="
        + evidence
        + "]";
  }
}
