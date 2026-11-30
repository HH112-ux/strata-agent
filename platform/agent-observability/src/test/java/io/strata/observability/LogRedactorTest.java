package io.strata.observability;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LogRedactorTest {

  private final LogRedactor redactor = new LogRedactor();

  @Test
  void redactsCredentialsPromptsAndPersonalFields() {
    var input =
        "api_key=super-secret prompt=private prompt email=user@example.com phone=13800138000";

    var redacted = redactor.redact(input);

    assertThat(redacted)
        .doesNotContain("super-secret")
        .doesNotContain("private prompt")
        .doesNotContain("user@example.com")
        .doesNotContain("13800138000")
        .contains("[REDACTED]");
  }
}
