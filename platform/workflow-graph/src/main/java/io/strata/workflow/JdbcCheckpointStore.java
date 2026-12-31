package io.strata.workflow;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import javax.sql.DataSource;

/**
 * Durable PostgreSQL-backed checkpoint storage.
 *
 * <p>The {@code workflow_checkpoint} table is created by the module's {@code
 * db/migration/V2__workflow_checkpoint.sql} migration. Each save commits before returning, so a new
 * store and engine can recover the latest committed snapshot after a process restart.
 *
 * @author Caspian
 */
public final class JdbcCheckpointStore implements CheckpointStore {

  private final ConnectionProvider connectionProvider;

  /**
   * Creates a store using a managed data source.
   *
   * @param dataSource PostgreSQL data source
   */
  public JdbcCheckpointStore(DataSource dataSource) {
    Objects.requireNonNull(dataSource, "dataSource must not be null");
    this.connectionProvider = dataSource::getConnection;
  }

  /**
   * Creates a standalone store using direct PostgreSQL connections.
   *
   * <p>Applications should prefer the data-source constructor so connection pooling remains under
   * their control.
   *
   * @param jdbcUrl PostgreSQL JDBC URL
   * @param username database username
   * @param password database password
   */
  public JdbcCheckpointStore(String jdbcUrl, String username, String password) {
    if (jdbcUrl == null || jdbcUrl.isBlank() || username == null || username.isBlank()) {
      throw new IllegalArgumentException("jdbcUrl and username must not be blank");
    }
    this.connectionProvider = () -> DriverManager.getConnection(jdbcUrl, username, password);
  }

  @Override
  public void save(WorkflowInstance checkpoint) {
    Objects.requireNonNull(checkpoint, "checkpoint must not be null");
    try (Connection connection = connectionProvider.get()) {
      connection.setAutoCommit(false);
      try {
        lockInstance(connection, checkpoint.instanceId());
        if (latestSequence(connection, checkpoint.instanceId()) >= checkpoint.sequence()) {
          throw new IllegalArgumentException(
              "Checkpoint sequence must increase for instance: " + checkpoint.instanceId());
        }
        insert(connection, checkpoint);
        connection.commit();
      } catch (SQLException e) {
        connection.rollback();
        throw new IllegalStateException("Failed to persist workflow checkpoint", e);
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Failed to open workflow checkpoint connection", e);
    }
  }

  @Override
  public Optional<WorkflowInstance> latest(String instanceId) {
    validateInstanceId(instanceId);
    try (Connection connection = connectionProvider.get();
        var statement =
            connection.prepareStatement(
                "SELECT * FROM workflow_checkpoint WHERE instance_id = ? "
                    + "ORDER BY sequence DESC LIMIT 1")) {
      statement.setString(1, instanceId);
      try (ResultSet rows = statement.executeQuery()) {
        return rows.next() ? Optional.of(read(rows)) : Optional.empty();
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Failed to load workflow checkpoint", e);
    }
  }

  @Override
  public List<WorkflowInstance> history(String instanceId) {
    validateInstanceId(instanceId);
    var history = new ArrayList<WorkflowInstance>();
    try (Connection connection = connectionProvider.get();
        var statement =
            connection.prepareStatement(
                "SELECT * FROM workflow_checkpoint WHERE instance_id = ? ORDER BY sequence")) {
      statement.setString(1, instanceId);
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          history.add(read(rows));
        }
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Failed to load workflow checkpoint history", e);
    }
    return List.copyOf(history);
  }

  private void lockInstance(Connection connection, String instanceId) throws SQLException {
    try (var statement = connection.prepareStatement("SELECT pg_advisory_xact_lock(hashtext(?))")) {
      statement.setString(1, instanceId);
      statement.execute();
    }
  }

  private long latestSequence(Connection connection, String instanceId) throws SQLException {
    try (var statement =
        connection.prepareStatement(
            "SELECT MAX(sequence) FROM workflow_checkpoint WHERE instance_id = ?")) {
      statement.setString(1, instanceId);
      try (ResultSet rows = statement.executeQuery()) {
        return rows.next() && rows.getObject(1) != null ? rows.getLong(1) : -1;
      }
    }
  }

  private void insert(Connection connection, WorkflowInstance checkpoint) throws SQLException {
    try (var statement =
        connection.prepareStatement(
            "INSERT INTO workflow_checkpoint (instance_id, sequence, trace_id, status, "
                + "next_node_id, definition_json, state_json, executed_nodes_json, events_json, "
                + "corrections_json) VALUES (?, ?, ?, ?, ?, CAST(? AS JSONB), CAST(? AS JSONB), "
                + "CAST(? AS JSONB), CAST(? AS JSONB), CAST(? AS JSONB))")) {
      statement.setString(1, checkpoint.instanceId());
      statement.setLong(2, checkpoint.sequence());
      statement.setString(3, checkpoint.traceId());
      statement.setString(4, checkpoint.status().name());
      statement.setString(5, checkpoint.nextNodeId());
      statement.setString(6, json(checkpoint.definition()));
      statement.setString(7, json(checkpoint.state()));
      statement.setString(8, json(checkpoint.executedNodeIds()));
      statement.setString(9, json(checkpoint.events()));
      statement.setString(10, json(checkpoint.corrections()));
      statement.executeUpdate();
    }
  }

  private WorkflowInstance read(ResultSet rows) throws SQLException {
    try {
      return new WorkflowInstance(
          rows.getString("instance_id"),
          rows.getString("trace_id"),
          WorkflowInstance.Status.valueOf(rows.getString("status")),
          rows.getString("next_node_id"),
          rows.getLong("sequence"),
          WorkflowJson.MAPPER.readValue(
              rows.getString("definition_json"), WorkflowDefinition.class),
          WorkflowJson.MAPPER.readValue(rows.getString("state_json"), workflowStateType()),
          WorkflowJson.MAPPER.readValue(rows.getString("executed_nodes_json"), stringListType()),
          WorkflowJson.MAPPER.readValue(rows.getString("events_json"), eventListType()),
          WorkflowJson.MAPPER.readValue(rows.getString("corrections_json"), correctionListType()));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("Stored workflow checkpoint is invalid", e);
    }
  }

  private static TypeReference<Map<String, Object>> workflowStateType() {
    return new TypeReference<>() {};
  }

  private static TypeReference<List<String>> stringListType() {
    return new TypeReference<>() {};
  }

  private static TypeReference<List<WorkflowInstance.Event>> eventListType() {
    return new TypeReference<>() {};
  }

  private static TypeReference<List<WorkflowInstance.Correction>> correctionListType() {
    return new TypeReference<>() {};
  }

  private static String json(Object value) {
    try {
      return WorkflowJson.MAPPER.writeValueAsString(value);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("Workflow checkpoint is not JSON serializable", e);
    }
  }

  private static void validateInstanceId(String instanceId) {
    if (instanceId == null || instanceId.isBlank()) {
      throw new IllegalArgumentException("instanceId must not be blank");
    }
  }

  @FunctionalInterface
  private interface ConnectionProvider {
    Connection get() throws SQLException;
  }
}
