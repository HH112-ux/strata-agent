package io.strata.collab;

import io.strata.agent.error.StrataException;
import io.strata.agent.loop.AgentResult;
import io.strata.agent.loop.AgentStatus;
import io.strata.observability.StructuredLogger;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeoutException;

/**
 * Applies the bounded retry and pending-human policy after agent failures.
 *
 * @author Caspian
 */
public final class FailureDegrader {

  private final StructuredLogger logger = new StructuredLogger(FailureDegrader.class);

  /** Creates a failure degrader. */
  public FailureDegrader() {}

  /**
   * Runs a primary agent and, only when safe, one alternate agent.
   *
   * @param message message being processed
   * @param workEffect side-effect classification
   * @param primary primary invocation
   * @param fallback optional alternate invocation
   * @return final result and retry metadata
   */
  public DegradationResult degrade(
      AgentMessage message, WorkEffect workEffect, AgentHandler primary, AgentHandler fallback) {
    if (primary == null) {
      throw new IllegalArgumentException("primary must not be null");
    }
    return degradeOutput(
        message,
        workEffect,
        ignored -> {
          var result = primary.handle(ignored);
          return result == null ? null : AgentOutput.from(result);
        },
        fallback == null
            ? null
            : ignored -> {
              var result = fallback.handle(ignored);
              return result == null ? null : AgentOutput.from(result);
            });
  }

  DegradationResult degradeOutput(
      AgentMessage message,
      WorkEffect workEffect,
      OpinionHandler primary,
      OpinionHandler fallback) {
    if (primary == null) {
      throw new IllegalArgumentException("primary must not be null");
    }
    var primaryOutcome = invoke(primary, message, "primary");
    if (primaryOutcome.isSuccess()) {
      return new DegradationResult(
          primaryOutcome.output().result(),
          1,
          false,
          primaryOutcome.output().confidence(),
          primaryOutcome.output().evidence());
    }
    if (!isRetryable(workEffect) || fallback == null) {
      return pending(message, primaryOutcome, null);
    }
    var fallbackOutcome = invoke(fallback, message, "fallback");
    if (fallbackOutcome.isSuccess()) {
      var fallbackResult = fallbackOutcome.output().result();
      var result =
          new AgentResult(
              AgentStatus.COMPLETED,
              fallbackResult.output(),
              message.traceId(),
              primaryOutcome.steps() + fallbackOutcome.steps(),
              "fallback_success;primary_failure=" + primaryOutcome.reason(),
              primaryOutcome.tokens() + fallbackOutcome.tokens(),
              primaryOutcome.cost() + fallbackOutcome.cost());
      return new DegradationResult(
          result,
          2,
          true,
          fallbackOutcome.output().confidence(),
          fallbackOutcome.output().evidence());
    }
    return pending(message, primaryOutcome, fallbackOutcome);
  }

  private Outcome invoke(OpinionHandler invocation, AgentMessage message, String stage) {
    try {
      var output = invocation.handle(message);
      if (output == null || output.result() == null) {
        logger.warn("collab.agent_failure", Map.of("stage", stage, "reason", "agent_null_result"));
        return Outcome.failure("agent_null_result");
      }
      var result = output.result();
      return new Outcome(
          output, resultReason(result), result.steps(), result.usedTokens(), result.usedCostUsd());
    } catch (TimeoutException e) {
      return failure(stage, "agent_timeout", e);
    } catch (Exception e) {
      return failure(stage, failureReason(e), e);
    }
  }

  private String resultReason(AgentResult result) {
    if (result.status() == AgentStatus.COMPLETED) {
      if (result.output() == null || result.output().isBlank()) {
        return "agent_result_missing_output";
      }
      if (result.terminationReason() == null || result.terminationReason().isBlank()) {
        return "agent_result_missing_reason";
      }
    }
    return result.terminationReason() == null || result.terminationReason().isBlank()
        ? "agent_result_missing_reason"
        : result.terminationReason();
  }

  private Outcome failure(String stage, String reason, Exception failure) {
    logger.warn(
        "collab.agent_failure",
        Map.of(
            "stage", stage,
            "reason", reason,
            "error_type", failure.getClass().getSimpleName()));
    return Outcome.failure(reason);
  }

  private String failureReason(Exception failure) {
    Throwable current = failure;
    for (int depth = 0; current != null && depth < 8; depth++, current = current.getCause()) {
      if (current instanceof StrataException platformFailure) {
        return platformFailure.getCode();
      }
      if (current instanceof IllegalArgumentException) {
        return "agent_configuration_error";
      }
      var type = current.getClass().getSimpleName().toLowerCase(Locale.ROOT);
      if (type.contains("model") || type.contains("provider")) {
        return "agent_model_error";
      }
    }
    return "agent_handler_error";
  }

  private boolean isRetryable(WorkEffect workEffect) {
    if (workEffect == null) {
      return false;
    }
    return switch (workEffect) {
      case READ_ONLY, IDEMPOTENT -> true;
      default -> false;
    };
  }

  private DegradationResult pending(AgentMessage message, Outcome primary, Outcome fallback) {
    var reason = primary.reason();
    if (fallback != null) {
      reason = reason + ";fallback_" + fallback.reason();
    }
    var result =
        new AgentResult(
            AgentStatus.PENDING_HUMAN,
            null,
            message.traceId(),
            primary.steps() + (fallback == null ? 0 : fallback.steps()),
            reason,
            primary.tokens() + (fallback == null ? 0 : fallback.tokens()),
            primary.cost() + (fallback == null ? 0 : fallback.cost()));
    return new DegradationResult(
        result, fallback == null ? 1 : 2, fallback != null, null, List.of());
  }

  private record Outcome(AgentOutput output, String reason, int steps, long tokens, double cost) {

    private static Outcome failure(String reason) {
      return new Outcome(null, reason, 0, 0, 0.0);
    }

    private boolean isSuccess() {
      return output != null
          && output.result().status() == AgentStatus.COMPLETED
          && output.result().output() != null
          && !output.result().output().isBlank()
          && output.result().terminationReason() != null
          && !output.result().terminationReason().isBlank();
    }
  }
}
