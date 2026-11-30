package io.strata.tool;

import io.strata.agent.tool.ToolInput;
import io.strata.agent.tool.ToolResult;

/**
 * Executes a registered tool without exposing shell or process APIs.
 *
 * @author Caspian
 */
public interface ToolHandler {

  /**
   * Handles a tool invocation.
   *
   * @param input validated tool input
   * @return tool result
   */
  ToolResult handle(ToolInput input);
}
