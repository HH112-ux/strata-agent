package io.strata.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class McpSandboxTest {

  @TempDir Path root;

  @TempDir Path outside;

  @Test
  void permitsRegisteredNetworkAndResourceAccessForT066() throws IOException {
    var endpoint = URI.create("https://mcp.example.test/tools");
    var sandbox = sandbox(endpoint);
    Files.writeString(root.resolve("report.txt"), "report-data");

    var session = sandbox.open("catalog");

    session.requireNetwork(endpoint);
    try (var resource = session.openResource(root.resolve("report.txt"))) {
      assertThat(new String(resource.inputStream().readAllBytes(), StandardCharsets.UTF_8))
          .isEqualTo("report-data");
    }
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
  void rejectsResourceEscapeBeforeAccessForT067() throws IOException {
    var endpoint = URI.create("https://mcp.example.test/tools");
    var session = sandbox(endpoint).open("catalog");
    var outsideFile = outside.resolve("secret.txt");
    Files.writeString(outsideFile, "outside-secret");
    var traversal = root.resolve("..").resolve(outside.getFileName()).normalize();

    assertThatThrownBy(() -> session.openResource(traversal))
        .isInstanceOf(McpSandboxException.class)
        .satisfies(
            error -> assertThat(((McpSandboxException) error).getReason()).contains("resource"));
  }

  @Test
  void rejectsSymbolicLinkEscapeBeforeAccessForT067() throws IOException {
    var endpoint = URI.create("https://mcp.example.test/tools");
    var session = sandbox(endpoint).open("catalog");
    var outsideFile = outside.resolve("secret.txt");
    Files.writeString(outsideFile, "outside-secret");
    var link = Files.createSymbolicLink(root.resolve("link"), outside);

    try {
      assertThatThrownBy(
              () -> {
                try (var resource = session.openResource(link.resolve("secret.txt"))) {
                  resource.inputStream().read();
                }
              })
          .isInstanceOf(McpSandboxException.class)
          .satisfies(
              error -> assertThat(((McpSandboxException) error).getReason()).contains("resource"));
    } finally {
      Files.deleteIfExists(link);
    }
  }

  @Test
  void rejectsSymbolicLinkAncestorEvenWhenTargetRemainsInsideRootForT067() throws IOException {
    var endpoint = URI.create("https://mcp.example.test/tools");
    var session = sandbox(endpoint).open("catalog");
    var realDirectory = Files.createDirectory(root.resolve("real"));
    Files.writeString(realDirectory.resolve("report.txt"), "report-data");
    var link = Files.createSymbolicLink(root.resolve("link"), realDirectory);

    assertThatThrownBy(() -> session.openResource(link.resolve("report.txt")))
        .isInstanceOf(McpSandboxException.class)
        .satisfies(
            error -> assertThat(((McpSandboxException) error).getReason()).contains("resource"));
  }

  @Test
  void rejectsConfiguredRootReplacementWithSymbolicLinkForT067() throws IOException {
    var endpoint = URI.create("https://mcp.example.test/tools");
    var registeredRoot = Files.createDirectory(root.resolve("registered"));
    var sandbox = new McpSandbox();
    sandbox.registerPolicy(
        new McpSandboxPolicy("catalog", Set.of(endpoint), Set.of(registeredRoot)));
    var session = sandbox.open("catalog");
    Files.writeString(outside.resolve("secret.txt"), "outside-secret");
    Files.delete(registeredRoot);
    Files.createSymbolicLink(registeredRoot, outside);

    assertThatThrownBy(() -> session.openResource(registeredRoot.resolve("secret.txt")))
        .isInstanceOf(McpSandboxException.class)
        .satisfies(
            error -> assertThat(((McpSandboxException) error).getReason()).contains("resource"));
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
