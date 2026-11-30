package io.strata.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class HumanInterventionAndRollbackTest {

  @Test
  void pausesAtHumanNodesAndResumesFromTheCheckpointForAc32() {
    var definition =
        new WorkflowDefinition(
            "human-flow",
            "prepare",
            List.of(
                new WorkflowDefinition.Node(
                    "prepare", WorkflowDefinition.NodeType.TASK, null, null),
                new WorkflowDefinition.Node(
                    "approval", WorkflowDefinition.NodeType.HUMAN, null, null),
                new WorkflowDefinition.Node(
                    "finish", WorkflowDefinition.NodeType.TASK, null, null)),
            List.of(
                new WorkflowDefinition.Edge("prepare", "approval", null),
                new WorkflowDefinition.Edge("approval", "finish", null)));
    var finishCalls = new AtomicInteger();
    var engine =
        new WorkflowEngine(
            new InMemoryCheckpointStore(),
            Map.of(
                "prepare", context -> NodeExecutor.Result.pass(Map.of("ready", true)),
                "finish",
                    context -> {
                      finishCalls.incrementAndGet();
                      return NodeExecutor.Result.pass(Map.of("published", true));
                    }));

    var paused = engine.start(definition, Map.of());

    assertThat(paused.status()).isEqualTo(WorkflowInstance.Status.PAUSED);
    assertThat(paused.nextNodeId()).isEqualTo("approval");
    assertThat(engine.get(paused.instanceId()).status()).isEqualTo(WorkflowInstance.Status.PAUSED);
    assertThat(finishCalls).hasValue(0);

    var completed = engine.resume(paused.instanceId(), Map.of("approved", true));
    var recovered = engine.recover(completed.instanceId());

    assertThat(completed.status()).isEqualTo(WorkflowInstance.Status.COMPLETED);
    assertThat(finishCalls).hasValue(1);
    assertThat(completed.events())
        .extracting(WorkflowInstance.Event::type)
        .contains("human_paused", "human_resumed");
    assertThat(recovered.sequence()).isEqualTo(completed.sequence());
  }

  @Test
  void rollsBackWithCorrectionInformationForAc34() {
    var definition = definition(true);
    var engine =
        new WorkflowEngine(
            new InMemoryCheckpointStore(),
            Map.of(
                "draft",
                    context ->
                        NodeExecutor.Result.pass(
                            Map.of("text", context.correction() == null ? "initial" : "corrected")),
                "inspect",
                    context ->
                        context.correction() == null
                            ? NodeExecutor.Result.fail(Map.of("score", 0), "missing evidence")
                            : NodeExecutor.Result.pass(Map.of("score", 1)),
                "publish", context -> NodeExecutor.Result.pass(Map.of("published", true))));

    var completed = engine.start(definition, Map.of());

    assertThat(completed.status()).isEqualTo(WorkflowInstance.Status.COMPLETED);
    assertThat(completed.executedNodeIds())
        .containsExactly("draft", "inspect", "draft", "inspect", "publish");
    assertThat(completed.corrections())
        .singleElement()
        .satisfies(
            correction -> {
              assertThat(correction.failedNodeId()).isEqualTo("inspect");
              assertThat(correction.targetNodeId()).isEqualTo("draft");
              assertThat(correction.reason()).isEqualTo("missing evidence");
            });
    assertThat(completed.state())
        .containsEntry("draft", Map.of("text", "corrected", "quality_status", "pass"));
    assertThat(completed.events())
        .extracting(WorkflowInstance.Event::type)
        .contains("correction_requested");
  }

  @Test
  void failsClosedForInvalidExecutionsForAc34() {
    var noRollback = definition(false);
    var noTarget =
        new TaskExecution(
            Map.of("draft", context -> NodeExecutor.Result.fail(Map.of(), "bad")),
            new TransitionSelector());
    assertThat(
            noTarget
                .execute(
                    instance(noRollback, "draft", 0, Map.of(), List.of()), noRollback.node("draft"))
                .status())
        .isEqualTo(WorkflowInstance.Status.FAILED);

    var missing = new TaskExecution(Map.of(), new TransitionSelector());
    assertThat(
            missing
                .execute(
                    instance(noRollback, "draft", 0, Map.of(), List.of()), noRollback.node("draft"))
                .events())
        .anyMatch(event -> event.type().equals("node_failed"));

    var throwing =
        new TaskExecution(
            Map.of(
                "draft",
                context -> {
                  throw new IllegalStateException("boom");
                }),
            new TransitionSelector());
    assertThat(
            throwing
                .execute(
                    instance(noRollback, "draft", 0, Map.of(), List.of()), noRollback.node("draft"))
                .status())
        .isEqualTo(WorkflowInstance.Status.FAILED);

    var nullResult = new TaskExecution(Map.of("draft", context -> null), new TransitionSelector());
    assertThat(
            nullResult
                .execute(
                    instance(noRollback, "draft", 0, Map.of(), List.of()), noRollback.node("draft"))
                .status())
        .isEqualTo(WorkflowInstance.Status.FAILED);
  }

  @Test
  void rejectsUnexecutedRollbackTargetsAndUnmatchedBranchesForAc34() {
    var definition = definition(true);
    var invalidTarget =
        new TaskExecution(
            Map.of("inspect", context -> NodeExecutor.Result.fail(Map.of(), "bad")),
            new TransitionSelector());
    var invalid =
        invalidTarget.execute(
            instance(definition, "inspect", 0, Map.of(), List.of()), definition.node("inspect"));
    assertThat(invalid.events())
        .extracting(WorkflowInstance.Event::type)
        .contains("invalid_rollback_target");

    var branchDefinition =
        new WorkflowDefinition(
            "branch",
            "draft",
            List.of(
                new WorkflowDefinition.Node("draft", WorkflowDefinition.NodeType.TASK, null, null)),
            List.of(
                new WorkflowDefinition.Edge(
                    "draft", "draft", new WorkflowDefinition.Condition("$.match", true))));
    var branch =
        new TaskExecution(
            Map.of("draft", context -> NodeExecutor.Result.pass(Map.of("match", false))),
            new TransitionSelector());
    assertThat(
            branch
                .execute(
                    instance(branchDefinition, "draft", 0, Map.of(), List.of()),
                    branchDefinition.node("draft"))
                .events())
        .anyMatch(event -> event.type().equals("branch_not_matched"));
  }

  private WorkflowDefinition definition(boolean rollback) {
    return new WorkflowDefinition(
        "flow",
        "draft",
        List.of(
            new WorkflowDefinition.Node("draft", WorkflowDefinition.NodeType.TASK, null, null),
            new WorkflowDefinition.Node(
                "inspect", WorkflowDefinition.NodeType.TASK, null, rollback ? "draft" : null),
            new WorkflowDefinition.Node("publish", WorkflowDefinition.NodeType.TASK, null, null)),
        List.of(
            new WorkflowDefinition.Edge("draft", "inspect", null),
            new WorkflowDefinition.Edge("inspect", "publish", null)));
  }

  private WorkflowInstance instance(
      WorkflowDefinition definition,
      String next,
      long sequence,
      Map<String, Object> state,
      List<String> executed) {
    return new WorkflowInstance(
        "instance",
        "trace",
        WorkflowInstance.Status.RUNNING,
        next,
        sequence,
        definition,
        state,
        executed,
        List.of(),
        List.of());
  }
}
