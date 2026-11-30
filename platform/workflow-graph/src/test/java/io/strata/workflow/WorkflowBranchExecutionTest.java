package io.strata.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WorkflowBranchExecutionTest {

  @Test
  void createsImmutableSnapshotsAndAuditRecordsForAc31() {
    var definition = definition();
    var event = new WorkflowInstance.Event(1, "workflow_started", "draft", Map.of("attempt", 1));
    var correction =
        new WorkflowInstance.Correction("inspect", "draft", "missing evidence", Map.of("score", 0));
    var instance =
        new WorkflowInstance(
            "instance-1",
            "trace-1",
            WorkflowInstance.Status.RUNNING,
            "draft",
            0,
            definition,
            Map.of("draft", Map.of("text", "initial")),
            List.of("draft"),
            List.of(event),
            List.of(correction));

    assertThat(instance.state()).containsEntry("draft", Map.of("text", "initial"));
    assertThat(instance.events()).containsExactly(event);
    assertThat(instance.corrections()).containsExactly(correction);
    assertThatThrownBy(() -> instance.state().put("other", true))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> instance.executedNodeIds().add("other"))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> instance.events().clear()).isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> instance.corrections().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> event.details().put("other", true))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThatThrownBy(() -> correction.corrections().put("other", true))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void rejectsInvalidSnapshotAndAuditValuesForAc31() {
    var definition = definition();
    assertThatThrownBy(
            () ->
                new WorkflowInstance(
                    " ",
                    "trace",
                    WorkflowInstance.Status.RUNNING,
                    "draft",
                    0,
                    definition,
                    Map.of(),
                    List.of(),
                    List.of(),
                    List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                new WorkflowInstance(
                    "instance",
                    "trace",
                    null,
                    "draft",
                    0,
                    definition,
                    Map.of(),
                    List.of(),
                    List.of(),
                    List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new WorkflowInstance.Event(0, "event", null, Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new WorkflowInstance.Correction("inspect", "draft", " ", Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void appendsOrderedEventsAndExecutedNodesForAc31() {
    var first = WorkflowEvents.event(null, "workflow_started", "draft", Map.of());
    var events = WorkflowEvents.appendEvent(List.of(first), "node_executed", "draft", Map.of());
    var executed = new ArrayList<>(List.of("draft"));
    executed = new ArrayList<>(WorkflowEvents.appendExecuted(executed, "inspect"));

    assertThat(first.sequence()).isEqualTo(1);
    assertThat(events).extracting(WorkflowInstance.Event::sequence).containsExactly(1L, 2L);
    assertThat(events).extracting(WorkflowInstance.Event::type)
        .containsExactly("workflow_started", "node_executed");
    assertThat(executed).containsExactly("draft", "inspect");
  }

  @Test
  void selectsTheFirstMatchBeforeTheDefaultEdgeForAc31() {
    var definition = definition();
    var selector = new TransitionSelector();
    var conditional =
        selector.select(definition, "draft", Map.of("draft", Map.of("approved", true)));
    var fallback = selector.select(definition, "draft", Map.of("draft", Map.of("approved", false)));

    assertThat(conditional.edge().to()).isEqualTo("review");
    assertThat(conditional.condition()).isEqualTo("$.draft.approved");
    assertThat(fallback.edge().to()).isEqualTo("publish");
    assertThat(fallback.condition()).isEqualTo("default");
    assertThat(selector.branchDetails("draft", conditional))
        .containsEntry("from", "draft")
        .containsEntry("to", "review")
        .containsEntry("condition", "$.draft.approved");
  }

  private WorkflowDefinition definition() {
    return new WorkflowDefinition(
        "branch",
        "draft",
        List.of(
            new WorkflowDefinition.Node("draft", WorkflowDefinition.NodeType.TASK, null, null),
            new WorkflowDefinition.Node("review", WorkflowDefinition.NodeType.HUMAN, null, null),
            new WorkflowDefinition.Node("publish", WorkflowDefinition.NodeType.TASK, null, null)),
        List.of(
            new WorkflowDefinition.Edge(
                "draft",
                "review",
                new WorkflowDefinition.Condition("$.draft.approved", true)),
            new WorkflowDefinition.Edge("draft", "publish", null)));
  }
}
