package io.strata.agent.api;

import java.time.Instant;

/**
 * Task status response.
 *
 * @param taskId task identifier
 * @param traceId trace identifier
 * @param status task status
 * @param output optional final output
 * @param error optional error detail
 * @param createdAt creation time
 * @param updatedAt last update time
 * @author Caspian
 */
public record TaskView(
    String taskId,
    String traceId,
    String status,
    String output,
    ErrorView error,
    Instant createdAt,
    Instant updatedAt) {}
