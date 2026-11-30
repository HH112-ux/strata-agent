package io.strata.agent.api;

import java.time.Instant;

/**
 * In-memory task state for the prototype API.
 *
 * @param taskId task identifier
 * @param traceId trace identifier
 * @param status task status
 * @param output optional output
 * @param errorCode optional error code
 * @param createdAt creation time
 * @param updatedAt update time
 * @param durationMs execution duration
 * @author Caspian
 */
public record TaskRecord(
    String taskId,
    String traceId,
    String status,
    String output,
    String errorCode,
    Instant createdAt,
    Instant updatedAt,
    long durationMs) {}
