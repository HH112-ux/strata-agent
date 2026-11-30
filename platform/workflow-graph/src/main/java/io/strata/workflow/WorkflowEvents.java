package io.strata.workflow;

import java.util.ArrayList;
import java.util.List;

/**
 * Creates ordered workflow trace events and executed-node records.
 *
 * @author Caspian
 */
final class WorkflowEvents {

  private WorkflowEvents() {}

  static List<WorkflowInstance.Event> appendEvent(
      List<WorkflowInstance.Event> events,
      String type,
      String nodeId,
      java.util.Map<String, Object> details) {
    var copy = new ArrayList<>(events);
    copy.add(event(copy, type, nodeId, details));
    return List.copyOf(copy);
  }

  static WorkflowInstance.Event event(
      List<WorkflowInstance.Event> previous,
      String type,
      String nodeId,
      java.util.Map<String, Object> details) {
    return new WorkflowInstance.Event(
        previous == null ? 1 : previous.size() + 1, type, nodeId, details);
  }

  static List<String> appendExecuted(List<String> executed, String nodeId) {
    var copy = new ArrayList<>(executed);
    copy.add(nodeId);
    return List.copyOf(copy);
  }
}
