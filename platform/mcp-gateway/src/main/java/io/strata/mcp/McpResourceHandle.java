package io.strata.mcp;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;

/**
 * Owns an already-opened resource channel authorized by an MCP sandbox session.
 *
 * <p>Transports must read through this handle instead of reopening the original path. Closing the
 * handle releases the channel.
 *
 * @author Caspian
 */
public final class McpResourceHandle implements AutoCloseable {

  private final SeekableByteChannel channel;

  McpResourceHandle(SeekableByteChannel channel) {
    this.channel = channel;
  }

  /**
   * Opens an input stream over the authorized resource channel.
   *
   * @return stream bound to the checked resource
   */
  public InputStream inputStream() {
    return Channels.newInputStream(channel);
  }

  /**
   * Closes the authorized resource channel.
   *
   * @throws IOException when the channel cannot be closed
   */
  @Override
  public void close() throws IOException {
    channel.close();
  }
}
