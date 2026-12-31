package io.strata.workflow;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Immutable workflow graph definition.
 *
 * @param name human-readable workflow name
 * @param startNodeId identifier of the first node
 * @param nodes ordered node definitions
 * @param edges ordered transitions
 * @author Caspian
 */
public record WorkflowDefinition(
    String name,
    @JsonProperty("start_node") String startNodeId,
    List<Node> nodes,
    List<Edge> edges) {

  private static final String NODE_ID_REGEX = "[A-Za-z_][A-Za-z0-9_-]{0,127}";
  private static final Pattern NODE_ID = Pattern.compile(NODE_ID_REGEX);
  private static final Pattern CONDITION_PATH =
      Pattern.compile("\\$(\\." + NODE_ID_REGEX + "(\\.[A-Za-z0-9_-]+)*)?");

  /** Creates a validated workflow definition. */
  public WorkflowDefinition {
    if (name == null || name.isBlank() || startNodeId == null || startNodeId.isBlank()) {
      throw new IllegalArgumentException("name and start_node must not be blank");
    }
    requireNodeId(startNodeId, "start node");
    nodes = List.copyOf(nodes);
    edges = List.copyOf(edges);
    var byId = new LinkedHashMap<String, Node>();
    for (Node node : nodes) {
      if (byId.putIfAbsent(node.id(), node) != null) {
        throw new IllegalArgumentException("Duplicate node id: " + node.id());
      }
    }
    if (!byId.containsKey(startNodeId)) {
      throw new IllegalArgumentException("Unknown start node: " + startNodeId);
    }
    for (Node node : nodes) {
      if (node.rollbackTarget() != null && !byId.containsKey(node.rollbackTarget())) {
        throw new IllegalArgumentException("Unknown rollback target: " + node.rollbackTarget());
      }
    }
    var unconditionalSources = new HashSet<String>();
    for (Edge edge : edges) {
      if (!byId.containsKey(edge.from()) || !byId.containsKey(edge.to())) {
        throw new IllegalArgumentException(
            "Unknown edge endpoint: " + edge.from() + " -> " + edge.to());
      }
      if (edge.condition() == null && !unconditionalSources.add(edge.from())) {
        throw new IllegalArgumentException("Multiple default edges from node: " + edge.from());
      }
    }
  }

  /**
   * Looks up a node by identifier.
   *
   * @param nodeId node identifier
   * @return matching node
   */
  public Node node(String nodeId) {
    for (Node node : nodes) {
      if (node.id().equals(nodeId)) {
        return node;
      }
    }
    throw new IllegalArgumentException("Unknown node: " + nodeId);
  }

  /**
   * Returns outgoing transitions in declaration order.
   *
   * @param nodeId source node identifier
   * @return immutable outgoing edge list
   */
  public List<Edge> outgoingEdges(String nodeId) {
    var result = new ArrayList<Edge>();
    for (Edge edge : edges) {
      if (edge.from().equals(nodeId)) {
        result.add(edge);
      }
    }
    return List.copyOf(result);
  }

  /** Supported workflow node kinds. */
  public enum NodeType {
    /** Executes a registered node handler. */
    TASK("task"),
    /** Pauses until a human submission is supplied. */
    HUMAN("human");

    private final String value;

    NodeType(String value) {
      this.value = value;
    }

    /**
     * Returns the schema representation.
     *
     * @return lowercase node kind
     */
    @JsonValue
    public String value() {
      return value;
    }

    /**
     * Parses a schema node kind.
     *
     * @param value lowercase node kind
     * @return matching node kind
     */
    @JsonCreator
    public static NodeType from(String value) {
      for (NodeType type : values()) {
        if (type.value.equals(value)) {
          return type;
        }
      }
      throw new IllegalArgumentException("Unknown node type: " + value);
    }
  }

  /**
   * A workflow node definition.
   *
   * @param id unique node identifier
   * @param type execution kind
   * @param description optional human-readable purpose
   * @param rollbackTarget optional node to rerun when quality fails
   * @author Caspian
   */
  public record Node(
      String id,
      NodeType type,
      String description,
      @JsonProperty("rollback_target") String rollbackTarget) {

    /** Creates a validated node definition. */
    public Node {
      if (id == null || id.isBlank() || type == null) {
        throw new IllegalArgumentException("node id and type are required");
      }
      requireNodeId(id, "node id");
      if (rollbackTarget != null) {
        requireNodeId(rollbackTarget, "rollback target");
      }
    }
  }

  /**
   * A deterministic equality condition over workflow state.
   *
   * @param path JSON path beginning with {@code $}
   * @param expected expected JSON value
   * @author Caspian
   */
  public record Condition(String path, @JsonProperty("equals") Object expected) {

    /** Creates a validated condition. */
    public Condition {
      if (path == null || path.isBlank()) {
        throw new IllegalArgumentException("condition path must not be blank");
      }
      if (!path.equals("$") && !CONDITION_PATH.matcher(path).matches()) {
        throw new IllegalArgumentException("Invalid condition path: " + path);
      }
      expected = WorkflowJson.immutableValue(WorkflowJson.copy(expected));
    }

    /**
     * Evaluates the condition against workflow state.
     *
     * @param state current workflow state
     * @return {@code true} when the path exists and equals the expected value
     */
    public boolean matches(Map<String, Object> state) {
      var resolved = WorkflowJson.resolve(path, state);
      return resolved.found() && Objects.equals(resolved.value(), expected);
    }
  }

  /**
   * A directed workflow transition.
   *
   * @param from source node identifier
   * @param to target node identifier
   * @param condition optional condition; {@code null} denotes the default transition
   * @author Caspian
   */
  public record Edge(String from, String to, Condition condition) {

    /** Creates a validated edge. */
    public Edge {
      if (from == null || from.isBlank() || to == null || to.isBlank()) {
        throw new IllegalArgumentException("edge endpoints must not be blank");
      }
      requireNodeId(from, "edge endpoint");
      requireNodeId(to, "edge endpoint");
    }
  }

  private static void requireNodeId(String nodeId, String label) {
    if (!NODE_ID.matcher(nodeId).matches()) {
      throw new IllegalArgumentException("Invalid " + label + ": " + nodeId);
    }
  }
}
