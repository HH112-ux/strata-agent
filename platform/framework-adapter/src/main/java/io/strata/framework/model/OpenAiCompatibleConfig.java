package io.strata.framework.model;

import java.net.URI;
import java.time.Duration;

/**
 * OpenAI-compatible endpoint settings.
 *
 * @param baseUrl absolute HTTP(S) endpoint
 * @param apiKey provider credential
 * @param model model identifier
 * @param timeout request timeout
 * @param maxRetries maximum retry count
 * @author Caspian
 */
public record OpenAiCompatibleConfig(
    String baseUrl, String apiKey, String model, Duration timeout, int maxRetries) {

  /** Creates validated OpenAI-compatible settings. */
  public OpenAiCompatibleConfig {
    if (baseUrl == null || baseUrl.isBlank()) {
      throw new IllegalArgumentException("baseUrl must not be blank");
    }
    var uri = URI.create(baseUrl);
    if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
        || uri.getHost() == null) {
      throw new IllegalArgumentException("baseUrl must be an absolute HTTP(S) URL");
    }
    if (apiKey == null || apiKey.isBlank()) {
      throw new IllegalArgumentException("apiKey must not be blank");
    }
    if (model == null || model.isBlank()) {
      throw new IllegalArgumentException("model must not be blank");
    }
    if (timeout == null || timeout.isNegative() || timeout.isZero()) {
      throw new IllegalArgumentException("timeout must be positive");
    }
    if (maxRetries < 0) {
      throw new IllegalArgumentException("maxRetries must not be negative");
    }
  }
}
