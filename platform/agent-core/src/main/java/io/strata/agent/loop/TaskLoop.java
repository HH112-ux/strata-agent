package io.strata.agent.loop;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.strata.agent.tool.ToolExecutor;
import io.strata.agent.tool.ToolInput;
import io.strata.agent.tool.ToolResult;
import io.strata.framework.model.ChatRequest;
import io.strata.framework.model.ChatResponse;
import io.strata.framework.model.ModelProvider;
import io.strata.observability.StructuredLogger;
import io.strata.observability.TraceContext;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Executes a bounded model/tool task loop.
 *
 * @author Caspian
 */
public final class TaskLoop {

  private static final Pattern TOOL_CALL =
      Pattern.compile("^TOOL\\s+([A-Za-z0-9_.-]+)\\s+(\\{.*\\})$", Pattern.DOTALL);
  private final ModelProvider model;
  private final ToolExecutor tools;
  private final ConversationContext context;
  private final String systemPrompt;
  private final StructuredLogger logger = new StructuredLogger(TaskLoop.class);
  private final ObjectMapper objectMapper = new ObjectMapper();

  /**
   * Creates a task loop.
   *
   * @param model model provider
   * @param tools controlled tool executor
   * @param context conversation context
   * @param systemPrompt system policy
   */
  public TaskLoop(
      ModelProvider model, ToolExecutor tools, ConversationContext context, String systemPrompt) {
    if (model == null || tools == null || context == null) {
      throw new IllegalArgumentException("model, tools, and context must not be null");
    }
    this.model = model;
    this.tools = tools;
    this.context = context.fresh();
    this.systemPrompt = systemPrompt;
  }

  /**
   * Runs one task to a terminal state.
   *
   * @param task task policy
   * @return task outcome
   */
  public AgentResult run(AgentTask task) {
    return run(task, UUID.randomUUID().toString());
  }

  /**
   * Runs one task with a caller-provided trace identifier.
   *
   * @param task task policy
   * @param traceId trace identifier
   * @return task outcome
   */
  public AgentResult run(AgentTask task, String traceId) {
    if (traceId == null || traceId.isBlank()) {
      throw new IllegalArgumentException("traceId must not be blank");
    }
    var budget = new BudgetGuard(task.maxTokens(), task.maxCostUsd(), task.costPerTokenUsd());
    context.clear();
    context.add("user", task.input());
    try (var ignored = TraceContext.create(traceId).activate()) {
      logger.info(
          "task.start",
          Map.of("input_length", task.input().length(), "max_steps", task.maxSteps()));
      for (int step = 1; step <= task.maxSteps(); step++) {
        if (budget.isExceeded()) {
          return result(
              AgentStatus.FAILED,
              traceId,
              step - 1,
              budget.isExceeded() && budget.usedTokens() > task.maxTokens()
                  ? "token_budget"
                  : "cost_budget",
              null,
              budget);
        }
        ChatResponse response;
        try {
          response =
              model.chat(new ChatRequest(task.model(), systemPrompt, context.render(), null, null));
        } catch (Exception e) {
          logger.error("task.model_error", Map.of("error_type", e.getClass().getSimpleName()));
          return result(AgentStatus.FAILED, traceId, step - 1, "model_error", null, budget);
        }
        budget.account(response.inputTokens(), response.outputTokens());
        context.add("assistant", response.content());
        if (budget.isExceeded()) {
          return result(
              AgentStatus.FAILED,
              traceId,
              step,
              budget.usedTokens() > task.maxTokens() ? "token_budget" : "cost_budget",
              null,
              budget);
        }

        ToolCall call;
        try {
          call = parseToolCall(response.content());
        } catch (Exception e) {
          return result(AgentStatus.FAILED, traceId, step, "invalid_tool_call", null, budget);
        }
        if (call == null) {
          logger.info("task.complete", Map.of("steps", step, "status", "completed"));
          return result(
              AgentStatus.COMPLETED, traceId, step, "final_answer", response.content(), budget);
        }

        ToolResult toolResult;
        try {
          toolResult =
              tools.execute(
                  new ToolInput(call.name(), call.arguments(), task.callerScopes(), traceId));
        } catch (Exception e) {
          toolResult = ToolResult.failure("E-TOOL-EXECUTION_FAILED");
        }
        context.add(
            "tool",
            "tool_result name=%s success=%s error=%s output=%s"
                .formatted(
                    call.name(),
                    toolResult.success(),
                    toolResult.errorCode() == null ? "none" : toolResult.errorCode(),
                    toolResult.output() == null ? "none" : toolResult.output()));
      }
      logger.info("task.pending_human", Map.of("reason", "step_limit"));
      return result(
          AgentStatus.PENDING_HUMAN, traceId, task.maxSteps(), "step_limit", null, budget);
    }
  }

  private ToolCall parseToolCall(String content) throws Exception {
    if (content == null || !content.stripLeading().startsWith("TOOL")) {
      return null;
    }
    var matcher = TOOL_CALL.matcher(content.strip());
    if (!matcher.matches()) {
      throw new IllegalArgumentException("Invalid tool call format");
    }
    var arguments =
        objectMapper.readValue(matcher.group(2), new TypeReference<Map<String, Object>>() {});
    return new ToolCall(matcher.group(1), arguments);
  }

  private AgentResult result(
      AgentStatus status,
      String traceId,
      int steps,
      String reason,
      String output,
      BudgetGuard budget) {
    return new AgentResult(
        status, output, traceId, steps, reason, budget.usedTokens(), budget.usedCostUsd());
  }

  private record ToolCall(String name, Map<String, Object> arguments) {}
}
