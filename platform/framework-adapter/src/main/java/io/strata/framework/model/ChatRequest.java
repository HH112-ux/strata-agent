package io.strata.framework.model;

/**
 * Immutable request passed to a model provider.
 *
 * @param model model identifier
 * @param systemPrompt optional system policy
 * @param userMessage user input
 * @param temperature optional sampling temperature
 * @param maxTokens optional output token limit
 * @author Caspian
 */
public record ChatRequest(
    String model, String systemPrompt, String userMessage, Double temperature, Integer maxTokens) {

  /** Creates a validated chat request. */
  public ChatRequest {
    if (model == null || model.isBlank()) {
      throw new IllegalArgumentException("model must not be blank");
    }
    if (userMessage == null || userMessage.isBlank()) {
      throw new IllegalArgumentException("userMessage must not be blank");
    }
    if (temperature != null && (temperature < 0 || temperature > 2)) {
      throw new IllegalArgumentException("temperature must be between 0 and 2");
    }
    if (maxTokens != null && maxTokens <= 0) {
      throw new IllegalArgumentException("maxTokens must be positive");
    }
  }
}
