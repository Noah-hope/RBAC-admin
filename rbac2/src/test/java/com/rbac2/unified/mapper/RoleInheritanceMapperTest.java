package com.rbac2.unified.mapper;

import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.RoleInheritance;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleInheritanceMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import static org.assertj.core.api.Assertions.assertThat;

/** 仅验证共享 Repository 可以保存和读取直接父角色关系，不执行继承规则。 */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
class RoleInheritanceMapperTest {
  @Autowired
  private TestEntityManager entities;

  @Autowired
  private RoleInheritanceMapper inheritance;

  /** 从数据库读回直接继承边，确认复合主键映射。 */
  @Test
  @DisplayName("共享数据层：写入和读取直接父角色关系")
  void persistsDirectEdge() {
    long child = persistRole("子角色");
    long parentRole = persistRole("父角色");
    RoleInheritance link = new RoleInheritance();
    link.setRoleId(child);
    link.setInheritedRoleId(parentRole);
    inheritance.save(link);
    entities.flush();
    entities.clear();

    assertThat(inheritance.findById(new RoleInheritance.Key(child, parentRole)))
        .isPresent();
  }

  private long persistRole(String name) {
    Role role = new Role();
    role.setName(name);
    role.setDescription("");
    role.setRoleType(Role.BUSINESS);
    return entities.persist(role).getId();
  }
}
