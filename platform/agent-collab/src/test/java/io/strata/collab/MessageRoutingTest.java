package io.strata.collab;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.agent.loop.AgentResult;
import io.strata.agent.loop.AgentStatus;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class MessageRoutingTest {

  private static final Instant CREATED_AT = Instant.parse("2026-11-30T12:00:00Z");

  @Test
  void routesAuthenticatedMessageByRoleAndRecordsInputOutputForAc22() {
    var registry = new RoleRegistry();
    var received = new AtomicInteger();
    registry.register(
        new AgentRole(
            "coordinator",
            "Coordinates work",
            Set.of("analyst"),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> success("unused"),
        key("coordinator"));
    registry.register(
        new AgentRole(
            "analyst",
            "Analyzes input",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> {
          received.incrementAndGet();
          return success("analysis:" + message.content());
        },
        key("analyst"));
    var authenticator = new MessageAuthenticator(registry);

    try (var router =
        new MessageRouter(registry, authenticator, Clock.fixed(CREATED_AT, ZoneOffset.UTC))) {
      var message =
          new AgentMessage("m-1", "coordinator", "analyst", "inspect", "trace-1", CREATED_AT);
      RoutingResult result = router.route(authenticator.sign(message));

      assertThat(result.status()).isEqualTo(AgentStatus.COMPLETED);
      assertThat(result.output()).isEqualTo("analysis:inspect");
      assertThat(result.traceId()).isEqualTo("trace-1");
      assertThat(result.recipientId()).isEqualTo("analyst");
      assertThat(result.executedBy()).isEqualTo("analyst");
      assertThat(result.attempts()).isEqualTo(1);
      assertThat(received.get()).isEqualTo(1);
      assertThat(router.history())
          .singleElement()
          .satisfies(
              record -> {
                assertThat(record.message().messageId()).isEqualTo("m-1");
                assertThat(record.result()).isSameAs(result);
              });
    }
  }

  @Test
  void timesOutSlowAgentAndMarksPendingHumanForAc24() {
    var registry = new RoleRegistry();
    registry.register(
        new AgentRole(
            "coordinator",
            "Coordinates work",
            Set.of("slow"),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> success("unused"),
        key("coordinator"));
    registry.register(
        new AgentRole(
            "slow", "Times out", Set.of(), Duration.ofMillis(20), WorkEffect.READ_ONLY, null),
        message -> {
          Thread.sleep(150);
          return success("late");
        },
        key("slow"));
    var authenticator = new MessageAuthenticator(registry);

    try (var router =
        new MessageRouter(registry, authenticator, Clock.fixed(CREATED_AT, ZoneOffset.UTC))) {
      var message =
          new AgentMessage(
              "m-timeout", "coordinator", "slow", "inspect", "trace-timeout", CREATED_AT);
      RoutingResult result = router.route(authenticator.sign(message));

      assertThat(result.status()).isEqualTo(AgentStatus.PENDING_HUMAN);
      assertThat(result.terminationReason()).contains("agent_timeout");
      assertThat(result.attempts()).isEqualTo(1);
      assertThat(result.traceId()).isEqualTo("trace-timeout");
    }
  }

  @Test
  void readdressesFallbackInputToFallbackRoleForAc24() {
    var registry = new RoleRegistry();
    var fallbackInput = new AtomicReference<AgentMessage>();
    registry.register(
        new AgentRole(
            "coordinator",
            "Coordinates work",
            Set.of("analyst", "analyst-fallback"),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> success("unused"),
        key("coordinator"));
    registry.register(
        new AgentRole(
            "analyst",
            "Analyzes input",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            "analyst-fallback"),
        message -> {
          throw new IllegalStateException("primary unavailable");
        },
        key("analyst"));
    registry.register(
        new AgentRole(
            "analyst-fallback",
            "Alternate analysis",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> {
          fallbackInput.set(message);
          return success("fallback analysis");
        },
        key("analyst-fallback"));
    var authenticator = new MessageAuthenticator(registry);

    try (var router =
        new MessageRouter(registry, authenticator, Clock.fixed(CREATED_AT, ZoneOffset.UTC))) {
      var message =
          new AgentMessage(
              "m-fallback", "coordinator", "analyst", "inspect", "trace-fallback", CREATED_AT);
      RoutingResult result = router.route(authenticator.sign(message));

      assertThat(result.status()).isEqualTo(AgentStatus.COMPLETED);
      assertThat(result.executedBy()).isEqualTo("analyst-fallback");
      assertThat(fallbackInput.get()).isNotNull();
      assertThat(fallbackInput.get().recipientId()).isEqualTo("analyst-fallback");
      assertThat(fallbackInput.get().senderId()).isEqualTo("coordinator");
      assertThat(fallbackInput.get().messageId()).isEqualTo("m-fallback");
      assertThat(fallbackInput.get().content()).isEqualTo("inspect");
      assertThat(fallbackInput.get().traceId()).isEqualTo("trace-fallback");
    }
  }

  @Test
  void doesNotRetryWhenFallbackRoleHasWriteEffectForAc24() {
    var registry = new RoleRegistry();
    var fallbackCalls = new AtomicInteger();
    registry.register(
        new AgentRole(
            "coordinator",
            "Coordinates work",
            Set.of("analyst", "writer-fallback"),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> success("unused"),
        key("coordinator"));
    registry.register(
        new AgentRole(
            "analyst",
            "Analyzes input",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            "writer-fallback"),
        message -> {
          throw new IllegalStateException("primary unavailable");
        },
        key("analyst"));
    registry.register(
        new AgentRole(
            "writer-fallback",
            "Writes data",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.WRITE,
            null),
        message -> {
          fallbackCalls.incrementAndGet();
          return success("unsafe retry");
        },
        key("writer-fallback"));
    var authenticator = new MessageAuthenticator(registry);

    try (var router =
        new MessageRouter(registry, authenticator, Clock.fixed(CREATED_AT, ZoneOffset.UTC))) {
      var message =
          new AgentMessage(
              "m-write-fallback", "coordinator", "analyst", "inspect", "trace-write", CREATED_AT);
      RoutingResult result = router.route(authenticator.sign(message));

      assertThat(result.status()).isEqualTo(AgentStatus.PENDING_HUMAN);
      assertThat(result.attempts()).isEqualTo(1);
      assertThat(result.executedBy()).isEqualTo("analyst");
      assertThat(fallbackCalls.get()).isZero();
    }
  }

  @Test
  void doesNotRetryWritePrimaryEvenWhenFallbackIsReadOnlyForAc24() {
    var registry = new RoleRegistry();
    var fallbackCalls = new AtomicInteger();
    registry.register(
        new AgentRole(
            "coordinator",
            "Coordinates work",
            Set.of("writer", "analyst-fallback"),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> success("unused"),
        key("coordinator"));
    registry.register(
        new AgentRole(
            "writer",
            "Writes data",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.WRITE,
            "analyst-fallback"),
        message -> failure("write_failed"),
        key("writer"));
    registry.register(
        new AgentRole(
            "analyst-fallback",
            "Read-only alternate",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> {
          fallbackCalls.incrementAndGet();
          return success("unsafe retry");
        },
        key("analyst-fallback"));
    var authenticator = new MessageAuthenticator(registry);

    try (var router =
        new MessageRouter(registry, authenticator, Clock.fixed(CREATED_AT, ZoneOffset.UTC))) {
      var message =
          new AgentMessage(
              "m-write-primary", "coordinator", "writer", "write", "trace-write", CREATED_AT);
      RoutingResult result = router.route(authenticator.sign(message));

      assertThat(result.status()).isEqualTo(AgentStatus.PENDING_HUMAN);
      assertThat(result.attempts()).isEqualTo(1);
      assertThat(result.executedBy()).isEqualTo("writer");
      assertThat(result.terminationReason()).contains("write_failed");
      assertThat(fallbackCalls.get()).isZero();
    }
  }

  private static AgentResult success(String output) {
    return new AgentResult(AgentStatus.COMPLETED, output, "trace", 1, "final_answer", 1, 0.0);
  }

  private static AgentResult failure(String reason) {
    return new AgentResult(AgentStatus.FAILED, null, "trace", 1, reason, 1, 0.0);
  }

  private static byte[] key(String role) {
    return (role + "-demo-authentication-key-0123456789").getBytes(StandardCharsets.UTF_8);
  }
}
