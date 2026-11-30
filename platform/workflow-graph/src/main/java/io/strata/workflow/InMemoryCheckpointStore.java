package io.strata.workflow;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Thread-safe in-memory append-only checkpoint store for tests and ephemeral prototypes.
 *
 * <p>This store is not durable and must not be used for production recovery. Use {@code
 * JdbcCheckpointStore} or another durable {@link CheckpointStore} implementation instead.
 *
 * @author Caspian
 */
public final class InMemoryCheckpointStore implements CheckpointStore {

  private final Map<String, List<WorkflowInstance>> checkpoints = new HashMap<>();

  /** Creates an empty checkpoint store. */
  public InMemoryCheckpointStore() {}

  @Override
  public synchronized void save(WorkflowInstance checkpoint) {
    var history =
        checkpoints.computeIfAbsent(checkpoint.instanceId(), ignored -> new ArrayList<>());
    if (!history.isEmpty() && history.get(history.size() - 1).sequence() >= checkpoint.sequence()) {
      throw new IllegalArgumentException(
          "Checkpoint sequence must increase for instance: " + checkpoint.instanceId());
    }
    history.add(checkpoint);
  }

  @Override
  public synchronized Optional<WorkflowInstance> latest(String instanceId) {
    var history = checkpoints.get(instanceId);
    return history == null || history.isEmpty()
        ? Optional.empty()
        : Optional.of(history.get(history.size() - 1));
  }

  @Override
  public synchronized List<WorkflowInstance> history(String instanceId) {
    var history = checkpoints.get(instanceId);
    return history == null
        ? List.of()
        : history.stream().sorted(Comparator.comparingLong(WorkflowInstance::sequence)).toList();
  }
}
