package io.strata.workflow;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import io.strata.agent.error.ErrorCode;
import io.strata.agent.error.StrataException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Parses and validates JSON workflow definitions.
 *
 * @author Caspian
 */
public final class WorkflowDefinitionParser {

  private static final Set<String> ROOT_FIELDS = Set.of("name", "start_node", "nodes", "edges");
  private static final Set<String> NODE_FIELDS =
      Set.of("id", "type", "description", "rollback_target");
  private static final Set<String> EDGE_FIELDS = Set.of("from", "to", "condition");
  private static final Set<String> CONDITION_FIELDS = Set.of("path", "equals");

  /** Creates a workflow definition parser. */
  public WorkflowDefinitionParser() {}

  /**
   * Parses a JSON workflow definition.
   *
   * @param json workflow definition JSON
   * @return validated immutable definition
   */
  public WorkflowDefinition parse(String json) {
    if (json == null || json.isBlank()) {
      throw rejected("Workflow definition must not be blank");
    }
    try {
      return parse(WorkflowJson.MAPPER.readTree(json));
    } catch (JsonProcessingException e) {
      throw rejected("Workflow definition is not valid JSON");
    }
  }

  private WorkflowDefinition parse(JsonNode root) {
    requireObject(root, "Workflow definition");
    rejectUnknown(root, ROOT_FIELDS, "Workflow definition");
    requireFields(root, ROOT_FIELDS, "Workflow definition");
    var name = requiredText(root, "name", "Workflow definition");
    var startNodeId = requiredText(root, "start_node", "Workflow definition");
    var nodes = parseNodes(root.get("nodes"));
    var edges = parseEdges(root.get("edges"));
    try {
      return new WorkflowDefinition(name, startNodeId, nodes, edges);
    } catch (IllegalArgumentException e) {
      throw rejected(e.getMessage());
    }
  }

  private List<WorkflowDefinition.Node> parseNodes(JsonNode array) {
    if (array == null || !array.isArray() || array.isEmpty()) {
      throw rejected("nodes must be a non-empty array");
    }
    var nodes = new ArrayList<WorkflowDefinition.Node>();
    for (JsonNode value : array) {
      requireObject(value, "Node");
      rejectUnknown(value, NODE_FIELDS, "Node");
      requireFields(value, Set.of("id", "type"), "Node");
      var id = requiredText(value, "id", "Node");
      var typeText = requiredText(value, "type", "Node");
      var description = optionalText(value, "description", "Node");
      var rollbackTarget = optionalText(value, "rollback_target", "Node");
      try {
        nodes.add(
            new WorkflowDefinition.Node(
                id, WorkflowDefinition.NodeType.from(typeText), description, rollbackTarget));
      } catch (IllegalArgumentException e) {
        throw rejected(e.getMessage());
      }
    }
    return nodes;
  }

  private List<WorkflowDefinition.Edge> parseEdges(JsonNode array) {
    if (array == null || !array.isArray()) {
      throw rejected("edges must be an array");
    }
    var edges = new ArrayList<WorkflowDefinition.Edge>();
    for (JsonNode value : array) {
      requireObject(value, "Edge");
      rejectUnknown(value, EDGE_FIELDS, "Edge");
      requireFields(value, Set.of("from", "to"), "Edge");
      var from = requiredText(value, "from", "Edge");
      var to = requiredText(value, "to", "Edge");
      WorkflowDefinition.Condition condition = null;
      if (value.has("condition") && !value.get("condition").isNull()) {
        condition = parseCondition(value.get("condition"));
      }
      try {
        edges.add(new WorkflowDefinition.Edge(from, to, condition));
      } catch (IllegalArgumentException e) {
        throw rejected(e.getMessage());
      }
    }
    return edges;
  }

  private WorkflowDefinition.Condition parseCondition(JsonNode value) {
    requireObject(value, "Condition");
    rejectUnknown(value, CONDITION_FIELDS, "Condition");
    requireFields(value, CONDITION_FIELDS, "Condition");
    var path = requiredText(value, "path", "Condition");
    try {
      return new WorkflowDefinition.Condition(
          path, WorkflowJson.MAPPER.convertValue(value.get("equals"), Object.class));
    } catch (IllegalArgumentException e) {
      throw rejected(e.getMessage());
    }
  }

  private void requireObject(JsonNode value, String label) {
    if (value == null || !value.isObject()) {
      throw rejected(label + " must be an object");
    }
  }

  private void rejectUnknown(JsonNode value, Set<String> allowed, String label) {
    var names = new ArrayList<String>();
    value.fieldNames().forEachRemaining(names::add);
    for (String name : names) {
      if (!allowed.contains(name)) {
        throw rejected("Unknown " + label + " field: " + name);
      }
    }
  }

  private void requireFields(JsonNode value, Set<String> required, String label) {
    for (String field : required) {
      if (!value.has(field) || value.get(field).isNull()) {
        throw rejected(label + " is missing required field: " + field);
      }
    }
  }

  private String requiredText(JsonNode value, String field, String label) {
    var child = value.get(field);
    if (child == null || !child.isTextual() || child.textValue().isBlank()) {
      throw rejected(label + "." + field + " must be a non-blank string");
    }
    return child.textValue();
  }

  private String optionalText(JsonNode value, String field, String label) {
    if (!value.has(field) || value.get(field).isNull()) {
      return null;
    }
    return requiredText(value, field, label);
  }

  private StrataException rejected(String message) {
    return new StrataException(ErrorCode.WORKFLOW_REJECTED, message, Map.of("domain", "workflow"));
  }
}
