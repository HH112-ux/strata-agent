package io.strata.framework.model;

import com.openai.client.OpenAIClientImpl;
import com.openai.core.ClientOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.http.okhttp.SpringAiOpenAiHttpClient;

/**
 * Builds Spring AI providers for OpenAI-compatible endpoints.
 *
 * @author Caspian
 */
public final class SpringAiModelProviderFactory {

  /**
   * Creates a provider without performing a network request.
   *
   * @param config endpoint settings
   * @return configured provider
   */
  public SpringAiModelProvider create(OpenAiCompatibleConfig config) {
    var clientOptions =
        ClientOptions.builder()
            .httpClient(SpringAiOpenAiHttpClient.builder().timeout(config.timeout()).build())
            .baseUrl(config.baseUrl())
            .apiKey(config.apiKey())
            .timeout(config.timeout())
            .maxRetries(config.maxRetries())
            .build();
    var client = new OpenAIClientImpl(clientOptions);
    var options =
        OpenAiChatOptions.builder()
            .model(config.model())
            .baseUrl(config.baseUrl())
            .apiKey(config.apiKey())
            .timeout(config.timeout())
            .maxRetries(config.maxRetries())
            .build();
    var model = OpenAiChatModel.builder().openAiClient(client).options(options).build();
    return new SpringAiModelProvider(model, config.model(), client::close);
  }
}
