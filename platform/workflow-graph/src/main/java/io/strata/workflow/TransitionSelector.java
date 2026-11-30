package io.strata.workflow;

import java.util.Map;

/**
 * Selects the first matching conditional edge, then the default edge.
 *
 * @author Caspian
 */
final class TransitionSelector {

  Transition select(WorkflowDefinition definition, String nodeId, Map<String, Object> state) {
    var outgoing = definition.outgoingEdges(nodeId);
    for (WorkflowDefinition.Edge edge : outgoing) {
      if (edge.condition() != null && edge.condition().matches(state)) {
        return new Transition(edge, edge.condition().path());
      }
    }
    for (WorkflowDefinition.Edge edge : outgoing) {
      if (edge.condition() == null) {
        return new Transition(edge, "default");
      }
    }
    return null;
  }

  Map<String, Object> branchDetails(String nodeId, Transition transition) {
    return Map.of(
        "from", nodeId,
        "to", transition.edge().to(),
        "condition", transition.condition());
  }

  record Transition(WorkflowDefinition.Edge edge, String condition) {}
}
