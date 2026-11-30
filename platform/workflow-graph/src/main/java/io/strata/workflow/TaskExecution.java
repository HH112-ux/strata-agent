package io.strata.workflow;

import io.strata.agent.error.StrataException;
import io.strata.observability.StructuredLogger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Executes task nodes and applies quality gates and correction rollback.
 *
 * @author Caspian
 */
final class TaskExecution {

  private final Map<String, NodeExecutor> executors;
  private final TransitionSelector transitionSelector;
  private final StructuredLogger logger = new StructuredLogger(TaskExecution.class);

  TaskExecution(Map<String, NodeExecutor> executors, TransitionSelector transitionSelector) {
    this.executors = Map.copyOf(executors);
    this.transitionSelector = transitionSelector;
  }

  WorkflowInstance execute(WorkflowInstance instance, WorkflowDefinition.Node node) {
    var executor = executors.get(node.id());
    if (executor == null) {
      return fail(instance, node.id(), "node_failed", Map.of("error_type", "missing_executor"));
    }
    var correction =
        instance.corrections().isEmpty()
            ? null
            : instance.corrections().get(instance.corrections().size() - 1);
    var context =
        new NodeExecutor.Context(
            instance.instanceId(),
            instance.traceId(),
            node.id(),
            (int) instance.sequence() + 1,
            instance.instanceId() + ":" + node.id() + ":" + (instance.sequence() + 1),
            instance.state(),
            correction);
    NodeExecutor.Result result;
    try {
      result = executor.execute(context);
    } catch (Exception e) {
      return fail(
          instance,
          node.id(),
          "node_failed",
          Map.of(
              "error_type",
              e.getClass().getSimpleName(),
              "error_code",
              e instanceof StrataException strata ? strata.getCode() : "E-WORKFLOW-REJECTED"));
    }
    if (result == null) {
      return fail(instance, node.id(), "node_failed", Map.of("error_type", "null_result"));
    }

    var state = new LinkedHashMap<String, Object>(instance.state());
    state.put(node.id(), result.values());
    var eventDetails = new LinkedHashMap<String, Object>();
    eventDetails.put("quality_status", result.qualityStatus());
    if (result.failureReason() != null) {
      eventDetails.put("failure_reason", result.failureReason());
    }
    var events =
        WorkflowEvents.appendEvent(instance.events(), "node_executed", node.id(), eventDetails);
    var executed = WorkflowEvents.appendExecuted(instance.executedNodeIds(), node.id());
    logger.info(
        "workflow.node",
        Map.of(
            "instance_id",
            instance.instanceId(),
            "node_id",
            node.id(),
            "quality_status",
            result.qualityStatus()));
    if ("fail".equals(result.qualityStatus())) {
      return rollback(instance, node, result, state, events, executed);
    }

    var outgoing = instance.definition().outgoingEdges(node.id());
    var transition = transitionSelector.select(instance.definition(), node.id(), state);
    if (!outgoing.isEmpty() && transition == null) {
      return fail(instance, node.id(), "branch_not_matched", Map.of(), state, events, executed);
    }
    var next = transition == null ? null : transition.edge().to();
    if (transition != null) {
      events =
          WorkflowEvents.appendEvent(
              events,
              "branch_selected",
              node.id(),
              transitionSelector.branchDetails(node.id(), transition));
    }
    var status = next == null ? WorkflowInstance.Status.COMPLETED : WorkflowInstance.Status.RUNNING;
    if (next == null) {
      events = WorkflowEvents.appendEvent(events, "workflow_completed", node.id(), Map.of());
    }
    return new WorkflowInstance(
        instance.instanceId(),
        instance.traceId(),
        status,
        next,
        instance.sequence() + 1,
        instance.definition(),
        state,
        executed,
        events,
        instance.corrections());
  }

  private WorkflowInstance rollback(
      WorkflowInstance instance,
      WorkflowDefinition.Node node,
      NodeExecutor.Result result,
      Map<String, Object> state,
      List<WorkflowInstance.Event> events,
      List<String> executed) {
    var target = node.rollbackTarget();
    if (target == null) {
      return fail(
          instance,
          node.id(),
          "quality_failed",
          Map.of("reason", result.failureReason()),
          state,
          events,
          executed);
    }
    int targetIndex = executed.lastIndexOf(target);
    if (targetIndex < 0) {
      return fail(
          instance,
          node.id(),
          "invalid_rollback_target",
          Map.of("target", target, "reason", result.failureReason()),
          state,
          events,
          executed);
    }
    for (String nodeId : executed.subList(targetIndex, executed.size())) {
      state.remove(nodeId);
    }
    state.put(node.id(), result.values());
    var corrections = new ArrayList<>(instance.corrections());
    corrections.add(
        new WorkflowInstance.Correction(
            node.id(),
            target,
            result.failureReason(),
            Map.of("failure_reason", result.failureReason(), "rejected_output", result.values())));
    events =
        WorkflowEvents.appendEvent(
            events,
            "correction_requested",
            node.id(),
            Map.of(
                "failed_node", node.id(), "target_node", target, "reason", result.failureReason()));
    return new WorkflowInstance(
        instance.instanceId(),
        instance.traceId(),
        WorkflowInstance.Status.RUNNING,
        target,
        instance.sequence() + 1,
        instance.definition(),
        state,
        List.copyOf(executed),
        events,
        List.copyOf(corrections));
  }

  private WorkflowInstance fail(
      WorkflowInstance instance, String nodeId, String type, Map<String, Object> details) {
    return fail(
        instance,
        nodeId,
        type,
        details,
        instance.state(),
        instance.events(),
        instance.executedNodeIds());
  }

  private WorkflowInstance fail(
      WorkflowInstance instance,
      String nodeId,
      String type,
      Map<String, Object> details,
      Map<String, Object> state,
      List<WorkflowInstance.Event> events,
      List<String> executed) {
    var failed =
        new WorkflowInstance(
            instance.instanceId(),
            instance.traceId(),
            WorkflowInstance.Status.FAILED,
            null,
            instance.sequence() + 1,
            instance.definition(),
            state,
            executed,
            WorkflowEvents.appendEvent(events, type, nodeId, details),
            instance.corrections());
    logger.warn(
        "workflow.failed",
        Map.of(
            "instance_id",
            instance.instanceId(),
            "node_id",
            nodeId == null ? "none" : nodeId,
            "reason",
            type));
    return failed;
  }
}
