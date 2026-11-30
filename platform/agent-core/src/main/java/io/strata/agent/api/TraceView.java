package io.strata.agent.api;

import java.util.List;

/**
 * Trace query response.
 *
 * @param taskId task identifier
 * @param traceId trace identifier
 * @param spans ordered trace spans
 * @author Caspian
 */
public record TraceView(String taskId, String traceId, List<TraceSpan> spans) {

  /** Creates an immutable trace view. */
  public TraceView {
    spans = List.copyOf(spans);
  }

  /**
   * One trace span.
   *
   * @param spanId span identifier
   * @param parentSpanId parent span identifier
   * @param name span name
   * @param status span status
   * @param startedAt start time
   * @param durationMs duration
   */
  public record TraceSpan(
      String spanId,
      String parentSpanId,
      String name,
      String status,
      java.time.Instant startedAt,
      long durationMs) {}
}
