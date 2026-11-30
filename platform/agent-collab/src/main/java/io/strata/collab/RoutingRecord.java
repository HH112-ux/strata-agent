package io.strata.collab;

import java.util.Objects;

/**
 * One authenticated routing record retained for trace inspection.
 *
 * <p>The package-private constructor ensures callers outside this package can obtain records only
 * from {@link MessageRouter} after authentication and routing.
 *
 * @author Caspian
 */
public final class RoutingRecord {

  private final AgentMessage message;
  private final RoutingResult result;

  RoutingRecord(AgentMessage message, RoutingResult result) {
    if (message == null || result == null) {
      throw new IllegalArgumentException("message and result must not be null");
    }
    this.message = message;
    this.result = result;
  }

  /**
   * Returns the authenticated routed message.
   *
   * @return routed message
   */
  public AgentMessage message() {
    return message;
  }

  /**
   * Returns the routing outcome.
   *
   * @return routing outcome
   */
  public RoutingResult result() {
    return result;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof RoutingRecord record
        && message.equals(record.message)
        && result.equals(record.result);
  }

  @Override
  public int hashCode() {
    return Objects.hash(message, result);
  }

  @Override
  public String toString() {
    return "RoutingRecord[message=" + message + ", result=" + result + "]";
  }
}
