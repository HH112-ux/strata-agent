package io.strata.agent.api;

/**
 * Task submission request.
 *
 * @param input task input
 * @param model optional model identifier
 * @param metadata optional caller metadata
 * @author Caspian
 */
public record TaskSubmission(String input, String model, Object metadata) {}
