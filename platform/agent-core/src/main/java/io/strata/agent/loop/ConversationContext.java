package io.strata.agent.loop;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Bounded short-term conversation context.
 *
 * @author Caspian
 */
public final class ConversationContext {

  private final int maxMessages;
  private final int maxCharacters;
  private final Deque<Message> messages = new ArrayDeque<>();

  /**
   * Creates a bounded context.
   *
   * @param maxMessages maximum retained messages
   * @param maxCharacters maximum rendered characters
   */
  public ConversationContext(int maxMessages, int maxCharacters) {
    if (maxMessages <= 0 || maxCharacters <= 0) {
      throw new IllegalArgumentException("context limits must be positive");
    }
    this.maxMessages = maxMessages;
    this.maxCharacters = maxCharacters;
  }

  /**
   * Appends a message and trims old context.
   *
   * @param role message role
   * @param content message content
   */
  public void add(String role, String content) {
    messages.addLast(new Message(role, content));
    while (messages.size() > maxMessages) {
      messages.removeFirst();
    }
    while (messages.size() > 1 && render().length() > maxCharacters) {
      messages.removeFirst();
    }
  }

  /**
   * Returns retained messages.
   *
   * @return immutable message list
   */
  public List<Message> messages() {
    return List.copyOf(messages);
  }

  /**
   * Renders context for the model.
   *
   * @return bounded conversation text
   */
  public String render() {
    var rendered =
        messages.stream()
            .map(message -> message.role() + ": " + message.content())
            .collect(Collectors.joining("\n"));
    return rendered.length() <= maxCharacters
        ? rendered
        : rendered.substring(rendered.length() - maxCharacters);
  }

  /** Clears all retained messages. */
  public void clear() {
    messages.clear();
  }

  ConversationContext fresh() {
    return new ConversationContext(maxMessages, maxCharacters);
  }

  /**
   * One conversation message.
   *
   * @param role message role
   * @param content message text
   */
  public record Message(String role, String content) {}
}
