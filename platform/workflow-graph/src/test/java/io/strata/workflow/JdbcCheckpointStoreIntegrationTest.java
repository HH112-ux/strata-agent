package io.strata.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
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
      statement.execute("DROP TABLE IF EXISTS workflow_test_effect");
      statement.execute(new String(migration.readAllBytes(), StandardCharsets.UTF_8));
      statement.execute("CREATE TABLE workflow_test_effect (idempotency_key TEXT PRIMARY KEY)");
    }
  }

  @Test
  void processRestartRecoversPostgresCheckpointWithoutRepeatingSideEffectsForAc33()
      throws Exception {
    var interruptedProcess = runProcess("interrupt", null);

    assertThat(interruptedProcess.exitCode()).isEqualTo(1);
    var instanceId =
        interruptedProcess
            .output()
            .lines()
            .filter(line -> line.startsWith("INSTANCE_ID="))
            .map(line -> line.substring("INSTANCE_ID=".length()))
            .findFirst()
            .orElseThrow();
    var restartedStore = new JdbcCheckpointStore(dataSource);
    var interrupted = restartedStore.latest(instanceId).orElseThrow();
    assertThat(interrupted.status()).isEqualTo(WorkflowInstance.Status.RUNNING);
    assertThat(interrupted.nextNodeId()).isEqualTo("second");
    assertThat(effectCount()).isEqualTo(2);

    var recoveredProcess = runProcess("recover", instanceId);

    assertThat(recoveredProcess.exitCode()).isZero();
    assertThat(recoveredProcess.output()).contains("STATUS=COMPLETED");
    assertThat(effectCount()).isEqualTo(2);
    var completed = restartedStore.latest(instanceId).orElseThrow();
    assertThat(completed.status()).isEqualTo(WorkflowInstance.Status.COMPLETED);
    assertThat(completed.traceId()).isEqualTo(interrupted.traceId());
    assertThat(completed.state())
        .containsEntry("second", Map.of("recovered", true, "quality_status", "pass"));
    assertThat(restartedStore.history(instanceId))
        .extracting(WorkflowInstance::sequence)
        .isSorted();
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
    assertThatThrownBy(() -> store.save(completed))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("sequence");
  }

  @Test
  void childProcessReceivesJdbcCredentialsOnlyThroughEnvironmentForAc33() {
    var interrupt = processBuilder("interrupt", null);
    var recover = processBuilder("recover", "instance-123");
    var classPath =
        System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
    var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();

    assertThat(interrupt.command().size()).isEqualTo(5);
    assertThat(interrupt.command().subList(0, 4))
        .containsExactly(java, "-cp", classPath, CheckpointRestartProcess.class.getName());
    assertThat(interrupt.command().get(4)).isEqualTo("interrupt");
    assertThat(recover.command().size()).isEqualTo(6);
    assertThat(recover.command().subList(0, 4))
        .containsExactly(java, "-cp", classPath, CheckpointRestartProcess.class.getName());
    assertThat(recover.command().subList(4, 6)).containsExactly("recover", "instance-123");
    for (var builder : List.of(interrupt, recover)) {
      assertThat(builder.environment())
          .containsEntry(CheckpointRestartProcess.JDBC_URL_ENV, POSTGRES.getJdbcUrl())
          .containsEntry(CheckpointRestartProcess.JDBC_USERNAME_ENV, POSTGRES.getUsername())
          .containsEntry(CheckpointRestartProcess.JDBC_PASSWORD_ENV, POSTGRES.getPassword());
    }
  }

  private ProcessResult runProcess(String mode, String instanceId) throws Exception {
    var process = processBuilder(mode, instanceId).start();
    if (!process.waitFor(30, TimeUnit.SECONDS)) {
      process.destroyForcibly();
      throw new AssertionError("Timed out waiting for workflow restart process");
    }
    var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    return new ProcessResult(process.exitValue(), output);
  }

  private static ProcessBuilder processBuilder(String mode, String instanceId) {
    var classPath =
        System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
    var command = new ArrayList<String>();
    command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
    command.add("-cp");
    command.add(classPath);
    command.add(CheckpointRestartProcess.class.getName());
    command.add(mode);
    if (instanceId != null) {
      command.add(instanceId);
    }
    var builder = new ProcessBuilder(command).redirectErrorStream(true);
    builder.environment().put(CheckpointRestartProcess.JDBC_URL_ENV, POSTGRES.getJdbcUrl());
    builder.environment().put(CheckpointRestartProcess.JDBC_USERNAME_ENV, POSTGRES.getUsername());
    builder.environment().put(CheckpointRestartProcess.JDBC_PASSWORD_ENV, POSTGRES.getPassword());
    return builder;
  }

  private int effectCount() throws Exception {
    try (Connection connection = dataSource.getConnection();
        var statement = connection.createStatement();
        var rows = statement.executeQuery("SELECT COUNT(*) FROM workflow_test_effect")) {
      rows.next();
      return rows.getInt(1);
    }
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

  private record ProcessResult(int exitCode, String output) {}
}
