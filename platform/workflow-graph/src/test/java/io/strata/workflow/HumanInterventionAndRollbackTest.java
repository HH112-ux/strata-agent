package io.strata.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HumanInterventionAndRollbackTest {

  @Test
  void executesTasksAndRecordsBranchEventsForAc31() {
    var definition = definition(false);
    var execution =
        new TaskExecution(
            Map.of("draft", context -> NodeExecutor.Result.pass(Map.of("ok", true))),
            new TransitionSelector());

    var result =
        execution.execute(
            instance(definition, "draft", 0, Map.of(), List.of()), definition.node("draft"));

    assertThat(result.status()).isEqualTo(WorkflowInstance.Status.RUNNING);
    assertThat(result.nextNodeId()).isEqualTo("publish");
    assertThat(result.state()).containsEntry("draft", Map.of("ok", true, "quality_status", "pass"));
    assertThat(result.executedNodeIds()).containsExactly("draft");
    assertThat(result.events())
        .extracting(WorkflowInstance.Event::type)
        .containsExactly("node_executed", "branch_selected");
  }

  @Test
  void rollsBackWithCorrectionInformationForAc34() {
    var definition = definition(true);
    var execution =
        new TaskExecution(
            Map.of(
                "inspect",
                context -> NodeExecutor.Result.fail(Map.of("score", 0), "missing evidence")),
            new TransitionSelector());
    var initial =
        instance(
            definition, "inspect", 1, Map.of("draft", Map.of("text", "initial")), List.of("draft"));

    var result = execution.execute(initial, definition.node("inspect"));

    assertThat(result.status()).isEqualTo(WorkflowInstance.Status.RUNNING);
    assertThat(result.nextNodeId()).isEqualTo("draft");
    assertThat(result.state()).doesNotContainKey("draft");
    assertThat(result.state())
        .containsEntry(
            "inspect",
            Map.of("score", 0, "quality_status", "fail", "failure_reason", "missing evidence"));
    assertThat(result.corrections())
        .singleElement()
        .satisfies(
            correction -> {
              assertThat(correction.failedNodeId()).isEqualTo("inspect");
              assertThat(correction.targetNodeId()).isEqualTo("draft");
              assertThat(correction.reason()).isEqualTo("missing evidence");
            });
    assertThat(result.events())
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
