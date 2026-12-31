package io.strata.collab;

import io.strata.agent.loop.AgentResult;

/**
 * Role-specific agent execution port.
 *
 * @author Caspian
 */
@FunctionalInterface
public interface AgentHandler {

  /**
   * Handles one authenticated message.
   *
   * @param message routed message
   * @return agent outcome
   * @throws Exception when the agent cannot complete
   */
  AgentResult handle(AgentMessage message) throws Exception;
}
