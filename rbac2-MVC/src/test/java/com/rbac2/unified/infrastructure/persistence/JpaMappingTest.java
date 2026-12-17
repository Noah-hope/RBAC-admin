package com.rbac2.unified.infrastructure.persistence;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMemberEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintRuleEntity;
import com.rbac2.unified.infrastructure.persistence.entity.SessionEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserRoleEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintMemberJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ConstraintRuleJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.SessionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserRoleJpaRepository;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import jakarta.persistence.metamodel.EntityType;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DataJpaTest(showSql = false, properties = {
    "spring.test.database.replace=none",
    "spring.flyway.enabled=false",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.datasource.url=jdbc:h2:mem:rbacMapping;MODE=MySQL",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true"
})
class JpaMappingTest {

  @Autowired
  private EntityManager em;

  @Test
  @DisplayName("共享持久层映射数据库设计中的全部关系表")
  void tables() {
    assertThat(em.getMetamodel().getEntities()).extracting(EntityType::getName)
        .containsExactlyInAnyOrder("DepartmentEntity", "UserEntity", "RoleEntity",
            "ApplicationEntity", "PermissionEntity", "ApiEntity", "SessionEntity",
            "UserRoleEntity", "RolePermissionEntity", "RoleInheritanceEntity",
            "ApiPermissionEntity", "ConstraintRuleEntity", "ConstraintMemberEntity");
  }

  @Test
  @DisplayName("账号、密文和签名按原值读写，直接角色支持联合主键和反向查询")
  void userAndRoles(@Autowired UserJpaRepository users, @Autowired UserRoleJpaRepository roles) {
    UserEntity user = new UserEntity();
    user.setDepartmentId(1L);
    user.setUsername("test");
    user.setPasswordHash("x".repeat(60));
    user.setNameCiphertext(new byte[]{1, 2});
    user.setPhoneCiphertext(new byte[]{3, 4});
    user.setStatus(ResourceStatus.ACTIVE);
    user.setProfileMac(new byte[32]);
    user.setRoleSetMac(new byte[32]);
    users.save(user);
    Long id = user.getId();
    roles.saveAndFlush(new UserRoleEntity(id, 7L));
    em.clear();

    UserEntity loaded = users.findByUsername("test").orElseThrow();
    assertThat(loaded.getNameCiphertext()).containsExactly(1, 2);
    assertThat(loaded.getPhoneCiphertext()).containsExactly(3, 4);
    assertThat(loaded.getProfileMac()).hasSize(32);
    assertThat(loaded.getRoleSetMac()).hasSize(32);
    assertThat(roles.findByRoleIdIn(List.of(7L))).extracting(UserRoleEntity::getUserId).containsExactly(id);
    assertThat(roles.findById(new UserRoleEntity.Key(id, 7L))).isPresent();
    assertThat(roles.findById(new UserRoleEntity.Key(id, 8L))).isEmpty();
  }

  @Test
  @DisplayName("同编号角色与权限分别检查，停用规则仍保留成员引用")
  void referenceType(@Autowired ConstraintRuleJpaRepository rules, @Autowired ConstraintMemberJpaRepository members) {
    ConstraintRuleEntity rule = new ConstraintRuleEntity();
    rule.setName("名额限制");
    rule.setKind("CARDINALITY");
    rule.setMaxCount(3);
    rule.setTargetType(TargetType.UR);
    rule.setStatus(ResourceStatus.DISABLED);
    rules.save(rule);
    members.saveAndFlush(new ConstraintMemberEntity(rule.getId(), 9L, ConstraintMemberEntity.MemberKind.MEMBER));
    em.clear();

    assertThat(members.existsReference(TargetType.UR, 9L)).isTrue();
    assertThat(members.existsReference(TargetType.RP, 9L)).isFalse();
  }

  @Test
  @DisplayName("按摘要内容查询和注销会话，保留同一用户在其他应用的会话")
  void sessionIsolation(@Autowired SessionJpaRepository sessions) {
    Instant expires = Instant.parse("2030-01-01T00:00:00.123456Z");
    for (long app = 1; app <= 2; app++) {
      SessionEntity session = new SessionEntity();
      byte[] hash = new byte[32];
      hash[0] = (byte) app;
      session.setTokenHash(hash);
      session.setUserId(7L);
      session.setApplicationId(app);
      session.setExpiresAt(expires);
      sessions.save(session);
    }
    sessions.flush();
    em.clear();

    byte[] token = new byte[32];
    token[0] = 1;
    assertThat(sessions.findById(token).orElseThrow().getExpiresAt()).isEqualTo(expires);
    sessions.deleteById(token.clone());
    sessions.flush();
    em.clear();
    assertThat(sessions.findById(token)).isEmpty();
    assertThat(sessions.findAll()).extracting(SessionEntity::getApplicationId).containsExactly(2L);
  }
}
