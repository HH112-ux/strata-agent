package io.strata.observability;

import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Emits deterministic key-value logs with trace context and redaction.
 *
 * @author Caspian
 */
public final class StructuredLogger {

  private final Logger delegate;
  private final LogRedactor redactor;

  /**
   * Creates a structured logger.
   *
   * @param type source class
   */
  public StructuredLogger(Class<?> type) {
    this.delegate = LoggerFactory.getLogger(type);
    this.redactor = new LogRedactor();
  }

  /**
   * Logs an informational event.
   *
   * @param event event name
   * @param fields structured fields
   */
  public void info(String event, Map<String, Object> fields) {
    delegate.info(format(event, fields));
  }

  /**
   * Logs a warning event.
   *
   * @param event event name
   * @param fields structured fields
   */
  public void warn(String event, Map<String, Object> fields) {
    delegate.warn(format(event, fields));
  }

  /**
   * Logs an error event.
   *
   * @param event event name
   * @param fields structured fields
   */
  public void error(String event, Map<String, Object> fields) {
    delegate.error(format(event, fields));
  }

  private String format(String event, Map<String, Object> fields) {
    var values = new TreeMap<String, Object>();
    values.put("traceId", TraceContext.current().orElse("none"));
    values.put("event", event);
    values.putAll(fields);
    var message = new StringBuilder();
    values.forEach(
        (key, value) -> {
          if (!message.isEmpty()) {
            message.append(' ');
          }
          message.append(key).append('=').append(value);
        });
    return redactor.redact(message.toString());
  }
}
