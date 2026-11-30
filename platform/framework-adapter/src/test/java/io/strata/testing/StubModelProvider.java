package io.strata.testing;

import java.util.Map;

/**
 * Deterministic offline model stub used only by tests.
 *
 * @author Caspian
 */
public final class StubModelProvider {

  private final Map<String, String> replay;
  private int invocationCount;

  /**
   * Creates a stub backed by synthetic replay data.
   *
   * @param replay immutable prompt-to-response map
   */
  public StubModelProvider(Map<String, String> replay) {
    this.replay = Map.copyOf(replay);
  }

  /**
   * Produces a deterministic response without network access.
   *
   * @param prompt synthetic input
   * @return replayed response or a fixed fallback
   */
  public String respond(String prompt) {
    invocationCount++;
    return replay.getOrDefault(prompt, "Stub response");
  }

  /**
   * Returns the number of local invocations.
   *
   * @return invocation count
   */
  public int invocationCount() {
    return invocationCount;
  }
}
