package com.rbac2.unified;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 使用临时 MySQL 库验证 V5 到 V6 的升级与旧规则保护。 */
@EnabledIfEnvironmentVariable(named = "RBAC_MYSQL_TEST_URL", matches = ".+")
class DirectionalCooccurrenceMigrationTest {
  private final String url = System.getenv("RBAC_MYSQL_TEST_URL");
  private final String user = System.getenv().getOrDefault("RBAC_MYSQL_TEST_USER", "root");
  private final String password = System.getenv().getOrDefault("RBAC_MYSQL_TEST_PASSWORD", "");

  @Test
  @DisplayName("T22 V6 保留普通成员，数据库拒绝未知成员类型")
  void preservesOrdinaryMembersAndChecksKind() throws SQLException {
    withV5Schema((schema, statement) -> {
      insertRule(statement, "MUTUAL_EXCLUSION");
      migrate(schema, "6");
      assertThat(scalar(statement, "SELECT COUNT(*) FROM sys_constraint_member WHERE member_kind='MEMBER'"))
          .isEqualTo("2");
      assertThatThrownBy(() -> statement.executeUpdate("UPDATE sys_constraint_member SET member_kind='UNKNOWN'"))
          .isInstanceOf(SQLException.class).hasMessageContaining("chk_constraint_member_kind");
    });
  }

  @Test
  @DisplayName("T22 V6 对方向未确认的旧共现停在变更表结构之前")
  void blocksUpgradeBeforeChangingLegacyRules() throws SQLException {
    withV5Schema((schema, statement) -> {
      insertRule(statement, "CO_OCCURRENCE");
      assertThatThrownBy(() -> migrate(schema, "6")).isInstanceOf(FlywayException.class)
          .hasMessageContaining("chk_confirm_legacy_cooccurrence_direction");
      assertThat(scalar(statement, "SELECT status FROM sys_constraint_rule")).isEqualTo("ACTIVE");
      assertThat(scalar(statement, "SELECT COUNT(*) FROM sys_constraint_member")).isEqualTo("2");
      assertThat(scalar(statement, """
          SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE()
          AND table_name = 'sys_constraint_member' AND column_name = 'member_kind'
          """)).isEqualTo("0");
    });
  }

  /** 只在测试自建的唯一数据库中运行及清理。 */
  private void withV5Schema(MigrationCheck check) throws SQLException {
    String schema = "rbac_cooccurrence_" + UUID.randomUUID().toString().replace("-", "");
    try (Connection connection = DriverManager.getConnection(url, user, password);
         Statement statement = connection.createStatement()) {
      statement.execute("CREATE DATABASE " + schema);
      try {
        migrate(schema, "5");
        try (Connection database = DriverManager.getConnection(url, user, password)) {
          database.setCatalog(schema);
          try (Statement fixtures = database.createStatement()) {
            check.run(schema, fixtures);
          }
        }
      } finally {
        statement.execute("DROP DATABASE " + schema);
      }
    }
  }

  private void migrate(String schema, String target) {
    Flyway.configure().dataSource(url, user, password).schemas(schema).target(target)
        .locations("classpath:db/migration").load().migrate();
  }

  private void insertRule(Statement statement, String type) throws SQLException {
    statement.executeUpdate("""
        INSERT INTO sys_role (id, name, role_type)
        VALUES (100, 'migration role A', 'BUSINESS'), (101, 'migration role B', 'BUSINESS')
        """);
    statement.executeUpdate("""
        INSERT INTO sys_constraint_rule (id, name, rule_type, relation_type, status)
        VALUES (100, 'migration rule', '%s', 'USER_ROLE', 'ACTIVE')
        """.formatted(type));
    statement.executeUpdate("INSERT INTO sys_constraint_member (constraint_id, role_id) VALUES (100, 100), (100, 101)");
  }

  private String scalar(Statement statement, String sql) throws SQLException {
    try (ResultSet result = statement.executeQuery(sql)) {
      assertThat(result.next()).isTrue();
      return result.getString(1);
    }
  }

  @FunctionalInterface
  private interface MigrationCheck {
    void run(String schema, Statement statement) throws SQLException;
  }
}
