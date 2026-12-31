package io.strata.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class WorkflowBranchExecutionTest {

  private final WorkflowDefinitionParser parser = new WorkflowDefinitionParser();

  @Test
  void executesTheFirstMatchingConditionalBranchForAc31() {
    var definition = parser.parse(branchDefinition());
    var engine = new WorkflowEngine(new InMemoryCheckpointStore(), handlers("yes"));

    var instance = engine.start(definition, Map.of("choice", "yes"));

    assertThat(instance.status()).isEqualTo(WorkflowInstance.Status.COMPLETED);
    assertThat(instance.state()).containsKey("yes").doesNotContainKeys("no", "fallback");
    assertThat(instance.events())
        .anyMatch(
            event ->
                event.type().equals("branch_selected") && event.details().get("to").equals("yes"));
  }

  @Test
  void executesTheFalseBranchWhenTheConditionDoesNotMatchForAc31() {
    var definition = parser.parse(branchDefinition());
    var engine = new WorkflowEngine(new InMemoryCheckpointStore(), handlers("no"));

    var instance = engine.start(definition, Map.of("choice", "no"));

    assertThat(instance.state()).containsKey("no").doesNotContainKeys("yes", "fallback");
  }

  @Test
  void executesTheDefaultBranchWhenNoConditionMatchesForAc31() {
    var definition = parser.parse(branchDefinition());
    var engine = new WorkflowEngine(new InMemoryCheckpointStore(), handlers("fallback"));

    var instance = engine.start(definition, Map.of("choice", "other"));

    assertThat(instance.state()).containsKey("fallback").doesNotContainKeys("yes", "no");
  }

  @Test
  void preservesExecutedNodeStateAndTraceWhenNoBranchMatchesForAc31() {
    var definition = parser.parse(noDefaultBranchDefinition());
    var observedTrace = new AtomicReference<String>();
    var engine =
        new WorkflowEngine(
            new InMemoryCheckpointStore(),
            Map.of(
                "route",
                context -> {
                  observedTrace.set(context.traceId());
                  return NodeExecutor.Result.pass(Map.of("selected", "other"));
                }));

    var failed = engine.start(definition, Map.of("choice", "other"));

    assertThat(failed.status()).isEqualTo(WorkflowInstance.Status.FAILED);
    assertThat(failed.traceId()).isEqualTo(observedTrace.get());
    assertThat(failed.state())
        .containsEntry("route", Map.of("selected", "other", "quality_status", "pass"));
    assertThat(failed.executedNodeIds()).containsExactly("route");
    assertThat(failed.events())
        .extracting(WorkflowInstance.Event::type)
        .containsExactly("workflow_started", "node_executed", "branch_not_matched");
  }

  private Map<String, NodeExecutor> handlers(String selected) {
    var result = NodeExecutor.Result.pass(Map.of("selected", selected));
    return Map.of(
        "route",
            context -> NodeExecutor.Result.pass(Map.of("selected", context.state().get("choice"))),
        "yes", context -> result,
        "no", context -> result,
        "fallback", context -> result);
  }

  private String noDefaultBranchDefinition() {
    return """
        {
          "name": "no-default-branch-flow",
          "start_node": "route",
          "nodes": [
            {"id": "route", "type": "task"},
            {"id": "yes", "type": "task"}
          ],
          "edges": [
            {"from": "route", "to": "yes",
             "condition": {"path": "$.route.selected", "equals": "yes"}}
          ]
        }
        """;
  }

  private String branchDefinition() {
    return """
        {
          "name": "branch-flow",
          "start_node": "route",
          "nodes": [
            {"id": "route", "type": "task"},
            {"id": "yes", "type": "task"},
            {"id": "no", "type": "task"},
            {"id": "fallback", "type": "task"}
          ],
          "edges": [
            {"from": "route", "to": "yes",
             "condition": {"path": "$.route.selected", "equals": "yes"}},
            {"from": "route", "to": "no",
             "condition": {"path": "$.route.selected", "equals": "no"}},
            {"from": "route", "to": "fallback"}
          ]
        }
        """;
  }
}
