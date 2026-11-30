package io.strata.example.mcpgateway;

import io.strata.agent.tool.ToolResult;
import io.strata.mcp.ConfiguredCaller;
import io.strata.mcp.ConfiguredCallerRegistry;
import io.strata.mcp.FixedWindowRateLimiter;
import io.strata.mcp.InMemoryMcpAudit;
import io.strata.mcp.McpAuditRecord;
import io.strata.mcp.McpInvocation;
import io.strata.mcp.McpInvocationResult;
import io.strata.mcp.McpSandbox;
import io.strata.mcp.McpSandboxPolicy;
import io.strata.mcp.McpServerTrust;
import io.strata.mcp.McpToolClient;
import io.strata.mcp.McpTransport;
import io.strata.mcp.McpTransportCall;
import io.strata.mcp.McpTrustRegistry;
import io.strata.tool.ToolDefinition;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Demonstrates MCP success, permission denial, rate limiting, sandboxing, and audit.
 *
 * @author Caspian
 */
public final class McpGatewayExample {

  private static final URI ENDPOINT = URI.create("https://mcp.example.test/tools");

  /** Creates the deterministic MCP gateway example. */
  public McpGatewayExample() {}

  /**
   * Runs the deterministic MCP gateway demonstration.
   *
   * @return invocation outcomes and audit records
   */
  public Result run() {
    var callers =
        new ConfiguredCallerRegistry(
            Map.of(
                "reader-token", new ConfiguredCaller("reader", Set.of("read")),
                "guest-token", new ConfiguredCaller("guest", Set.of()),
                "sandbox-token", new ConfiguredCaller("sandbox", Set.of("read"))));
    var trust =
        new McpTrustRegistry()
            .register(
                new McpServerTrust(
                    "catalog",
                    "1.0.0",
                    Set.of("read"),
                    Map.of("reader", Set.of("read"), "sandbox", Set.of("read"))));
    var audit = new InMemoryMcpAudit();
    var sandbox = new McpSandbox();
    sandbox.registerPolicy(
        new McpSandboxPolicy(
            "catalog", Set.of(ENDPOINT), Set.of(Path.of(".").toAbsolutePath().normalize())));

    try (var client =
        new McpToolClient(callers, trust, new FixedWindowRateLimiter(1), audit, sandbox, 2)) {
      client.registerTransport(
          "catalog",
          ENDPOINT,
          new McpTransport() {
            @Override
            public String serverVersion() {
              return "1.0.0";
            }

            @Override
            public ToolResult invoke(McpTransportCall call) {
              call.sandbox().requireNetwork(call.endpoint());
              if (call.toolName().equals("escape")) {
                call.sandbox().requireNetwork(URI.create("https://evil.example.test/data"));
              }
              return ToolResult.success("catalog-result");
            }
          });
      client.registerTool("catalog", definition("lookup"));
      client.registerTool("catalog", definition("escape"));

      var invocations =
          List.of(
              client.invoke(invocation(callers, "reader-token", "lookup", "e03-ok")),
              client.invoke(invocation(callers, "reader-token", "lookup", "e03-rate")),
              client.invoke(invocation(callers, "guest-token", "lookup", "e03-denied")),
              client.invoke(invocation(callers, "sandbox-token", "escape", "e03-sandbox")));
      return new Result(invocations, audit.records());
    }
  }

  private static ToolDefinition definition(String name) {
    return new ToolDefinition(
        name,
        name + " tool",
        Map.of("type", "object"),
        Set.of("read"),
        Duration.ofSeconds(1),
        1024,
        1);
  }

  private static McpInvocation invocation(
      ConfiguredCallerRegistry authenticator, String credential, String toolName, String traceId) {
    var caller = authenticator.authenticate(credential).orElseThrow();
    return new McpInvocation(caller, "catalog", toolName, Map.of("query", "strata"), traceId);
  }

  /**
   * Runs the example.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    var result = new McpGatewayExample().run();
    result
        .invocations()
        .forEach(
            invocation ->
                System.out.println(
                    "status="
                        + invocation.status()
                        + " traceId="
                        + invocation.traceId()
                        + " error="
                        + invocation.errorCode()
                        + " retryAfter="
                        + invocation.retryAfterSeconds()
                        + " output="
                        + invocation.output()));
    System.out.println("auditRecords=" + result.auditRecords().size());
  }

  /**
   * Immutable E03 demonstration output.
   *
   * @param invocations ordered invocation outcomes
   * @param auditRecords audit records produced by the demonstration
   * @author Caspian
   */
  public record Result(List<McpInvocationResult> invocations, List<McpAuditRecord> auditRecords) {

    /** Creates an immutable result snapshot. */
    public Result {
      invocations = List.copyOf(invocations);
      auditRecords = List.copyOf(auditRecords);
    }
  }
}
