package io.strata.collab;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.agent.loop.AgentStatus;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DeterministicArbitratorTest {

  private final EvidenceCatalog catalog = new EvidenceCatalog();
  private final PolicyEvaluator policyEvaluator =
      source ->
          switch (source.result().executedBy()) {
            case "permission" -> Set.of(PolicyViolation.PERMISSION);
            case "security" -> Set.of(PolicyViolation.SECURITY);
            default -> Set.of();
          };
  private final DeterministicArbitrator arbitrator =
      new DeterministicArbitrator(catalog, policyEvaluator);

  @Test
  void derivesOpinionRoleAndConclusionFromAuthenticatedOutputForAc23() {
    register("e1");
    var evidence = List.of(new Evidence("e1", "locator:e1", "support for e1"));
    var source = routing("analyst", "authenticated conclusion", 0.5, evidence);
    var opinion = AgentOpinion.fromAuthenticatedOutput(source);

    assertThat(opinion.roleId()).isEqualTo("analyst");
    assertThat(opinion.conclusion()).isEqualTo("authenticated conclusion");
    assertThat(opinion.confidence()).isEqualTo(0.5);
    assertThat(opinion.evidence()).containsExactlyElementsOf(evidence);
    assertThat(opinion.source()).isSameAs(source);
  }

  @Test
  void doesNotAcceptCallerSuppliedOpinionMetadataForAc23() {
    register("e1");
    var source = routing("analyst", "authenticated conclusion");
    var opinion = AgentOpinion.fromAuthenticatedOutput(source);

    assertThat(opinion.confidence()).isNull();
    assertThat(opinion.evidence()).isEmpty();
    assertThat(AgentOpinion.class.getConstructors()).isEmpty();
    assertThat(Arrays.stream(AgentOpinion.class.getMethods()))
        .noneMatch(
            method ->
                method.getName().equals("fromAuthenticatedOutput")
                    && method.getParameterCount() == 3);
  }

  @Test
  void excludesTrustedPolicyViolationsBeforeRankingForAc23() {
    register("e1", "e2", "e3");
    var permissionViolation =
        opinion("permission", "unsafe permission conclusion", 1.0, "e1", "e2", "e3");
    var securityViolation =
        opinion("security", "unsafe security conclusion", 1.0, "e1", "e2", "e3");
    var compliant = opinion("analyst", "compliant", 0.5, "e1");

    ConsensusOutput result =
        arbitrator.arbitrate("trace-1", List.of(permissionViolation, securityViolation, compliant));

    assertThat(result.status()).isEqualTo(ConsensusStatus.COMPLETED);
    assertThat(result.winner().roleId()).isEqualTo("analyst");
    assertThat(result.rankedOpinions()).hasSize(1);
    assertThat(result.exclusions())
        .extracting(ExcludedOpinion::reason)
        .anyMatch(reason -> reason.contains("permission_violation"))
        .anyMatch(reason -> reason.contains("security_violation"));
  }

  @Test
  void excludesMissingAndInvalidConfidenceForAc23() {
    register("e1");
    var missing = opinion("missing", "missing", null, "e1");
    var negative = opinion("negative", "negative", -0.1, "e1");
    var aboveOne = opinion("above", "above", 1.1, "e1");
    var notANumber = opinion("nan", "nan", Double.NaN, "e1");
    var compliant = opinion("analyst", "compliant", 0.5, "e1");

    ConsensusOutput result =
        arbitrator.arbitrate(
            "trace-1", List.of(missing, negative, aboveOne, notANumber, compliant));

    assertThat(result.winner().roleId()).isEqualTo("analyst");
    assertThat(result.exclusions())
        .extracting(ExcludedOpinion::reason)
        .anyMatch(reason -> reason.equals("missing_confidence"))
        .anyMatch(reason -> reason.equals("invalid_confidence"))
        .noneMatch(reason -> reason.contains("unverifiable"));
  }

  @Test
  void excludesOpinionWhenAnyEvidenceCannotBeLocatedForAc23() {
    register("e1");
    var invalid = opinion("analyst", "invalid", 0.9, "e1", "missing");
    var compliant = opinion("reviewer", "compliant", 0.5, "e1");

    ConsensusOutput result = arbitrator.arbitrate("trace-1", List.of(invalid, compliant));

    assertThat(result.winner().roleId()).isEqualTo("reviewer");
    assertThat(result.exclusions())
        .singleElement()
        .satisfies(
            excluded -> {
              assertThat(excluded.opinion().roleId()).isEqualTo("analyst");
              assertThat(excluded.reason()).isEqualTo("unverifiable_evidence:missing");
            });
  }

  @Test
  void excludesOpinionWhoseSourceTraceDiffersFromArbitrationForAc23() {
    register("e1");
    var evidence = List.of(new Evidence("e1", "locator:e1", "support for e1"));
    var opinion =
        AgentOpinion.fromAuthenticatedOutput(
            routing("analyst", "other trace", "trace-other", "m-other", 0.9, evidence));

    ConsensusOutput result = arbitrator.arbitrate("trace-1", List.of(opinion));

    assertThat(result.status()).isEqualTo(ConsensusStatus.PENDING_HUMAN);
    assertThat(result.rankedOpinions()).isEmpty();
    assertThat(result.exclusions())
        .singleElement()
        .satisfies(excluded -> assertThat(excluded.reason()).isEqualTo("trace_mismatch"));
  }

  @Test
  void excludesDuplicateSourceOpinionsForAc23() {
    register("e1");
    var opinion = opinion("analyst", "same source", 0.9, "e1");

    ConsensusOutput result = arbitrator.arbitrate("trace-1", List.of(opinion, opinion));

    assertThat(result.status()).isEqualTo(ConsensusStatus.COMPLETED);
    assertThat(result.rankedOpinions()).hasSize(1);
    assertThat(result.exclusions())
        .singleElement()
        .satisfies(excluded -> assertThat(excluded.reason()).isEqualTo("duplicate_source"));
  }

  @Test
  void ranksVerifiableEvidenceCountBeforeConfidenceForAc23() {
    register("e1", "e2", "e3");
    var stronger = opinion("analyst", "two sources", 0.7, "e1", "e2");
    var confident = opinion("reviewer", "one source", 0.99, "e3");

    ConsensusOutput result = arbitrator.arbitrate("trace-1", List.of(confident, stronger));

    assertThat(result.status()).isEqualTo(ConsensusStatus.COMPLETED);
    assertThat(result.winner().roleId()).isEqualTo("analyst");
    assertThat(result.rankedOpinions())
        .extracting(RankedOpinion::verifiableEvidenceCount)
        .containsExactly(2, 1);
    assertThat(result.rankedOpinions())
        .extracting(RankedOpinion::confidence)
        .containsExactly(0.7, 0.99);
  }

  @Test
  void usesConfidenceWhenEvidenceCountsTieForAc23() {
    register("e1", "e2");
    var lower = opinion("analyst", "lower", 0.8, "e1");
    var higher = opinion("reviewer", "higher", 0.9, "e2");

    ConsensusOutput result = arbitrator.arbitrate("trace-1", List.of(lower, higher));

    assertThat(result.winner().roleId()).isEqualTo("reviewer");
    assertThat(result.reason()).isEqualTo("unique_highest_score");
  }

  @Test
  void marksPendingHumanWhenBothSortValuesTieForAc23() {
    register("e1", "e2");
    var first = opinion("analyst", "first", 0.9, "e1");
    var second = opinion("reviewer", "second", 0.9, "e2");

    ConsensusOutput result = arbitrator.arbitrate("trace-1", List.of(first, second));

    assertThat(result.status()).isEqualTo(ConsensusStatus.PENDING_HUMAN);
    assertThat(result.winner()).isNull();
    assertThat(result.reason()).isEqualTo("tie_at_highest_score");
    assertThat(result.rankedOpinions()).hasSize(2);
  }

  @Test
  void marksPendingHumanWhenNoCompliantOpinionsRemainForAc23() {
    register("e1");
    var invalid = opinion("security", "invalid", null, "e1");

    ConsensusOutput result = arbitrator.arbitrate("trace-1", List.of(invalid));

    assertThat(result.status()).isEqualTo(ConsensusStatus.PENDING_HUMAN);
    assertThat(result.winner()).isNull();
    assertThat(result.reason()).isEqualTo("no_compliant_opinions");
    assertThat(result.rankedOpinions()).isEmpty();
    assertThat(result.exclusions()).hasSize(1);
  }

  @Test
  void producesSameOutputRegardlessOfInputOrderForAc23() {
    register("e1", "e2", "e3");
    var first = opinion("analyst", "first", 0.8, "e1", "e2");
    var second = opinion("reviewer", "second", 0.9, "e3");
    var excluded = opinion("permission", "excluded", 1.0, "e1");

    ConsensusOutput forward = arbitrator.arbitrate("trace-1", List.of(first, second, excluded));
    ConsensusOutput reversed = arbitrator.arbitrate("trace-1", List.of(excluded, second, first));

    assertThat(reversed).isEqualTo(forward);
    assertThat(forward.exclusions())
        .extracting(value -> value.opinion().roleId())
        .containsExactly("permission");
  }

  @Test
  void ordersExactMetricTiesBySourceIdentityForAc23() {
    register("e1", "e2", "e3");
    var third = opinionFromSource("analyst", "same conclusion", 0.9, "m-c", "e3");
    var first = opinionFromSource("analyst", "same conclusion", 0.9, "m-a", "e1");
    var second = opinionFromSource("analyst", "same conclusion", 0.9, "m-b", "e2");

    ConsensusOutput forward = arbitrator.arbitrate("trace-1", List.of(third, first, second));
    ConsensusOutput reversed = arbitrator.arbitrate("trace-1", List.of(second, first, third));

    assertThat(reversed).isEqualTo(forward);
    assertThat(forward.status()).isEqualTo(ConsensusStatus.PENDING_HUMAN);
    assertThat(forward.winner()).isNull();
    assertThat(forward.reason()).isEqualTo("tie_at_highest_score");
    assertThat(forward.rankedOpinions())
        .extracting(value -> value.opinion().source().message().messageId())
        .containsExactly("m-a", "m-b", "m-c");
    assertThat(forward.rankedOpinions())
        .extracting(RankedOpinion::verifiableEvidenceCount)
        .containsExactly(1, 1, 1);
    assertThat(forward.rankedOpinions())
        .extracting(RankedOpinion::confidence)
        .containsExactly(0.9, 0.9, 0.9);
  }

  @Test
  void ordersTiedExclusionsByConclusionAndSourceIdentityForAc23() {
    register("e1");
    var beta = opinionFromSource("permission", "beta", 1.0, "m-z", "e1");
    var alphaSecond = opinionFromSource("permission", "alpha", 1.0, "m-b", "e1");
    var alphaFirst = opinionFromSource("permission", "alpha", 1.0, "m-a", "e1");

    ConsensusOutput forward =
        arbitrator.arbitrate("trace-1", List.of(beta, alphaSecond, alphaFirst));
    ConsensusOutput reversed =
        arbitrator.arbitrate("trace-1", List.of(alphaFirst, alphaSecond, beta));

    assertThat(reversed).isEqualTo(forward);
    assertThat(forward.exclusions())
        .extracting(value -> value.opinion().source().message().messageId())
        .containsExactly("m-a", "m-b", "m-z");
  }

  private void register(String... ids) {
    for (String id : ids) {
      catalog.register(id, "locator:" + id, "authoritative source says support for " + id);
    }
  }

  private AgentOpinion opinion(
      String roleId, String conclusion, Double confidence, String... evidenceIds) {
    return opinionFromSource(roleId, conclusion, confidence, "m-" + roleId, evidenceIds);
  }

  private AgentOpinion opinionFromSource(
      String roleId,
      String conclusion,
      Double confidence,
      String messageId,
      String... evidenceIds) {
    var evidence =
        Arrays.stream(evidenceIds)
            .map(id -> new Evidence(id, "locator:" + id, "support for " + id))
            .toList();
    return AgentOpinion.fromAuthenticatedOutput(
        routing(roleId, conclusion, "trace-1", messageId, confidence, evidence));
  }

  private RoutingRecord routing(String roleId, String conclusion) {
    return routing(roleId, conclusion, null, List.of());
  }

  private RoutingRecord routing(
      String roleId, String conclusion, Double confidence, List<Evidence> evidence) {
    return routing(roleId, conclusion, "trace-1", "m-" + roleId, confidence, evidence);
  }

  private RoutingRecord routing(
      String roleId, String conclusion, String traceId, String messageId) {
    return routing(roleId, conclusion, traceId, messageId, null, List.of());
  }

  private RoutingRecord routing(
      String roleId,
      String conclusion,
      String traceId,
      String messageId,
      Double confidence,
      List<Evidence> evidence) {
    var message =
        new AgentMessage(messageId, "coordinator", roleId, "inspect", traceId, Instant.EPOCH);
    return new RoutingRecord(
        message,
        new RoutingResult(
            AgentStatus.COMPLETED,
            conclusion,
            traceId,
            roleId,
            roleId,
            "final_answer",
            1,
            confidence,
            evidence));
  }
}
