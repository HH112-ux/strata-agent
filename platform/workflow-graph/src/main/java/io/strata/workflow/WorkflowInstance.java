package io.strata.workflow;

import java.util.List;
import java.util.Map;

/**
 * Immutable checkpoint snapshot of a workflow instance.
 *
 * @param instanceId unique workflow instance identifier
 * @param traceId trace identifier propagated to every node
 * @param status current lifecycle status
 * @param nextNodeId next node to execute or resume; {@code null} when terminal
 * @param sequence monotonically increasing checkpoint sequence
 * @param definition graph definition used by this instance
 * @param state initial inputs and committed node outputs
 * @param executedNodeIds committed node execution order
 * @param events ordered workflow trace events
 * @param corrections quality-triggered rollback records
 * @author Caspian
 */
public record WorkflowInstance(
    String instanceId,
    String traceId,
    Status status,
    String nextNodeId,
    long sequence,
    WorkflowDefinition definition,
    Map<String, Object> state,
    List<String> executedNodeIds,
    List<Event> events,
    List<Correction> corrections) {

  /** Creates a validated immutable checkpoint snapshot. */
  public WorkflowInstance {
    if (instanceId == null || instanceId.isBlank() || traceId == null || traceId.isBlank()) {
      throw new IllegalArgumentException("instanceId and traceId must not be blank");
    }
    if (status == null || definition == null || state == null || sequence < 0) {
      throw new IllegalArgumentException("status, definition, and state are required");
    }
    state = WorkflowJson.immutableMap(state);
    executedNodeIds = List.copyOf(executedNodeIds);
    events = List.copyOf(events);
    corrections = List.copyOf(corrections);
  }

  /**
   * Returns a defensive immutable copy of the workflow state.
   *
   * @return initial inputs and committed node outputs
   */
  @Override
  public Map<String, Object> state() {
    return WorkflowJson.immutableMap(state);
  }

  /** Workflow lifecycle states. */
  public enum Status {
    /** Execution is advancing through task nodes. */
    RUNNING,
    /** Execution is waiting at a human node. */
    PAUSED,
    /** All reachable nodes completed successfully. */
    COMPLETED,
    /** Execution stopped because the graph could not continue safely. */
    FAILED
  }

  /**
   * A trace event emitted by the workflow engine.
   *
   * @param sequence one-based event order within the instance
   * @param type stable event type
   * @param nodeId associated node, if any
   * @param details non-sensitive structured event fields
   * @author Caspian
   */
  public record Event(long sequence, String type, String nodeId, Map<String, Object> details) {

    /** Creates an immutable trace event. */
    public Event {
      if (sequence <= 0 || type == null || type.isBlank()) {
        throw new IllegalArgumentException("event sequence and type are required");
      }
      details = details == null ? Map.of() : WorkflowJson.immutableMap(details);
    }

    /**
     * Returns a defensive immutable copy of event details.
     *
     * @return non-sensitive structured event fields
     */
    @Override
    public Map<String, Object> details() {
      return WorkflowJson.immutableMap(details);
    }
  }

  /**
   * Audit record for a quality-triggered correction rollback.
   *
   * @param failedNodeId node whose result failed quality validation
   * @param targetNodeId node that must be rerun
   * @param reason required failure reason
   * @param corrections correction information supplied to the rerun
   * @author Caspian
   */
  public record Correction(
      String failedNodeId, String targetNodeId, String reason, Map<String, Object> corrections) {

    /** Creates an immutable correction record. */
    public Correction {
      if (failedNodeId == null
          || failedNodeId.isBlank()
          || targetNodeId == null
          || targetNodeId.isBlank()
          || reason == null
          || reason.isBlank()) {
        throw new IllegalArgumentException("failed node, target node, and reason are required");
      }
      corrections = corrections == null ? Map.of() : WorkflowJson.immutableMap(corrections);
    }

    /**
     * Returns a defensive immutable copy of correction information.
     *
     * @return correction information supplied to the rerun
     */
    @Override
    public Map<String, Object> corrections() {
      return WorkflowJson.immutableMap(corrections);
    }
  }
}
