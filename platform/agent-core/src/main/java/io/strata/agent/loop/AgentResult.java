package io.strata.agent.loop;

/**
 * Agent task outcome and budget usage.
 *
 * @param status terminal status
 * @param output final answer when available
 * @param traceId trace identifier
 * @param steps executed model/tool iterations
 * @param terminationReason machine-readable termination reason
 * @param usedTokens consumed tokens
 * @param usedCostUsd estimated cost
 * @author Caspian
 */
public record AgentResult(
    AgentStatus status,
    String output,
    String traceId,
    int steps,
    String terminationReason,
    long usedTokens,
    double usedCostUsd) {}
