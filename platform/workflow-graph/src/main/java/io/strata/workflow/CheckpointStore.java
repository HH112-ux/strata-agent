package io.strata.workflow;

import java.util.List;
import java.util.Optional;

/**
 * Append-only storage for workflow checkpoints.
 *
 * <p>Production recovery requires a durable implementation that commits each checkpoint before
 * returning.
 *
 * @author Caspian
 */
public interface CheckpointStore {

  /**
   * Persists a newer checkpoint for an instance.
   *
   * @param checkpoint immutable workflow snapshot
   */
  void save(WorkflowInstance checkpoint);

  /**
   * Loads the most recent checkpoint for an instance.
   *
   * @param instanceId workflow instance identifier
   * @return latest checkpoint, if present
   */
  Optional<WorkflowInstance> latest(String instanceId);

  /**
   * Loads checkpoints in ascending sequence order.
   *
   * @param instanceId workflow instance identifier
   * @return immutable checkpoint history
   */
  List<WorkflowInstance> history(String instanceId);
}
