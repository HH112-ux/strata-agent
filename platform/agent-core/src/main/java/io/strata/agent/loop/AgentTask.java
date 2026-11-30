package io.strata.agent.loop;

import java.util.Set;

/**
 * Agent task execution policy.
 *
 * @param input user task
 * @param model model identifier
 * @param maxSteps maximum model/tool iterations
 * @param maxTokens total token budget
 * @param maxCostUsd total cost budget
 * @param costPerTokenUsd estimated cost per token
 * @param callerScopes scopes available to tool calls
 * @author Caspian
 */
public record AgentTask(
    String input,
    String model,
    int maxSteps,
    long maxTokens,
    double maxCostUsd,
    double costPerTokenUsd,
    Set<String> callerScopes) {

  /** Creates a validated task policy. */
  public AgentTask {
    if (input == null || input.isBlank()) {
      throw new IllegalArgumentException("input must not be blank");
    }
    if (maxSteps <= 0 || maxTokens <= 0 || maxCostUsd <= 0 || costPerTokenUsd < 0) {
      throw new IllegalArgumentException("task limits must be positive");
    }
    callerScopes = Set.copyOf(callerScopes);
  }
}
