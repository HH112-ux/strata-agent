package io.strata.mcp;

import io.strata.agent.tool.ToolResult;
import io.strata.tool.ToolDefinition;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/**
 * Registers MCP tools and invokes them through identity, trust, rate, audit, and sandbox policies.
 *
 * @author Caspian
 */
public final class McpToolClient implements AutoCloseable {

  private final McpAuthenticator authenticator;
  private final McpTrustRegistry trustRegistry;
  private final FixedWindowRateLimiter rateLimiter;
  private final McpAudit audit;
  private final McpSandbox sandbox;
  private final Map<ToolKey, ToolRegistration> tools = new ConcurrentHashMap<>();
  private final Map<String, TransportRegistration> transports = new ConcurrentHashMap<>();
  private final ExecutorService executor;

  /**
   * Creates an MCP gateway client.
   *
   * @param authenticator trusted caller authenticator
   * @param trustRegistry MCP trust registry
   * @param rateLimiter fixed-window rate limiter
   * @param audit audit sink
   * @param sandbox resource and network sandbox
   * @param workerThreads maximum transport worker threads
   */
  public McpToolClient(
      McpAuthenticator authenticator,
      McpTrustRegistry trustRegistry,
      FixedWindowRateLimiter rateLimiter,
      McpAudit audit,
      McpSandbox sandbox,
      int workerThreads) {
    if (authenticator == null
        || trustRegistry == null
        || rateLimiter == null
        || audit == null
        || sandbox == null
        || workerThreads <= 0) {
      throw new IllegalArgumentException("gateway dependencies and workerThreads are required");
    }
    this.authenticator = authenticator;
    this.trustRegistry = trustRegistry;
    this.rateLimiter = rateLimiter;
    this.audit = audit;
    this.sandbox = sandbox;
    this.executor =
        Executors.newFixedThreadPool(workerThreads, Thread.ofPlatform().daemon().factory());
  }

  /**
   * Registers a remote MCP transport and binds the currently approved server version to it.
   *
   * @param serverName server name
   * @param endpoint exact registered endpoint
   * @param transport transport implementation
   * @throws McpSandboxException when the endpoint is outside the registered boundary
   * @throws IllegalArgumentException when the server or attested transport version is not approved
   */
  public void registerTransport(String serverName, URI endpoint, McpTransport transport) {
    if (serverName == null || serverName.isBlank() || endpoint == null || transport == null) {
      throw new IllegalArgumentException("serverName, endpoint, and transport are required");
    }
    var trust =
        trustRegistry
            .find(serverName)
            .orElseThrow(
                () ->
                    new IllegalArgumentException("server is not registered in the trust registry"));
    if (!trust.pinnedVersion().equals(transport.serverVersion())) {
      throw new IllegalArgumentException("transport version differs from the approved version");
    }
    sandbox.validateEndpoint(serverName, endpoint);
    transports.put(
        serverName, new TransportRegistration(endpoint, transport, trust.pinnedVersion()));
  }

  /**
   * Registers an MCP tool definition.
   *
   * @param serverName server name
   * @param definition tool policy
   */
  public void registerTool(String serverName, ToolDefinition definition) {
    if (serverName == null || serverName.isBlank() || definition == null) {
      throw new IllegalArgumentException("serverName and definition are required");
    }
    var key = new ToolKey(serverName, definition.name());
    tools.compute(
        key,
        (ignored, current) ->
            new ToolRegistration(
                definition,
                current == null
                    ? new ToolConcurrency(definition.maxConcurrency())
                    : current.concurrency().withMaximum(definition.maxConcurrency())));
  }

