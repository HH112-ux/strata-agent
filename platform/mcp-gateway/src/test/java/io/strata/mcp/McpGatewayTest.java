package io.strata.mcp;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.strata.agent.tool.ToolResult;
import io.strata.tool.ToolDefinition;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class McpGatewayTest {

  private static final URI ENDPOINT = URI.create("https://mcp.example.test/tools");

  @TempDir Path root;

  @Test
  void rejectsTransportRegistrationWhenAttestedVersionDiffersForT141() {
    var callers =
        new ConfiguredCallerRegistry(
            Map.of("reader-token", new ConfiguredCaller("reader", Set.of("read"))));
    var trust =
        new McpTrustRegistry()
            .register(
                new McpServerTrust(
                    "catalog", "1.0.0", Set.of("read"), Map.of("reader", Set.of("read"))));
    var sandbox = new McpSandbox();
    sandbox.registerPolicy(new McpSandboxPolicy("catalog", Set.of(ENDPOINT), Set.of(root)));

    try (var client =
        new McpToolClient(
            callers, trust, new FixedWindowRateLimiter(2), new InMemoryMcpAudit(), sandbox, 2)) {
      client.registerTool("catalog", definition("lookup", Set.of("read"), 1024));

      assertThatThrownBy(
              () ->
                  client.registerTransport(
                      "catalog",
                      ENDPOINT,
                      transport("2.0.0", call -> ToolResult.success("drifted"))))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("version");
    }
  }

  private static ToolDefinition definition(String name, Set<String> scopes, long maxOutputBytes) {
    return new ToolDefinition(
        name,
        name + " tool",
        Map.of("type", "object"),
        scopes,
        Duration.ofSeconds(1),
        maxOutputBytes,
        1);
  }

  private static McpTransport transport(String version, TransportInvocation invocation) {
    return new McpTransport() {
      @Override
      public String serverVersion() {
        return version;
      }

      @Override
      public ToolResult invoke(McpTransportCall call) throws Exception {
        return invocation.invoke(call);
      }
    };
  }

  @FunctionalInterface
  private interface TransportInvocation {
    ToolResult invoke(McpTransportCall call) throws Exception;
  }
}
