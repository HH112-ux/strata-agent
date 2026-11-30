package io.strata.collab;

/**
 * Evidence reference that must resolve to a source locator and quoted supporting text.
 *
 * @param id stable evidence identifier
 * @param locator source location or replay locator
 * @param quote exact supporting quotation, or {@code null} for legacy locator-only references
 * @author Caspian
 */
public record Evidence(String id, String locator, String quote) {

  /**
   * Creates a legacy locator-only evidence reference.
   *
   * @param id stable evidence identifier
   * @param locator source location or replay locator
   * @deprecated use {@link #Evidence(String, String, String)} with quoted support
   */
  @Deprecated(since = "0.1.0")
  public Evidence(String id, String locator) {
    this(id, locator, null);
  }

  /** Creates a validated evidence reference. */
  public Evidence {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("id must not be blank");
    }
    if (locator == null || locator.isBlank()) {
      throw new IllegalArgumentException("locator must not be blank");
    }
    if (quote != null && quote.isBlank()) {
      throw new IllegalArgumentException("quote must not be blank");
    }
  }
}
