package io.strata.collab;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.agent.loop.AgentStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RolePolicyEvaluatorTest {

  @Test
  void acceptsOutputFromPrimaryOrConfiguredFallbackRoleForAc23() {
    var evaluator = new RolePolicyEvaluator(registry());

    assertThat(evaluator.evaluate(routing("analyst", "analyst"))).isEmpty();
    assertThat(evaluator.evaluate(routing("analyst", "reviewer"))).isEmpty();
  }

  @Test
  void rejectsOutputFromUnrelatedOrUnknownRoleForAc23() {
    var evaluator = new RolePolicyEvaluator(registry());

    assertThat(evaluator.evaluate(routing("analyst", "outsider")))
        .containsExactly(PolicyViolation.PERMISSION);
    assertThat(evaluator.evaluate(routing("analyst", "ghost")))
        .containsExactly(PolicyViolation.PERMISSION);
  }

  @Test
  void appliesConfiguredPolicyRuleToAuthenticatedOutputForAc23() {
    var evaluator =
        new RolePolicyEvaluator(
            registry(),
            List.of(
                (role, conclusion) ->
                    conclusion.contains("unsafe") ? Set.of(PolicyViolation.SECURITY) : Set.of()));

    assertThat(evaluator.evaluate(routing("analyst", "analyst")))
        .containsExactly(PolicyViolation.SECURITY);
  }

  private RoleRegistry registry() {
    var registry = new RoleRegistry();
    registry.register(
        new AgentRole(
            "coordinator",
            "Coordinates work",
            Set.of("analyst"),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> null,
        new byte[32]);
    registry.register(
        new AgentRole(
            "analyst",
            "Analyzes input",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            "reviewer"),
        message -> null,
        new byte[32]);
    registry.register(
        new AgentRole(
            "reviewer",
            "Fallback reviewer",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> null,
        new byte[32]);
    registry.register(
        new AgentRole(
            "outsider",
            "Unrelated role",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> null,
        new byte[32]);
    return registry;
  }

  private RoutingRecord routing(String recipientId, String executedBy) {
    var message =
        new AgentMessage(
            "m-" + executedBy,
            "coordinator",
            recipientId,
            "inspect",
            "trace-policy",
            Instant.EPOCH);
    return new RoutingRecord(
        message,
        new RoutingResult(
            AgentStatus.COMPLETED,
            "unsafe conclusion",
            "trace-policy",
            recipientId,
            executedBy,
            "final_answer",
            1));
  }
}
