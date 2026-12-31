package io.strata.collab;

import io.strata.agent.loop.AgentStatus;
import io.strata.observability.StructuredLogger;
import io.strata.observability.TraceContext;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Authenticates, authorizes, routes, and records collaboration messages.
 *
 * <p>Replay protection is process-local and bounded by both signed message age and cache capacity.
 * It is not persisted or shared across router instances and processes. A full cache rejects new
 * identifiers until retained entries expire, and all state lost on restart may be replayed while
 * the message is still fresh.
 *
 * @author Caspian
 */
public final class MessageRouter implements AutoCloseable {

  private static final Duration DEFAULT_MAX_MESSAGE_AGE = Duration.ofMinutes(5);
  private static final Duration DEFAULT_MAX_FUTURE_SKEW = Duration.ofMinutes(1);
  private static final int DEFAULT_REPLAY_CACHE_SIZE = 1024;

  private final RoleRegistry registry;
  private final MessageVerifier authenticator;
  private final FailureDegrader degrader;
  private final Clock clock;
  private final ReplayProtection replayProtection;
  private final java.util.concurrent.ExecutorService executor;
  private final List<RoutingRecord> history = new CopyOnWriteArrayList<>();
  private final StructuredLogger logger = new StructuredLogger(MessageRouter.class);

  /**
   * Creates a message router with system time and default freshness limits.
   *
   * @param registry role registry
   * @param authenticator message verifier
   */
  public MessageRouter(RoleRegistry registry, MessageVerifier authenticator) {
    this(registry, authenticator, Clock.systemUTC());
  }

  /**
   * Creates a message router with an injectable clock and default freshness limits.
   *
   * @param registry role registry
   * @param authenticator message verifier
   * @param clock source of the current time
   */
  public MessageRouter(RoleRegistry registry, MessageVerifier authenticator, Clock clock) {
    this(
        registry,
        authenticator,
        clock,
        DEFAULT_MAX_MESSAGE_AGE,
        DEFAULT_MAX_FUTURE_SKEW,
        DEFAULT_REPLAY_CACHE_SIZE);
  }

  /**
   * Creates a message router with explicit freshness and replay-cache limits.
   *
   * @param registry role registry
   * @param authenticator message verifier
   * @param clock source of the current time
   * @param maxMessageAge maximum accepted message age
   * @param maxFutureSkew maximum accepted future timestamp skew
   * @param replayCacheSize maximum number of retained message identifiers
   */
  public MessageRouter(
      RoleRegistry registry,
      MessageVerifier authenticator,
      Clock clock,
      Duration maxMessageAge,
      Duration maxFutureSkew,
      int replayCacheSize) {
    if (registry == null || authenticator == null || clock == null) {
      throw new IllegalArgumentException("registry, authenticator, and clock must not be null");
    }
    this.registry = registry;
    this.authenticator = authenticator;
    this.clock = clock;
    this.replayProtection = new ReplayProtection(maxMessageAge, maxFutureSkew, replayCacheSize);
    this.degrader = new FailureDegrader();
    this.executor = Executors.newFixedThreadPool(4, Thread.ofPlatform().daemon().factory());
  }

  /**
   * Routes one signed message or returns a pending-human rejection.
   *
   * @param signedMessage authenticated message
   * @return routing outcome
   */
  public RoutingResult route(SignedMessage signedMessage) {
    var message = signedMessage.message();
    if (!authenticator.verify(signedMessage)) {
      return rejected(message, "message_authentication_failed");
    }
    var sender = registry.find(message.senderId());
    var recipient = registry.find(message.recipientId());
    if (sender == null || recipient == null) {
      return rejected(message, "unknown_role");
    }
    if (!sender.role().allowedRecipients().contains(message.recipientId())) {
      return rejected(message, "route_not_allowed");
    }
    var replayDecision =
        replayProtection.check(message.messageId(), message.createdAt(), clock.instant());
    var rejectionReason =
        switch (replayDecision) {
          case ACCEPTED -> null;
          case REPLAY -> "message_replay";
          case STALE -> "message_stale";
          case FUTURE -> "message_future";
          case CACHE_FULL -> "message_replay_cache_full";
        };
    if (rejectionReason != null) {
      return rejected(message, rejectionReason);
    }
    try (var ignored = TraceContext.create(message.traceId()).activate()) {
      logger.info(
          "collab.handoff",
          Map.of(
              "message_id", message.messageId(),
              "sender", message.senderId(),
              "recipient", message.recipientId(),
              "input_length", message.content().length()));
      var fallback = fallbackFor(sender, recipient);
      var result =
          degrader.degradeOutput(
              message,
              recipient.role().workEffect(),
              ignoredMessage -> invoke(recipient, message),
              fallback == null
                  ? null
                  : ignoredMessage -> invoke(fallback, readdress(message, fallback.role().id())));
      var routingResult =
          new RoutingResult(
              result.result().status(),
              result.result().output(),
              message.traceId(),
              message.recipientId(),
              result.fallbackUsed() ? fallback.role().id() : recipient.role().id(),
              result.result().terminationReason(),
              result.attempts(),
              result.confidence(),
              result.evidence());
      history.add(new RoutingRecord(message, routingResult));
      return routingResult;
    }
  }

  /**
   * Returns authenticated routing records in handler-completion order.
   *
   * @return immutable routing history
   */
  public List<RoutingRecord> history() {
    return List.copyOf(history);
  }

  private RoleRegistry.RegisteredRole fallbackFor(
      RoleRegistry.RegisteredRole sender, RoleRegistry.RegisteredRole recipient) {
    if (recipient.role().workEffect() == WorkEffect.WRITE) {
      return null;
    }
    var fallbackId = recipient.role().fallbackRoleId();
    if (fallbackId == null || !sender.role().allowedRecipients().contains(fallbackId)) {
      return null;
    }
    var fallback = registry.find(fallbackId);
    return fallback == null || fallback.role().workEffect() == WorkEffect.WRITE ? null : fallback;
  }

  private AgentMessage readdress(AgentMessage message, String recipientId) {
    return new AgentMessage(
        message.messageId(),
        message.senderId(),
        recipientId,
        message.content(),
        message.traceId(),
        message.createdAt());
  }

  private AgentOutput invoke(RoleRegistry.RegisteredRole role, AgentMessage message)
      throws Exception {
    var opinionHandler = registry.opinionHandler(role.role().id());
    Future<AgentOutput> future =
        executor.submit(
            () -> {
              if (opinionHandler != null) {
                return opinionHandler.handle(message);
              }
              var result = role.handler().handle(message);
              return result == null ? null : AgentOutput.from(result);
            });
    try {
      return future.get(role.role().timeout().toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException e) {
      future.cancel(true);
      throw e;
    } catch (InterruptedException e) {
      future.cancel(true);
      Thread.currentThread().interrupt();
      throw e;
    } catch (ExecutionException e) {
      if (e.getCause() instanceof Exception cause) {
        throw cause;
      }
      throw e;
    }
  }

  private RoutingResult rejected(AgentMessage message, String reason) {
    return new RoutingResult(
        AgentStatus.PENDING_HUMAN, null, message.traceId(), message.recipientId(), null, reason, 0);
  }

  @Override
  public void close() {
    executor.shutdownNow();
  }
}
