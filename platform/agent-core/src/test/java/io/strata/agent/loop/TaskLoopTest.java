package io.strata.agent.loop;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.agent.tool.ToolExecutor;
import io.strata.agent.tool.ToolInput;
import io.strata.agent.tool.ToolResult;
import io.strata.framework.model.ChatRequest;
import io.strata.framework.model.ChatResponse;
import io.strata.framework.model.ModelProvider;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TaskLoopTest {

  @Test
  void completesModelToolFeedbackAndFinalAnswerLoop() {
    var model = new ScriptedModel("TOOL lookup {\"q\":\"strata\"}", "Final answer");
    var tools = new RecordingToolExecutor();
    var loop = new TaskLoop(model, tools, new ConversationContext(20, 4000), "system");

    var result =
        loop.run(
            new AgentTask("find strata", "test-model", 4, 1000, 1.0, 0.000001, Set.of("read")));

    assertThat(result.status()).isEqualTo(AgentStatus.COMPLETED);
    assertThat(result.output()).isEqualTo("Final answer");
    assertThat(result.steps()).isEqualTo(2);
    assertThat(result.traceId()).isNotBlank();
    assertThat(result.terminationReason()).isEqualTo("final_answer");
    assertThat(tools.inputs).hasSize(1);
    assertThat(tools.inputs.getFirst().toolName()).isEqualTo("lookup");
    assertThat(tools.inputs.getFirst().arguments()).containsEntry("q", "strata");
    assertThat(model.requests.getLast().userMessage()).contains("tool_result").contains("ok");
  }

  @Test
  void stopsAtStepLimitWithPendingHumanStatus() {
    var model = new ScriptedModel("TOOL lookup {}", "TOOL lookup {}", "TOOL lookup {}");
    var loop =
        new TaskLoop(
            model, new RecordingToolExecutor(), new ConversationContext(20, 4000), "system");

    var result =
        loop.run(new AgentTask("loop", "test-model", 2, 1000, 1.0, 0.000001, Set.of("read")));

    assertThat(result.status()).isEqualTo(AgentStatus.PENDING_HUMAN);
    assertThat(result.steps()).isEqualTo(2);
    assertThat(result.terminationReason()).isEqualTo("step_limit");
  }

  @Test
  void stopsWhenTokenBudgetIsExceeded() {
    var model = new ScriptedModel("answer");
    var loop =
        new TaskLoop(
            model, new RecordingToolExecutor(), new ConversationContext(20, 4000), "system");

    var result =
        loop.run(new AgentTask("budget", "test-model", 4, 4, 1.0, 0.000001, Set.of("read")));

    assertThat(result.status()).isEqualTo(AgentStatus.FAILED);
    assertThat(result.terminationReason()).isEqualTo("token_budget");
    assertThat(result.usedTokens()).isGreaterThan(4);
  }

  @Test
  void feedsToolFailureBackWithoutThrowing() {
    var model = new ScriptedModel("TOOL lookup {}", "Recovered answer");
    var tools = new RecordingToolExecutor(ToolResult.failure("E-TOOL-PERMISSION_DENIED"));
    var loop = new TaskLoop(model, tools, new ConversationContext(20, 4000), "system");

    var result =
        loop.run(new AgentTask("failure", "test-model", 3, 1000, 1.0, 0.000001, Set.of("read")));

    assertThat(result.status()).isEqualTo(AgentStatus.COMPLETED);
    assertThat(model.requests.getLast().userMessage())
        .contains("tool_result")
        .contains("E-TOOL-PERMISSION_DENIED");
  }

  private static final class ScriptedModel implements ModelProvider {

    private final Queue<String> responses = new ArrayDeque<>();
    private final List<ChatRequest> requests = new ArrayList<>();

    private ScriptedModel(String... responses) {
      this.responses.addAll(List.of(responses));
    }

    @Override
    public ChatResponse chat(ChatRequest request) {
      requests.add(request);
      return new ChatResponse(responses.remove(), request.model(), 3, 2, "test");
    }
  }

  private static final class RecordingToolExecutor implements ToolExecutor {

    private final List<ToolInput> inputs = new ArrayList<>();
    private final ToolResult result;

    private RecordingToolExecutor() {
      this(ToolResult.success("ok"));
    }

    private RecordingToolExecutor(ToolResult result) {
      this.result = result;
    }

    @Override
    public ToolResult execute(ToolInput input) {
      inputs.add(input);
      return result;
    }

    @Override
    public void close() {}
  }
}
