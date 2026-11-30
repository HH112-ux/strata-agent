package io.strata.example.recoverableworkflow;

import io.strata.workflow.CheckpointStore;
import io.strata.workflow.JdbcCheckpointStore;
import io.strata.workflow.NodeExecutor;
import io.strata.workflow.WorkflowDefinition;
import io.strata.workflow.WorkflowDefinitionParser;
import io.strata.workflow.WorkflowEngine;
import io.strata.workflow.WorkflowInstance;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Demonstrates conditional routing, human approval, checkpoint recovery, and quality rollback.
 *
 * <p>The default checkpoint store is PostgreSQL-backed and configured through {@code
 * STRATA_DATABASE_URL}, {@code STRATA_DATABASE_USERNAME}, and {@code STRATA_DATABASE_PASSWORD}. The
 * side-effect sets are demo ledgers; real side effects must use a durable idempotent sink keyed by
 * {@link NodeExecutor.Context#idempotencyKey()}.
 *
 * @author Caspian
 */
public final class RecoverableWorkflowExample {

  private static final String DEFINITION =
      """
      {
        "name": "recoverable-review",
        "start_node": "draft",
        "nodes": [
          {"id": "draft", "type": "task", "rollback_target": "draft"},
          {"id": "review", "type": "human"},
          {"id": "inspect", "type": "task", "rollback_target": "draft"},
          {"id": "publish", "type": "task"}
        ],
        "edges": [
          {"from": "draft", "to": "review",
           "condition": {"path": "$.draft.needs_review", "equals": true}},
          {"from": "draft", "to": "inspect"},
          {"from": "review", "to": "inspect"},
          {"from": "inspect", "to": "publish"}
        ]
      }
      """;

  private final WorkflowDefinition definition = new WorkflowDefinitionParser().parse(DEFINITION);
  private final Set<String> draftEffects;
  private final Set<String> qualityEffects;
  private final WorkflowEngine engine;
  private String instanceId;
  private boolean interruptAfterDraft;

  /**
   * Creates the demo with a PostgreSQL-backed checkpoint store.
   *
   * <p>The workflow checkpoint migration must be applied before starting the demo.
   */
  public RecoverableWorkflowExample() {
    this(
        new JdbcCheckpointStore(
            requiredEnvironment("STRATA_DATABASE_URL"),
            requiredEnvironment("STRATA_DATABASE_USERNAME"),
            requiredEnvironment("STRATA_DATABASE_PASSWORD")),
        ConcurrentHashMap.newKeySet(),
        ConcurrentHashMap.newKeySet());
  }

  /**
   * Creates the demo with explicit checkpoint storage.
   *
   * @param store checkpoint store; production callers must provide durable storage
   */
  public RecoverableWorkflowExample(CheckpointStore store) {
    this(store, ConcurrentHashMap.newKeySet(), ConcurrentHashMap.newKeySet());
  }

  RecoverableWorkflowExample(
      CheckpointStore store, Set<String> draftEffects, Set<String> qualityEffects) {
    this.draftEffects = Objects.requireNonNull(draftEffects, "draftEffects must not be null");
    this.qualityEffects = Objects.requireNonNull(qualityEffects, "qualityEffects must not be null");
    this.engine =
        new WorkflowEngine(
            Objects.requireNonNull(store, "store must not be null"),
            Map.of(
                "draft", this::draft,
                "inspect", this::inspect,
                "publish", context -> NodeExecutor.Result.pass(Map.of("published", true))));
  }

  /**
   * Starts the workflow and advances to the human review pause.
   *
   * @return paused workflow snapshot
   */
  public WorkflowInstance start() {
    var instance = engine.start(definition, Map.of());
    instanceId = instance.instanceId();
    return instance;
  }

  /**
   * Starts the workflow and simulates a process interruption after the draft side effect.
   *
   * @return interrupted workflow instance identifier
   */
  public String startInterruptedAfterDraft() {
    interruptAfterDraft = true;
    try {
      start();
      throw new IllegalStateException("Workflow did not interrupt after the draft side effect");
    } catch (SimulatedInterruption interruption) {
      return interruption.instanceId();
    } finally {
      interruptAfterDraft = false;
    }
  }

  /**
   * Submits human approval and continues through quality validation and rollback.
   *
   * @param approval human review submission
   * @return completed workflow snapshot
   */
  public WorkflowInstance resume(Map<String, Object> approval) {
    requireInstanceId();
    var instance = engine.resume(instanceId, approval);
    instanceId = instance.instanceId();
    return instance;
  }

  /**
   * Recovers the latest checkpoint without repeating committed side effects.
   *
   * @return current workflow snapshot
   */
  public WorkflowInstance recover() {
    requireInstanceId();
    return recover(instanceId);
  }

  /**
   * Recovers a checkpoint after constructing a new demo instance.
   *
   * @param instanceId workflow instance identifier
   * @return current workflow snapshot
   */
  public WorkflowInstance recover(String instanceId) {
    if (instanceId == null || instanceId.isBlank()) {
      throw new IllegalArgumentException("instanceId must not be blank");
    }
    this.instanceId = instanceId;
    return engine.recover(instanceId);
  }

  /**
   * Returns the number of distinct draft side effects.
   *
   * @return idempotent draft side-effect count
   */
  public int draftSideEffects() {
    return draftEffects.size();
  }

  /**
   * Returns the number of distinct quality-check side effects.
   *
   * @return idempotent quality side-effect count
   */
  public int qualitySideEffects() {
    return qualityEffects.size();
  }

  private NodeExecutor.Result draft(NodeExecutor.Context context) {
    draftEffects.add(context.idempotencyKey());
    if (interruptAfterDraft) {
      throw new SimulatedInterruption(context.instanceId());
    }
    boolean corrected = context.correction() != null;
    return NodeExecutor.Result.pass(
        Map.of(
            "needs_review", !corrected, "text", corrected ? "corrected draft" : "initial draft"));
  }

  private NodeExecutor.Result inspect(NodeExecutor.Context context) {
    qualityEffects.add(context.idempotencyKey());
    if (context.correction() == null) {
      return NodeExecutor.Result.fail(Map.of("score", 0), "missing evidence");
    }
    return NodeExecutor.Result.pass(Map.of("score", 1));
  }

  private void requireInstanceId() {
    if (instanceId == null) {
      throw new IllegalStateException("start() must be called first");
    }
  }

  private static String requiredEnvironment(String name) {
    var value = System.getenv(name);
    if (value == null || value.isBlank()) {
      throw new IllegalStateException("Missing required environment variable: " + name);
    }
    return value;
  }

  static void run(RecoverableWorkflowExample example) {
    var paused = example.start();
    System.out.println(
        "paused status="
            + paused.status()
            + " node="
            + paused.nextNodeId()
            + " traceId="
            + paused.traceId());
    var completed = example.resume(Map.of("approved", true));
    System.out.println(
        "completed status=" + completed.status() + " traceId=" + completed.traceId());
    completed
        .events()
        .forEach(
            event ->
                System.out.println(
                    "event="
                        + event.type()
                        + " node="
                        + event.nodeId()
                        + " details="
                        + event.details()));
    var recovered = example.recover();
    System.out.println(
        "recovered status="
            + recovered.status()
            + " draftEffects="
            + example.draftSideEffects()
            + " qualityEffects="
            + example.qualitySideEffects());
  }

  /**
   * Runs the E06 demo.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    run(new RecoverableWorkflowExample());
  }

  private static final class SimulatedInterruption extends Error {
    private final String instanceId;

    private SimulatedInterruption(String instanceId) {
      super("Simulated process interruption after draft side effect");
      this.instanceId = instanceId;
    }

    private String instanceId() {
      return instanceId;
    }
  }
}
