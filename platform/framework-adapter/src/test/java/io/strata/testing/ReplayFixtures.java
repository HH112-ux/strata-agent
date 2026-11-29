package io.strata.testing;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Test-only synthetic replay loader; it never accesses external services.
 *
 * @author Caspian
 */
public final class ReplayFixtures {

  private ReplayFixtures() {}

  /**
   * Loads synthetic prompt-to-response properties.
   *
   * @param input fixture stream
   * @return immutable replay map
   * @throws IOException when the fixture cannot be read
   */
  public static Map<String, String> load(InputStream input) throws IOException {
    Properties properties = new Properties();
    properties.load(input);
    Map<String, String> replay = new HashMap<>();
    for (String key : properties.stringPropertyNames()) {
      replay.put(key, properties.getProperty(key));
    }
    return Map.copyOf(replay);
  }
}
