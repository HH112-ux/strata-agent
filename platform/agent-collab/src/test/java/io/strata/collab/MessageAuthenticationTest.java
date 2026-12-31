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
import org.junit.jupiter.api.Test;

class MessageAuthenticationTest {

  private static final Instant CREATED_AT = Instant.parse("2026-11-30T12:00:00Z");

  @Test
  void rejectsForgedSenderForT140() {
    var registry = registry();
    var authenticator = new MessageAuthenticator(registry);
    var signed =
        authenticator.sign(
            new AgentMessage(
                "forged", "coordinator", "analyst", "inspect", "trace-forged", CREATED_AT));
    var forged =
        new SignedMessage(
            new AgentMessage("forged", "analyst", "analyst", "inspect", "trace-forged", CREATED_AT),
            signed.signature());

    try (var router =
        new MessageRouter(registry, authenticator, Clock.fixed(CREATED_AT, ZoneOffset.UTC))) {
      RoutingResult result = router.route(forged);

      assertThat(result.status()).isEqualTo(AgentStatus.PENDING_HUMAN);
      assertThat(result.terminationReason()).isEqualTo("message_authentication_failed");
      assertThat(result.attempts()).isZero();
      assertThat(router.history()).isEmpty();
    }
  }

  @Test
  void rejectsTamperedContentForT140() {
    var registry = registry();
    var authenticator = new MessageAuthenticator(registry);
    var signed =
        authenticator.sign(
            new AgentMessage(
                "tampered", "coordinator", "analyst", "inspect", "trace-tampered", CREATED_AT));
    var tampered =
        new SignedMessage(
            new AgentMessage(
                "tampered", "coordinator", "analyst", "tampered", "trace-tampered", CREATED_AT),
            signed.signature());

    try (var router =
        new MessageRouter(registry, authenticator, Clock.fixed(CREATED_AT, ZoneOffset.UTC))) {
      RoutingResult result = router.route(tampered);

      assertThat(result.status()).isEqualTo(AgentStatus.PENDING_HUMAN);
      assertThat(result.terminationReason()).isEqualTo("message_authentication_failed");
      assertThat(router.history()).isEmpty();
    }
  }

  @Test
  void rejectsReplayWithoutSecondHandlerInvocationForT140() {
    var calls = new AtomicInteger();
    var registry = registry(calls);
    var authenticator = new MessageAuthenticator(registry);
    var signed =
        authenticator.sign(
            new AgentMessage(
                "replay", "coordinator", "analyst", "inspect", "trace-replay", CREATED_AT));

    try (var router =
        new MessageRouter(registry, authenticator, Clock.fixed(CREATED_AT, ZoneOffset.UTC))) {
      RoutingResult first = router.route(signed);
      RoutingResult replay = router.route(signed);

      assertThat(first.status()).isEqualTo(AgentStatus.COMPLETED);
      assertThat(replay.status()).isEqualTo(AgentStatus.PENDING_HUMAN);
      assertThat(replay.terminationReason()).isEqualTo("message_replay");
      assertThat(replay.attempts()).isZero();
      assertThat(calls.get()).isEqualTo(1);
      assertThat(router.history()).hasSize(1);
    }
  }

  @Test
  void rejectsNewMessageWithoutEvictingUnexpiredReplayIdForT140() {
    var calls = new AtomicInteger();
    var registry = registry(calls);
    var authenticator = new MessageAuthenticator(registry);
    var first =
        authenticator.sign(
            new AgentMessage(
                "cache-first", "coordinator", "analyst", "inspect", "trace-cache", CREATED_AT));
    var second =
        authenticator.sign(
            new AgentMessage(
                "cache-second",
                "coordinator",
                "analyst",
                "inspect",
                "trace-cache",
                CREATED_AT.plusSeconds(1)));

    try (var router =
        new MessageRouter(
            registry,
            authenticator,
            Clock.fixed(CREATED_AT.plusSeconds(1), ZoneOffset.UTC),
            Duration.ofMinutes(5),
            Duration.ofMinutes(1),
            1)) {
      assertThat(router.route(first).status()).isEqualTo(AgentStatus.COMPLETED);
      RoutingResult rejected = router.route(second);

      assertThat(rejected.status()).isEqualTo(AgentStatus.PENDING_HUMAN);
      assertThat(rejected.terminationReason()).isEqualTo("message_replay_cache_full");
      assertThat(rejected.attempts()).isZero();
      assertThat(calls.get()).isEqualTo(1);
      assertThat(router.history()).hasSize(1);
    }
  }

