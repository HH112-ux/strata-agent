package io.strata.collab;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.agent.error.ConfigurationException;
import io.strata.agent.error.ErrorCode;
import io.strata.agent.error.StrataException;
import io.strata.agent.loop.AgentResult;
import io.strata.agent.loop.AgentStatus;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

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

  @Test
  void doesNotRetryWriteFailureForAc24() {
    var fallbackCalls = new AtomicInteger();

    DegradationResult result =
        degrader.degrade(
            MESSAGE,
            WorkEffect.WRITE,
            message -> failure("primary_failed"),
            message -> {
              fallbackCalls.incrementAndGet();
              return success("fallback");
            });

    assertThat(result.result().status()).isEqualTo(AgentStatus.PENDING_HUMAN);
    assertThat(result.result().terminationReason()).contains("primary_failed");
    assertThat(result.attempts()).isEqualTo(1);
    assertThat(result.fallbackUsed()).isFalse();
    assertThat(fallbackCalls.get()).isZero();
  }

  @Test
  void failsClosedWhenWorkEffectIsUnknownForAc24() {
    var fallbackCalls = new AtomicInteger();

    DegradationResult result =
        degrader.degrade(
            MESSAGE,
            null,
            message -> failure("primary_failed"),
            message -> {
              fallbackCalls.incrementAndGet();
              return success("unsafe fallback");
            });

    assertThat(result.result().status()).isEqualTo(AgentStatus.PENDING_HUMAN);
    assertThat(result.result().terminationReason()).contains("primary_failed");
    assertThat(result.attempts()).isEqualTo(1);
    assertThat(result.fallbackUsed()).isFalse();
    assertThat(fallbackCalls.get()).isZero();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = " ")
  void treatsCompletedResultWithBlankOutputAsFailureForAc24(String output) {
    var fallbackCalls = new AtomicInteger();

    DegradationResult result =
        degrader.degrade(
            MESSAGE,
            WorkEffect.READ_ONLY,
            message -> success(AgentStatus.COMPLETED, output, "final_answer"),
            message -> {
              fallbackCalls.incrementAndGet();
              return success("fallback");
            });

    assertThat(result.result().status()).isEqualTo(AgentStatus.COMPLETED);
    assertThat(result.result().output()).isEqualTo("fallback");
    assertThat(result.result().terminationReason()).contains("agent_result_missing_output");
    assertThat(result.attempts()).isEqualTo(2);
    assertThat(fallbackCalls.get()).isEqualTo(1);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = " ")
  void treatsCompletedResultWithBlankReasonAsFailureForAc24(String reason) {
    var fallbackCalls = new AtomicInteger();

    DegradationResult result =
        degrader.degrade(
            MESSAGE,
            WorkEffect.READ_ONLY,
            message -> success(AgentStatus.COMPLETED, "primary output", reason),
            message -> {
              fallbackCalls.incrementAndGet();
              return success("fallback");
            });

    assertThat(result.result().status()).isEqualTo(AgentStatus.COMPLETED);
    assertThat(result.result().output()).isEqualTo("fallback");
    assertThat(result.result().terminationReason()).contains("agent_result_missing_reason");
    assertThat(result.attempts()).isEqualTo(2);
    assertThat(fallbackCalls.get()).isEqualTo(1);
  }

  @Test
  void retainsPrimaryFailureReasonAfterSuccessfulFallbackForAc24() {
    DegradationResult result =
        degrader.degrade(
            MESSAGE,
            WorkEffect.READ_ONLY,
            message -> failure("primary_failed"),
            message -> success("fallback"));

    assertThat(result.result().status()).isEqualTo(AgentStatus.COMPLETED);
    assertThat(result.result().terminationReason())
        .contains("fallback_success")
        .contains("primary_failed");
  }

  @ParameterizedTest
  @EnumSource(ErrorCode.class)
  void preservesEveryStrataExceptionErrorCodeForAc24(ErrorCode errorCode) {
    DegradationResult result =
        degrader.degrade(
            MESSAGE,
            WorkEffect.READ_ONLY,
            message -> {
              throw new StrataException(errorCode, "safe failure", Map.of());
            },
            null);

    assertThat(result.result().status()).isEqualTo(AgentStatus.PENDING_HUMAN);
    assertThat(result.result().terminationReason()).isEqualTo(errorCode.getCode());
  }

  @Test
  void marksPendingHumanWhenNoFallbackIsAvailableForAc24() {
    DegradationResult result =
        degrader.degrade(MESSAGE, WorkEffect.READ_ONLY, message -> failure("primary_failed"), null);

    assertThat(result.result().status()).isEqualTo(AgentStatus.PENDING_HUMAN);
    assertThat(result.result().terminationReason()).contains("primary_failed");
    assertThat(result.attempts()).isEqualTo(1);
    assertThat(result.fallbackUsed()).isFalse();
  }

  @Test
  void marksPendingHumanWhenFallbackAlsoFailsForAc24() {
    DegradationResult result =
        degrader.degrade(
            MESSAGE,
            WorkEffect.READ_ONLY,
            message -> failure("primary_failed"),
            message -> failure("fallback_failed"));

    assertThat(result.result().status()).isEqualTo(AgentStatus.PENDING_HUMAN);
    assertThat(result.result().terminationReason())
        .contains("primary_failed")
        .contains("fallback_failed");
    assertThat(result.attempts()).isEqualTo(2);
    assertThat(result.fallbackUsed()).isTrue();
  }

  @Test
  void preservesConfigurationFailureCauseWithoutLeakingDetailsForAc24() {
    DegradationResult result =
        degrader.degrade(
            MESSAGE,
            WorkEffect.READ_ONLY,
            message -> {
              throw new ConfigurationException("api-key=secret-value");
            },
            null);

    assertThat(result.result().status()).isEqualTo(AgentStatus.PENDING_HUMAN);
    assertThat(result.result().terminationReason()).isEqualTo(ErrorCode.CONFIG_INVALID.getCode());
    assertThat(result.result().terminationReason()).doesNotContain("secret-value");
  }

  @Test
  void preservesModelFailureCauseForAc24() {
    DegradationResult result =
        degrader.degrade(
            MESSAGE,
            WorkEffect.READ_ONLY,
            message -> {
              throw new StrataException(ErrorCode.MODEL_CALL_FAILED, "model unavailable", Map.of());
            },
            null);

    assertThat(result.result().status()).isEqualTo(AgentStatus.PENDING_HUMAN);
    assertThat(result.result().terminationReason())
        .isEqualTo(ErrorCode.MODEL_CALL_FAILED.getCode());
  }

  @Test
  void preservesHandlerFailureCauseForAc24() {
    DegradationResult result =
        degrader.degrade(
            MESSAGE,
            WorkEffect.READ_ONLY,
            message -> {
              throw new IllegalStateException("handler secret");
            },
            null);

    assertThat(result.result().status()).isEqualTo(AgentStatus.PENDING_HUMAN);
    assertThat(result.result().terminationReason()).isEqualTo("agent_handler_error");
    assertThat(result.result().terminationReason()).doesNotContain("handler secret");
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
