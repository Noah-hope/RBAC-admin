package com.rbac2.unified.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** 仅在显式指定的全新 MySQL 测试库验证迁移及 Hibernate 映射。 */
@EnabledIfEnvironmentVariable(named = "RBAC_MYSQL_MIGRATION_TEST", matches = "true")
@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class MySqlMigrationTest {

  @Test
  @DisplayName("角色名称具有独立的全局唯一索引")
  void uniqueRoleName(@Autowired JdbcTemplate jdbc) {
    assertThat(jdbc.queryForList("""
        select column_name from information_schema.statistics
        where table_schema = database() and table_name = 'sys_role'
          and index_name = 'uq_role_name' and non_unique = 0
        """, String.class)).containsExactly("name");
  }

  @Test
  @DisplayName("初始化唯一根部门、权限中心和完整接口目录，重复执行无待迁移版本")
  void bootstrap(@Autowired JdbcTemplate jdbc, @Autowired Flyway flyway) {
    assertThat(flyway.info().pending()).isEmpty();
    assertThat(jdbc.queryForObject("select count(*) from sys_department where parent_id is null",
        Long.class)).isOne();
    assertThat(jdbc.queryForObject("""
        select count(*) from sys_permission p join sys_application a on p.application_id = a.id
        where a.code = 'permission-center' and p.code = 'application:login'
          and p.type = 'BUTTON' and p.parent_id is null
        """, Long.class)).isOne();
    assertThat(jdbc.queryForObject("select count(*) from sys_api", Long.class)).isEqualTo(55L);
    assertThat(jdbc.queryForObject("""
        select count(*) from sys_api a where not exists (
          select 1 from sys_api_permission ap join sys_permission p on ap.permission_id = p.id
          where ap.api_id = a.id and p.application_id = a.application_id)
        """, Long.class)).isZero();
  }
}
