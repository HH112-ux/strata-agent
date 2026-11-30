package io.strata.collab;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.agent.loop.AgentStatus;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeterministicArbitratorTest {

  private final EvidenceCatalog catalog = new EvidenceCatalog();

  @Test
  void derivesOpinionRoleAndConclusionFromAuthenticatedOutputForAc23() {
    catalog.register("e1", "locator:e1", "support for e1");
    var evidence = List.of(new Evidence("e1", "locator:e1", "support for e1"));
    var message =
        new AgentMessage(
            "m-analyst", "coordinator", "analyst", "inspect", "trace-1", Instant.EPOCH);
    var source =
        new RoutingRecord(
            message,
            new RoutingResult(
                AgentStatus.COMPLETED,
                "authenticated conclusion",
                "trace-1",
                "analyst",
                "analyst",
                "final_answer",
                1,
                0.5,
                evidence));
    var opinion = AgentOpinion.fromAuthenticatedOutput(source);

    assertThat(opinion.roleId()).isEqualTo("analyst");
    assertThat(opinion.conclusion()).isEqualTo("authenticated conclusion");
    assertThat(opinion.confidence()).isEqualTo(0.5);
    assertThat(opinion.evidence()).containsExactlyElementsOf(evidence);
    assertThat(opinion.source()).isSameAs(source);
  }
}
