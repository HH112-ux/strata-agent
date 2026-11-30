package io.strata.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.strata.agent.tool.ToolResult;
import io.strata.tool.ToolDefinition;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class McpGatewayTest {

  private static final URI ENDPOINT = URI.create("https://mcp.example.test/tools");

  @TempDir Path root;

  private MutableClock clock;
  private InMemoryMcpAudit audit;
  private McpToolClient client;
  private AtomicInteger transportCalls;
  private ConfiguredCallerRegistry callers;
  private McpTrustRegistry trust;
  private McpSandbox sandbox;

  @BeforeEach
  void setUp() {
    clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    audit = new InMemoryMcpAudit();
    transportCalls = new AtomicInteger();
    callers =
        new ConfiguredCallerRegistry(
            Map.of(
                "reader-token", new ConfiguredCaller("reader", Set.of("read")),
                "guest-token", new ConfiguredCaller("guest", Set.of()),
                "noconsent-token", new ConfiguredCaller("noconsent", Set.of("read"))));
    trust =
        new McpTrustRegistry()
            .register(
                new McpServerTrust(
                    "catalog", "1.0.0", Set.of("read"), Map.of("reader", Set.of("read"))));
    sandbox = new McpSandbox();
    sandbox.registerPolicy(new McpSandboxPolicy("catalog", Set.of(ENDPOINT), Set.of(root)));
    client =
        new McpToolClient(callers, trust, new FixedWindowRateLimiter(2, clock), audit, sandbox, 2);
    client.registerTransport(
        "catalog",
        ENDPOINT,
        transport(
            "1.0.0",
            call -> {
              transportCalls.incrementAndGet();
              return ToolResult.success("catalog-result");
            }));
    client.registerTool("catalog", definition("lookup", Set.of("read"), 1024));
  }

  @AfterEach
  void tearDown() {
    client.close();
  }

  @Test
  void deniesCallerWithoutScopeAndAuditsForAc42() {
    var result = client.invoke(invocation("guest-token", "lookup", Map.of(), "trace-denied"));

    assertThat(result.success()).isFalse();
    assertThat(result.errorCode()).isEqualTo(McpErrorCode.PERMISSION_DENIED.getCode());
    assertThat(result.status()).isEqualTo("denied");
    assertThat(transportCalls).hasValue(0);
    assertThat(audit.findByTraceId("trace-denied"))
        .singleElement()
        .satisfies(
            record -> {
              assertThat(record.callerId()).isEqualTo("guest");
              assertThat(record.toolName()).isEqualTo("lookup");
              assertThat(record.status()).isEqualTo("denied");
            });
  }

  @Test
  void rejectsUnknownAndSpoofedCallerCredentialsForAc42() {
    assertThat(callers.authenticate("unknown-token")).isEmpty();
    assertThat(callers.authenticate("reader")).isEmpty();
    assertThat(transportCalls).hasValue(0);
  }

  @Test
  void rejectsPrincipalIssuedByAnotherAuthenticatorForAc42() {
    var otherAuthenticator =
        new ConfiguredCallerRegistry(
            Map.of("other-token", new ConfiguredCaller("reader", Set.of("read"))));
    var spoofed = otherAuthenticator.authenticate("other-token").orElseThrow();

    var result =
        client.invoke(new McpInvocation(spoofed, "catalog", "lookup", Map.of(), "trace-spoofed"));

    assertThat(result.errorCode()).isEqualTo(McpErrorCode.PERMISSION_DENIED.getCode());
    assertThat(transportCalls).hasValue(0);
    assertThat(audit.findByTraceId("trace-spoofed"))
        .singleElement()
        .satisfies(record -> assertThat(record.callerId()).isEqualTo("unverified"));
  }

  @Test
  void rejectsUnregisteredServerForT141() {
    var unknown =
        client.invoke(
            new McpInvocation(
                verifiedCaller("reader-token"), "unknown", "lookup", Map.of(), "trace-server"));

    assertThat(unknown.errorCode()).isEqualTo(McpErrorCode.TRUST_DENIED.getCode());
    assertThat(transportCalls).hasValue(0);
  }

  @Test
  void rejectsRemoteVersionDriftBeforeExecutionForT141() {
    var remoteVersion = new AtomicReference<>("1.0.0");
    client.registerTransport(
        "catalog",
        ENDPOINT,
        new McpTransport() {
          @Override
          public String serverVersion() {
            return remoteVersion.get();
          }

          @Override
          public ToolResult invoke(McpTransportCall call) {
            transportCalls.incrementAndGet();
            return ToolResult.success("drifted");
          }
        });
    remoteVersion.set("2.0.0");

    var result = client.invoke(invocation("reader-token", "lookup", Map.of(), "trace-drift"));

    assertThat(result.errorCode()).isEqualTo(McpErrorCode.VERSION_MISMATCH.getCode());
    assertThat(transportCalls).hasValue(0);
  }

  @Test
  void validatesConsentBeforeProbingTransportVersionForAc41() {
    var versionProbes = new AtomicInteger();
    client.registerTransport(
        "catalog",
        ENDPOINT,
        new McpTransport() {
          @Override
          public String serverVersion() {
            versionProbes.incrementAndGet();
            return "1.0.0";
          }

          @Override
          public ToolResult invoke(McpTransportCall call) {
            transportCalls.incrementAndGet();
            return ToolResult.success("unexpected");
          }
        });
    versionProbes.set(0);

    var result =
        client.invoke(
            invocation("noconsent-token", "lookup", Map.of(), "trace-consent-before-version"));

    assertThat(result.errorCode()).isEqualTo(McpErrorCode.CONSENT_REQUIRED.getCode());
    assertThat(versionProbes).hasValue(0);
    assertThat(transportCalls).hasValue(0);
  }

  @Test
  void rejectsTransportRegistrationWhenAttestedVersionDiffersForT141() {
    assertThatThrownBy(
            () ->
                client.registerTransport(
                    "catalog", ENDPOINT, transport("2.0.0", call -> ToolResult.success("drifted"))))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("version");
  }

  private static ToolDefinition definition(String name, Set<String> scopes, long maxOutputBytes) {
    return new ToolDefinition(
        name,
        name + " tool",
        Map.of("type", "object"),
        scopes,
        java.time.Duration.ofSeconds(1),
        maxOutputBytes,
        1);
  }

  private McpInvocation invocation(
      String credential, String tool, Map<String, Object> arguments, String traceId) {
    return new McpInvocation(verifiedCaller(credential), "catalog", tool, arguments, traceId);
  }

  private VerifiedCaller verifiedCaller(String credential) {
    return callers.authenticate(credential).orElseThrow();
  }

  private static McpTransport transport(String version, TransportInvocation invocation) {
    return new McpTransport() {
      @Override
      public String serverVersion() {
        return version;
      }

      @Override
      public ToolResult invoke(McpTransportCall call) throws Exception {
        return invocation.invoke(call);
      }
    };
  }

  @FunctionalInterface
  private interface TransportInvocation {
    ToolResult invoke(McpTransportCall call) throws Exception;
  }

  private static final class MutableClock extends Clock {

    private final AtomicLong epochMilli;

    private MutableClock(Instant start) {
      epochMilli = new AtomicLong(start.toEpochMilli());
    }

    private void advanceSeconds(long seconds) {
      epochMilli.addAndGet(seconds * 1000);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return Instant.ofEpochMilli(epochMilli.get());
    }
  }
}
