package io.strata.framework.model;

/**
 * Deterministic offline provider used when no remote model is configured.
 *
 * @author Caspian
 */
public final class StubModelProvider implements ModelProvider {

  @Override
  public ChatResponse chat(ChatRequest request) {
    return new ChatResponse(
        "Stub response: " + request.userMessage(),
        request.model() == null ? "stub" : request.model(),
        0,
        0,
        "stub");
  }
}