  /**
   * Invokes a registered MCP tool after all gateway policy checks.
   *
   * @param invocation invocation request
   * @return gateway outcome
   */
  public McpInvocationResult invoke(McpInvocation invocation) {
    long started = System.nanoTime();
    var caller = invocation.caller();
    if (!caller.isIssuedBy(authenticator)) {
      return finish(
          invocation,
          started,
          "denied",
          McpInvocationResult.failure(
              McpErrorCode.PERMISSION_DENIED.getCode(),
              "denied",
              0,
              "caller is not authorized",
              invocation.traceId()),
          null);
    }

    var rateDecision = rateLimiter.tryAcquire(caller.callerId());
    if (!rateDecision.allowed()) {
      return finish(
          invocation,
          started,
          "rate_limited",
          McpInvocationResult.failure(
              McpErrorCode.RATE_LIMITED.getCode(),
              "rate_limited",
              rateDecision.retryAfterSeconds(),
              "rate limit exceeded; retry later",
              invocation.traceId()),
          null);
    }

    var trust = trustRegistry.find(invocation.serverName()).orElse(null);
    if (trust == null) {
      return finish(
          invocation,
          started,
          "denied",
          McpInvocationResult.failure(
              McpErrorCode.TRUST_DENIED.getCode(),
              "denied",
              0,
              "server is not trusted",
              invocation.traceId()),
          null);
    }

    var tool = tools.get(new ToolKey(invocation.serverName(), invocation.toolName()));
    if (tool == null || !caller.scopes().containsAll(tool.definition().scopes())) {
      return finish(
          invocation,
          started,
          "denied",
          McpInvocationResult.failure(
              McpErrorCode.PERMISSION_DENIED.getCode(),
              "denied",
              0,
              "caller is not authorized for tool",
              invocation.traceId()),
          null);
    }

    var definition = tool.definition();
    var transport = transports.get(invocation.serverName());
    if (transport == null) {
      return finish(
          invocation,
          started,
          "error",
          McpInvocationResult.failure(
              McpErrorCode.CALL_FAILED.getCode(),
              "error",
              0,
              "transport is not registered",
              invocation.traceId()),
          null);
    }
    var trustDecision =
        trustRegistry.validate(trust, transport.registeredVersion(), definition.scopes(), caller);
    if (!trustDecision.allowed()) {
      return finish(
          invocation,
          started,
          "denied",
          McpInvocationResult.failure(
              trustDecision.errorCode().getCode(),
              "denied",
              0,
              trustDecision.reason(),
              invocation.traceId()),
          null);
    }

    String attestedVersion;
    try {
      attestedVersion = transport.transport().serverVersion();
    } catch (RuntimeException e) {
      return finish(
          invocation,
          started,
          "error",
          McpInvocationResult.failure(
              McpErrorCode.CALL_FAILED.getCode(),
              "error",
              0,
              "transport version cannot be verified",
              invocation.traceId()),
          null);
    }
    if (!transport.registeredVersion().equals(attestedVersion)) {
      return versionMismatch(invocation, started);
    }

    var concurrency = tool.concurrency();
    if (!concurrency.tryAcquire()) {
      return finish(
          invocation,
          started,
          "sandbox_denied",
          McpInvocationResult.failure(
              McpErrorCode.SANDBOX_VIOLATION.getCode(),
              "sandbox_denied",
              0,
              "concurrency limit exceeded",
              invocation.traceId()),
          "concurrency limit exceeded");
    }

    var completion = new CompletableFuture<ToolResult>();
    var workerLock = new Object();
    var cancelled = new AtomicBoolean();
    var activeWorker = new AtomicReference<Thread>();
    completion.whenComplete((ignored, error) -> concurrency.release());
    try {
      var session = sandbox.open(invocation.serverName());
      var call =
          new McpTransportCall(
              invocation.serverName(),
              transport.registeredVersion(),
              invocation.toolName(),
              invocation.arguments(),
              transport.endpoint(),
              session);
      executor.execute(
          () -> {
            synchronized (workerLock) {
              if (cancelled.get()) {
                completion.completeExceptionally(new CancellationException());
                return;
              }
              activeWorker.set(Thread.currentThread());
            }
            try {
              completion.complete(transport.transport().invoke(call));
            } catch (Throwable error) {
              completion.completeExceptionally(error);
            } finally {
              synchronized (workerLock) {
                activeWorker.set(null);
              }
            }
          });
      ToolResult toolResult =
          completion.get(definition.timeout().toMillis(), TimeUnit.MILLISECONDS);
      if (toolResult.output() != null
          && toolResult.output().getBytes(StandardCharsets.UTF_8).length
              > definition.maxOutputBytes()) {
        return finish(
            invocation,
            started,
            "sandbox_denied",
            McpInvocationResult.failure(
                McpErrorCode.SANDBOX_VIOLATION.getCode(),
                "sandbox_denied",
                0,
                "output exceeds registered resource limit",
                invocation.traceId()),
            "output limit exceeded");
      }
      if (!toolResult.success()) {
        String errorCode =
            toolResult.errorCode() == null
                ? McpErrorCode.CALL_FAILED.getCode()
                : toolResult.errorCode();
        return finish(
            invocation,
            started,
            "error",
            McpInvocationResult.failure(
                errorCode, "error", 0, "MCP tool call failed", invocation.traceId()),
            null);
      }
      return finish(
          invocation,
          started,
          "ok",
          McpInvocationResult.success(toolResult.output(), invocation.traceId()),
          null);
    } catch (McpSandboxException e) {
      completion.completeExceptionally(e);
      return finish(
          invocation,
          started,
          "sandbox_denied",
          McpInvocationResult.failure(
              McpErrorCode.SANDBOX_VIOLATION.getCode(),
              "sandbox_denied",
              0,
              e.getReason(),
              invocation.traceId()),
          e.getReason());
    } catch (TimeoutException e) {
      cancelWorker(cancelled, workerLock, activeWorker);
      return finish(
          invocation,
          started,
          "timeout",
          McpInvocationResult.failure(
              McpErrorCode.TIMEOUT.getCode(),
              "timeout",
              0,
              "MCP tool call timed out",
              invocation.traceId()),
          null);
    } catch (InterruptedException e) {
      cancelWorker(cancelled, workerLock, activeWorker);
      Thread.currentThread().interrupt();
      return finish(
          invocation,
          started,
          "error",
          McpInvocationResult.failure(
              McpErrorCode.CALL_FAILED.getCode(),
              "error",
              0,
              "MCP tool call interrupted",
              invocation.traceId()),
          null);
    } catch (ExecutionException e) {
      if (e.getCause() instanceof McpSandboxException sandboxException) {
        return finish(
            invocation,
            started,
            "sandbox_denied",
            McpInvocationResult.failure(
                McpErrorCode.SANDBOX_VIOLATION.getCode(),
                "sandbox_denied",
                0,
                sandboxException.getReason(),
                invocation.traceId()),
            sandboxException.getReason());
      }
      return finish(
          invocation,
          started,
          "error",
          McpInvocationResult.failure(
              McpErrorCode.CALL_FAILED.getCode(),
              "error",
              0,
              "MCP transport failed",
              invocation.traceId()),
          null);
    } catch (RuntimeException e) {
      completion.completeExceptionally(e);
      return finish(
          invocation,
          started,
          "error",
          McpInvocationResult.failure(
              McpErrorCode.CALL_FAILED.getCode(),
              "error",
              0,
              "MCP transport failed",
              invocation.traceId()),
          null);
    }
  }

