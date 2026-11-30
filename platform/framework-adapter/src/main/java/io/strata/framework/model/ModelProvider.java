package io.strata.framework.model;

/**
 * Provider-neutral chat model port.
 *
 * @author Caspian
 */
public interface ModelProvider extends AutoCloseable {

  /**
   * Invokes the configured model.
   *
   * @param request normalized request
   * @return normalized response
   */
  ChatResponse chat(ChatRequest request);

  /** Closes provider resources. */
  @Override
  default void close() {}
}
