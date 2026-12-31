package io.strata.tool;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.agent.tool.ToolInput;
import io.strata.agent.tool.ToolResult;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ToolExecutorTest {

  private final RecordingAudit audit = new RecordingAudit();

  @Test
  void rejectsUnregisteredTool() {
    var executor = new ControlledToolExecutor(new ToolRegistry(), audit, 1);

    var result = executor.execute(new ToolInput("missing", Map.of(), Set.of(), "trace-1"));

    assertThat(result.success()).isFalse();
    assertThat(result.errorCode()).isEqualTo("E-TOOL-PERMISSION_DENIED");
    assertThat(audit.records).hasSize(1);
    assertThat(audit.records.getFirst().traceId()).isEqualTo("trace-1");
  }

  @Test
  void rejectsToolOutsideCallerScopes() {
    var registry =
        registry(
            "lookup",
            Set.of("read"),
            Duration.ofSeconds(1),
            1024,
            1,
            input -> ToolResult.success("ok"));
    var executor = new ControlledToolExecutor(registry, audit, 1);

    var result = executor.execute(new ToolInput("lookup", Map.of(), Set.of(), "trace-2"));

    assertThat(result.success()).isFalse();
    assertThat(result.errorCode()).isEqualTo("E-TOOL-PERMISSION_DENIED");
  }

  @Test
  void timesOutSlowToolWithinTolerance() {
    var registry =
        registry(
            "slow",
            Set.of("read"),
            Duration.ofMillis(100),
            1024,
            1,
            input -> {
              sleep(500);
              return ToolResult.success("late");
            });
    var executor = new ControlledToolExecutor(registry, audit, 1);

    long start = System.nanoTime();
    var result = executor.execute(new ToolInput("slow", Map.of(), Set.of("read"), "trace-3"));
    long elapsedMs = Duration.ofNanos(System.nanoTime() - start).toMillis();

    assertThat(result.success()).isFalse();
    assertThat(result.errorCode()).isEqualTo("E-TOOL-TIMEOUT");
    assertThat(elapsedMs).isLessThan(1000);
    assertThat(audit.records.getFirst().status()).isEqualTo("timeout");
  }

  @Test
  void rejectsOutputAboveLimit() {
    var registry =
        registry(
            "large",
            Set.of("read"),
            Duration.ofSeconds(1),
            4,
            1,
            input -> ToolResult.success("12345"));
    var executor = new ControlledToolExecutor(registry, audit, 1);

    var result = executor.execute(new ToolInput("large", Map.of(), Set.of("read"), "trace-4"));

    assertThat(result.success()).isFalse();
    assertThat(result.errorCode()).isEqualTo("E-TOOL-OUTPUT_LIMIT");
  }

  @Test
  void limitsConcurrentExecutions() throws Exception {
    var started = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var registry =
        registry(
            "blocking",
            Set.of("read"),
            Duration.ofSeconds(2),
            1024,
            1,
            input -> {
              started.countDown();
              try {
                release.await(1, TimeUnit.SECONDS);
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
              }
              return ToolResult.success("done");
            });
    var executor = new ControlledToolExecutor(registry, audit, 1);
    var first =
        Thread.ofPlatform()
            .start(
                () ->
                    executor.execute(
                        new ToolInput("blocking", Map.of(), Set.of("read"), "trace-5a")));

    assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
    var second = executor.execute(new ToolInput("blocking", Map.of(), Set.of("read"), "trace-5b"));
    release.countDown();
    first.join();

    assertThat(second.success()).isFalse();
    assertThat(second.errorCode()).isEqualTo("E-TOOL-CONCURRENCY_LIMIT");
  }

  @Test
  void recordsSuccessfulAuditWithTraceId() {
    var registry =
        registry(
            "lookup",
            Set.of("read"),
            Duration.ofSeconds(1),
            1024,
            1,
            input -> ToolResult.success("ok"));
    var executor = new ControlledToolExecutor(registry, audit, 1);

    var result =
        executor.execute(new ToolInput("lookup", Map.of("q", "strata"), Set.of("read"), "trace-6"));

    assertThat(result.success()).isTrue();
    assertThat(audit.records).hasSize(1);
    var record = audit.records.getFirst();
    assertThat(record.traceId()).isEqualTo("trace-6");
    assertThat(record.tool()).isEqualTo("lookup");
    assertThat(record.status()).isEqualTo("ok");
    assertThat(record.argumentSummary()).contains("q");
  }

  private static ToolRegistry registry(
      String name,
      Set<String> scopes,
      Duration timeout,
      long maxOutputBytes,
      int maxConcurrency,
      ToolHandler handler) {
    var registry = new ToolRegistry();
    registry.register(
        new ToolDefinition(
            name,
            "test tool",
            Map.of("type", "object"),
            scopes,
            timeout,
            maxOutputBytes,
            maxConcurrency),
        handler);
    return registry;
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static final class RecordingAudit implements ToolAudit {

    private final List<ToolAuditRecord> records = new java.util.concurrent.CopyOnWriteArrayList<>();

    @Override
    public void record(ToolAuditRecord record) {
      records.add(record);
    }
  }
}
