package io.strata.workflow;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Child process used to prove checkpoint recovery across a JVM restart.
 *
 * @author Caspian
 */
public final class CheckpointRestartProcess {

  static final String JDBC_URL_ENV = "STRATA_JDBC_URL";
  static final String JDBC_USERNAME_ENV = "STRATA_JDBC_USERNAME";
  static final String JDBC_PASSWORD_ENV = "STRATA_JDBC_PASSWORD";

  private CheckpointRestartProcess() {}

  /**
   * Runs either the interrupting or recovery phase against PostgreSQL.
   *
   * <p>The JDBC URL, username, and password are read from {@code STRATA_JDBC_URL}, {@code
   * STRATA_JDBC_USERNAME}, and {@code STRATA_JDBC_PASSWORD} environment variables.
   *
   * @param args mode and optional instance identifier
   */
  public static void main(String[] args) {
    try {
      if (args.length < 1 || args.length > 2) {
        throw new IllegalArgumentException("Expected mode and optional instance identifier");
      }
      var mode = args[0];
      if (!"interrupt".equals(mode) && !"recover".equals(mode)) {
        throw new IllegalArgumentException("Unknown mode: " + mode);
      }
      var requestedInstanceId = args.length == 2 ? args[1] : null;
      if ("recover".equals(mode) && requestedInstanceId == null) {
        throw new IllegalArgumentException("Recovery mode requires an instance identifier");
      }
      var jdbcUrl = requiredEnv(JDBC_URL_ENV);
      var username = requiredEnv(JDBC_USERNAME_ENV);
      var password = requiredEnv(JDBC_PASSWORD_ENV);
      var store = new JdbcCheckpointStore(jdbcUrl, username, password);
      var definition = new WorkflowDefinitionParser().parse(definition());
      var instanceId = new AtomicReference<String>();
      var first =
          new NodeExecutor() {
            @Override
            public NodeExecutor.Result execute(NodeExecutor.Context context) throws SQLException {
              instanceId.set(context.instanceId());
              recordEffect(jdbcUrl, username, password, context.idempotencyKey());
              return NodeExecutor.Result.pass(Map.of("committed", true));
            }
          };
      var second =
          new NodeExecutor() {
            @Override
            public NodeExecutor.Result execute(NodeExecutor.Context context) throws SQLException {
              recordEffect(jdbcUrl, username, password, context.idempotencyKey());
              if ("interrupt".equals(mode)) {
                throw new SimulatedCrash();
              }
              return NodeExecutor.Result.pass(Map.of("recovered", true));
            }
          };
      var engine = new WorkflowEngine(store, Map.of("first", first, "second", second));
      if ("interrupt".equals(mode)) {
        try {
          engine.start(definition, Map.of());
          throw new IllegalStateException("Workflow did not interrupt");
        } catch (SimulatedCrash ignored) {
          System.out.println("INSTANCE_ID=" + instanceId.get());
          System.exit(1);
        }
      } else {
        var recovered = engine.recover(requestedInstanceId);
        System.out.println("STATUS=" + recovered.status());
      }
    } catch (Throwable failure) {
      failure.printStackTrace();
      System.exit(2);
    }
  }

  private static String requiredEnv(String name) {
    var value = System.getenv(name);
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("Missing required environment variable: " + name);
    }
    return value;
  }

  private static void recordEffect(
      String jdbcUrl, String username, String password, String idempotencyKey) throws SQLException {
    try (var connection = DriverManager.getConnection(jdbcUrl, username, password);
        var statement =
            connection.prepareStatement(
                "INSERT INTO workflow_test_effect (idempotency_key) VALUES (?) "
                    + "ON CONFLICT DO NOTHING")) {
      statement.setString(1, idempotencyKey);
      statement.executeUpdate();
    }
  }

  private static String definition() {
    return """
        {
          "name": "process-restart-flow",
          "start_node": "first",
          "nodes": [
            {"id": "first", "type": "task"},
            {"id": "second", "type": "task"}
          ],
          "edges": [{"from": "first", "to": "second"}]
        }
        """;
  }

  private static final class SimulatedCrash extends Error {
    private SimulatedCrash() {
      super("Simulated process crash");
    }
  }
}
