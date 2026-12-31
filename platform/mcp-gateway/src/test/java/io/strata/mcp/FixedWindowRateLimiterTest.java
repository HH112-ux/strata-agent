package io.strata.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class FixedWindowRateLimiterTest {

  @Test
  void deniesEveryRequestAboveLimitWithRetryAfterForT060() {
    var clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    var limiter = new FixedWindowRateLimiter(2, clock);

    assertThat(limiter.tryAcquire("reader").allowed()).isTrue();
    assertThat(limiter.tryAcquire("reader").allowed()).isTrue();
    var denied = limiter.tryAcquire("reader");
    assertThat(denied.allowed()).isFalse();
    assertThat(denied.retryAfterSeconds()).isBetween(1L, 60L);
    assertThat(limiter.tryAcquire("reader").allowed()).isFalse();
  }

  @Test
  void resetsAtFixedSixtySecondBoundaryAndIsolatesCallersForT064() {
    var clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    var limiter = new FixedWindowRateLimiter(1, clock);

    assertThat(limiter.tryAcquire("reader").allowed()).isTrue();
    clock.advanceSeconds(30);
    assertThat(limiter.tryAcquire("other").allowed()).isTrue();
    assertThat(limiter.tryAcquire("reader").allowed()).isFalse();
    clock.advanceSeconds(30);
    assertThat(limiter.tryAcquire("reader").allowed()).isTrue();
  }

  private static final class MutableClock extends Clock {

    private final AtomicLong epochMilli;

    private MutableClock(Instant start) {
      epochMilli = new AtomicLong(start.toEpochMilli());
    }

    private void advanceSeconds(long seconds) {
      epochMilli.addAndGet(seconds * 1000);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return Instant.ofEpochMilli(epochMilli.get());
    }
  }
}
