package io.strata.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DisabledIfEnvironmentVariable(named = "STRATA_SKIP_TESTCONTAINERS", matches = "(?i)true")
class InfrastructureIntegrationTest {

  @Container
  static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("pgvector/pgvector:pg17");

  @Container
  static final GenericContainer<?> REDIS =
      new GenericContainer<>("redis:7.4-alpine").withExposedPorts(6379);

  @Test
  void migratesPostgresAndUsesRealRedis() throws Exception {
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
        .locations("classpath:db/migration")
        .load()
        .migrate();

    try (var connection =
            DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var statement = connection.createStatement();
        var rows =
            statement.executeQuery("SELECT extname FROM pg_extension WHERE extname = 'vector'")) {
      assertThat(rows.next()).isTrue();
      assertThat(rows.getString(1)).isEqualTo("vector");
    }
    UUID id = UUID.randomUUID();
    try (var connection =
            DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var statement =
            connection.prepareStatement("INSERT INTO platform_baseline (id) VALUES (?)")) {
      statement.setObject(1, id);
      assertThat(statement.executeUpdate()).isEqualTo(1);
    }

    var redisConfig = new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379));
    var factory = new LettuceConnectionFactory(redisConfig);
    factory.afterPropertiesSet();
    try {
      try (var connection = factory.getConnection()) {
        connection.stringCommands().set("integration-key".getBytes(), "available".getBytes());
        assertThat(connection.stringCommands().get("integration-key".getBytes()))
            .isEqualTo("available".getBytes());
      }
    } finally {
      factory.destroy();
    }
  }
}
