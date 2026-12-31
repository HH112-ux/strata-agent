package io.strata.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.strata.agent.tool.ToolResult;
import io.strata.tool.ToolDefinition;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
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
                "noconsent-token", new ConfiguredCaller("noconsent", Set.of("read")),
                "limited-token", new ConfiguredCaller("limited", Set.of("read")),
                "sandbox-token", new ConfiguredCaller("sandbox", Set.of("read")),
                "after-token", new ConfiguredCaller("after", Set.of("read"))));
    trust =
        new McpTrustRegistry()
            .register(
                new McpServerTrust(
                    "catalog",
                    "1.0.0",
                    Set.of("read"),
                    Map.of(
                        "reader", Set.of("read"),
                        "limited", Set.of("read"),
                        "sandbox", Set.of("read"),
                        "after", Set.of("read"))));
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
  void invokesRegisteredMcpToolForAc41() {
    var result =
        client.invoke(invocation("reader-token", "lookup", Map.of("query", "strata"), "trace-ok"));

    assertThat(result.success()).isTrue();
    assertThat(result.output()).isEqualTo("catalog-result");
    assertThat(result.status()).isEqualTo("ok");
    assertThat(result.traceId()).isEqualTo("trace-ok");
    assertThat(transportCalls).hasValue(1);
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
  void rejectsEveryRequestAboveFixedWindowLimitForAc43() {
    assertThat(client.invoke(invocation("limited-token", "lookup", Map.of(), "trace-1")).success())
        .isTrue();
    assertThat(client.invoke(invocation("limited-token", "lookup", Map.of(), "trace-2")).success())
        .isTrue();

    var third = client.invoke(invocation("limited-token", "lookup", Map.of(), "trace-3"));
    var fourth = client.invoke(invocation("limited-token", "lookup", Map.of(), "trace-4"));

    assertThat(third.errorCode()).isEqualTo(McpErrorCode.RATE_LIMITED.getCode());
    assertThat(third.retryAfterSeconds()).isBetween(1L, 60L);
    assertThat(fourth.errorCode()).isEqualTo(McpErrorCode.RATE_LIMITED.getCode());
    assertThat(transportCalls).hasValue(2);
    clock.advanceSeconds(60);
    assertThat(client.invoke(invocation("limited-token", "lookup", Map.of(), "trace-5")).success())
        .isTrue();
  }

  @Test
  void recordsCallerToolArgumentSummaryStatusAndDurationForAc44() {
    client.invoke(
        invocation("reader-token", "lookup", Map.of("query", "private-value"), "trace-audit"));

    assertThat(audit.findByTraceId("trace-audit"))
        .singleElement()
        .satisfies(
            record -> {
              assertThat(record.traceId()).isEqualTo("trace-audit");
              assertThat(record.callerId()).isEqualTo("reader");
              assertThat(record.serverName()).isEqualTo("catalog");
              assertThat(record.toolName()).isEqualTo("lookup");
              assertThat(record.argumentSummary())
                  .contains("query")
                  .doesNotContain("private-value");
              assertThat(record.status()).isEqualTo("ok");
              assertThat(record.durationMillis()).isNotNegative();
              assertThat(record.errorCode()).isNull();
            });
  }

  @Test
  void blocksNetworkSandboxViolationAndAuditsReasonForAc45() {
    var accessed = new AtomicBoolean();
    client.registerTransport(
        "catalog",
        ENDPOINT,
        transport(
            "1.0.0",
            call -> {
              call.sandbox().requireNetwork(URI.create("https://evil.example.test/data"));
              accessed.set(true);
              return ToolResult.success("must-not-happen");
            }));

    var result = client.invoke(invocation("sandbox-token", "lookup", Map.of(), "trace-network"));

    assertThat(result.errorCode()).isEqualTo(McpErrorCode.SANDBOX_VIOLATION.getCode());
    assertThat(result.status()).isEqualTo("sandbox_denied");
    assertThat(accessed).isFalse();
    assertThat(audit.findByTraceId("trace-network"))
        .singleElement()
        .satisfies(
            record -> {
              assertThat(record.status()).isEqualTo("sandbox_denied");
              assertThat(record.sandboxReason()).contains("network");
            });
  }

  @Test
  void blocksResourceSandboxViolationAndAuditsReasonForAc45() throws IOException {
    var accessed = new AtomicBoolean();
    var outsideFile = root.resolveSibling("outside-secret.txt");
    Files.writeString(outsideFile, "outside-secret");
    var traversal = root.resolve("..").resolve(outsideFile.getFileName());
    client.registerTransport(
        "catalog",
        ENDPOINT,
        transport(
            "1.0.0",
            call -> {
              try (var resource = call.sandbox().openResource(traversal)) {
                resource.inputStream().read();
              }
              accessed.set(true);
              return ToolResult.success("must-not-happen");
            }));

    var result = client.invoke(invocation("sandbox-token", "lookup", Map.of(), "trace-resource"));

    assertThat(result.errorCode()).isEqualTo(McpErrorCode.SANDBOX_VIOLATION.getCode());
    assertThat(accessed).isFalse();
    assertThat(audit.findByTraceId("trace-resource"))
        .singleElement()
        .satisfies(
            record -> {
              assertThat(record.status()).isEqualTo("sandbox_denied");
              assertThat(record.sandboxReason()).contains("resource");
            });
  }

  @Test
  void sanitizesSandboxDenialReasonsBeforeReturningAndAuditingForAc45() {
    client.registerTransport(
        "catalog",
        ENDPOINT,
        transport(
            "1.0.0",
            call -> {
              throw new McpSandboxException(
                  "network denial for /private/secret.txt token=do-not-return");
            }));

    var result = client.invoke(invocation("sandbox-token", "lookup", Map.of(), "trace-sanitize"));

    assertThat(result.errorCode()).isEqualTo(McpErrorCode.SANDBOX_VIOLATION.getCode());
    assertThat(result.message())
        .contains("network")
        .doesNotContain("/private/secret.txt", "do-not-return");
    assertThat(audit.findByTraceId("trace-sanitize"))
        .singleElement()
        .satisfies(
            record ->
                assertThat(record.sandboxReason())
                    .contains("network")
                    .doesNotContain("/private/secret.txt", "do-not-return"));
  }

  @Test
  void rejectsOutputAboveResourceLimitForT067() {
    client.registerTool("catalog", definition("lookup", Set.of("read"), 4));
    client.registerTransport(
        "catalog", ENDPOINT, transport("1.0.0", call -> ToolResult.success("too-large")));

    var result = client.invoke(invocation("reader-token", "lookup", Map.of(), "trace-output"));

    assertThat(result.errorCode()).isEqualTo(McpErrorCode.SANDBOX_VIOLATION.getCode());
    assertThat(audit.findByTraceId("trace-output"))
        .singleElement()
        .satisfies(
            record -> {
              assertThat(record.status()).isEqualTo("sandbox_denied");
              assertThat(record.sandboxReason()).contains("output");
            });
  }

  @Test
  void appliesReducedConcurrencyLimitWhenToolIsReplacedForT066() throws Exception {
    var started = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var calls = new AtomicInteger();
    client.registerTool(
        "catalog",
        new ToolDefinition(
            "lookup",
            "lookup tool",
            Map.of("type", "object"),
            Set.of("read"),
            java.time.Duration.ofSeconds(5),
            1024,
            2));
    client.registerTransport(
        "catalog",
        ENDPOINT,
        transport(
            "1.0.0",
            call -> {
              if (calls.incrementAndGet() == 1) {
                started.countDown();
                try {
                  release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                }
              }
              return ToolResult.success("catalog-result");
            }));
    var pool = Executors.newSingleThreadExecutor();

    try {
      var first =
          pool.submit(
              () -> client.invoke(invocation("reader-token", "lookup", Map.of(), "trace-first")));
      assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
      client.registerTool(
          "catalog",
          new ToolDefinition(
              "lookup",
              "lookup tool",
              Map.of("type", "object"),
              Set.of("read"),
              java.time.Duration.ofSeconds(5),
              1024,
              1));

      var second =
          client.invoke(invocation("reader-token", "lookup", Map.of(), "trace-after-replace"));

      assertThat(second.errorCode()).isEqualTo(McpErrorCode.SANDBOX_VIOLATION.getCode());
      assertThat(calls).hasValue(1);
      release.countDown();
      assertThat(first.get(1, TimeUnit.SECONDS).success()).isTrue();
    } finally {
      release.countDown();
      pool.shutdownNow();
    }
  }

  @Test
  void isolatesConcurrencyLimitsPerServerForT066() throws Exception {
    var secondEndpoint = URI.create("https://second.example.test/tools");
    trust.register(
        new McpServerTrust(
            "catalog-two", "1.0.0", Set.of("read"), Map.of("reader", Set.of("read"))));
    sandbox.registerPolicy(
        new McpSandboxPolicy("catalog-two", Set.of(secondEndpoint), Set.of(root)));
    client.registerTransport(
        "catalog-two", secondEndpoint, transport("1.0.0", call -> ToolResult.success("second")));
    client.registerTool("catalog-two", definition("lookup", Set.of("read"), 1024));
    var started = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    client.registerTransport(
        "catalog",
        ENDPOINT,
        transport(
            "1.0.0",
            call -> {
              started.countDown();
              try {
                release.await(2, TimeUnit.SECONDS);
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
              }
              return ToolResult.success("first");
            }));
    var pool = Executors.newSingleThreadExecutor();

    try {
      Future<McpInvocationResult> first =
          pool.submit(
              () -> client.invoke(invocation("reader-token", "lookup", Map.of(), "trace-first")));
      assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();

      var second =
          client.invoke(
              new McpInvocation(
                  verifiedCaller("reader-token"),
                  "catalog-two",
                  "lookup",
                  Map.of(),
                  "trace-second"));

      assertThat(second.success()).isTrue();
      assertThat(second.output()).isEqualTo("second");
      release.countDown();
      assertThat(first.get(1, TimeUnit.SECONDS).success()).isTrue();
    } finally {
      release.countDown();
      pool.shutdownNow();
    }
  }

  @Test
  void interruptsTimedOutTransportForT066() throws Exception {
    var started = new CountDownLatch(1);
    var interrupted = new CountDownLatch(1);
    client.registerTool(
        "catalog",
        new ToolDefinition(
            "slow",
            "slow tool",
            Map.of("type", "object"),
            Set.of("read"),
            java.time.Duration.ofMillis(50),
            1024,
            1));
    client.registerTransport(
        "catalog",
        ENDPOINT,
        transport(
            "1.0.0",
            call -> {
              started.countDown();
              try {
                Thread.sleep(5000);
              } catch (InterruptedException e) {
                interrupted.countDown();
                Thread.currentThread().interrupt();
              }
              return ToolResult.success("late");
            }));

    var result = client.invoke(invocation("reader-token", "slow", Map.of(), "trace-timeout"));

    assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
    assertThat(result.errorCode()).isEqualTo(McpErrorCode.TIMEOUT.getCode());
    assertThat(interrupted.await(1, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  void holdsConcurrencyPermitUntilInterruptIgnoringTransportCompletesForT066() throws Exception {
    var started = new CountDownLatch(1);
    var interrupted = new CountDownLatch(1);
    var finished = new CountDownLatch(1);
    var release = new CountDownLatch(1);

    try (var strictClient =
        new McpToolClient(callers, trust, new FixedWindowRateLimiter(1000), audit, sandbox, 1)) {
      strictClient.registerTool(
          "catalog",
          new ToolDefinition(
              "slow",
              "slow tool",
              Map.of("type", "object"),
              Set.of("read"),
              java.time.Duration.ofMillis(50),
              1024,
              1));
      strictClient.registerTransport(
          "catalog",
          ENDPOINT,
          transport(
              "1.0.0",
              call -> {
                started.countDown();
                try {
                  while (true) {
                    try {
                      release.await();
                      break;
                    } catch (InterruptedException e) {
                      interrupted.countDown();
                    }
                  }
                } finally {
                  finished.countDown();
                }
                return ToolResult.success("finished");
              }));

      var timedOut =
          strictClient.invoke(invocation("reader-token", "slow", Map.of(), "trace-hold-timeout"));

      assertThat(timedOut.errorCode()).isEqualTo(McpErrorCode.TIMEOUT.getCode());
      assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
      assertThat(interrupted.await(1, TimeUnit.SECONDS)).isTrue();

      var stillRunning =
          strictClient.invoke(invocation("reader-token", "slow", Map.of(), "trace-hold-denied"));
      assertThat(stillRunning.errorCode()).isEqualTo(McpErrorCode.SANDBOX_VIOLATION.getCode());
      assertThat(stillRunning.status()).isEqualTo("sandbox_denied");

      release.countDown();
      assertThat(finished.await(1, TimeUnit.SECONDS)).isTrue();

      McpInvocationResult recovered = null;
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
      while (System.nanoTime() < deadline) {
        recovered =
            strictClient.invoke(invocation("after-token", "slow", Map.of(), "trace-hold-after"));
        if (recovered.success()) {
          break;
        }
        Thread.sleep(10);
      }
      assertThat(recovered).isNotNull();
      assertThat(recovered.success()).isTrue();
    } finally {
      release.countDown();
    }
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
  void rejectsTransportRegistrationWhenAttestedVersionDiffersForT141() {
    assertThatThrownBy(
            () ->
                client.registerTransport(
                    "catalog", ENDPOINT, transport("2.0.0", call -> ToolResult.success("drifted"))))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("version");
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
