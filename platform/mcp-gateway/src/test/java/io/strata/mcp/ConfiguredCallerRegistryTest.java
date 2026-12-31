package io.strata.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ConfiguredCallerRegistryTest {

  @Test
  void authenticatesConfiguredCredentialsInsteadOfCallerIdsForT063() {
    var registry =
        new ConfiguredCallerRegistry(
            Map.of(
                "reader-token", new ConfiguredCaller("reader", Set.of("read", "audit")),
                "guest-token", new ConfiguredCaller("guest", Set.of())));

    assertThat(registry.authenticate("reader-token"))
        .get()
        .satisfies(
            caller -> {
              assertThat(caller.callerId()).isEqualTo("reader");
              assertThat(caller.scopes()).containsExactlyInAnyOrder("read", "audit");
            });
    assertThat(registry.authenticate("guest-token"))
        .get()
        .satisfies(caller -> assertThat(caller.scopes()).isEmpty());
  }

  @Test
  void rejectsSpoofedCallerIdAndUnknownCredentialsForT063() {
    var registry =
        new ConfiguredCallerRegistry(
            Map.of("reader-token", new ConfiguredCaller("reader", Set.of("read"))));

    assertThat(registry.authenticate("reader")).isEmpty();
    assertThat(registry.authenticate("unknown-token")).isEmpty();
  }
}
