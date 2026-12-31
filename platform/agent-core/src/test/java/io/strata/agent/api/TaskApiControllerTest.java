package io.strata.agent.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.strata.agent.loop.ConversationContext;
import io.strata.agent.loop.TaskLoop;
import io.strata.agent.tool.ToolExecutor;
import io.strata.agent.tool.ToolInput;
import io.strata.agent.tool.ToolResult;
import io.strata.framework.model.StubModelProvider;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class TaskApiControllerTest {

  private final ObjectMapper objectMapper = new ObjectMapper();
  private final TaskLoop taskLoop =
      new TaskLoop(
          new StubModelProvider(),
          new DenyToolExecutor(),
          new ConversationContext(20, 4000),
          "system");
  private final TaskApiController controller = new TaskApiController(taskLoop);
  private final MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();

  @Test
  void submitsQueriesAndReadsTrace() throws Exception {
    var response =
        mvc.perform(
                post("/api/v1/tasks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"input\":\"hello\"}"))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.status").value("queued"))
            .andExpect(jsonPath("$.traceId").isNotEmpty())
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
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString();
      if (objectMapper.readTree(taskJson).get("status").asText().equals("completed")) {
        break;
      }
      Thread.sleep(10);
    }
    assertThat(objectMapper.readTree(taskJson).get("status").asText()).isEqualTo("completed");
    assertThat(objectMapper.readTree(taskJson).get("output").asText()).contains("hello");

    mvc.perform(get("/api/v1/tasks/{taskId}/trace", taskId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.traceId").value(traceId))
        .andExpect(jsonPath("$.spans[0].name").value("run"));
  }

  private static final class DenyToolExecutor implements ToolExecutor {

    @Override
    public ToolResult execute(ToolInput input) {
      return ToolResult.failure("E-TOOL-PERMISSION_DENIED");
    }

    @Override
    public void close() {}
  }
}
