package io.strata.example.singleagent;

import io.strata.agent.loop.AgentResult;
import io.strata.agent.loop.AgentTask;
import io.strata.agent.loop.ConversationContext;
import io.strata.agent.loop.TaskLoop;
import io.strata.agent.tool.ToolResult;
import io.strata.framework.model.ChatRequest;
import io.strata.framework.model.ChatResponse;
import io.strata.framework.model.ModelProvider;
import io.strata.tool.ControlledToolExecutor;
import io.strata.tool.StructuredToolAudit;
import io.strata.tool.ToolDefinition;
import io.strata.tool.ToolRegistry;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;

/**
 * Demonstrates a bounded single-agent task loop.
 *
 * @author Caspian
 */
public final class SingleAgentLoopExample {

  private final IntSupplier toolCall;

  /** Creates the example with a no-op call counter. */
  public SingleAgentLoopExample() {
    this(() -> 1);
  }

  /**
   * Creates the example with a call counter.
   *
   * @param toolCall tool invocation counter
   */
  public SingleAgentLoopExample(IntSupplier toolCall) {
    this.toolCall = toolCall;
  }

  /**
   * Runs the task loop.
   *
   * @param maxSteps maximum iterations
   * @return task result
   */
  public AgentResult run(int maxSteps) {
    var registry = new ToolRegistry();
    registry.register(
        new ToolDefinition(
            "lookup",
            "Look up a synthetic answer",
            Map.of("type", "object"),
            Set.of("read"),
            Duration.ofSeconds(1),
            1024,
            1),
        input -> {
          toolCall.getAsInt();
          return ToolResult.success("lookup-result");
        });
    var executor = new ControlledToolExecutor(registry, new StructuredToolAudit(), 1);
    try {
      var loop =
          new TaskLoop(
              new ScriptedModel(),
              executor,
              new ConversationContext(20, 4000),
              "Complete the task with the available tool.");
      return loop.run(
          new AgentTask("inspect strata", "stub", maxSteps, 1000, 1.0, 0.000001, Set.of("read")));
    } finally {
      executor.close();
    }
  }

  /**
   * Runs the example.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    var result = new SingleAgentLoopExample().run(4);
    System.out.println("status=" + result.status() + " steps=" + result.steps());
    System.out.println(
        "termination=" + result.terminationReason() + " traceId=" + result.traceId());
    System.out.println("output=" + result.output());
  }

  private static final class ScriptedModel implements ModelProvider {

    private int calls;

    @Override
    public ChatResponse chat(ChatRequest request) {
      calls++;
      var content = calls == 1 ? "TOOL lookup {\"q\":\"strata\"}" : "Single agent complete";
      return new ChatResponse(content, request.model(), 3, 2, "scripted");
    }
  }
}
