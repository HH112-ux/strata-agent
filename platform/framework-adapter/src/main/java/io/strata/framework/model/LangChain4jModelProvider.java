package io.strata.framework.model;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import java.util.ArrayList;

/**
 * LangChain4j adapter used only as a model-provider comparison implementation.
 *
 * @author Caspian
 */
public final class LangChain4jModelProvider implements ModelProvider {

  private final ChatModel delegate;
  private final String defaultModel;

  /**
   * Creates a LangChain4j-backed provider.
   *
   * @param delegate LangChain4j chat model
   * @param defaultModel fallback model identifier
   */
  public LangChain4jModelProvider(ChatModel delegate, String defaultModel) {
    if (delegate == null) {
      throw new IllegalArgumentException("delegate must not be null");
    }
    this.delegate = delegate;
    this.defaultModel = defaultModel;
  }

  /**
   * Builds an OpenAI-compatible LangChain4j provider without calling the network.
   *
   * @param config endpoint settings
   * @return configured provider
   */
  public static LangChain4jModelProvider fromOpenAiCompatibleConfig(OpenAiCompatibleConfig config) {
    var model =
        OpenAiChatModel.builder()
            .baseUrl(config.baseUrl())
            .apiKey(config.apiKey())
            .modelName(config.model())
            .timeout(config.timeout())
            .maxRetries(config.maxRetries())
            .build();
    return new LangChain4jModelProvider(model, config.model());
  }

  @Override
  public ChatResponse chat(ChatRequest request) {
    var messages = new ArrayList<dev.langchain4j.data.message.ChatMessage>();
    if (request.systemPrompt() != null && !request.systemPrompt().isBlank()) {
      messages.add(new dev.langchain4j.data.message.SystemMessage(request.systemPrompt()));
    }
    messages.add(new dev.langchain4j.data.message.UserMessage(request.userMessage()));
    var langRequest =
        dev.langchain4j.model.chat.request.ChatRequest.builder()
            .messages(messages)
            .modelName(request.model() == null ? defaultModel : request.model())
            .temperature(request.temperature())
            .maxOutputTokens(request.maxTokens())
            .build();
    var response = delegate.chat(langRequest);
    var usage = response.tokenUsage();
    return new ChatResponse(
        response.aiMessage().text(),
        response.modelName() == null ? defaultModel : response.modelName(),
        usage == null || usage.inputTokenCount() == null ? 0 : usage.inputTokenCount(),
        usage == null || usage.outputTokenCount() == null ? 0 : usage.outputTokenCount(),
        "langchain4j");
  }
}
