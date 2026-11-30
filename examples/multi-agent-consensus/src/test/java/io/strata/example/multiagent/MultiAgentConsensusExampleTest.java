package io.strata.example.multiagent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import io.strata.agent.loop.AgentStatus;
import io.strata.collab.ConsensusStatus;
import org.junit.jupiter.api.Test;

class MultiAgentConsensusExampleTest {

  @Test
  void runsAuthenticatedConsensusWithSemanticConflictAndFailureFallbackForAc22Ac23Ac24() {
    MultiAgentConsensusExample.ExampleRun run = new MultiAgentConsensusExample().run();

    assertThat(run.consensus().status()).isEqualTo(ConsensusStatus.COMPLETED);
    assertThat(run.consensus().winner().conclusion())
        .isEqualTo("PostgreSQL is the authoritative store.");
    assertThat(run.consensus().winner().source()).isSameAs(run.routings().get(0));
    assertThat(run.consensus().rankedOpinions().getFirst().verifiableEvidenceCount()).isEqualTo(2);
    assertThat(run.consensus().rankedOpinions())
        .extracting(ranked -> ranked.confidence())
        .containsExactly(0.91, 0.87);
    assertThat(run.consensus().rankedOpinions())
        .flatExtracting(ranked -> ranked.opinion().evidence())
        .extracting(evidence -> evidence.id())
        .containsExactly("postgresql-decision", "postgresql-authority", "redis-non-authoritative");
    assertThat(run.consensus().exclusions()).isEmpty();
    assertThat(run.routings()).hasSize(2);
    assertThat(run.routings().get(0).result().executedBy()).isEqualTo("analyst");
    assertThat(run.routings().get(0).result().output())
        .isEqualTo("PostgreSQL is the authoritative store.");
    assertThat(run.routings().get(1).result().status()).isEqualTo(AgentStatus.COMPLETED);
    assertThat(run.routings().get(1).result().executedBy()).isEqualTo("reviewer-fallback");
    assertThat(run.routings().get(1).result().attempts()).isEqualTo(2);
    assertThat(run.routings().get(1).result().terminationReason())
        .contains("fallback_success")
        .contains("primary_failure=agent_handler_error");
    assertThat(run.routings().get(1).result().output())
        .isEqualTo("Redis is not authoritative and may only hold rebuildable state.")
        .isNotEqualTo(run.routings().get(0).result().output());
    assertThat(run.consensus().rankedOpinions())
        .extracting(ranked -> ranked.opinion().conclusion())
        .containsExactly(
            run.routings().get(0).result().output(), run.routings().get(1).result().output());
    assertThat(run.consensus().rankedOpinions())
        .extracting(ranked -> ranked.opinion().roleId())
        .containsExactly("analyst", "reviewer-fallback");
    assertThat(run.routings())
        .allSatisfy(record -> assertThat(record.result().traceId()).isEqualTo("trace-e05"));
  }

  @Test
  void runsMainWithoutRemoteCallsForAc22() {
    assertThatCode(() -> MultiAgentConsensusExample.main(new String[0])).doesNotThrowAnyException();
  }
}
