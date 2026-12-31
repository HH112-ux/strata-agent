package io.strata.collab;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ReplayProtectionTest {

  private static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");

  @Test
  void failsClosedWhenCacheContainsOnlyUnexpiredIdentifiersForT140() {
    var protection = new ReplayProtection(Duration.ofMinutes(5), Duration.ofMinutes(1), 1);
    var futureCreatedAt = NOW.plus(Duration.ofMinutes(1));

    assertThat(protection.check("m1", futureCreatedAt, NOW))
        .isEqualTo(ReplayProtection.Decision.ACCEPTED);
    assertThat(protection.check("m2", futureCreatedAt, futureCreatedAt))
        .isNotEqualTo(ReplayProtection.Decision.ACCEPTED);
    assertThat(protection.size()).isEqualTo(1);
    assertThat(protection.check("m1", futureCreatedAt, NOW.plus(Duration.ofMinutes(5))))
        .isEqualTo(ReplayProtection.Decision.REPLAY);
  }

  @Test
  void rejectsFutureSkewAcceptedIdAtSignedCreationTimeExpiryForT140() {
    var protection = new ReplayProtection(Duration.ofMinutes(5), Duration.ofMinutes(1), 8);
    var futureCreatedAt = NOW.plus(Duration.ofMinutes(1));

    assertThat(protection.check("m1", futureCreatedAt, NOW))
        .isEqualTo(ReplayProtection.Decision.ACCEPTED);
    assertThat(protection.check("m1", futureCreatedAt, NOW.plus(Duration.ofMinutes(5))))
        .isEqualTo(ReplayProtection.Decision.REPLAY);
    assertThat(protection.check("m1", futureCreatedAt, NOW.plus(Duration.ofMinutes(6))))
        .isEqualTo(ReplayProtection.Decision.STALE);
  }

  @Test
  void rejectsMessageAtExactSignedExpiryForT140() {
    var protection = new ReplayProtection(Duration.ofMinutes(5), Duration.ofMinutes(1), 8);

    assertThat(protection.check("m1", NOW, NOW.plus(Duration.ofMinutes(5))))
        .isEqualTo(ReplayProtection.Decision.STALE);
  }

  @Test
  void rejectsMessageAtSixMinutesForT140() {
    var protection = new ReplayProtection(Duration.ofMinutes(5), Duration.ofMinutes(1), 8);

    assertThat(protection.check("m1", NOW, NOW.plus(Duration.ofMinutes(6))))
        .isEqualTo(ReplayProtection.Decision.STALE);
  }

  @Test
  void prunesExpiredReplayIdentifiersForT140() {
    var protection = new ReplayProtection(Duration.ofMinutes(5), Duration.ofMinutes(1), 8);
    var later = NOW.plus(Duration.ofMinutes(6));

    assertThat(protection.check("m1", NOW, NOW)).isEqualTo(ReplayProtection.Decision.ACCEPTED);
    assertThat(protection.check("m2", later, later)).isEqualTo(ReplayProtection.Decision.ACCEPTED);
    assertThat(protection.size()).isEqualTo(1);
  }
}
