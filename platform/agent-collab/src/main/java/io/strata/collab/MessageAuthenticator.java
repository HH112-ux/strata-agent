package io.strata.collab;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signs and verifies collaboration messages with per-role HMAC-SHA256 keys.
 *
 * @author Caspian
 */
public final class MessageAuthenticator implements MessageVerifier {

  private static final String ALGORITHM = "HmacSHA256";
  private static final String DOMAIN = "strata-collab-message-v1";
  private final RoleRegistry registry;

  /**
   * Creates an authenticator backed by a role registry.
   *
   * @param registry source of role authentication keys
   */
  public MessageAuthenticator(RoleRegistry registry) {
    if (registry == null) {
      throw new IllegalArgumentException("registry must not be null");
    }
    this.registry = registry;
  }

  /**
   * Signs a message as its declared sender.
   *
   * @param message message to sign
   * @return signed message
   */
  public SignedMessage sign(AgentMessage message) {
    var key = registry.authenticationKey(message.senderId());
    if (key == null) {
      throw new IllegalArgumentException("unknown sender role: " + message.senderId());
    }
    try {
      return new SignedMessage(message, Base64.getEncoder().encodeToString(mac(key, message)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Unable to sign collaboration message", e);
    }
  }

  /**
   * Verifies message integrity and sender authenticity.
   *
   * @param signedMessage message and signature to verify
   * @return {@code true} when the signature is valid
   */
  @Override
  public boolean verify(SignedMessage signedMessage) {
    var key = registry.authenticationKey(signedMessage.message().senderId());
    if (key == null) {
      return false;
    }
    try {
      var supplied = Base64.getDecoder().decode(signedMessage.signature());
      var expected = mac(key, signedMessage.message());
      return java.security.MessageDigest.isEqual(expected, supplied);
    } catch (IllegalArgumentException | GeneralSecurityException e) {
      return false;
    }
  }

  private byte[] mac(byte[] key, AgentMessage message) throws GeneralSecurityException {
    try {
      var bytes = new ByteArrayOutputStream();
      try (var output = new DataOutputStream(bytes)) {
        writeField(output, DOMAIN);
        writeField(output, message.messageId());
        writeField(output, message.senderId());
        writeField(output, message.recipientId());
        writeField(output, message.content());
        writeField(output, message.traceId());
        writeField(output, message.createdAt().toString());
      }
      var mac = Mac.getInstance(ALGORITHM);
      mac.init(new SecretKeySpec(key, ALGORITHM));
      return mac.doFinal(bytes.toByteArray());
    } catch (IOException e) {
      throw new GeneralSecurityException("Unable to encode message for authentication", e);
    }
  }

  private void writeField(DataOutputStream output, String value) throws IOException {
    var field = value.getBytes(StandardCharsets.UTF_8);
    output.writeInt(field.length);
    output.write(field);
  }
}
