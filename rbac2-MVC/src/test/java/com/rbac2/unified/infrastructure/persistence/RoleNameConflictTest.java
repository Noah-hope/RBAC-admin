package com.rbac2.unified.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaRoleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.entity.RoleEntity;
import com.rbac2.unified.infrastructure.persistence.repository.RoleInheritanceJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RoleJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.RolePermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserRoleJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.sql.SQLException;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

/** 模拟 MySQL 返回的约束名，验证两套适配器对数据库错误的处理。 */
@ExtendWith(MockitoExtension.class)
@DisplayName("角色名称唯一键冲突")
class RoleNameConflictTest {
  @Mock
  private RoleJpaRepository roles;
  @Mock
  private RolePermissionJpaRepository permissions;
  @Mock
  private RoleInheritanceJpaRepository inheritance;
  @Mock
  private UserRoleJpaRepository users;
  @Mock
  private ProtectedData protection;
  @InjectMocks
  private JpaRoleRepositoryAdapter ddd;
  @InjectMocks
  private com.rbac2.unified.infrastructure.persistence.adapter.fullpower.JpaRoleRepositoryAdapter fullPower;

  @Test
  @DisplayName("新增时将角色名称唯一键冲突转换为业务冲突")
  void duplicateOnCreate() {
    when(roles.saveAndFlush(any(RoleEntity.class))).thenThrow(violation("uq_role_name"));
    expectConflict(() -> ddd.save(Role.create("助教", null)));
    expectConflict(() -> fullPower.save(com.rbac2.unified.service.fullpower.domain.model.Role.create("助教", null)));
  }

  @Test
  @DisplayName("改名时识别带表名前缀的角色名称唯一键")
  void duplicateOnRename() {
    when(roles.findById(1L)).thenAnswer(invocation -> {
      RoleEntity row = new RoleEntity();
      row.setId(1L);
      row.setName("教师");
      row.setStatus(ResourceStatus.ACTIVE);
      return Optional.of(row);
    });
    when(roles.saveAndFlush(any(RoleEntity.class))).thenThrow(violation("sys_role.uq_role_name"));
    Role role = ddd.findById(1L).orElseThrow();
    role.updateBasicInfo("助教", null);
    expectConflict(() -> ddd.save(role));
    com.rbac2.unified.service.fullpower.domain.model.Role other = fullPower.findById(1L).orElseThrow();
    other.updateBasicInfo("助教", null);
    expectConflict(() -> fullPower.save(other));
  }

  @Test
  @DisplayName("其他完整性错误原样抛出")
  void unrelatedViolation() {
    DataIntegrityViolationException error = violation("other_constraint");
    when(roles.saveAndFlush(any(RoleEntity.class))).thenThrow(error);
    assertThatThrownBy(() -> ddd.save(Role.create("助教", null))).isSameAs(error);
    assertThatThrownBy(() -> fullPower.save(com.rbac2.unified.service.fullpower.domain.model.Role
        .create("助教", null))).isSameAs(error);
  }

  private DataIntegrityViolationException violation(String constraint) {
    return new DataIntegrityViolationException("写入失败",
        new ConstraintViolationException("约束冲突", new SQLException(), constraint));
  }

  private void expectConflict(Runnable action) {
    assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class, error -> {
      assertThat(error.errorCode()).isEqualTo(ErrorCode.CONFLICT);
      assertThat(error.getMessage()).isEqualTo("角色名称已存在");
    });
  }
}
