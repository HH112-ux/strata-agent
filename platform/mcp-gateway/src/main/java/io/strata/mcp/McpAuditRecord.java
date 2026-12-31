package io.strata.mcp;

/**
 * Audit record for one MCP gateway invocation.
 *
 * @param traceId trace identifier
 * @param callerId authenticated caller identifier
 * @param serverName MCP server name
 * @param toolName requested tool name
 * @param argumentSummary non-sensitive argument names and types
 * @param status terminal gateway status
 * @param durationMillis end-to-end gateway duration
 * @param errorCode stable error code, or null on success
 * @param sandboxReason sandbox interception reason, or null
 * @author Caspian
 */
public record McpAuditRecord(
    String traceId,
    String callerId,
    String serverName,
    String toolName,
    String argumentSummary,
    String status,
    long durationMillis,
    String errorCode,
    String sandboxReason) {}
