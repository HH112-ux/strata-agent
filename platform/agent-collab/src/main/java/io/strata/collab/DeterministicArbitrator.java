package io.strata.collab;

import io.strata.observability.StructuredLogger;
import io.strata.observability.TraceContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Filters and ranks agent opinions using the deterministic AC-2.3 policy.
 *
 * @author Caspian
 */
public final class DeterministicArbitrator {

  private final EvidenceCatalog catalog;
  private final PolicyEvaluator policyEvaluator;
  private final StructuredLogger logger = new StructuredLogger(DeterministicArbitrator.class);

  /**
   * Creates an arbitrator with verifiable evidence and a trusted policy evaluator.
   *
   * @param catalog evidence catalog
   * @param policyEvaluator trusted policy evaluator
   */
  public DeterministicArbitrator(EvidenceCatalog catalog, PolicyEvaluator policyEvaluator) {
    if (catalog == null || policyEvaluator == null) {
      throw new IllegalArgumentException("catalog and policyEvaluator must not be null");
    }
    this.catalog = catalog;
    this.policyEvaluator = policyEvaluator;
  }

  /**
   * Arbitrates a collection of opinions and records all filtering and ranking values.
   *
   * @param traceId trace identifier
   * @param opinions agent opinions
   * @return deterministic consensus output
   */
  public ConsensusOutput arbitrate(String traceId, List<AgentOpinion> opinions) {
    if (traceId == null || traceId.isBlank() || opinions == null) {
      throw new IllegalArgumentException("traceId and opinions must not be blank");
    }
    var ranked = new ArrayList<RankedOpinion>();
    var exclusions = new ArrayList<ExcludedOpinion>();
    var seenSources = new HashSet<SourceKey>();
    for (var opinion : opinions) {
      String exclusion;
      if (!matchesTrace(traceId, opinion)) {
        exclusion = "trace_mismatch";
      } else if (!seenSources.add(sourceKey(opinion))) {
        exclusion = "duplicate_source";
      } else {
        exclusion = exclusionReason(opinion);
      }
      if (exclusion != null) {
        exclusions.add(new ExcludedOpinion(opinion, exclusion));
        continue;
      }
      var count = opinion.evidence().stream().map(Evidence::id).distinct().count();
      ranked.add(new RankedOpinion(opinion, Math.toIntExact(count), opinion.confidence()));
    }
    ranked.sort(
        Comparator.comparingInt(RankedOpinion::verifiableEvidenceCount)
            .reversed()
            .thenComparing(RankedOpinion::confidence, Comparator.reverseOrder())
            .thenComparing(value -> value.opinion().roleId())
            .thenComparing(value -> value.opinion().conclusion())
            .thenComparing(value -> sourceKey(value.opinion()).traceId())
            .thenComparing(value -> sourceKey(value.opinion()).senderId())
            .thenComparing(value -> sourceKey(value.opinion()).recipientId())
            .thenComparing(value -> sourceKey(value.opinion()).messageId()));
    exclusions.sort(
        Comparator.comparing((ExcludedOpinion value) -> value.opinion().roleId())
            .thenComparing(ExcludedOpinion::reason)
            .thenComparing(value -> value.opinion().conclusion())
            .thenComparing(value -> sourceKey(value.opinion()).traceId())
            .thenComparing(value -> sourceKey(value.opinion()).senderId())
            .thenComparing(value -> sourceKey(value.opinion()).recipientId())
            .thenComparing(value -> sourceKey(value.opinion()).messageId()));

    ConsensusStatus status;
    AgentOpinion winner = null;
    String reason;
    if (ranked.isEmpty()) {
      status = ConsensusStatus.PENDING_HUMAN;
      reason = "no_compliant_opinions";
    } else if (ranked.size() > 1 && tiedForFirst(ranked.get(0), ranked.get(1))) {
      status = ConsensusStatus.PENDING_HUMAN;
      reason = "tie_at_highest_score";
    } else {
      status = ConsensusStatus.COMPLETED;
      winner = ranked.getFirst().opinion();
      reason = "unique_highest_score";
    }
    try (var ignored = TraceContext.create(traceId).activate()) {
      logger.info(
          "collab.arbitration",
          Map.of(
              "status", status.name(),
              "reason", reason,
              "ranked", ranked.size(),
              "excluded", exclusions.size()));
    }
    return new ConsensusOutput(traceId, status, winner, reason, ranked, exclusions);
  }

  private boolean matchesTrace(String traceId, AgentOpinion opinion) {
    return traceId.equals(opinion.source().message().traceId())
        && traceId.equals(opinion.source().result().traceId());
  }

  private SourceKey sourceKey(AgentOpinion opinion) {
    var message = opinion.source().message();
    return new SourceKey(
        message.traceId(), message.senderId(), message.recipientId(), message.messageId());
  }

  private String exclusionReason(AgentOpinion opinion) {
    var violations = policyEvaluator.evaluate(opinion.source());
    if (!violations.isEmpty()) {
      return violations.stream()
          .map(value -> value.name().toLowerCase(Locale.ROOT) + "_violation")
          .sorted()
          .collect(Collectors.joining(";"));
    }
    if (opinion.confidence() == null) {
      return "missing_confidence";
    }
    if (!Double.isFinite(opinion.confidence())
        || opinion.confidence() < 0
        || opinion.confidence() > 1) {
      return "invalid_confidence";
    }
    for (var evidence : opinion.evidence()) {
      if (!catalog.verify(evidence)) {
        return "unverifiable_evidence:" + evidence.id();
      }
    }
    return null;
  }

  private boolean tiedForFirst(RankedOpinion first, RankedOpinion second) {
    return first.verifiableEvidenceCount() == second.verifiableEvidenceCount()
        && first.confidence() == second.confidence();
  }

  private record SourceKey(String traceId, String senderId, String recipientId, String messageId) {}
}
