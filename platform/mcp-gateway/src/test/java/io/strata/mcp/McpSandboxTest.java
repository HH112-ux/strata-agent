package io.strata.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class McpSandboxTest {

  @TempDir Path root;

  @Test
  void permitsRegisteredNetworkAccessForT066() {
    var endpoint = URI.create("https://mcp.example.test/tools");
    var session = sandbox(endpoint).open("catalog");

    session.requireNetwork(endpoint);
  }

  @Test
  void rejectsNetworkEscapeBeforeAccessForT067() {
    var endpoint = URI.create("https://mcp.example.test/tools");
    var session = sandbox(endpoint).open("catalog");

    assertThatThrownBy(() -> session.requireNetwork(URI.create("https://evil.example.test/data")))
        .isInstanceOf(McpSandboxException.class)
        .satisfies(
            error -> assertThat(((McpSandboxException) error).getReason()).contains("network"));
  }

  @Test
  void rejectsUnknownServerPolicyForT066() {
    assertThatThrownBy(() -> new McpSandbox().open("unknown"))
        .isInstanceOf(McpSandboxException.class)
        .hasMessageContaining("policy");
  }

  private McpSandbox sandbox(URI endpoint) {
    var sandbox = new McpSandbox();
    sandbox.registerPolicy(new McpSandboxPolicy("catalog", Set.of(endpoint), Set.of(root)));
    return sandbox;
  }
}
