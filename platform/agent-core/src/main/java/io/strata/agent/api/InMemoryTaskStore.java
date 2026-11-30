package io.strata.agent.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory task store.
 *
 * @author Caspian
 */
public final class InMemoryTaskStore {

  private final Map<String, TaskRecord> tasks = new ConcurrentHashMap<>();

  /**
   * Saves a task state.
   *
   * @param record task state
   */
  public void save(TaskRecord record) {
    tasks.put(record.taskId(), record);
  }

  /**
   * Finds a task state.
   *
   * @param taskId task identifier
   * @return task state or null
   */
  public TaskRecord find(String taskId) {
    return tasks.get(taskId);
  }
}
