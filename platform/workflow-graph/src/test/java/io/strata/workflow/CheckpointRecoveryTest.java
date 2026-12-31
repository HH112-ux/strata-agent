package io.strata.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class CheckpointRecoveryTest {

  @Test
  void recoveryReusesTheIdempotencyKeyAndSkipsCommittedNodesForAc33() {
    var definition = new WorkflowDefinitionParser().parse(recoveryDefinition());
    var store = new InMemoryCheckpointStore();
    var committedEffects = new HashSet<String>();
    var interruptedKeys = new ArrayList<String>();
    var firstInvocations = new ArrayList<String>();
    var secondEffects = new HashSet<String>();
    var instanceId = new AtomicReference<String>();
    var first =
        new NodeExecutor() {
          @Override
          public NodeExecutor.Result execute(NodeExecutor.Context context) {
            instanceId.set(context.instanceId());
            firstInvocations.add(context.idempotencyKey());
            committedEffects.add(context.idempotencyKey());
            return NodeExecutor.Result.pass(Map.of("committed", true));
          }
        };
    var interruptingSecond =
        new NodeExecutor() {
          @Override
          public NodeExecutor.Result execute(NodeExecutor.Context context) {
            interruptedKeys.add(context.idempotencyKey());
            secondEffects.add(context.idempotencyKey());
            throw new SimulatedCrash();
          }
        };
    var engine = new WorkflowEngine(store, Map.of("first", first, "second", interruptingSecond));

    assertThatThrownBy(() -> engine.start(definition, Map.of())).isInstanceOf(SimulatedCrash.class);

    var interrupted = store.latest(instanceId.get()).orElseThrow();
    assertThat(interrupted.status()).isEqualTo(WorkflowInstance.Status.RUNNING);
    assertThat(interrupted.nextNodeId()).isEqualTo("second");
    assertThat(committedEffects).hasSize(1);

    var recoveredSecond =
        new NodeExecutor() {
          @Override
          public NodeExecutor.Result execute(NodeExecutor.Context context) {
            interruptedKeys.add(context.idempotencyKey());
            secondEffects.add(context.idempotencyKey());
            return NodeExecutor.Result.pass(Map.of("recovered", true));
          }
        };
    var recoveredEngine =
        new WorkflowEngine(store, Map.of("first", first, "second", recoveredSecond));

    var completed = recoveredEngine.recover(interrupted.instanceId());
    var completedAgain = recoveredEngine.recover(completed.instanceId());

    assertThat(completed.status()).isEqualTo(WorkflowInstance.Status.COMPLETED);
    assertThat(completed.state())
        .containsEntry("second", Map.of("recovered", true, "quality_status", "pass"));
    assertThat(firstInvocations).hasSize(1);
    assertThat(interruptedKeys).hasSize(2);
    assertThat(interruptedKeys.get(0)).isEqualTo(interruptedKeys.get(1));
    assertThat(secondEffects).hasSize(1);
    assertThat(completedAgain.sequence()).isEqualTo(completed.sequence());
    assertThat(store.history(completed.instanceId()))
        .extracting(WorkflowInstance::sequence)
        .isSorted();
  }

  @Test
  void checkpointSnapshotsAreImmutableForAc33() {
    var definition = new WorkflowDefinitionParser().parse(recoveryDefinition());
    var store = new InMemoryCheckpointStore();
    var engine =
        new WorkflowEngine(
            store,
            Map.of(
                "first", context -> NodeExecutor.Result.pass(Map.of("committed", true)),
                "second", context -> NodeExecutor.Result.pass(Map.of("done", true))));

    var instance = engine.start(definition, Map.of("input", "value"));
    var snapshot = store.latest(instance.instanceId()).orElseThrow();

    assertThatThrownBy(() -> snapshot.state().put("tampered", true))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThat(snapshot.state()).containsEntry("input", "value").doesNotContainKey("tampered");
  }

  private String recoveryDefinition() {
    return """
        {
          "name": "recovery-flow",
          "start_node": "first",
          "nodes": [
            {"id": "first", "type": "task"},
            {"id": "second", "type": "task"}
          ],
          "edges": [{"from": "first", "to": "second"}]
        }
        """;
  }

  private static final class SimulatedCrash extends Error {
    private SimulatedCrash() {
      super("Simulated process crash");
    }
  }
}
