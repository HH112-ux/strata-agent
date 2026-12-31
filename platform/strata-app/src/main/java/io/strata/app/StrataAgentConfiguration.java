package io.strata.app;

import io.strata.agent.loop.ConversationContext;
import io.strata.agent.loop.TaskLoop;
import io.strata.agent.tool.ToolExecutor;
import io.strata.framework.model.ModelProvider;
import io.strata.framework.model.ModelProviderSelector;
import io.strata.tool.ControlledToolExecutor;
import io.strata.tool.StructuredToolAudit;
import io.strata.tool.ToolRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the prototype agent runtime for the bootstrap application.
 *
 * @author Caspian
 */
@Configuration
public final class StrataAgentConfiguration {

  /**
   * Selects the configured model provider.
   *
   * @return model provider
   */
  @Bean
  public ModelProvider modelProvider() {
    return new ModelProviderSelector().select(System.getenv());
  }

  /**
   * Creates the controlled tool runtime.
   *
   * @return tool executor
   */
  @Bean
  public ToolExecutor toolExecutor() {
    return new ControlledToolExecutor(new ToolRegistry(), new StructuredToolAudit(), 4);
  }

  /**
   * Creates the task loop.
   *
   * @param model model provider
   * @param tools tool executor
   * @return task loop
   */
  @Bean
  public TaskLoop taskLoop(ModelProvider model, ToolExecutor tools) {
    return new TaskLoop(
        model, tools, new ConversationContext(20, 4000), "You are a helpful assistant.");
  }
}
