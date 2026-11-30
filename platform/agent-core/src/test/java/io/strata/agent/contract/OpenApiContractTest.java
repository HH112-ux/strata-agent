package io.strata.agent.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

class OpenApiContractTest {

  @Test
  @SuppressWarnings("unchecked")
  void definesTaskSubmissionQueryAndTraceContracts() throws Exception {
    Map<String, Object> document;
    try (var reader = Files.newBufferedReader(Path.of("../../contracts/openapi.yaml"))) {
      document = new Yaml().load(reader);
    }

    assertThat(document.get("openapi")).asString().startsWith("3.1");
    var paths = (Map<String, Object>) document.get("paths");
    assertThat(paths)
        .containsKeys("/api/v1/tasks", "/api/v1/tasks/{taskId}", "/api/v1/tasks/{taskId}/trace");

    var submit =
        (Map<String, Object>) ((Map<String, Object>) paths.get("/api/v1/tasks")).get("post");
    assertThat(submit).containsKey("requestBody");
    assertThat(((Map<String, Object>) submit.get("responses")).keySet())
        .contains("202", "400", "403");

    var schemas =
        (Map<String, Object>) ((Map<String, Object>) document.get("components")).get("schemas");
    assertThat(schemas).containsKeys("TaskSubmission", "TaskView", "TraceView", "Error");
    assertThat(((Map<?, ?>) schemas.get("Error")).get("required"))
        .isEqualTo(java.util.List.of("code", "message", "traceId"));
  }
}
