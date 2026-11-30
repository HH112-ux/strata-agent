package io.strata.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class HumanInterventionAndRollbackTest {

  private final WorkflowDefinitionParser parser = new WorkflowDefinitionParser();

  @Test
  void pausesAtHumanNodeAndResumesFromThatNodeForAc32() {
    var definition = parser.parse(humanDefinition());
    var finishCalls = new AtomicInteger();
    var engine =
        new WorkflowEngine(
            new InMemoryCheckpointStore(),
            Map.of(
                "prepare", context -> NodeExecutor.Result.pass(Map.of("ready", true)),
                "finish",
                    context -> {
                      finishCalls.incrementAndGet();
                      assertThat(context.state())
                          .containsEntry("approval", Map.of("approved", true));
                      return NodeExecutor.Result.pass(Map.of("published", true));
                    }));

    var paused = engine.start(definition, Map.of());

    assertThat(paused.status()).isEqualTo(WorkflowInstance.Status.PAUSED);
    assertThat(paused.nextNodeId()).isEqualTo("approval");
    assertThat(finishCalls).hasValue(0);
    assertThat(engine.get(paused.instanceId()).status()).isEqualTo(WorkflowInstance.Status.PAUSED);

    var completed = engine.resume(paused.instanceId(), Map.of("approved", true));

    assertThat(completed.status()).isEqualTo(WorkflowInstance.Status.COMPLETED);
    assertThat(finishCalls).hasValue(1);
    assertThat(completed.events())
        .extracting(WorkflowInstance.Event::type)
        .contains("human_paused", "human_resumed");
  }

  @Test
  void rollsBackWithCorrectionInformationWhenQualityFailsForAc34() {
    var definition = parser.parse(rollbackDefinition());
    var publishCalls = new AtomicInteger();
    var correctionSeen = new AtomicInteger();
    var engine =
        new WorkflowEngine(
            new InMemoryCheckpointStore(),
            Map.of(
                "draft",
                    context ->
                        NodeExecutor.Result.pass(
                            Map.of(
                                "needs_review",
                                context.correction() == null,
                                "text",
                                context.correction() == null ? "initial" : "corrected")),
                "inspect",
                    context -> {
                      if (context.correction() == null) {
                        return NodeExecutor.Result.fail(Map.of("score", 0), "missing evidence");
                      }
                      correctionSeen.incrementAndGet();
                      assertThat(context.correction().targetNodeId()).isEqualTo("draft");
                      assertThat(context.correction().reason()).isEqualTo("missing evidence");
                      assertThat(context.correction().corrections())
                          .containsEntry("failure_reason", "missing evidence");
                      return NodeExecutor.Result.pass(Map.of("score", 1));
                    },
                "publish",
                    context -> {
                      publishCalls.incrementAndGet();
                      return NodeExecutor.Result.pass(Map.of("published", true));
                    }));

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
        .containsEntry(
            "draft", Map.of("needs_review", false, "text", "corrected", "quality_status", "pass"));
    assertThat(correctionSeen).hasValue(1);
    assertThat(publishCalls).hasValue(1);
    assertThat(completed.events()).anyMatch(event -> event.type().equals("correction_requested"));
  }

  @Test
  void failsClosedWhenRollbackTargetIsOnAnUnexecutedBranchForAc34() {
    var definition = parser.parse(unexecutedRollbackTargetDefinition());
    var targetCalls = new AtomicInteger();
    var downstreamCalls = new AtomicInteger();
    var observedTrace = new AtomicReference<String>();
    var engine =
        new WorkflowEngine(
            new InMemoryCheckpointStore(),
            Map.of(
                "route", context -> NodeExecutor.Result.pass(Map.of("selected", "inspect")),
                "inspect",
                    context -> {
                      observedTrace.set(context.traceId());
                      return NodeExecutor.Result.fail(Map.of("score", 0), "missing evidence");
                    },
                "draft",
                    context -> {
                      targetCalls.incrementAndGet();
                      return NodeExecutor.Result.pass(Map.of("drafted", true));
                    },
                "publish",
                    context -> {
                      downstreamCalls.incrementAndGet();
                      return NodeExecutor.Result.pass(Map.of("published", true));
                    }));

    var failed = engine.start(definition, Map.of("choice", "inspect"));

    assertThat(targetCalls).hasValue(0);
    assertThat(downstreamCalls).hasValue(0);
    assertThat(failed.status()).isEqualTo(WorkflowInstance.Status.FAILED);
    assertThat(failed.nextNodeId()).isNull();
    assertThat(failed.traceId()).isEqualTo(observedTrace.get());
    assertThat(failed.state())
        .containsEntry("choice", "inspect")
        .containsEntry("route", Map.of("selected", "inspect", "quality_status", "pass"))
        .containsEntry(
            "inspect",
            Map.of("score", 0, "quality_status", "fail", "failure_reason", "missing evidence"))
        .doesNotContainKeys("draft", "publish");
    assertThat(failed.executedNodeIds()).containsExactly("route", "inspect");
    assertThat(failed.corrections()).isEmpty();
    assertThat(failed.events())
        .extracting(WorkflowInstance.Event::type)
        .containsExactly(
            "workflow_started",
            "node_executed",
            "branch_selected",
            "node_executed",
            "invalid_rollback_target");
    assertThat(failed.events())
        .filteredOn(event -> event.type().equals("invalid_rollback_target"))
        .singleElement()
        .satisfies(
            event -> {
              assertThat(event.nodeId()).isEqualTo("inspect");
              assertThat(event.details())
                  .containsEntry("target", "draft")
                  .containsEntry("reason", "missing evidence");
            });
  }

  @Test
  void treatsJsonNullTaskOutputAsEmptyForAc34() {
    var definition = parser.parse(singleTaskDefinition());
    var engine =
        new WorkflowEngine(
            new InMemoryCheckpointStore(),
            Map.of("task", context -> NodeExecutor.Result.pass(null)));

    var completed = engine.start(definition, Map.of());

    assertThat(completed.status()).isEqualTo(WorkflowInstance.Status.COMPLETED);
    assertThat(completed.state()).containsEntry("task", Map.of("quality_status", "pass"));
  }

  @Test
  void preservesJsonNullValuesInsideTaskOutputForAc34() {
    var definition = parser.parse(singleTaskDefinition());
    var output = new java.util.HashMap<String, Object>();
    output.put("nullable", null);
    var engine =
        new WorkflowEngine(
            new InMemoryCheckpointStore(),
            Map.of("task", context -> NodeExecutor.Result.pass(output)));

    var completed = engine.start(definition, Map.of());

    assertThat(completed.status()).isEqualTo(WorkflowInstance.Status.COMPLETED);
    assertThat((Map<String, Object>) completed.state().get("task"))
        .containsEntry("nullable", null)
        .containsEntry("quality_status", "pass");
  }

  @Test
  void rejectsFailedQualityResultsWithoutAReasonForAc34() {
    assertThatThrownBy(() -> NodeExecutor.Result.fail(Map.of(), " "))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("failure_reason");
  }

  @Test
  void failsClosedWhenQualityFailureHasNoRollbackTargetForAc34() {
    var withoutRollback =
        new WorkflowDefinitionParser()
            .parse(
                """
        {
          "name": "no-rollback",
          "start_node": "inspect",
          "nodes": [{"id": "inspect", "type": "task"}],
          "edges": []
        }
        """);
    var engine =
        new WorkflowEngine(
            new InMemoryCheckpointStore(),
            Map.of("inspect", context -> NodeExecutor.Result.fail(Map.of(), "quality failed")));

    var failed = engine.start(withoutRollback, Map.of());

    assertThat(failed.status()).isEqualTo(WorkflowInstance.Status.FAILED);
    assertThat(failed.state())
        .containsEntry(
            "inspect", Map.of("quality_status", "fail", "failure_reason", "quality failed"));
    assertThat(failed.executedNodeIds()).containsExactly("inspect");
    assertThat(failed.events())
        .extracting(WorkflowInstance.Event::type)
        .containsExactly("workflow_started", "node_executed", "quality_failed");
    assertThat(failed.events())
        .filteredOn(event -> event.type().equals("node_executed"))
        .singleElement()
        .satisfies(event -> assertThat(event.details()).containsEntry("quality_status", "fail"));
  }

  private String unexecutedRollbackTargetDefinition() {
    return """
        {
          "name": "unexecuted-rollback-target-flow",
          "start_node": "route",
          "nodes": [
            {"id": "route", "type": "task"},
            {"id": "inspect", "type": "task", "rollback_target": "draft"},
            {"id": "draft", "type": "task"},
            {"id": "publish", "type": "task"}
          ],
          "edges": [
            {"from": "route", "to": "inspect",
             "condition": {"path": "$.choice", "equals": "inspect"}},
            {"from": "route", "to": "draft"},
            {"from": "inspect", "to": "publish"},
            {"from": "draft", "to": "publish"}
          ]
        }
        """;
  }

  private String singleTaskDefinition() {
    return """
        {
          "name": "single-task",
          "start_node": "task",
          "nodes": [{"id": "task", "type": "task"}],
          "edges": []
        }
        """;
  }

  private String humanDefinition() {
    return """
        {
          "name": "human-flow",
          "start_node": "prepare",
          "nodes": [
            {"id": "prepare", "type": "task"},
            {"id": "approval", "type": "human"},
            {"id": "finish", "type": "task"}
          ],
          "edges": [
            {"from": "prepare", "to": "approval"},
            {"from": "approval", "to": "finish"}
          ]
        }
        """;
  }

  private String rollbackDefinition() {
    return """
        {
          "name": "rollback-flow",
          "start_node": "draft",
          "nodes": [
            {"id": "draft", "type": "task", "rollback_target": "draft"},
            {"id": "inspect", "type": "task", "rollback_target": "draft"},
            {"id": "publish", "type": "task"}
          ],
          "edges": [
            {"from": "draft", "to": "inspect"},
            {"from": "inspect", "to": "publish"}
          ]
        }
        """;
  }
}
