package io.strata.tool;

import io.strata.agent.error.ErrorCode;
import io.strata.agent.tool.ToolExecutor;
import io.strata.agent.tool.ToolInput;
import io.strata.agent.tool.ToolResult;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Executes registered tools under whitelist, scope, timeout, and resource policies.
 *
 * @author Caspian
 */
public final class ControlledToolExecutor implements ToolExecutor {

  private final ToolRegistry registry;
  private final ToolAudit audit;
  private final Map<String, Semaphore> semaphores = new ConcurrentHashMap<>();
  private final java.util.concurrent.ExecutorService executor;

  /**
   * Creates a tool executor.
   *
   * @param registry tool registry
   * @param audit audit sink
   * @param workerThreads maximum worker threads
   */
  public ControlledToolExecutor(ToolRegistry registry, ToolAudit audit, int workerThreads) {
    if (registry == null || audit == null) {
      throw new IllegalArgumentException("registry and audit must not be null");
    }
    if (workerThreads <= 0) {
      throw new IllegalArgumentException("workerThreads must be positive");
    }
    this.registry = registry;
    this.audit = audit;
    this.executor =
        Executors.newFixedThreadPool(workerThreads, Thread.ofPlatform().daemon().factory());
  }

  /**
   * Executes a registered tool.
   *
   * @param input tool input
   * @return tool result
   */
  public ToolResult execute(ToolInput input) {
    long started = System.nanoTime();
    var registered = registry.find(input.toolName());
    if (registered == null) {
      return finish(
          input, started, ToolResult.failure(ErrorCode.TOOL_NOT_ALLOWED.getCode()), "denied");
    }
    var definition = registered.definition();
    if (!definition.scopes().isEmpty() && !input.callerScopes().containsAll(definition.scopes())) {
      return finish(
          input, started, ToolResult.failure(ErrorCode.TOOL_NOT_ALLOWED.getCode()), "denied");
    }
    var semaphore =
        semaphores.computeIfAbsent(
            definition.name(), ignored -> new Semaphore(definition.maxConcurrency()));
    if (!semaphore.tryAcquire()) {
      return finish(
          input,
          started,
          ToolResult.failure(ErrorCode.TOOL_CONCURRENCY_LIMIT.getCode()),
          "rejected");
    }
    java.util.concurrent.Future<ToolResult> future = null;
    try {
      future = executor.submit(() -> registered.handler().handle(input));
      var result = future.get(definition.timeout().toMillis(), TimeUnit.MILLISECONDS);
      if (result.output() != null
          && result.output().getBytes(java.nio.charset.StandardCharsets.UTF_8).length
              > definition.maxOutputBytes()) {
        return finish(
            input, started, ToolResult.failure(ErrorCode.TOOL_OUTPUT_LIMIT.getCode()), "rejected");
      }
      return finish(input, started, result, result.success() ? "ok" : "error");
    } catch (TimeoutException e) {
      if (future != null) {
        future.cancel(true);
      }
      return finish(
          input, started, ToolResult.failure(ErrorCode.TOOL_TIMEOUT.getCode()), "timeout");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return finish(
          input, started, ToolResult.failure(ErrorCode.TOOL_EXECUTION_FAILED.getCode()), "error");
    } catch (Exception e) {
      return finish(
          input, started, ToolResult.failure(ErrorCode.TOOL_EXECUTION_FAILED.getCode()), "error");
    } finally {
      semaphore.release();
    }
  }

  private ToolResult finish(ToolInput input, long started, ToolResult result, String status) {
    long duration = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    audit.record(
        new ToolAuditRecord(
            input.traceId(),
            input.toolName(),
            status,
            duration,
            input.arguments().keySet().toString(),
            result.errorCode()));
    return result;
  }

  @Override
  public void close() {
    executor.shutdownNow();
  }
}
