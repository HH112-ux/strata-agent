package io.strata.agent.tool;

/**
 * Agent-core port for controlled tool execution.
 *
 * @author Caspian
 */
public interface ToolExecutor extends AutoCloseable {

  /**
   * Executes a registered tool under the runtime policy.
   *
   * @param input tool input
   * @return tool result
   */
  ToolResult execute(ToolInput input);
}
