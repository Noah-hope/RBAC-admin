package com.rbac2.unified.service.port.department;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rbac2.unified.infrastructure.persistence.entity.DepartmentEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.repository.DepartmentJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.department.command.ConfigureDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 各套部门服务独立装配，按相同的用例契约检查结果和持久化状态。 */
@DataJpaTest(showSql = false, properties = {
    "spring.flyway.enabled=false",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.test.database.replace=none",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
public abstract class DepartmentUseCaseContract {

  @Autowired
  private TestEntityManager entityManager;

  @Autowired
  private DepartmentUseCase service;

  @Autowired
  private DepartmentJpaRepository departments;

  @Autowired
  private UserJpaRepository users;

  @MockitoBean
  private Authorization access;

  private Long root;

  @BeforeEach
  protected void prepare() {
    when(access.canAccessApi(anyString())).thenReturn(true);
    DepartmentEntity entity = new DepartmentEntity();
    entity.setName("学校");
    root = departments.save(entity).getId();
  }

  @Test
  @DisplayName("部门树平铺返回，调整上级保留下级关系，空叶子可删除")
  protected void lifecycle() {
    DepartmentResult renamed = service.updateDepartment(root, command("大学", null));
    assertThat(renamed).isEqualTo(new DepartmentResult(root, "大学", null));
    DepartmentResult a = service.createDepartment(command("学院", root));
    DepartmentResult b = service.createDepartment(command("系", a.id()));
    DepartmentResult c = service.createDepartment(command("教研室", b.id()));
    DepartmentResult moved = service.updateDepartment(b.id(), command("新系", root));
    entityManager.flush();
    entityManager.clear();
    assertThat(moved).isEqualTo(new DepartmentResult(b.id(), "新系", root));
    assertThat(service.listDepartments()).containsExactlyInAnyOrder(renamed, a, moved, c);
    service.deleteDepartment(a.id());
    assertThat(departments.existsById(a.id())).isFalse();
    assertThat(service.getDepartment(c.id())).isEqualTo(c);
  }

  @Test
  @DisplayName("禁止新增根部门、移动根部门、移除非根上级以及直接或间接成环")
  protected void invalidParents() {
    Long a = service.createDepartment(command("学院", root)).id();
    Long b = service.createDepartment(command("系", a)).id();
    Long c = service.createDepartment(command("教研室", b)).id();
    reject(ErrorCode.CONFLICT, () -> service.createDepartment(command("第二根", null)));
    reject(ErrorCode.CONFLICT, () -> service.updateDepartment(root, command("学校", a)));
    reject(ErrorCode.CONFLICT, () -> service.updateDepartment(a, command("新名", null)));
    reject(ErrorCode.CONFLICT, () -> service.updateDepartment(a, command("新名", a)));
    reject(ErrorCode.CONFLICT, () -> service.updateDepartment(a, command("新名", c)));
    assertThat(service.getDepartment(a)).isEqualTo(new DepartmentResult(a, "学院", root));
  }

  @Test
  @DisplayName("根部门、有下级或仍有用户的部门不能删除")
  protected void deletionRules() {
    reject(ErrorCode.CONFLICT, () -> service.deleteDepartment(root));
    Long a = service.createDepartment(command("学院", root)).id();
    Long b = service.createDepartment(command("系", a)).id();
    reject(ErrorCode.CONFLICT, () -> service.deleteDepartment(a));
    UserEntity user = new UserEntity();
    user.setDepartmentId(b);
    user.setUsername("teacher");
    user.setStatus(ResourceStatus.DISABLED);
    user.setPasswordHash("x".repeat(60));
    user.setNameCiphertext(new byte[]{1});
    user.setPhoneCiphertext(new byte[]{2});
    user.setProfileMac(new byte[32]);
    user.setRoleSetMac(new byte[32]);
    users.save(user);
    reject(ErrorCode.CONFLICT, () -> service.deleteDepartment(b));
    assertThat(departments.count()).isEqualTo(3);
  }

  @Test
  @DisplayName("目标部门或指定上级不存在时返回资源不存在")
  protected void notFound() {
    Long missing = Long.MAX_VALUE;
    Long a = service.createDepartment(command("学院", root)).id();
    reject(ErrorCode.NOT_FOUND, () -> service.getDepartment(missing));
    reject(ErrorCode.NOT_FOUND, () -> service.deleteDepartment(missing));
    reject(ErrorCode.NOT_FOUND, () -> service.updateDepartment(missing, command("系", root)));
    reject(ErrorCode.NOT_FOUND, () -> service.createDepartment(command("系", missing)));
    reject(ErrorCode.NOT_FOUND, () -> service.updateDepartment(a, command("系", missing)));
  }

  @Test
  @DisplayName("五个部门操作分别按自己的接口标识鉴权，拒绝后部门不变")
  protected void authorization() {
    denied("listDepartments", service::listDepartments);
    denied("getDepartment", () -> service.getDepartment(root));
    denied("createDepartment", () -> service.createDepartment(command("学院", root)));
    denied("updateDepartment", () -> service.updateDepartment(root, command("大学", null)));
    denied("deleteDepartment", () -> service.deleteDepartment(root));
    assertThat(departments.findAll()).singleElement()
        .satisfies(department -> {
          assertThat(department.getId()).isEqualTo(root);
          assertThat(department.getName()).isEqualTo("学校");
          assertThat(department.getParentId()).isNull();
        });
  }

  private void denied(String operationId, Runnable action) {
    when(access.canAccessApi(operationId)).thenReturn(false);
    reject(ErrorCode.FORBIDDEN, action);
    verify(access).canAccessApi(operationId);
  }

  private ConfigureDepartmentCommand command(String name, Long parentId) {
    return new ConfigureDepartmentCommand(name, parentId);
  }

  private void reject(ErrorCode expected, Runnable action) {
    BusinessException failure = catchThrowableOfType(BusinessException.class, action::run);
    assertThat(failure.errorCode()).isEqualTo(expected);
  }
}