  private McpInvocationResult versionMismatch(McpInvocation invocation, long started) {
    return finish(
        invocation,
        started,
        "denied",
        McpInvocationResult.failure(
            McpErrorCode.VERSION_MISMATCH.getCode(),
            "denied",
            0,
            "server version is not approved",
            invocation.traceId()),
        null);
  }

  private static void cancelWorker(
      AtomicBoolean cancelled, Object workerLock, AtomicReference<Thread> activeWorker) {
    synchronized (workerLock) {
      cancelled.set(true);
      Thread worker = activeWorker.get();
      if (worker != null) {
        worker.interrupt();
      }
    }
  }

  private McpInvocationResult finish(
      McpInvocation invocation,
      long started,
      String status,
      McpInvocationResult result,
      String sandboxReason) {
    long durationMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    audit.record(
        new McpAuditRecord(
            invocation.traceId(),
            invocation.caller().isIssuedBy(authenticator)
                ? invocation.caller().callerId()
                : "unverified",
            invocation.serverName(),
            invocation.toolName(),
            argumentSummary(invocation.arguments()),
            status,
            durationMillis,
            result.errorCode(),
            sandboxReason));
    return result;
  }

  private static String argumentSummary(Map<String, Object> arguments) {
    return arguments.entrySet().stream()
        .sorted(Map.Entry.comparingByKey())
        .map(
            entry ->
                entry.getKey()
                    + "="
                    + (entry.getValue() == null
                        ? "null"
                        : entry.getValue().getClass().getSimpleName()))
        .collect(Collectors.joining(", ", "{", "}"));
  }

  @Override
  public void close() {
    executor.shutdownNow();
  }

  private record ToolRegistration(ToolDefinition definition, ToolConcurrency concurrency) {}

  private static final class ToolConcurrency {

    private final Object lock = new Object();
    private int maximum;
    private int active;

    private ToolConcurrency(int maximum) {
      this.maximum = maximum;
    }

    private ToolConcurrency withMaximum(int maximum) {
      synchronized (lock) {
        this.maximum = maximum;
        return this;
      }
    }

    private boolean tryAcquire() {
      synchronized (lock) {
        if (active >= maximum) {
          return false;
        }
        active++;
        return true;
      }
    }

    private void release() {
      synchronized (lock) {
        active--;
      }
    }
  }

  private record ToolKey(String serverName, String toolName) {}

  private record TransportRegistration(
      URI endpoint, McpTransport transport, String registeredVersion) {}
}
