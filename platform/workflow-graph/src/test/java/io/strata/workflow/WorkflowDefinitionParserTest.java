package io.strata.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.strata.agent.error.StrataException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WorkflowDefinitionParserTest {

  private final WorkflowDefinitionParser parser = new WorkflowDefinitionParser();

  @Test
  void parsesNodesConditionsAndRollbackTargetsForAc31() {
    var definition = parser.parse(validDefinition());

    assertThat(definition.name()).isEqualTo("review-flow");
    assertThat(definition.startNodeId()).isEqualTo("draft");
    assertThat(definition.nodes())
        .extracting(WorkflowDefinition.Node::id)
        .containsExactly("draft", "review", "publish");
    assertThat(definition.node("review").type()).isEqualTo(WorkflowDefinition.NodeType.HUMAN);
    assertThat(definition.node("draft").rollbackTarget()).isEqualTo("draft");
    assertThat(definition.outgoingEdges("draft")).hasSize(2);
    assertThat(
            definition
                .outgoingEdges("draft")
                .get(0)
                .condition()
                .matches(Map.of("draft", Map.of("needs_review", true))))
        .isTrue();
    assertThat(
            definition
                .outgoingEdges("draft")
                .get(0)
                .condition()
                .matches(Map.of("draft", Map.of("needs_review", false))))
        .isFalse();
  }

  @Test
  void rejectsUnknownBranchTargetsForAc31() {
    var json = validDefinition().replace("\"to\": \"publish\"", "\"to\": \"missing\"");

    assertThatThrownBy(() -> parser.parse(json))
        .isInstanceOf(StrataException.class)
        .hasMessageContaining("E-WORKFLOW-REJECTED")
        .hasMessageContaining("missing");
  }

  @Test
  void rejectsDuplicateNodeIdentifiersForAc31() {
    var json =
        validDefinition()
            .replace(
                "\"id\": \"review\", \"type\": \"human\"",
                "\"id\": \"draft\", \"type\": \"human\"");

    assertThatThrownBy(() -> parser.parse(json))
        .isInstanceOf(StrataException.class)
        .hasMessageContaining("Duplicate node id");
  }

  @Test
  void parsesNullConditionAsDefaultTransitionForAc31() {
    var json =
        validDefinition()
            .replace(
                "{\"from\": \"draft\", \"to\": \"publish\"}",
                "{\"from\": \"draft\", \"to\": \"publish\", \"condition\": null}");

    var definition = parser.parse(json);

    assertThat(definition.outgoingEdges("draft").get(1).condition()).isNull();
  }

  @Test
  void rejectsBlankWorkflowNameForAc31() {
    var json = validDefinition().replace("\"name\": \"review-flow\"", "\"name\": \"   \"");

    assertThatThrownBy(() -> parser.parse(json))
        .isInstanceOf(StrataException.class)
        .hasMessageContaining("name");
  }

  @Test
  void rejectsBlankNodeDescriptionForAc31() {
    var json =
        validDefinition()
            .replace(
                "\"id\": \"review\", \"type\": \"human\"",
                "\"id\": \"review\", \"type\": \"human\", \"description\": \"   \"");

    assertThatThrownBy(() -> parser.parse(json))
        .isInstanceOf(StrataException.class)
        .hasMessageContaining("description");
  }

  @Test
  void rejectsConditionsWithoutAnEqualityValueForAc31() {
    var json = validDefinition().replace(", \"equals\": true", "");

    assertThatThrownBy(() -> parser.parse(json))
        .isInstanceOf(StrataException.class)
        .hasMessageContaining("equals");
  }

  @Test
  void rejectsInvalidNodeIdentifiersForAc31() {
    for (String invalidId : List.of("draft.v1", "1draft", "a".repeat(129))) {
      assertThatThrownBy(() -> parser.parse(identifierDefinition(invalidId, invalidId, invalidId)))
          .isInstanceOf(StrataException.class)
          .hasMessageContaining("Invalid node id");
    }
  }

  @Test
  void rejectsInvalidStartNodeIdentifiersForAc31() {
    for (String invalidId : List.of("draft.v1", "1draft", "a".repeat(129))) {
      assertThatThrownBy(() -> parser.parse(identifierDefinition(invalidId, "draft", "draft")))
          .isInstanceOf(StrataException.class)
          .hasMessageContaining("Invalid start node");
    }
  }

  @Test
  void rejectsInvalidRollbackTargetIdentifiersForAc31() {
    for (String invalidId : List.of("draft.v1", "1draft", "a".repeat(129))) {
      assertThatThrownBy(() -> parser.parse(identifierDefinition("draft", "draft", invalidId)))
          .isInstanceOf(StrataException.class)
          .hasMessageContaining("Invalid rollback target");
    }
  }

  @Test
  void rejectsInvalidEdgeEndpointIdentifiersForAc31() {
    for (String invalidId : List.of("draft.v1", "1draft", "a".repeat(129))) {
      var invalidFrom =
          validDefinition().replace("\"from\": \"draft\"", "\"from\": \"" + invalidId + "\"");
      var invalidTo =
          validDefinition().replace("\"to\": \"review\"", "\"to\": \"" + invalidId + "\"");

      assertThatThrownBy(() -> parser.parse(invalidFrom))
          .isInstanceOf(StrataException.class)
          .hasMessageContaining("Invalid edge endpoint");
      assertThatThrownBy(() -> parser.parse(invalidTo))
          .isInstanceOf(StrataException.class)
          .hasMessageContaining("Invalid edge endpoint");
    }
  }

  @Test
  void rejectsConditionPathsWhoseNodeSegmentExceedsTheNodeIdLimitForAc31() {
    var json = validDefinition().replace("$.draft.needs_review", "$." + "a".repeat(129) + ".value");

    assertThatThrownBy(() -> parser.parse(json))
        .isInstanceOf(StrataException.class)
        .hasMessageContaining("Invalid condition path");
  }

  @Test
  void acceptsNodeIdentifiersAtThe128CharacterBoundaryForAc31() {
    var maxLengthId = "a".repeat(128);
    var maxLengthDefinition =
        parser.parse(identifierDefinition(maxLengthId, maxLengthId, maxLengthId));
    var symbolicDefinition = parser.parse(identifierDefinition("_draft-1", "_draft-1", "_draft-1"));

    assertThat(maxLengthDefinition.startNodeId()).isEqualTo(maxLengthId);
    assertThat(maxLengthDefinition.nodes().get(0).id()).isEqualTo(maxLengthId);
    assertThat(maxLengthDefinition.nodes().get(0).rollbackTarget()).isEqualTo(maxLengthId);
    assertThat(symbolicDefinition.startNodeId()).isEqualTo("_draft-1");
    assertThat(symbolicDefinition.nodes().get(0).id()).isEqualTo("_draft-1");
    assertThat(symbolicDefinition.nodes().get(0).rollbackTarget()).isEqualTo("_draft-1");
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

  private String validDefinition() {
    return """
        {
          "name": "review-flow",
          "start_node": "draft",
          "nodes": [
            {"id": "draft", "type": "task", "rollback_target": "draft"},
            {"id": "review", "type": "human"},
            {"id": "publish", "type": "task"}
          ],
          "edges": [
            {"from": "draft", "to": "review",
             "condition": {"path": "$.draft.needs_review", "equals": true}},
            {"from": "draft", "to": "publish"},
            {"from": "review", "to": "publish"}
          ]
        }
        """;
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
