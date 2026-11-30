package io.strata.example.singleagent;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.agent.loop.AgentResult;
import io.strata.agent.loop.AgentStatus;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SingleAgentLoopExampleTest {

  @Test
  void completesTaskLoopForAc21() {
    var calls = new AtomicInteger();
    var example = new SingleAgentLoopExample(calls::incrementAndGet);

    AgentResult result = example.run(4);

    assertThat(result.status()).isEqualTo(AgentStatus.COMPLETED);
    assertThat(result.output()).isEqualTo("Single agent complete");
    assertThat(result.steps()).isEqualTo(2);
    assertThat(result.terminationReason()).isEqualTo("final_answer");
    assertThat(result.traceId()).isNotBlank();
    assertThat(calls.get()).isEqualTo(1);
  }

  @Test
  void stopsAtStepLimitForAc21() {
    var example = new SingleAgentLoopExample(() -> 1);

    AgentResult result = example.run(1);

    assertThat(result.status()).isEqualTo(AgentStatus.PENDING_HUMAN);
    assertThat(result.steps()).isEqualTo(1);
    assertThat(result.terminationReason()).isEqualTo("step_limit");
  }
}
