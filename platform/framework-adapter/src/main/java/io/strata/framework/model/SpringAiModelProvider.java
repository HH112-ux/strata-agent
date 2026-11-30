package io.strata.framework.model;

import java.util.ArrayList;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;

/**
 * Spring AI adapter for OpenAI-compatible chat models.
 *
 * @author Caspian
 */
public final class SpringAiModelProvider implements ModelProvider {

  private final ChatModel delegate;
  private final String defaultModel;
  private final Runnable closeable;

  /**
   * Creates a Spring AI-backed provider.
   *
   * @param delegate Spring AI chat model
   * @param defaultModel model used when the request does not specify one
   */
  public SpringAiModelProvider(ChatModel delegate, String defaultModel) {
    this(delegate, defaultModel, () -> {});
  }

  /**
   * Creates a Spring AI-backed provider with closeable resources.
   *
   * @param delegate Spring AI chat model
   * @param defaultModel model used when the request does not specify one
   * @param closeable resource cleanup action
   */
  public SpringAiModelProvider(ChatModel delegate, String defaultModel, Runnable closeable) {
    if (delegate == null) {
      throw new IllegalArgumentException("delegate must not be null");
    }
    this.delegate = delegate;
    this.defaultModel = defaultModel;
    this.closeable = closeable;
  }

  @Override
  public ChatResponse chat(ChatRequest request) {
    var messages = new ArrayList<org.springframework.ai.chat.messages.Message>();
    if (request.systemPrompt() != null && !request.systemPrompt().isBlank()) {
      messages.add(new SystemMessage(request.systemPrompt()));
    }
    messages.add(new UserMessage(request.userMessage()));
    var options =
        OpenAiChatOptions.builder()
            .model(request.model() == null ? defaultModel : request.model())
            .temperature(request.temperature())
            .maxTokens(request.maxTokens())
            .build();
    var response = delegate.call(new Prompt(messages, options));
    var metadata = response.getMetadata();
    var usage = metadata == null ? null : metadata.getUsage();
    return new ChatResponse(
        response.getResult().getOutput().getText(),
        metadata == null || metadata.getModel() == null ? defaultModel : metadata.getModel(),
        usage == null || usage.getPromptTokens() == null ? 0 : usage.getPromptTokens(),
        usage == null || usage.getCompletionTokens() == null ? 0 : usage.getCompletionTokens(),
        "spring-ai");
  }

  @Override
  public void close() {
    closeable.run();
  }
}
