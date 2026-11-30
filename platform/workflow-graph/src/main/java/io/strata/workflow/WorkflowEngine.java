package io.strata.workflow;

import io.strata.agent.error.ErrorCode;
import io.strata.agent.error.StrataException;
import io.strata.observability.StructuredLogger;
import io.strata.observability.TraceContext;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Executes workflow graphs with checkpoints, human intervention, and correction rollback.
 *
 * @author Caspian
 */
public final class WorkflowEngine {

  private static final int DEFAULT_MAX_TRANSITIONS = 1000;
  private final CheckpointStore store;
  private final TaskExecution taskExecution;
  private final TransitionSelector transitionSelector = new TransitionSelector();
  private final int maxTransitions;
  private final StructuredLogger logger = new StructuredLogger(WorkflowEngine.class);

  /**
   * Creates an engine with explicit checkpoint storage.
   *
   * @param store append-only checkpoint store; production callers must provide durable storage
   * @param executors task node handlers keyed by node identifier
   */
  public WorkflowEngine(CheckpointStore store, Map<String, NodeExecutor> executors) {
    this(store, executors, DEFAULT_MAX_TRANSITIONS);
  }

  /**
   * Creates an engine with explicit checkpoint storage and transition limit.
   *
   * @param store append-only checkpoint store; production callers must provide durable storage
   * @param executors task node handlers keyed by node identifier
   * @param maxTransitions maximum transitions per advance operation
   */
  public WorkflowEngine(
      CheckpointStore store, Map<String, NodeExecutor> executors, int maxTransitions) {
    if (store == null || executors == null || maxTransitions <= 0) {
      throw new IllegalArgumentException(
          "store, executors, and a positive maxTransitions are required");
    }
    this.store = store;
    this.taskExecution = new TaskExecution(executors, transitionSelector);
    this.maxTransitions = maxTransitions;
  }

  /**
   * Starts a new workflow instance and advances until pause, completion, or failure.
   *
   * @param definition workflow definition
   * @param inputs initial JSON-compatible workflow state
   * @return current immutable instance snapshot
   */
  public synchronized WorkflowInstance start(
      WorkflowDefinition definition, Map<String, Object> inputs) {
    if (definition == null || inputs == null) {
      throw new IllegalArgumentException("definition and inputs must not be null");
    }
    var instanceId = UUID.randomUUID().toString();
    var traceId = UUID.randomUUID().toString();
    var initial =
        new WorkflowInstance(
            instanceId,
            traceId,
            WorkflowInstance.Status.RUNNING,
            definition.startNodeId(),
            0,
            definition,
            inputs,
            List.of(),
            List.of(
                WorkflowEvents.event(null, "workflow_started", definition.startNodeId(), Map.of())),
            List.of());
    store.save(initial);
    try (var ignored = TraceContext.create(traceId).activate()) {
      logger.info(
          "workflow.start", Map.of("instance_id", instanceId, "node_id", definition.startNodeId()));
      return advance(initial);
    }
  }

  /**
   * Submits human input at a paused node and continues execution.
   *
   * @param instanceId paused workflow instance identifier
   * @param submission human-approved JSON-compatible node output
   * @return current immutable instance snapshot
   */
  public synchronized WorkflowInstance resume(String instanceId, Map<String, Object> submission) {
    var instance = requireInstance(instanceId);
    if (instance.status() != WorkflowInstance.Status.PAUSED) {
      throw rejected("Workflow is not paused: " + instanceId);
    }
    if (submission == null) {
      throw new IllegalArgumentException("submission must not be null");
    }
    var node = instance.definition().node(instance.nextNodeId());
    if (node.type() != WorkflowDefinition.NodeType.HUMAN) {
      throw rejected("Current node is not a human node: " + node.id());
    }
    var state = new LinkedHashMap<String, Object>(instance.state());
    state.put(node.id(), WorkflowJson.copyMap(submission));
    var events =
        WorkflowEvents.appendEvent(instance.events(), "human_resumed", node.id(), Map.of());
    var executed = WorkflowEvents.appendExecuted(instance.executedNodeIds(), node.id());
    var transition = transitionSelector.select(instance.definition(), node.id(), state);
    var next = transition == null ? null : transition.edge().to();
    var nextEvents =
        transition == null
            ? events
            : WorkflowEvents.appendEvent(
                events,
                "branch_selected",
                node.id(),
                transitionSelector.branchDetails(node.id(), transition));
    var status =
        instance.definition().outgoingEdges(node.id()).isEmpty() || transition != null
            ? WorkflowInstance.Status.RUNNING
            : WorkflowInstance.Status.FAILED;
    if (transition == null && !instance.definition().outgoingEdges(node.id()).isEmpty()) {
      nextEvents =
          WorkflowEvents.appendEvent(nextEvents, "branch_not_matched", node.id(), Map.of());
    }
    var resumed =
        new WorkflowInstance(
            instance.instanceId(),
            instance.traceId(),
            status,
            next,
            instance.sequence() + 1,
            instance.definition(),
            state,
            executed,
            nextEvents,
            instance.corrections());
    store.save(resumed);
    return advance(resumed);
  }

