package io.strata.example.functioncalling;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.agent.loop.AgentResult;
import io.strata.agent.loop.AgentStatus;
import io.strata.agent.tool.ToolInput;
import io.strata.agent.tool.ToolResult;
import io.strata.tool.ControlledToolExecutor;
import io.strata.tool.StructuredToolAudit;
import io.strata.tool.ToolDefinition;
import io.strata.tool.ToolRegistry;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class FunctionCallingExampleTest {

  @Test
  void completesModelToolLoopForAc11() {
    var calls = new AtomicInteger();
    var example = new FunctionCallingExample(() -> calls.incrementAndGet());

    AgentResult result = example.run();

    assertThat(result.status()).isEqualTo(AgentStatus.COMPLETED);
    assertThat(result.output()).isEqualTo("Function calling complete");
    assertThat(result.traceId()).isNotBlank();
    assertThat(calls.get()).isEqualTo(1);
  }

  @Test
  void deniesUnregisteredToolForAc12() {
    var registry = new ToolRegistry();
    var executor = new ControlledToolExecutor(registry, new StructuredToolAudit(), 1);

    try {
      ToolResult result =
          executor.execute(new ToolInput("shell", Map.of(), Set.of("read"), "trace-deny"));
      assertThat(result.success()).isFalse();
      assertThat(result.errorCode()).isEqualTo("E-TOOL-PERMISSION_DENIED");
    } finally {
      executor.close();
    }
  }

  @Test
  void timesOutSlowToolForAc13() {
    var registry = new ToolRegistry();
    registry.register(
        new ToolDefinition(
            "slow", "slow tool", Map.of(), Set.of("read"), Duration.ofMillis(50), 1024, 1),
        input -> {
          try {
            Thread.sleep(200);
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
          return ToolResult.success("late");
        });
    var executor = new ControlledToolExecutor(registry, new StructuredToolAudit(), 1);

    try {
      ToolResult result =
          executor.execute(new ToolInput("slow", Map.of(), Set.of("read"), "trace-timeout"));
      assertThat(result.success()).isFalse();
      assertThat(result.errorCode()).isEqualTo("E-TOOL-TIMEOUT");
    } finally {
      executor.close();
    }
  }
}
