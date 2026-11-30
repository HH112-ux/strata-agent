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
