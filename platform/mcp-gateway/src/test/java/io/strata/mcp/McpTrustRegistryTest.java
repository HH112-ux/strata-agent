package io.strata.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class McpTrustRegistryTest {

  @Test
  void acceptsPinnedVersionAllowedScopeAndCallerConsentForT134() {
    var registry = registryWithTrust();

    var decision =
        registry.validate("catalog", "1.0.0", Set.of("read"), verifiedCaller("reader-token"));

    assertThat(decision.allowed()).isTrue();
    assertThat(decision.errorCode()).isNull();
  }

  @Test
  void validatesCapturedPolicyAfterRegistryReplacementForT134() {
    var registry = registryWithTrust();
    var snapshot = registry.find("catalog").orElseThrow();
    registry.register(
        new McpServerTrust("catalog", "2.0.0", Set.of("read"), Map.of("reader", Set.of("read"))));

    var decision =
        registry.validate(snapshot, "1.0.0", Set.of("read"), verifiedCaller("reader-token"));

    assertThat(decision.allowed()).isTrue();
    assertThat(decision.errorCode()).isNull();
  }

  @Test
  void rejectsUnregisteredServerForT141() {
    var registry = new McpTrustRegistry();

    var decision =
        registry.validate("unknown", "1.0.0", Set.of("read"), verifiedCaller("reader-token"));

    assertThat(decision.allowed()).isFalse();
    assertThat(decision.errorCode()).isEqualTo(McpErrorCode.TRUST_DENIED);
  }

  @Test
  void rejectsVersionDriftForT141() {
    var registry = registryWithTrust();

    var decision =
        registry.validate("catalog", "1.1.0", Set.of("read"), verifiedCaller("reader-token"));

    assertThat(decision.allowed()).isFalse();
    assertThat(decision.errorCode()).isEqualTo(McpErrorCode.VERSION_MISMATCH);
  }

  @Test
  void rejectsScopeExpansionForT141() {
    var registry = registryWithTrust();

    var decision =
        registry.validate("catalog", "1.0.0", Set.of("write"), verifiedCaller("reader-token"));

    assertThat(decision.allowed()).isFalse();
    assertThat(decision.errorCode()).isEqualTo(McpErrorCode.SCOPE_DENIED);
  }

  @Test
  void rejectsMissingCallerConsentForT141() {
    var registry = registryWithTrust();

    var decision =
        registry.validate("catalog", "1.0.0", Set.of("read"), verifiedCaller("new-caller-token"));

    assertThat(decision.allowed()).isFalse();
    assertThat(decision.errorCode()).isEqualTo(McpErrorCode.CONSENT_REQUIRED);
  }

  @Test
  void rejectsConsentThatDoesNotCoverToolScopeForT141() {
    var registry =
        new McpTrustRegistry()
            .register(
                new McpServerTrust(
                    "catalog", "1.0.0", Set.of("read", "write"), Map.of("reader", Set.of("read"))));

    var decision =
        registry.validate("catalog", "1.0.0", Set.of("write"), verifiedCaller("reader-token"));

    assertThat(decision.allowed()).isFalse();
    assertThat(decision.errorCode()).isEqualTo(McpErrorCode.CONSENT_REQUIRED);
  }

  private static VerifiedCaller verifiedCaller(String credential) {
    var callerId = credential.equals("reader-token") ? "reader" : "new-caller";
    var authenticator =
        new ConfiguredCallerRegistry(
            Map.of(credential, new ConfiguredCaller(callerId, Set.of("read"))));
    return authenticator.authenticate(credential).orElseThrow();
  }

  private static McpTrustRegistry registryWithTrust() {
    return new McpTrustRegistry()
        .register(
            new McpServerTrust(
                "catalog", "1.0.0", Set.of("read"), Map.of("reader", Set.of("read"))));
  }
}