  /**
   * Resumes the latest running checkpoint after an interruption.
   *
   * @param instanceId workflow instance identifier
   * @return current immutable instance snapshot
   */
  public synchronized WorkflowInstance recover(String instanceId) {
    var instance = requireInstance(instanceId);
    return instance.status() == WorkflowInstance.Status.RUNNING ? advance(instance) : instance;
  }

  /**
   * Returns the latest checkpoint for status and trace queries.
   *
   * @param instanceId workflow instance identifier
   * @return latest immutable instance snapshot
   */
  public synchronized WorkflowInstance get(String instanceId) {
    return requireInstance(instanceId);
  }

  private WorkflowInstance advance(WorkflowInstance instance) {
    try (var ignored = TraceContext.create(instance.traceId()).activate()) {
      int transitions = 0;
      while (instance.status() == WorkflowInstance.Status.RUNNING) {
        if (instance.nextNodeId() == null) {
          return complete(instance);
        }
        if (++transitions > maxTransitions) {
          return fail(instance, null, "transition_limit", Map.of("limit", maxTransitions));
        }
        var node = instance.definition().node(instance.nextNodeId());
        if (node.type() == WorkflowDefinition.NodeType.HUMAN) {
          return pause(instance, node);
        }
        instance = taskExecution.execute(instance, node);
        store.save(instance);
      }
      return instance;
    }
  }

  private WorkflowInstance pause(WorkflowInstance instance, WorkflowDefinition.Node node) {
    var events = WorkflowEvents.appendEvent(instance.events(), "human_paused", node.id(), Map.of());
    var paused =
        new WorkflowInstance(
            instance.instanceId(),
            instance.traceId(),
            WorkflowInstance.Status.PAUSED,
            node.id(),
            instance.sequence() + 1,
            instance.definition(),
            instance.state(),
            instance.executedNodeIds(),
            events,
            instance.corrections());
    store.save(paused);
    logger.info(
        "workflow.paused", Map.of("instance_id", instance.instanceId(), "node_id", node.id()));
    return paused;
  }

  private WorkflowInstance complete(WorkflowInstance instance) {
    var events =
        WorkflowEvents.appendEvent(instance.events(), "workflow_completed", null, Map.of());
    var completed =
        new WorkflowInstance(
            instance.instanceId(),
            instance.traceId(),
            WorkflowInstance.Status.COMPLETED,
            null,
            instance.sequence() + 1,
            instance.definition(),
            instance.state(),
            instance.executedNodeIds(),
            events,
            instance.corrections());
    store.save(completed);
    return completed;
  }

  private WorkflowInstance fail(
      WorkflowInstance instance, String nodeId, String type, Map<String, Object> details) {
    var failed =
        new WorkflowInstance(
            instance.instanceId(),
            instance.traceId(),
            WorkflowInstance.Status.FAILED,
            null,
            instance.sequence() + 1,
            instance.definition(),
            instance.state(),
            instance.executedNodeIds(),
            WorkflowEvents.appendEvent(instance.events(), type, nodeId, details),
            instance.corrections());
    store.save(failed);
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

  private WorkflowInstance requireInstance(String instanceId) {
    if (instanceId == null || instanceId.isBlank()) {
      throw rejected("instanceId must not be blank");
    }
    return store
        .latest(instanceId)
        .orElseThrow(() -> rejected("Workflow instance not found: " + instanceId));
  }

  private StrataException rejected(String message) {
    return new StrataException(ErrorCode.WORKFLOW_REJECTED, message, Map.of("domain", "workflow"));
  }
}
