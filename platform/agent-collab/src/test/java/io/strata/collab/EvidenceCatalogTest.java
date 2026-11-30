package io.strata.collab;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class EvidenceCatalogTest {

  @Test
  @SuppressWarnings("deprecation")
  void rejectsLocatorOnlyEvidenceWithoutQuotedSupportForAc23() {
    var catalog = new EvidenceCatalog();
    catalog.register("e1", "locator:e1");

    assertThat(catalog.verify(new Evidence("e1", "locator:e1"))).isFalse();
  }

  @Test
  void verifiesExistingLocatorAndQuotedSupportForAc23() {
    var catalog = new EvidenceCatalog();
    catalog.register("e1", "locator:e1", "Redis is not authoritative and holds rebuildable state.");

    assertThat(catalog.verify(new Evidence("e1", "locator:e1", "Redis is not authoritative")))
        .isTrue();
  }

  @Test
  void rejectsWrongLocatorOrUnsupportedQuotationForAc23() {
    var catalog = new EvidenceCatalog();
    catalog.register("e1", "locator:e1", "Redis is not authoritative and holds rebuildable state.");

    assertThat(catalog.verify(new Evidence("e1", "locator:other", "Redis is not authoritative")))
        .isFalse();
    assertThat(catalog.verify(new Evidence("e1", "locator:e1", "Redis is authoritative")))
        .isFalse();
    assertThat(catalog.verify(new Evidence("missing", "locator:e1", "Redis is not authoritative")))
        .isFalse();
  }

  @Test
  void rejectsDuplicateRegistrationWithoutOverwritingOriginalLocatorForAc23() {
    var catalog = new EvidenceCatalog();
    catalog.register("e1", "locator:original", "original source text");

    assertThatThrownBy(
            () -> catalog.register("e1", "locator:replacement", "replacement source text"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("e1");
    assertThat(catalog.verify(new Evidence("e1", "locator:original", "original source text")))
        .isTrue();
    assertThat(catalog.verify(new Evidence("e1", "locator:replacement", "original source text")))
        .isFalse();
  }
}
