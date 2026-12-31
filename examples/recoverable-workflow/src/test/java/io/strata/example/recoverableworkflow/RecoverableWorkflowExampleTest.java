package io.strata.example.recoverableworkflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.strata.workflow.InMemoryCheckpointStore;
import io.strata.workflow.WorkflowInstance;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RecoverableWorkflowExampleTest {

  @Test
  void demonstratesPauseRecoveryConditionalRollbackAndIdempotencyForAc31ToAc34() {
    var example = new RecoverableWorkflowExample(new InMemoryCheckpointStore());

    var paused = example.start();

    assertThat(paused.status()).isEqualTo(WorkflowInstance.Status.PAUSED);
    assertThat(paused.nextNodeId()).isEqualTo("review");
    assertThat(paused.traceId()).isNotBlank();
    assertThat(example.draftSideEffects()).isEqualTo(1);
    assertThat(example.qualitySideEffects()).isZero();

    var completed = example.resume(Map.of("approved", true));

    assertThat(completed.status()).isEqualTo(WorkflowInstance.Status.COMPLETED);
    assertThat(completed.executedNodeIds())
        .containsExactly("draft", "review", "inspect", "draft", "inspect", "publish");
    assertThat(completed.corrections())
        .singleElement()
        .satisfies(
            correction -> {
              assertThat(correction.targetNodeId()).isEqualTo("draft");
              assertThat(correction.reason()).isEqualTo("missing evidence");
            });
    assertThat(completed.state())
        .containsEntry("inspect", Map.of("score", 1, "quality_status", "pass"));
    assertThat(completed.events())
        .anyMatch(
            event ->
                event.type().equals("branch_selected")
                    && event.details().get("condition").equals("$.draft.needs_review"));
    assertThat(completed.events())
        .anyMatch(
            event ->
                event.type().equals("branch_selected")
                    && event.details().get("condition").equals("default"));
    assertThat(example.draftSideEffects()).isEqualTo(2);
    assertThat(example.qualitySideEffects()).isEqualTo(2);

    var recovered = example.recover();

    assertThat(recovered.sequence()).isEqualTo(completed.sequence());
    assertThat(example.draftSideEffects()).isEqualTo(2);
    assertThat(example.qualitySideEffects()).isEqualTo(2);
  }

  @Test
  void runPrintsPauseCompletionTraceAndRecoveryEvidenceForAc31ToAc34() {
    var output = new ByteArrayOutputStream();
    var originalOut = System.out;
    try (var printStream = new PrintStream(output, true, StandardCharsets.UTF_8)) {
      System.setOut(printStream);

      RecoverableWorkflowExample.run(new RecoverableWorkflowExample(new InMemoryCheckpointStore()));
    } finally {
      System.setOut(originalOut);
    }

    assertThat(output.toString(StandardCharsets.UTF_8))
        .contains("paused status=PAUSED node=review traceId=")
        .contains("completed status=COMPLETED traceId=")
        .contains("event=correction_requested")
        .contains("recovered status=COMPLETED draftEffects=2 qualityEffects=2");
  }

  @Test
  void recoverBeforeStartFailsClearlyForAc33() {
    var example = new RecoverableWorkflowExample(new InMemoryCheckpointStore());

    assertThatThrownBy(example::recover)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("start()");
  }
}
