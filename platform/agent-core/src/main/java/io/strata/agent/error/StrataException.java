package io.strata.agent.error;

import java.util.Map;

/**
 * Base exception carrying a stable platform error code and safe context.
 *
 * @author Caspian
 */
public class StrataException extends RuntimeException {

  private final ErrorCode errorCode;
  private final Map<String, String> details;

  /**
   * Creates a platform failure.
   *
   * @param errorCode stable domain error code
   * @param message safe diagnostic message
   * @param details non-sensitive diagnostic fields
   */
  public StrataException(ErrorCode errorCode, String message, Map<String, String> details) {
    super(errorCode.getCode() + ": " + message);
    this.errorCode = errorCode;
    this.details = Map.copyOf(details);
  }

  /**
   * Returns the structured error code.
   *
   * @return stable wire error code
   */
  public String getCode() {
    return errorCode.getCode();
  }

  /**
   * Returns the enumerated domain error code.
   *
   * @return domain error code
   */
  public ErrorCode getErrorCode() {
    return errorCode;
  }

  /**
   * Returns immutable non-sensitive context.
   *
   * @return diagnostic details
   */
  public Map<String, String> getDetails() {
    return details;
  }
}
