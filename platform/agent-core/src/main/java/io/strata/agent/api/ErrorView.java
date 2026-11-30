package io.strata.agent.api;

/**
 * API error response.
 *
 * @param code domain error code
 * @param message safe error message
 * @param traceId trace identifier
 * @author Caspian
 */
public record ErrorView(String code, String message, String traceId) {}
