package io.strata.agent.tool;

import java.util.Map;
import java.util.Set;

/**
 * Tool invocation request with caller authority and trace context.
 *
 * @param toolName registered tool name
 * @param arguments tool arguments
 * @param callerScopes scopes granted to the caller
 * @param traceId trace identifier
 * @author Caspian
 */
public record ToolInput(
    String toolName, Map<String, Object> arguments, Set<String> callerScopes, String traceId) {

  /** Creates an immutable tool input. */
  public ToolInput {
    arguments = Map.copyOf(arguments);
    callerScopes = Set.copyOf(callerScopes);
  }
}
