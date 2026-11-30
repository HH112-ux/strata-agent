package io.strata.collab;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Catalog of evidence identifiers, source locators, and quoted source text.
 *
 * @author Caspian
 */
public final class EvidenceCatalog {

  private final Map<String, Source> sources = new ConcurrentHashMap<>();

  /** Creates an empty evidence catalog. */
  public EvidenceCatalog() {}

  /**
   * Registers a legacy locator-only evidence location.
   *
   * <p>Locator-only entries cannot verify quoted support and therefore always fail verification.
   *
   * @param id evidence identifier
   * @param locator source or replay locator
   * @deprecated use {@link #register(String, String, String)} with source text
   */
  @Deprecated(since = "0.1.0")
  public void register(String id, String locator) {
    var evidence = new Evidence(id, locator);
    if (sources.putIfAbsent(evidence.id(), new Source(evidence.locator(), "")) != null) {
      throw new IllegalArgumentException("evidence already registered: " + evidence.id());
    }
  }

  /**
   * Registers a verifiable evidence location and its source text.
   *
   * @param id evidence identifier
   * @param locator source or replay locator
   * @param sourceText authoritative text at the locator
   */
  public void register(String id, String locator, String sourceText) {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("id must not be blank");
    }
    if (locator == null || locator.isBlank()) {
      throw new IllegalArgumentException("locator must not be blank");
    }
    if (sourceText == null || sourceText.isBlank()) {
      throw new IllegalArgumentException("sourceText must not be blank");
    }
    if (sources.putIfAbsent(id, new Source(locator, sourceText)) != null) {
      throw new IllegalArgumentException("evidence already registered: " + id);
    }
  }

  /**
   * Checks that the locator exists and the quoted text is supported by its registered source.
   *
   * @param evidence evidence reference
   * @return {@code true} when the locator and quotation are verifiable
   */
  public boolean verify(Evidence evidence) {
    if (evidence == null
        || evidence.quote() == null
        || evidence.quote().isBlank()
        || evidence.locator() == null
        || evidence.locator().isBlank()) {
      return false;
    }
    var source = sources.get(evidence.id());
    if (source == null || !source.locator().equals(evidence.locator())) {
      return false;
    }
    return normalize(source.sourceText()).contains(normalize(evidence.quote()));
  }

  private String normalize(String value) {
    return value.strip().replaceAll("\\s+", " ");
  }

  private record Source(String locator, String sourceText) {}
}
