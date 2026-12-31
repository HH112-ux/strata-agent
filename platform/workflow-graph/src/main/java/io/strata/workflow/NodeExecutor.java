package io.strata.workflow;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Executes one task node in a workflow.
 *
 * @author Caspian
 */
@FunctionalInterface
public interface NodeExecutor {

  /**
   * Executes a task node.
   *
   * <p>Implementations with side effects MUST use {@link Context#idempotencyKey()} to suppress
   * duplicates when the same checkpoint is replayed after an interruption.
   *
   * @param context immutable node execution context
   * @return quality-gated node result
   * @throws Exception when node execution fails
   */
  NodeExecutor.Result execute(Context context) throws Exception;

  /**
   * Inputs supplied to a task node.
   *
   * @param instanceId workflow instance identifier
   * @param traceId workflow trace identifier
   * @param nodeId node identifier
   * @param attempt checkpoint-derived attempt number
   * @param idempotencyKey stable key for replayed node executions
   * @param state current workflow state
   * @param correction active correction, if this execution follows a rollback
   * @author Caspian
   */
  record Context(
      String instanceId,
      String traceId,
      String nodeId,
      int attempt,
      String idempotencyKey,
      Map<String, Object> state,
      WorkflowInstance.Correction correction) {

    /** Creates an immutable node context. */
    public Context {
      state = WorkflowJson.immutableMap(state);
    }

    /**
     * Returns a defensive immutable copy of the workflow state.
     *
     * @return current workflow state
     */
    @Override
    public Map<String, Object> state() {
      return WorkflowJson.immutableMap(state);
    }
  }

  /**
   * Quality-gated task node output.
   *
   * <p>A JSON {@code null} output is normalized to an empty map. Null values inside a non-null
   * output map are preserved.
   *
   * @param output node-specific JSON-compatible values
   * @param qualityStatus {@code pass} or {@code fail}
   * @param failureReason required when quality status is {@code fail}
   * @author Caspian
   */
  record Result(Map<String, Object> output, String qualityStatus, String failureReason) {

    private static final Set<String> RESERVED_KEYS = Set.of("quality_status", "failure_reason");

    /** Creates a validated node result. */
    public Result {
      if (output == null) {
        output = Map.of();
      }
      if (!"pass".equals(qualityStatus) && !"fail".equals(qualityStatus)) {
        throw new IllegalArgumentException("quality_status must be pass or fail");
      }
      if ("fail".equals(qualityStatus) && (failureReason == null || failureReason.isBlank())) {
        throw new IllegalArgumentException("failure_reason is required when quality_status=fail");
      }
      if (RESERVED_KEYS.stream().anyMatch(output::containsKey)) {
        throw new IllegalArgumentException("output must not contain reserved quality fields");
      }
      output = WorkflowJson.immutableMap(output);
    }

    /**
     * Returns a defensive immutable copy of the node output.
     *
     * @return node-specific output values
     */
    @Override
    public Map<String, Object> output() {
      return WorkflowJson.immutableMap(output);
    }

    /**
     * Creates a passing node result.
     *
     * @param output node-specific values
     * @return passing result
     */
    public static Result pass(Map<String, Object> output) {
      return new Result(output, "pass", null);
    }

    /**
     * Creates a failed node result.
     *
     * @param output node-specific values
     * @param failureReason quality failure reason
     * @return failed result
     */
    public static Result fail(Map<String, Object> output, String failureReason) {
      return new Result(output, "fail", failureReason);
    }

    /**
     * Returns the output including the required wire quality fields.
     *
     * @return immutable node output with {@code quality_status} and optional {@code failure_reason}
     */
    public Map<String, Object> values() {
      var values = new LinkedHashMap<String, Object>(output);
      values.put("quality_status", qualityStatus);
      if (failureReason != null) {
        values.put("failure_reason", failureReason);
      }
      return WorkflowJson.immutableMap(values);
    }
  }
}
