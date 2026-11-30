package io.strata.agent.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.strata.agent.loop.ConversationContext;
import io.strata.agent.loop.TaskLoop;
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
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class TaskClosedLoopIntegrationTest {

  private final ObjectMapper objectMapper = new ObjectMapper();
  private final RecordingToolExecutor tools = new RecordingToolExecutor();
  private final MockMvc mvc =
      MockMvcBuilders.standaloneSetup(
              new TaskApiController(
                  new TaskLoop(
                      new ScriptedModel("TOOL lookup {\"q\":\"strata\"}", "Closed-loop answer"),
                      tools,
                      new ConversationContext(20, 4000),
                      "system")))
          .build();

  @Test
  void runsModelToolApiAndTraceEndToEnd() throws Exception {
    var response =
        mvc.perform(
                post("/api/v1/tasks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"input\":\"find strata\"}"))
            .andExpect(status().isAccepted())
            .andReturn()
            .getResponse()
            .getContentAsString();
    var submitted = objectMapper.readTree(response);
    String taskId = submitted.get("taskId").asText();
    String traceId = submitted.get("traceId").asText();

    String taskJson = null;
    for (int i = 0; i < 50; i++) {
      taskJson =
          mvc.perform(get("/api/v1/tasks/{taskId}", taskId))
              .andReturn()
              .getResponse()
              .getContentAsString();
      if (objectMapper.readTree(taskJson).get("status").asText().equals("completed")) {
        break;
      }
      Thread.sleep(10);
    }

    assertThat(objectMapper.readTree(taskJson).get("output").asText())
        .isEqualTo("Closed-loop answer");
    assertThat(tools.inputs).hasSize(1);
    assertThat(tools.inputs.getFirst().traceId()).isEqualTo(traceId);
    mvc.perform(get("/api/v1/tasks/{taskId}/trace", taskId))
        .andExpect(status().isOk())
        .andExpect(
            result -> assertThat(result.getResponse().getContentAsString()).contains(traceId));
  }

  private static final class ScriptedModel implements ModelProvider {

    private final Queue<String> responses = new ArrayDeque<>();

    private ScriptedModel(String... responses) {
      this.responses.addAll(List.of(responses));
    }

    @Override
    public ChatResponse chat(ChatRequest request) {
      return new ChatResponse(responses.remove(), request.model(), 3, 2, "test");
    }
  }

  private static final class RecordingToolExecutor implements ToolExecutor {

    private final List<ToolInput> inputs = new ArrayList<>();

    @Override
    public ToolResult execute(ToolInput input) {
      inputs.add(input);
      return ToolResult.success("tool-ok");
    }

    @Override
    public void close() {}
  }
}
