package io.strata.collab;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.agent.loop.AgentResult;
import io.strata.agent.loop.AgentStatus;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SingleAgentFailureDegraderTest {

  private static final AgentMessage MESSAGE =
      new AgentMessage("m-1", "coordinator", "analyst", "inspect", "trace-degrade", Instant.EPOCH);

  private final FailureDegrader degrader = new FailureDegrader();

  @Test
  void retriesReadOnlyFailureOnceWithFallbackForAc24() {
    var fallbackCalls = new AtomicInteger();

    DegradationResult result =
        degrader.degrade(
            MESSAGE,
            WorkEffect.READ_ONLY,
            message -> {
              throw new IllegalStateException("primary unavailable");
            },
            message -> {
              fallbackCalls.incrementAndGet();
              return success("fallback");
            });

    assertThat(result.result().status()).isEqualTo(AgentStatus.COMPLETED);
    assertThat(result.result().output()).isEqualTo("fallback");
    assertThat(result.result().traceId()).isEqualTo("trace-degrade");
    assertThat(result.result().terminationReason())
        .contains("fallback_success")
        .contains("primary_failure=agent_handler_error");
    assertThat(result.attempts()).isEqualTo(2);
    assertThat(result.fallbackUsed()).isTrue();
    assertThat(fallbackCalls.get()).isEqualTo(1);
  }

  @Test
  void retriesIdempotentFailureOnceWithFallbackForAc24() {
    DegradationResult result =
        degrader.degrade(
            MESSAGE,
            WorkEffect.IDEMPOTENT,
            message -> failure("primary_failed"),
            message -> success("fallback"));

    assertThat(result.result().status()).isEqualTo(AgentStatus.COMPLETED);
    assertThat(result.attempts()).isEqualTo(2);
    assertThat(result.fallbackUsed()).isTrue();
  }

  private static AgentResult success(String output) {
    return success(AgentStatus.COMPLETED, output, "final_answer");
  }

  private static AgentResult failure(String reason) {
    return success(AgentStatus.FAILED, null, reason);
  }

  private static AgentResult success(AgentStatus status, String output, String reason) {
    return new AgentResult(status, output, "trace-degrade", 1, reason, 1, 0.0);
  }
}
