package io.strata.mcp;

import java.io.IOException;
import java.net.URI;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SecureDirectoryStream;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.Set;

/**
 * Capability guard that trusted transports must use before resource or network access.
 *
 * <p>This is a cooperative check, not operating-system isolation.
 *
 * @author Caspian
 */
public final class McpSandboxSession {

  private final McpSandboxPolicy policy;
  private final Map<Path, Path> pinnedRoots;

  McpSandboxSession(McpSandboxPolicy policy, Map<Path, Path> pinnedRoots) {
    this.policy = policy;
    this.pinnedRoots = pinnedRoots;
  }

  /**
   * Requires an exact registered network endpoint.
   *
   * @param endpoint endpoint to access
   * @throws McpSandboxException when the endpoint is outside the policy
   */
  public void requireNetwork(URI endpoint) {
    if (endpoint == null || !policy.allowedEndpoints().contains(endpoint.normalize())) {
      throw new McpSandboxException("network endpoint is outside the registered boundary");
    }
  }

  /**
   * Opens a resource under a registered root and returns its already-authorized channel.
   *
   * <p>Transports must use the returned handle instead of reopening the original path. Traversal is
   * descriptor-relative and rejects symbolic links in every component below the registered root, so
   * replacing an ancestor after validation cannot redirect the open. Filesystems without secure
   * directory streams fail closed.
   *
   * @param resource resource path to open
   * @return handle owning the authorized open channel
   * @throws McpSandboxException when the path cannot be resolved or opened inside the policy
   */
  public McpResourceHandle openResource(Path resource) {
    if (resource == null) {
      throw new McpSandboxException("resource path is outside the registered boundary");
    }
    Path normalized = resource.toAbsolutePath().normalize();
    for (Path root : policy.resourceRoots()) {
      try {
        var pinnedRoot = pinnedRoots.get(root);
        if (pinnedRoot == null) {
          continue;
        }
        var handle = openWithinRoot(root, pinnedRoot, normalized);
        if (handle != null) {
          return handle;
        }
      } catch (IOException | RuntimeException e) {
        // Try another registered root; all failures use the same non-sensitive response.
      }
    }
    throw new McpSandboxException("resource path is outside the registered boundary");
  }

  private McpResourceHandle openWithinRoot(Path configuredRoot, Path pinnedRoot, Path resource)
      throws IOException {
    Path candidate = resource;
    while (candidate != null) {
      Path realCandidate;
      try {
        realCandidate = candidate.toRealPath();
      } catch (IOException e) {
        candidate = candidate.getParent();
        continue;
      }
      if ((candidate.equals(configuredRoot) || candidate.equals(pinnedRoot))
          && realCandidate.equals(pinnedRoot)) {
        Path relative = candidate.relativize(resource);
        if (relative.getNameCount() == 0) {
          return null;
        }
        return openRelative(pinnedRoot, relative);
      }
      candidate = candidate.getParent();
    }
    return null;
  }

  private static McpResourceHandle openRelative(Path root, Path relative) throws IOException {
    Path filesystemRoot = root.getRoot();
    if (filesystemRoot == null) {
      throw new IOException("resource root is not absolute");
    }
    SecureDirectoryStream<Path> current = openDirectory(filesystemRoot);
    Path fullPath = root.resolve(relative);
    try {
      for (int index = 0; index < fullPath.getNameCount() - 1; index++) {
        SecureDirectoryStream<Path> next = openDirectory(current, fullPath.getName(index));
        current.close();
        current = next;
      }
      SeekableByteChannel channel =
          current.newByteChannel(
              fullPath.getFileName(), Set.of(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS));
      return new McpResourceHandle(channel);
    } finally {
      current.close();
    }
  }

  private static SecureDirectoryStream<Path> openDirectory(Path root) throws IOException {
    DirectoryStream<Path> stream = Files.newDirectoryStream(root);
    if (stream instanceof SecureDirectoryStream<Path> secure) {
      return secure;
    }
    stream.close();
    throw new IOException("secure directory stream is unavailable");
  }

  private static SecureDirectoryStream<Path> openDirectory(
      SecureDirectoryStream<Path> parent, Path name) throws IOException {
    return parent.newDirectoryStream(name, LinkOption.NOFOLLOW_LINKS);
  }
}
