package io.strata.framework.model;

/**
 * Normalized model response used by all provider adapters.
 *
 * @param content assistant text
 * @param model resolved model identifier
 * @param inputTokens prompt token usage
 * @param outputTokens completion token usage
 * @param provider provider implementation name
 * @author Caspian
 */
public record ChatResponse(
    String content, String model, int inputTokens, int outputTokens, String provider) {}
