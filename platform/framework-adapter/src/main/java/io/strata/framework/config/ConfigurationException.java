package io.strata.framework.config;

/**
 * Signals invalid external configuration without exposing values.
 *
 * @author Caspian
 */
public class ConfigurationException extends RuntimeException {

  /**
   * Creates a configuration failure.
   *
   * @param message safe diagnostic naming missing fields
   */
  public ConfigurationException(String message) {
    super(message);
  }
}
