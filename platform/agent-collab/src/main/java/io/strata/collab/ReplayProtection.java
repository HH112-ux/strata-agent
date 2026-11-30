package io.strata.collab;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;

/**
 * Validates message freshness and retains a bounded process-local replay cache.
 *
 * @author Caspian
 */
final class ReplayProtection {

  private final Duration maxMessageAge;
  private final Duration maxFutureSkew;
  private final int capacity;
  private final LinkedHashMap<String, Instant> messageExpirations = new LinkedHashMap<>();

  ReplayProtection(Duration maxMessageAge, Duration maxFutureSkew, int capacity) {
    if (maxMessageAge == null || maxMessageAge.isNegative() || maxMessageAge.isZero()) {
      throw new IllegalArgumentException("maxMessageAge must be positive");
    }
    if (maxFutureSkew == null || maxFutureSkew.isNegative()) {
      throw new IllegalArgumentException("maxFutureSkew must not be negative");
    }
    if (capacity <= 0) {
      throw new IllegalArgumentException("capacity must be positive");
    }
    this.maxMessageAge = maxMessageAge;
    this.maxFutureSkew = maxFutureSkew;
    this.capacity = capacity;
  }

  synchronized Decision check(String messageId, Instant createdAt, Instant receivedAt) {
    if (!createdAt.isAfter(receivedAt.minus(maxMessageAge))) {
      return Decision.STALE;
    }
    if (createdAt.isAfter(receivedAt.plus(maxFutureSkew))) {
      return Decision.FUTURE;
    }
    messageExpirations.values().removeIf(expiresAt -> !expiresAt.isAfter(receivedAt));
    if (messageExpirations.containsKey(messageId)) {
      return Decision.REPLAY;
    }
    if (messageExpirations.size() >= capacity) {
      return Decision.CACHE_FULL;
    }
    messageExpirations.put(messageId, createdAt.plus(maxMessageAge));
    return Decision.ACCEPTED;
  }

  synchronized int size() {
    return messageExpirations.size();
  }

  enum Decision {
    ACCEPTED,
    REPLAY,
    STALE,
    FUTURE,
    CACHE_FULL
  }
}
