package io.strata.testing;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ReplayFixturesTest {

  @Test
  void replaysSyntheticResponsesWithoutNetwork() throws Exception {
    String fixture = "hello=world\nhello=world\n";
    StubModelProvider provider =
        new StubModelProvider(
            ReplayFixtures.load(
                new ByteArrayInputStream(fixture.getBytes(StandardCharsets.UTF_8))));

    assertThat(provider.respond("hello")).isEqualTo("world");
    assertThat(provider.respond("hello")).isEqualTo("world");
    assertThat(provider.respond("unknown")).isEqualTo("Stub response");
    assertThat(provider.invocationCount()).isEqualTo(3);
  }
}
