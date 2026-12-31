package io.strata.collab;

/**
 * Verification port for signed collaboration messages.
 *
 * @author Caspian
 */
@FunctionalInterface
public interface MessageVerifier {

  /**
   * Verifies message integrity and sender authenticity.
   *
   * @param message message and signature to verify
   * @return {@code true} when the signature is valid
   */
  boolean verify(SignedMessage message);
}
