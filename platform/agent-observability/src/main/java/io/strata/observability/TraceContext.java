package io.strata.observability;

import java.util.Optional;
import org.slf4j.MDC;

/**
 * Scoped trace identifier propagated through structured logging.
 *
 * @param traceId unique trace identifier
 * @author Caspian
 */
public record TraceContext(String traceId) {

  private static final String MDC_KEY = "traceId";

  /** Creates a validated trace context. */
  public TraceContext {
    if (traceId == null || traceId.isBlank()) {
      throw new IllegalArgumentException("traceId must not be blank");
    }
  }

  /**
   * Creates a new trace context.
   *
   * @param traceId unique trace identifier
   * @return trace context
   */
  public static TraceContext create(String traceId) {
    return new TraceContext(traceId);
  }

  /**
   * Returns the active trace identifier, if any.
   *
   * @return current trace identifier
   */
  public static Optional<String> current() {
    return Optional.ofNullable(MDC.get(MDC_KEY));
  }

  /**
   * Activates this trace in the current thread.
   *
   * @return scope that restores the previous MDC value
   */
  public Scope activate() {
    var previous = MDC.get(MDC_KEY);
    MDC.put(MDC_KEY, traceId);
    return new Scope(previous);
  }

  /** Restores the previous MDC trace value when closed. */
  public static final class Scope implements AutoCloseable {

    private final String previous;

    private Scope(String previous) {
      this.previous = previous;
    }

    @Override
    public void close() {
      if (previous == null) {
        MDC.remove(MDC_KEY);
      } else {
        MDC.put(MDC_KEY, previous);
      }
    }
  }
}
