package io.strata.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CheckpointRecoveryTest {

  @Test
  void validatesQualityResultsAndNormalizesNullOutputForAc34() {
    var passing = NodeExecutor.Result.pass(null);
    var failing = NodeExecutor.Result.fail(Map.of("score", 0), "missing evidence");
    var nullable = new HashMap<String, Object>();
    nullable.put("value", null);

    assertThat(passing.output()).isEmpty();
    assertThat(passing.values()).containsEntry("quality_status", "pass");
    assertThat(failing.values())
        .containsEntry("quality_status", "fail")
        .containsEntry("failure_reason", "missing evidence");
    assertThat(NodeExecutor.Result.pass(nullable).output()).containsEntry("value", null);
    assertThatThrownBy(() -> new NodeExecutor.Result(Map.of(), "unknown", null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> NodeExecutor.Result.fail(Map.of(), " "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> NodeExecutor.Result.pass(Map.of("quality_status", "pass")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> passing.output().put("other", true))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void createsImmutableExecutionContextsForAc33() {
    var correction = new WorkflowInstance.Correction("inspect", "draft", "retry", Map.of());
    var context =
        new NodeExecutor.Context(
            "instance", "trace", "draft", 1, "instance:draft:1", Map.of("value", 1), correction);

    assertThat(context.idempotencyKey()).isEqualTo("instance:draft:1");
    assertThat(context.correction()).isEqualTo(correction);
    assertThatThrownBy(() -> context.state().put("other", true))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void storesAppendOnlyCheckpointHistoryForAc33() {
    var store = new InMemoryCheckpointStore();
    var definition =
        new WorkflowDefinition(
            "recovery",
            "task",
            List.of(
                new WorkflowDefinition.Node("task", WorkflowDefinition.NodeType.TASK, null, null)),
            List.of());
    var first =
        new WorkflowInstance(
            "instance",
            "trace",
            WorkflowInstance.Status.RUNNING,
            "task",
            0,
            definition,
            Map.of(),
            List.of(),
            List.of(),
            List.of());
    var second =
        new WorkflowInstance(
            "instance",
            "trace",
            WorkflowInstance.Status.COMPLETED,
            null,
            1,
            definition,
            Map.of("task", Map.of("quality_status", "pass")),
            List.of("task"),
            List.of(),
            List.of());

    assertThat(store.latest("missing")).isEmpty();
    assertThat(store.history("missing")).isEmpty();
    store.save(first);
    store.save(second);

    assertThat(store.latest("instance")).contains(second);
    assertThat(store.history("instance")).containsExactly(first, second);
    assertThatThrownBy(() -> store.save(second)).isInstanceOf(IllegalArgumentException.class);
  }
}
