package io.strata.collab;

/**
 * Message payload paired with its Base64-encoded authentication tag.
 *
 * @param message signed payload
 * @param signature HMAC signature
 * @author Caspian
 */
public record SignedMessage(AgentMessage message, String signature) {

  /** Creates a validated signed message. */
  public SignedMessage {
    if (message == null) {
      throw new IllegalArgumentException("message must not be null");
    }
    if (signature == null || signature.isBlank()) {
      throw new IllegalArgumentException("signature must not be blank");
    }
  }
}
