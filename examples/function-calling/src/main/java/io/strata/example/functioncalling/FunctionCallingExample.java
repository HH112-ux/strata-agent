package io.strata.example.functioncalling;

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
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.function.IntSupplier;

/**
 * Demonstrates a model-driven function call through the controlled tool runtime.
 *
 * @author Caspian
 */
public final class FunctionCallingExample {

  private final IntSupplier toolCall;

  /** Creates the example with a no-op call counter. */
  public FunctionCallingExample() {
    this(() -> 1);
  }

  /**
   * Creates the example with a call counter.
   *
   * @param toolCall tool invocation counter
   */
  public FunctionCallingExample(IntSupplier toolCall) {
    this.toolCall = toolCall;
  }

  /**
   * Runs the function calling loop.
   *
   * @return task result
   */
  public AgentResult run() {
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
              new ScriptedModel("TOOL lookup {\"q\":\"strata\"}", "Function calling complete"),
              executor,
              new ConversationContext(20, 4000),
              "Use the lookup tool when needed.");
      return loop.run(new AgentTask("find strata", "stub", 4, 1000, 1.0, 0.000001, Set.of("read")));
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
    var result = new FunctionCallingExample().run();
    System.out.println("status=" + result.status() + " traceId=" + result.traceId());
    System.out.println("output=" + result.output());
  }

  private static final class ScriptedModel implements ModelProvider {

    private final Queue<String> responses = new ArrayDeque<>();

    private ScriptedModel(String... responses) {
      this.responses.addAll(List.of(responses));
    }

    @Override
    public ChatResponse chat(ChatRequest request) {
      return new ChatResponse(responses.remove(), request.model(), 3, 2, "scripted");
    }
  }
}
