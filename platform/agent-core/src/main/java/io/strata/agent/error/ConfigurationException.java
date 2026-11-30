package io.strata.agent.error;

/**
 * Exception raised for invalid platform configuration.
 *
 * @author Caspian
 */
public class ConfigurationException extends StrataException {

  /**
   * Creates a configuration failure.
   *
   * @param message safe message naming invalid fields
   */
  public ConfigurationException(String message) {
    super(ErrorCode.CONFIG_INVALID, message, java.util.Map.of());
  }
}
