package io.strata.agent.api;

import io.strata.agent.loop.AgentStatus;
import io.strata.agent.loop.AgentTask;
import io.strata.agent.loop.TaskLoop;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API for task submission, status, and trace queries.
 *
 * @author Caspian
 */
@RestController
@RequestMapping("/api/v1/tasks")
public final class TaskApiController {

  private final TaskLoop taskLoop;
  private final InMemoryTaskStore store = new InMemoryTaskStore();
  private final java.util.concurrent.ExecutorService executor =
      Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().factory());

  /**
   * Creates the task API.
   *
   * @param taskLoop task loop
   */
  public TaskApiController(TaskLoop taskLoop) {
    if (taskLoop == null) {
      throw new IllegalArgumentException("taskLoop must not be null");
    }
    this.taskLoop = taskLoop;
  }

  /**
   * Submits a task.
   *
   * @param submission task input
   * @return accepted task view
   */
  @PostMapping
  public ResponseEntity<TaskView> submit(@RequestBody TaskSubmission submission) {
    if (submission == null || submission.input() == null || submission.input().isBlank()) {
      return ResponseEntity.badRequest()
          .body(
              new TaskView(
                  null,
                  null,
                  null,
                  null,
                  new ErrorView("E-WORKFLOW-REJECTED", "input must not be blank", "unknown"),
                  null,
                  null));
    }
    var taskId = UUID.randomUUID().toString();
    var traceId = UUID.randomUUID().toString();
    var now = Instant.now();
    var queued = new TaskRecord(taskId, traceId, "queued", null, null, now, now, 0);
    store.save(queued);
    var task =
        new AgentTask(
            submission.input(),
            submission.model() == null ? "stub" : submission.model(),
            8,
            4000,
            1.0,
            0.000001,
            Set.of("read"));
    executor.execute(
        () -> {
          store.save(new TaskRecord(taskId, traceId, "running", null, null, now, Instant.now(), 0));
          try {
            var result = taskLoop.run(task, traceId);
            store.save(
                new TaskRecord(
                    taskId,
                    traceId,
                    result.status().name().toLowerCase(),
                    result.output(),
                    result.terminationReason(),
                    now,
                    Instant.now(),
                    0));
          } catch (Exception e) {
            store.save(
                new TaskRecord(
                    taskId,
                    traceId,
                    AgentStatus.FAILED.name().toLowerCase(),
                    null,
                    "E-WORKFLOW-REJECTED",
                    now,
                    Instant.now(),
                    0));
          }
        });
    return ResponseEntity.accepted().body(view(queued));
  }

  /**
   * Gets task status.
   *
   * @param taskId task identifier
   * @return task view or 404
   */
  @GetMapping("/{taskId}")
  public ResponseEntity<TaskView> get(@PathVariable String taskId) {
    var record = store.find(taskId);
    if (record == null) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND)
          .body(
              new TaskView(
                  taskId,
                  null,
                  null,
                  null,
                  new ErrorView("E-WORKFLOW-REJECTED", "task not found", "unknown"),
                  null,
                  null));
    }
    return ResponseEntity.ok(view(record));
  }

  /**
   * Gets task trace.
   *
   * @param taskId task identifier
   * @return trace view or 404
   */
  @GetMapping("/{taskId}/trace")
  public ResponseEntity<TraceView> trace(@PathVariable String taskId) {
    var record = store.find(taskId);
    if (record == null) {
      return ResponseEntity.notFound().build();
    }
    var span =
        new TraceView.TraceSpan(
            record.traceId(),
            null,
            "run",
            "completed".equals(record.status()) ? "ok" : "error",
            record.createdAt(),
            record.durationMs());
    return ResponseEntity.ok(new TraceView(record.taskId(), record.traceId(), List.of(span)));
  }

  private TaskView view(TaskRecord record) {
    return new TaskView(
        record.taskId(),
        record.traceId(),
        record.status(),
        record.output(),
        record.errorCode() == null
            ? null
            : new ErrorView(record.errorCode(), record.status(), record.traceId()),
        record.createdAt(),
        record.updatedAt());
  }
}
