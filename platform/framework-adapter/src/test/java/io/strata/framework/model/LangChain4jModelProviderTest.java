package io.strata.framework.model;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

class LangChain4jModelProviderTest {

  @Test
  void mapsRequestAndMatchesSpringAiOutput() {
    var langChain4j = new RecordingLangChain4jModel();
    var springAi = new RecordingSpringAiModel();
    var request = new ChatRequest("model-x", "system", "hello", 0.3, 64);

    var actual = new LangChain4jModelProvider(langChain4j, "model-x").chat(request);
    var expected = new SpringAiModelProvider(springAi, "model-x").chat(request);

    assertThat(langChain4j.request.messages())
        .extracting(Object::getClass)
        .containsExactly(SystemMessage.class, UserMessage.class);
    assertThat(langChain4j.request.modelName()).isEqualTo("model-x");
    assertThat(langChain4j.request.temperature()).isEqualTo(0.3);
    assertThat(langChain4j.request.maxOutputTokens()).isEqualTo(64);
    assertThat(actual.content()).isEqualTo(expected.content());
    assertThat(actual.model()).isEqualTo(expected.model());
    assertThat(actual.inputTokens()).isEqualTo(expected.inputTokens());
    assertThat(actual.outputTokens()).isEqualTo(expected.outputTokens());
    assertThat(actual.provider()).isEqualTo("langchain4j");
  }

  private static final class RecordingLangChain4jModel implements ChatModel {

    private dev.langchain4j.model.chat.request.ChatRequest request;

    @Override
    public ChatResponse doChat(dev.langchain4j.model.chat.request.ChatRequest request) {
      this.request = request;
      return ChatResponse.builder()
          .aiMessage(AiMessage.from("same answer"))
          .modelName("model-x")
          .tokenUsage(new TokenUsage(5, 3))
          .build();
    }
  }

  private static final class RecordingSpringAiModel
      implements org.springframework.ai.chat.model.ChatModel {

    private Prompt prompt;

    @Override
    public org.springframework.ai.chat.model.ChatResponse call(Prompt prompt) {
      this.prompt = prompt;
      var usage =
          new Usage() {
            @Override
            public Integer getPromptTokens() {
              return 5;
            }

            @Override
            public Integer getCompletionTokens() {
              return 3;
            }

            @Override
            public Object getNativeUsage() {
              return null;
            }
          };
      var metadata = ChatResponseMetadata.builder().model("model-x").usage(usage).build();
      return new org.springframework.ai.chat.model.ChatResponse(
          List.of(
              new org.springframework.ai.chat.model.Generation(
                  new AssistantMessage("same answer"))),
          metadata);
    }

    @Override
    public Flux<org.springframework.ai.chat.model.ChatResponse> stream(Prompt prompt) {
      return Flux.just(call(prompt));
    }
  }
}
