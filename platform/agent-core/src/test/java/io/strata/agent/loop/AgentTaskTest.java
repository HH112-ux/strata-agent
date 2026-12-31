package io.strata.agent.loop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AgentTaskTest {

  @Test
  void rejectsBlankInput() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> task(" "))
        .withMessage("input must not be blank");
  }

  @Test
  void rejectsInvalidLimits() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new AgentTask("task", "model", 0, 1, 1.0, 0.0, Set.of()));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new AgentTask("task", "model", 1, 0, 1.0, 0.0, Set.of()));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new AgentTask("task", "model", 1, 1, 0.0, 0.0, Set.of()));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new AgentTask("task", "model", 1, 1, 1.0, -0.01, Set.of()));
  }

  @Test
  void takesImmutableSnapshotOfCallerScopes() {
    var scopes = new HashSet<>(Set.of("read"));
    var task = new AgentTask("task", "model", 1, 1, 1.0, 0.0, scopes);

    scopes.add("write");

    assertThat(task.callerScopes()).containsExactly("read");
  }

  private static AgentTask task(String input) {
    return new AgentTask(input, "model", 1, 1, 1.0, 0.0, Set.of());
  }
}
