package io.strata.framework.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

class SpringAiModelProviderTest {

  @Test
  void mapsRequestOptionsAndResponseUsage() {
    var delegate = new RecordingChatModel();
    var provider = new SpringAiModelProvider(delegate, "configured-model");

    var response =
        provider.chat(
            new ChatRequest("requested-model", "system policy", "user question", 0.2, 128));

    assertThat(delegate.prompt.getOptions())
        .isInstanceOf(org.springframework.ai.openai.OpenAiChatOptions.class);
    var options = (org.springframework.ai.openai.OpenAiChatOptions) delegate.prompt.getOptions();
    assertThat(options.getModel()).isEqualTo("requested-model");
    assertThat(options.getTemperature()).isEqualTo(0.2);
    assertThat(options.getMaxTokens()).isEqualTo(128);
    assertThat(delegate.prompt.getSystemMessage().getText()).isEqualTo("system policy");
    assertThat(delegate.prompt.getUserMessage().getText()).isEqualTo("user question");
    assertThat(response.content()).isEqualTo("assistant answer");
    assertThat(response.model()).isEqualTo("response-model");
    assertThat(response.inputTokens()).isEqualTo(11);
    assertThat(response.outputTokens()).isEqualTo(7);
    assertThat(response.provider()).isEqualTo("spring-ai");
  }

  private static final class RecordingChatModel implements ChatModel {

    private Prompt prompt;

    @Override
    public ChatResponse call(Prompt prompt) {
      this.prompt = prompt;
      var usage =
          new Usage() {
            @Override
            public Integer getPromptTokens() {
              return 11;
            }

            @Override
            public Integer getCompletionTokens() {
              return 7;
            }

            @Override
            public Object getNativeUsage() {
              return null;
            }
          };
      var metadata = ChatResponseMetadata.builder().model("response-model").usage(usage).build();
      return new ChatResponse(
          List.of(new Generation(new AssistantMessage("assistant answer"))), metadata);
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
      return Flux.just(call(prompt));
    }
  }
}
