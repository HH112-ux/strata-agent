package io.strata.mcp;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Thread-safe fixed sixty-second window rate limiter.
 *
 * @author Caspian
 */
public final class FixedWindowRateLimiter {

  private static final long WINDOW_MILLIS = TimeUnit.SECONDS.toMillis(60);

  private final int limit;
  private final Clock clock;
  private final Map<String, Window> windows = new HashMap<>();

  /**
   * Creates a limiter using the system UTC clock.
   *
   * @param limit maximum requests per caller and window
   */
  public FixedWindowRateLimiter(int limit) {
    this(limit, Clock.systemUTC());
  }

  /**
   * Creates a limiter with an injectable clock.
   *
   * @param limit maximum requests per caller and window
   * @param clock time source
   */
  public FixedWindowRateLimiter(int limit, Clock clock) {
    if (limit <= 0 || clock == null) {
      throw new IllegalArgumentException("limit must be positive and clock must not be null");
    }
    this.limit = limit;
    this.clock = clock;
  }

  /**
   * Attempts to consume one request from the caller's current fixed window.
   *
   * @param callerId caller identifier
   * @return admission decision and retry hint
   */
  public synchronized Decision tryAcquire(String callerId) {
    if (callerId == null || callerId.isBlank()) {
      throw new IllegalArgumentException("callerId must not be blank");
    }
    long now = clock.millis();
    var window = windows.get(callerId);
    if (window == null || now - window.startedAtMillis() >= WINDOW_MILLIS) {
      window = new Window(now, 0);
      windows.put(callerId, window);
    }
    if (window.requests() >= limit) {
      long remainingMillis = window.startedAtMillis() + WINDOW_MILLIS - now;
      long retryAfterSeconds = Math.max(1, Math.min(60, (remainingMillis + 999) / 1000));
      return new Decision(false, retryAfterSeconds);
    }
    windows.put(callerId, new Window(window.startedAtMillis(), window.requests() + 1));
    return new Decision(true, 0);
  }

  /**
   * Rate-limit admission decision.
   *
   * @param allowed whether the request may proceed
   * @param retryAfterSeconds seconds until the fixed window resets
   * @author Caspian
   */
  public record Decision(boolean allowed, long retryAfterSeconds) {}

  private record Window(long startedAtMillis, int requests) {}
}
