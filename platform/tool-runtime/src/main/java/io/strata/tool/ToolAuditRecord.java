package io.strata.tool;

/**
 * Audit record for one tool invocation.
 *
 * @param traceId trace identifier
 * @param tool tool name
 * @param status outcome status
 * @param durationMillis execution duration
 * @param argumentSummary non-sensitive argument keys
 * @param errorCode stable error code or null
 * @author Caspian
 */
public record ToolAuditRecord(
    String traceId,
    String tool,
    String status,
    long durationMillis,
    String argumentSummary,
    String errorCode) {}
