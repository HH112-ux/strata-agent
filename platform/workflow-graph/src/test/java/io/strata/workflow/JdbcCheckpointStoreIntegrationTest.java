package io.strata.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DisabledIfEnvironmentVariable(named = "STRATA_SKIP_TESTCONTAINERS", matches = "(?i)true")
class JdbcCheckpointStoreIntegrationTest {

  @Container
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:14");

  private DataSource dataSource;

  @BeforeEach
  void createCheckpointTable() throws Exception {
    dataSource = dataSource();
    try (Connection connection = dataSource.getConnection();
        var statement = connection.createStatement();
        InputStream migration =
            getClass().getResourceAsStream("/db/migration/V2__workflow_checkpoint.sql")) {
      assertThat(migration).isNotNull();
      statement.execute("DROP TABLE IF EXISTS workflow_checkpoint");
      statement.execute(new String(migration.readAllBytes(), StandardCharsets.UTF_8));
    }
  }

  @Test
  void persistsNullOutputValuesAndRejectsDuplicateSequencesForAc33() {
    var store = new JdbcCheckpointStore(dataSource);
    var definition = new WorkflowDefinitionParser().parse(singleTaskDefinition());
    var output = new java.util.HashMap<String, Object>();
    output.put("nullable", null);
    var engine =
        new WorkflowEngine(store, Map.of("task", context -> NodeExecutor.Result.pass(output)));

    var completed = engine.start(definition, Map.of());
    var restored = new JdbcCheckpointStore(dataSource).latest(completed.instanceId()).orElseThrow();

    assertThat((Map<String, Object>) restored.state().get("task"))
        .containsEntry("nullable", null)
        .containsEntry("quality_status", "pass");
    assertThat(store.history(completed.instanceId()))
        .extracting(WorkflowInstance::sequence)
        .isSorted();
    assertThatThrownBy(() -> store.save(completed))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("sequence");
  }

  @Test
  void enforcesNodeIdGrammarAndLengthInPostgresForAc33() {
    var store = new JdbcCheckpointStore(dataSource);
    var parser = new WorkflowDefinitionParser();
    var definition = parser.parse(singleTaskDefinition());
    var invalidIds = List.of("draft.v1", "1draft", "a".repeat(129));
    for (int index = 0; index < invalidIds.size(); index++) {
      var invalid =
          new WorkflowInstance(
              "invalid-node-" + index,
              "invalid-trace-" + index,
              WorkflowInstance.Status.RUNNING,
              invalidIds.get(index),
              0,
              definition,
              Map.of(),
              List.of(),
              List.of(),
              List.of());

      assertThatThrownBy(() -> store.save(invalid))
          .isInstanceOf(IllegalStateException.class)
          .hasRootCauseInstanceOf(SQLException.class);
    }

    var maxLengthId = "a".repeat(128);
    var maxLengthDefinition =
        parser.parse(
            """
            {
              "name": "max-length-node-id-flow",
              "start_node": "%s",
              "nodes": [{"id": "%s", "type": "task"}],
              "edges": []
            }
            """
                .formatted(maxLengthId, maxLengthId));
    var valid =
        new WorkflowInstance(
            "valid-node",
            "valid-trace",
            WorkflowInstance.Status.RUNNING,
            maxLengthId,
            0,
            maxLengthDefinition,
            Map.of(),
            List.of(),
            List.of(),
            List.of());
    store.save(valid);

    assertThat(store.latest(valid.instanceId()).orElseThrow().nextNodeId()).isEqualTo(maxLengthId);
  }

  @Test
  void supportsStandaloneConnectionsForAc33() {
    var store =
        new JdbcCheckpointStore(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    var definition = new WorkflowDefinitionParser().parse(singleTaskDefinition());
    var instance =
        new WorkflowInstance(
            "standalone",
            "trace",
            WorkflowInstance.Status.RUNNING,
            "task",
            0,
            definition,
            Map.of(),
            List.of(),
            List.of(),
            List.of());

    store.save(instance);

    assertThat(store.latest(instance.instanceId())).contains(instance);
  }

  private DataSource dataSource() {
    var source = new PGSimpleDataSource();
    source.setUrl(POSTGRES.getJdbcUrl());
    source.setUser(POSTGRES.getUsername());
    source.setPassword(POSTGRES.getPassword());
    return source;
  }

  private String singleTaskDefinition() {
    return """
        {
          "name": "jdbc-null-output-flow",
          "start_node": "task",
          "nodes": [{"id": "task", "type": "task"}],
          "edges": []
        }
        """;
  }
}
