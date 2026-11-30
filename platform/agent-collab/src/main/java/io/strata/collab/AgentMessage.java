package io.strata.collab;

import java.time.Instant;

/**
 * Immutable message payload exchanged between collaboration roles.
 *
 * @param messageId unique identifier used for replay detection
 * @param senderId sending role identifier
 * @param recipientId receiving role identifier
 * @param content agent input
 * @param traceId trace identifier propagated to the handler
 * @param createdAt message creation time
 * @author Caspian
 */
public record AgentMessage(
    String messageId,
    String senderId,
    String recipientId,
    String content,
    String traceId,
    Instant createdAt) {

  /** Creates a validated message payload. */
  public AgentMessage {
    if (messageId == null || messageId.isBlank()) {
      throw new IllegalArgumentException("messageId must not be blank");
    }
    if (senderId == null || senderId.isBlank()) {
      throw new IllegalArgumentException("senderId must not be blank");
    }
    if (recipientId == null || recipientId.isBlank()) {
      throw new IllegalArgumentException("recipientId must not be blank");
    }
    if (content == null || content.isBlank()) {
      throw new IllegalArgumentException("content must not be blank");
    }
    if (traceId == null || traceId.isBlank()) {
      throw new IllegalArgumentException("traceId must not be blank");
    }
    if (createdAt == null) {
      throw new IllegalArgumentException("createdAt must not be null");
    }
  }
}
