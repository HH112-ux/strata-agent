package io.strata.agent.loop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ConversationContextTest {

  @Test
  void trimsOldestMessagesWhilePreservingLatestInput() {
    var context = new ConversationContext(3, 1000);

    context.add("user", "first");
    context.add("assistant", "second");
    context.add("user", "third");
    context.add("assistant", "fourth");

    assertThat(context.messages()).hasSize(3);
    assertThat(context.render()).contains("third").contains("fourth").doesNotContain("first");
  }

  @Test
  void trimsByCharacterBudget() {
    var context = new ConversationContext(10, 20);

    context.add("user", "12345678901234567890");
    context.add("assistant", "latest");

    assertThat(context.render().length()).isLessThanOrEqualTo(20);
    assertThat(context.render()).contains("latest");
  }
}