  @Test
  void rejectsCrossRoleRoutingForT140() {
    var registry = registry();
    var authenticator = new MessageAuthenticator(registry);
    var signed =
        authenticator.sign(
            new AgentMessage(
                "cross-role", "coordinator", "reviewer", "inspect", "trace-route", CREATED_AT));

    try (var router =
        new MessageRouter(registry, authenticator, Clock.fixed(CREATED_AT, ZoneOffset.UTC))) {
      RoutingResult result = router.route(signed);

      assertThat(result.status()).isEqualTo(AgentStatus.PENDING_HUMAN);
      assertThat(result.terminationReason()).isEqualTo("route_not_allowed");
      assertThat(result.attempts()).isZero();
      assertThat(router.history()).isEmpty();
    }
  }

  @Test
  void rejectsStaleAuthenticatedMessageBeforeHandlerInvocationForT140() {
    var calls = new AtomicInteger();
    var registry = registry(calls);
    var authenticator = new MessageAuthenticator(registry);
    var signed =
        authenticator.sign(
            new AgentMessage(
                "stale",
                "coordinator",
                "analyst",
                "inspect",
                "trace-stale",
                CREATED_AT.minus(Duration.ofMinutes(6))));

    try (var router =
        new MessageRouter(
            registry,
            authenticator,
            Clock.fixed(CREATED_AT, ZoneOffset.UTC),
            Duration.ofMinutes(5),
            Duration.ofMinutes(1),
            8)) {
      RoutingResult result = router.route(signed);

      assertThat(result.status()).isEqualTo(AgentStatus.PENDING_HUMAN);
      assertThat(result.terminationReason()).isEqualTo("message_stale");
      assertThat(result.attempts()).isZero();
      assertThat(calls.get()).isZero();
      assertThat(router.history()).isEmpty();
    }
  }

  @Test
  void rejectsFutureAuthenticatedMessageBeforeHandlerInvocationForT140() {
    var calls = new AtomicInteger();
    var registry = registry(calls);
    var authenticator = new MessageAuthenticator(registry);
    var signed =
        authenticator.sign(
            new AgentMessage(
                "future",
                "coordinator",
                "analyst",
                "inspect",
                "trace-future",
                CREATED_AT.plus(Duration.ofMinutes(2))));

    try (var router =
        new MessageRouter(
            registry,
            authenticator,
            Clock.fixed(CREATED_AT, ZoneOffset.UTC),
            Duration.ofMinutes(5),
            Duration.ofMinutes(1),
            8)) {
      RoutingResult result = router.route(signed);

      assertThat(result.status()).isEqualTo(AgentStatus.PENDING_HUMAN);
      assertThat(result.terminationReason()).isEqualTo("message_future");
      assertThat(result.attempts()).isZero();
      assertThat(calls.get()).isZero();
      assertThat(router.history()).isEmpty();
    }
  }

  private static RoleRegistry registry() {
    return registry(new AtomicInteger());
  }

  private static RoleRegistry registry(AtomicInteger calls) {
    var registry = new RoleRegistry();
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
          calls.incrementAndGet();
          return success("analysis");
        },
        key("analyst"));
    registry.register(
        new AgentRole(
            "reviewer",
            "Reviews output",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> success("review"),
        key("reviewer"));
    return registry;
  }

  private static AgentResult success(String output) {
    return new AgentResult(AgentStatus.COMPLETED, output, "trace", 1, "final_answer", 1, 0.0);
  }

  private static byte[] key(String role) {
    return (role + "-demo-authentication-key-0123456789").getBytes(StandardCharsets.UTF_8);
  }
}
