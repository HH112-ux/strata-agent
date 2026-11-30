package io.strata.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.agent.loop.TaskLoop;
import io.strata.agent.tool.ToolExecutor;
import io.strata.framework.model.ModelProvider;
import io.strata.framework.model.StubModelProvider;
import org.junit.jupiter.api.Test;

class StrataAgentConfigurationTest {

  @Test
  void createsOfflineRuntimeBeans() throws Exception {
    var configuration = new StrataAgentConfiguration();
    ModelProvider model = configuration.modelProvider();
    ToolExecutor tools = configuration.toolExecutor();

    try {
      TaskLoop loop = configuration.taskLoop(model, tools);
      assertThat(model).isInstanceOf(StubModelProvider.class);
      assertThat(tools).isNotNull();
      assertThat(loop).isNotNull();
    } finally {
      tools.close();
      model.close();
    }
  }
}
