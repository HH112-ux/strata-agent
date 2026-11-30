package io.strata.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WorkflowDefinitionParserTest {

  @Test
  void validatesGraphStructureAndConditionsForAc31() {
    var condition = new WorkflowDefinition.Condition("$.draft.score", 1);
    var definition =
        new WorkflowDefinition(
            "review",
            "draft",
            List.of(
                new WorkflowDefinition.Node(
                    "draft", WorkflowDefinition.NodeType.TASK, null, "draft"),
                new WorkflowDefinition.Node(
                    "review", WorkflowDefinition.NodeType.HUMAN, null, null)),
            List.of(
                new WorkflowDefinition.Edge("draft", "review", condition),
                new WorkflowDefinition.Edge("draft", "draft", null)));

    assertThat(definition.node("review").type()).isEqualTo(WorkflowDefinition.NodeType.HUMAN);
    assertThat(definition.outgoingEdges("draft")).hasSize(2);
    assertThat(condition.matches(Map.of("draft", Map.of("score", 1)))).isTrue();
    assertThat(condition.matches(Map.of("draft", Map.of("score", 2)))).isFalse();
    assertThat(WorkflowDefinition.NodeType.from("task"))
        .isEqualTo(WorkflowDefinition.NodeType.TASK);
    assertThat(WorkflowDefinition.NodeType.TASK.value()).isEqualTo("task");
  }

  @Test
  void rejectsInvalidGraphDefinitionsForAc31() {
    var node = new WorkflowDefinition.Node("draft", WorkflowDefinition.NodeType.TASK, null, null);
    assertThatThrownBy(() -> new WorkflowDefinition(" ", "draft", List.of(node), List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new WorkflowDefinition("review", "missing", List.of(node), List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                new WorkflowDefinition(
                    "review",
                    "draft",
                    List.of(node, node),
                    List.of(new WorkflowDefinition.Edge("draft", "draft", null))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                new WorkflowDefinition(
                    "review",
                    "draft",
                    List.of(node),
                    List.of(
                        new WorkflowDefinition.Edge("draft", "draft", null),
                        new WorkflowDefinition.Edge("draft", "draft", null))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> WorkflowDefinition.NodeType.from("shell"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new WorkflowDefinition.Condition("draft.score", 1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void copiesJsonValuesAndResolvesPathsForAc31() {
    var source = new java.util.HashMap<String, Object>();
    source.put("nested", Map.of("value", 1));
    source.put("items", List.of(Map.of("value", 2)));
    var copy = WorkflowJson.copyMap(source);
    var immutable = WorkflowJson.immutableMap(copy);

    assertThat(immutable).containsEntry("nested", Map.of("value", 1));
    assertThatThrownBy(() -> immutable.put("other", true))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThat(WorkflowJson.resolve("$", immutable).found()).isTrue();
    assertThat(WorkflowJson.resolve("$.items.0.value", immutable).value()).isEqualTo(2);
    assertThat(WorkflowJson.resolve("$.missing", immutable).found()).isFalse();
    assertThat(WorkflowJson.resolve("$.items.bad", immutable).found()).isFalse();
    assertThat(WorkflowJson.resolve("$.nested.value", immutable).value()).isEqualTo(1);
  }

  private String identifierDefinition(String startNodeId, String nodeId, String rollbackTarget) {
    return """
        {
          "name": "identifier-flow",
          "start_node": "%s",
          "nodes": [
            {"id": "%s", "type": "task", "rollback_target": "%s"}
          ],
          "edges": []
        }
        """
        .formatted(startNodeId, nodeId, rollbackTarget);
  }
}
