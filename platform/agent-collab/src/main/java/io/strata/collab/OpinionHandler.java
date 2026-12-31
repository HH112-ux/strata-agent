package io.strata.collab;

/**
 * Role-specific agent execution port that returns consensus metadata.
 *
 * @author Caspian
 */
@FunctionalInterface
public interface OpinionHandler {

  /**
   * Handles one authenticated message and returns its complete agent output.
   *
   * @param message routed message
   * @return agent result with confidence and evidence fields
   * @throws Exception when the agent cannot complete
   */
  AgentOutput handle(AgentMessage message) throws Exception;
}
