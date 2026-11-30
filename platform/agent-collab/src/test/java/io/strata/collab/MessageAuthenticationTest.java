package io.strata.collab;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MessageAuthenticationTest {

  private static final Instant CREATED_AT = Instant.parse("2026-11-30T12:00:00Z");

  @Test
  void rejectsForgedSenderForT140() {
    var authenticator = new MessageAuthenticator(registry());
    var signed =
        authenticator.sign(
            new AgentMessage(
                "forged", "coordinator", "analyst", "inspect", "trace-forged", CREATED_AT));
    var forged =
        new SignedMessage(
            new AgentMessage("forged", "analyst", "analyst", "inspect", "trace-forged", CREATED_AT),
            signed.signature());

    assertThat(authenticator.verify(forged)).isFalse();
  }

  private static RoleRegistry registry() {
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
        key("coordinator"));
    registry.register(
        new AgentRole(
            "analyst",
            "Analyzes input",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> null,
        key("analyst"));
    return registry;
  }

  private static byte[] key(String role) {
    return (role + "-demo-authentication-key-0123456789").getBytes(StandardCharsets.UTF_8);
  }
}
