package com.rbac2.unified.infrastructure.config;

import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaRoleRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.adapter.ddd.JpaUserRepositoryAdapter;
import com.rbac2.unified.infrastructure.persistence.entity.DepartmentEntity;
import com.rbac2.unified.infrastructure.persistence.entity.PermissionEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.DepartmentJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.common.ResourceStatus;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 仅显式启用时在空用户库创建首个管理员，复用正式加密和签名写入。 */
@Component
@ConditionalOnProperty(name = "rbac.bootstrap.enabled", havingValue = "true")
@RequiredArgsConstructor
public class InitialAdministrator implements ApplicationRunner {
  private final Environment environment;
  private final DepartmentJpaRepository departments;
  private final ApplicationJpaRepository applications;
  private final PermissionJpaRepository permissions;
  private final JpaRoleRepositoryAdapter roles;
  private final JpaUserRepositoryAdapter users;
  private final PasswordHasher hasher;
  private final UserJpaRepository accounts;

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (accounts.count() != 0) {
      return;
    }
    String phone = environment.getRequiredProperty("RBAC_ADMIN_PHONE");
    String password = environment.getRequiredProperty("RBAC_ADMIN_PASSWORD");
    if (phone.isBlank() || phone.length() > 24 || password.isEmpty()) {
      throw new IllegalArgumentException("请配置有效的初始手机号与密码");
    }
    DepartmentEntity root = departments.findAll().stream().filter(d -> d.getParentId() == null)
        .findFirst().orElseThrow();
    Long app = applications.findByCode("permission-center").orElseThrow().getId();
    Set<Long> ids = permissions.findByApplicationId(app).stream()
        .map(PermissionEntity::getId).collect(Collectors.toSet());
    Role role = Role.restore(null, "管理员", null, ResourceStatus.ACTIVE,
        Set.of(), ids);
    User admin = User.create("admin", "管理员", phone, hasher.hash(password), root.getId());
    admin.replaceRoles(Set.of(roles.save(role).getId()));
    users.save(admin);
  }
}
