package io.strata.example.recoverableworkflow;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.workflow.JdbcCheckpointStore;
import io.strata.workflow.WorkflowInstance;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DisabledIfEnvironmentVariable(named = "STRATA_SKIP_TESTCONTAINERS", matches = "(?i)true")
class RecoverableWorkflowRestartIntegrationTest {

  @Container
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:14");

  @BeforeEach
  void createCheckpointTable() throws Exception {
    try (Connection connection = dataSource().getConnection();
        var statement = connection.createStatement();
        InputStream migration =
            RecoverableWorkflowRestartIntegrationTest.class.getResourceAsStream(
                "/db/migration/V2__workflow_checkpoint.sql")) {
      assertThat(migration).isNotNull();
      statement.execute("DROP TABLE IF EXISTS workflow_checkpoint");
      statement.execute(new String(migration.readAllBytes(), StandardCharsets.UTF_8));
    }
  }

  @Test
  void interruptsAfterDraftSideEffectAndRecoversWithNewStoreForAc33() {
    Set<String> draftEffects = new HashSet<>();
    Set<String> qualityEffects = new HashSet<>();
    var firstStore = new JdbcCheckpointStore(dataSource());
    var first = new RecoverableWorkflowExample(firstStore, draftEffects, qualityEffects);

    var instanceId = first.startInterruptedAfterDraft();
    var interrupted = firstStore.latest(instanceId).orElseThrow();

    assertThat(interrupted.status()).isEqualTo(WorkflowInstance.Status.RUNNING);
    assertThat(interrupted.nextNodeId()).isEqualTo("draft");
    assertThat(draftEffects).hasSize(1);

    var restartedStore = new JdbcCheckpointStore(dataSource());
    var restarted = new RecoverableWorkflowExample(restartedStore, draftEffects, qualityEffects);

    var paused = restarted.recover(instanceId);

    assertThat(paused.status()).isEqualTo(WorkflowInstance.Status.PAUSED);
    assertThat(paused.nextNodeId()).isEqualTo("review");
    assertThat(paused.traceId()).isEqualTo(interrupted.traceId());
    assertThat(draftEffects).hasSize(1);
    assertThat(qualityEffects).isEmpty();
    assertThat(restartedStore.latest(instanceId)).contains(paused);
  }

  private PGSimpleDataSource dataSource() {
    var source = new PGSimpleDataSource();
    source.setUrl(POSTGRES.getJdbcUrl());
    source.setUser(POSTGRES.getUsername());
    source.setPassword(POSTGRES.getPassword());
    return source;
  }
}
