package io.strata.tool;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry of tools explicitly allowed to execute.
 *
 * @author Caspian
 */
public final class ToolRegistry {

  private final Map<String, RegisteredTool> tools = new ConcurrentHashMap<>();

  /**
   * Registers a tool and its handler.
   *
   * @param definition tool policy
   * @param handler tool implementation
   */
  public void register(ToolDefinition definition, ToolHandler handler) {
    if (handler == null) {
      throw new IllegalArgumentException("handler must not be null");
    }
    tools.put(definition.name(), new RegisteredTool(definition, handler));
  }

  /**
   * Finds a registered tool.
   *
   * @param name tool name
   * @return registered tool or null
   */
  public RegisteredTool find(String name) {
    return tools.get(name);
  }

  /**
   * Lists registered definitions.
   *
   * @return immutable definitions
   */
  public List<ToolDefinition> definitions() {
    return tools.values().stream().map(RegisteredTool::definition).toList();
  }

  /**
   * Registered tool definition and handler.
   *
   * @param definition tool policy
   * @param handler tool implementation
   */
  public record RegisteredTool(ToolDefinition definition, ToolHandler handler) {}
}
