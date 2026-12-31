package io.strata.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class WorkflowSchemaContractTest {

  private final ObjectMapper mapper = new ObjectMapper();

  @Test
  void schemaAcceptsAValidConditionalWorkflowForAc31() throws Exception {
    var schema = loadSchema();
    var definition = mapper.readTree(validDefinition());

    assertThat(schema.validate(definition)).isEmpty();
  }

  @Test
  void schemaRejectsMissingStartNodesAndInvalidNodeTypesForAc31() throws Exception {
    var schema = loadSchema();
    var missingStart = (ObjectNode) mapper.readTree(validDefinition());
    missingStart.remove("start_node");
    var invalidType = (ObjectNode) mapper.readTree(validDefinition());
    ((ObjectNode) invalidType.withArray("nodes").get(0)).put("type", "shell");

    assertThat(schema.validate(missingStart)).isNotEmpty();
    assertThat(schema.validate(invalidType)).isNotEmpty();
  }

  @Test
  void schemaAcceptsNullConditionAsDefaultTransitionForAc31() throws Exception {
    var schema = loadSchema();
    var definition = mapper.readTree(validDefinition());
    ((ObjectNode) definition.withArray("edges").get(0)).putNull("condition");

    assertThat(schema.validate(definition)).isEmpty();
  }

  @Test
  void schemaRejectsBlankNameAndDescriptionForAc31() throws Exception {
    var schema = loadSchema();
    var blankName = (ObjectNode) mapper.readTree(validDefinition());
    blankName.put("name", "   ");
    var blankDescription = (ObjectNode) mapper.readTree(validDefinition());
    ((ObjectNode) blankDescription.withArray("nodes").get(1)).put("description", "   ");

    assertThat(schema.validate(blankName)).isNotEmpty();
    assertThat(schema.validate(blankDescription)).isNotEmpty();
  }

  @Test
  void schemaRejectsInvalidNodeIdentifiersForAc31() throws Exception {
    var schema = loadSchema();
    for (String invalidId : List.of("draft.v1", "1draft", "a".repeat(129))) {
      var definition = (ObjectNode) mapper.readTree(validDefinition());
      ((ObjectNode) definition.withArray("nodes").get(0)).put("id", invalidId);

      assertThat(schema.validate(definition)).as("node id %s", invalidId).isNotEmpty();
    }
  }

  @Test
  void schemaRejectsInvalidIdentifiersInEveryReferenceFieldForAc31() throws Exception {
    var schema = loadSchema();
    for (String invalidId : List.of("draft.v1", "1draft", "a".repeat(129))) {
      var invalidStart = (ObjectNode) mapper.readTree(validDefinition());
      invalidStart.put("start_node", invalidId);
      assertThat(schema.validate(invalidStart)).as("start_node %s", invalidId).isNotEmpty();

      var invalidRollback = (ObjectNode) mapper.readTree(validDefinition());
      ((ObjectNode) invalidRollback.withArray("nodes").get(0)).put("rollback_target", invalidId);
      assertThat(schema.validate(invalidRollback)).as("rollback_target %s", invalidId).isNotEmpty();

      var invalidFrom = (ObjectNode) mapper.readTree(validDefinition());
      ((ObjectNode) invalidFrom.withArray("edges").get(0)).put("from", invalidId);
      assertThat(schema.validate(invalidFrom)).as("edge from %s", invalidId).isNotEmpty();

      var invalidTo = (ObjectNode) mapper.readTree(validDefinition());
      ((ObjectNode) invalidTo.withArray("edges").get(0)).put("to", invalidId);
      assertThat(schema.validate(invalidTo)).as("edge to %s", invalidId).isNotEmpty();
    }
  }

  @Test
  void schemaRejectsConditionPathsWhoseNodeSegmentExceedsTheLimitForAc31() throws Exception {
    var schema = loadSchema();
    var definition = (ObjectNode) mapper.readTree(validDefinition());
    var condition =
        (ObjectNode) ((ObjectNode) definition.withArray("edges").get(0)).get("condition");
    condition.put("path", "$." + "a".repeat(129) + ".value");

    assertThat(schema.validate(definition)).isNotEmpty();
  }

  @Test
  void schemaRejectsLineTerminatorSuffixedIdentifiersForAc31() throws Exception {
    var schema = loadSchema();
    for (String invalidId : List.of("draft\n", "a".repeat(128) + "\n")) {
      var invalidNode = (ObjectNode) mapper.readTree(validDefinition());
      ((ObjectNode) invalidNode.withArray("nodes").get(0)).put("id", invalidId);
      assertThat(schema.validate(invalidNode)).as("node id %s", invalidId).isNotEmpty();

      var invalidStart = (ObjectNode) mapper.readTree(validDefinition());
      invalidStart.put("start_node", invalidId);
      assertThat(schema.validate(invalidStart)).as("start_node %s", invalidId).isNotEmpty();
    }

    var invalidCondition = (ObjectNode) mapper.readTree(validDefinition());
    var condition =
        (ObjectNode) ((ObjectNode) invalidCondition.withArray("edges").get(0)).get("condition");
    condition.put("path", "$.draft\n");
    assertThat(schema.validate(invalidCondition)).isNotEmpty();
  }

  @Test
  void schemaAcceptsNodeIdentifiersAtThe128CharacterBoundaryForAc31() throws Exception {
    var schema = loadSchema();
    var maxLengthId = "a".repeat(128);
    var definition = (ObjectNode) mapper.readTree(validDefinition());
    definition.put("start_node", maxLengthId);
    var node = (ObjectNode) definition.withArray("nodes").get(0);
    node.put("id", maxLengthId);
    node.put("rollback_target", maxLengthId);
    var edge = (ObjectNode) definition.withArray("edges").get(0);
    edge.put("from", maxLengthId);
    edge.put("to", maxLengthId);
    ((ObjectNode) edge.get("condition")).put("path", "$." + maxLengthId + ".value");

    assertThat(schema.validate(definition)).isEmpty();
  }

  private com.networknt.schema.JsonSchema loadSchema() throws Exception {
    var schemaNode =
        mapper.readTree(Files.readString(Path.of("../../contracts/workflow-schema.json")));
    return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(schemaNode);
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
}
