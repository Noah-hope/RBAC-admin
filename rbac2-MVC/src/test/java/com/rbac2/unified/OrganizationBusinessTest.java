package com.rbac2.unified;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rbac2.unified.infrastructure.persistence.entity.DepartmentEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserRoleEntity;
import com.rbac2.unified.infrastructure.persistence.repository.DepartmentJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.SessionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserRoleJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.ddd.application.department.DddDepartmentApplicationService;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.Department;
import com.rbac2.unified.service.ddd.domain.model.DepartmentTree;
import com.rbac2.unified.service.ddd.domain.model.Permission;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.model.Role;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.port.common.CurrentIdentity;
import com.rbac2.unified.service.port.common.PasswordHasher;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.department.DepartmentUsageGateway;
import com.rbac2.unified.service.port.department.command.ConfigureDepartmentCommand;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import com.rbac2.unified.service.port.permission.PermissionType;
import com.rbac2.unified.service.port.user.AssignmentAction;
import com.rbac2.unified.service.port.user.command.BatchAssignRolesCommand;
import com.rbac2.unified.service.structured.constraint.StructuredConstraints;
import com.rbac2.unified.service.structured.department.DepartmentScope;
import com.rbac2.unified.service.structured.role.StructuredGrants;
import com.rbac2.unified.service.structured.user.StructuredUserService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** 根部门下设甲、乙，甲下设丙，丙下设丁。 */
class OrganizationBusinessTest {
  private final Department root = Department.restore(1L, "根", null);
  private final Department a = Department.restore(2L, "甲", root.getId());
  private final Department b = Department.restore(3L, "乙", root.getId());
  private final Department c = Department.restore(4L, "丙", a.getId());
  private final Department d = Department.restore(5L, "丁", c.getId());
  private final List<Department> nodes = List.of(root, a, b, c, d);
  private final DepartmentTree tree = new DepartmentTree(nodes);

  @Test
  @DisplayName("BE-R4c-03、BE-R4e-07、BE-R4e-08 新增和调整部门时须保留唯一根部门")
  void uniqueRoot() {
    expectError(ErrorCode.CONFLICT, () -> Department.create("新根", null, tree));
    expectError(ErrorCode.CONFLICT, () -> c.moveUnder(null, tree));
    expectError(ErrorCode.CONFLICT, () -> root.moveUnder(b.getId(), tree));
    assertThat(root.getParentId()).isNull();
    assertThat(c.getParentId()).isEqualTo(a.getId());
  }

  @Test
  @DisplayName("BE-R4e-04、BE-R4e-05、BE-R4e-06、BE-R4e-09 上级成环或不存在时不保存改名和迁移")
  void rejectedMoveKeepsNameAndParent() {
    DepartmentRepository departments = mock(DepartmentRepository.class);
    when(departments.findAll()).thenReturn(nodes);
    when(departments.findById(a.getId())).thenReturn(Optional.of(a));
    when(departments.findById(c.getId())).thenReturn(Optional.of(c));
    DddDepartmentApplicationService service = new DddDepartmentApplicationService(
        departments, mock(DepartmentUsageGateway.class));

    for (Department target : List.of(a, c, d)) {
      ConfigureDepartmentCommand move = new ConfigureDepartmentCommand("新名称", target.getId());
      expectError(ErrorCode.CONFLICT, () -> service.updateDepartment(a.getId(), move));
      assertThat(a.getName()).isEqualTo("甲");
      assertThat(a.getParentId()).isEqualTo(root.getId());
    }
    ConfigureDepartmentCommand missing = new ConfigureDepartmentCommand("新名称", 99L);
    expectError(ErrorCode.NOT_FOUND, () -> service.updateDepartment(c.getId(), missing));
    assertThat(c.getName()).isEqualTo("丙");
    assertThat(c.getParentId()).isEqualTo(a.getId());
    assertThat(d.getParentId()).isEqualTo(c.getId());
    verify(departments, never()).save(any());
  }

  @Test
  @DisplayName("BE-R4e-02、BE-R4e-03 整支迁移后，原上级和新上级的管理范围同时变化")
  void moveSubtree() {
    assertThat(tree.subtreeOf(a.getId())).containsExactlyInAnyOrder(2L, 4L, 5L);
    assertThat(tree.subtreeOf(b.getId())).containsExactly(3L);
    c.moveUnder(b.getId(), tree);
    c.rename("丙分部");
    DepartmentTree moved = new DepartmentTree(nodes);

    assertThat(moved.childrenOf(b.getId())).extracting(Department::getName).containsExactly("丙分部");
    assertThat(moved.childrenOf(c.getId())).extracting(Department::getId).containsExactly(d.getId());
    assertThat(moved.subtreeOf(a.getId())).containsExactly(2L);
    assertThat(moved.subtreeOf(b.getId())).containsExactlyInAnyOrder(3L, 4L, 5L);
    assertThat(moved.subtreeOf(root.getId())).containsExactlyInAnyOrder(1L, 2L, 3L, 4L, 5L);
  }

  @Test
  @DisplayName("BE-R4e-01 丁调至根部门下后，不再属于丙和甲的管理范围")
  void moveToRoot() {
    assertThat(d.getParentId()).isEqualTo(c.getId());
    d.moveUnder(root.getId(), tree);
    DepartmentTree moved = new DepartmentTree(nodes);

    assertThat(d.getParentId()).isEqualTo(root.getId());
    assertThat(moved.childrenOf(root.getId())).extracting(Department::getId)
        .containsExactlyInAnyOrder(a.getId(), b.getId(), d.getId());
    assertThat(moved.childrenOf(c.getId())).isEmpty();
    assertThat(moved.subtreeOf(a.getId())).containsExactlyInAnyOrder(a.getId(), c.getId());
  }

  @Test
  @DisplayName("BE-R4f-01、BE-R4f-02、BE-R4f-03、BE-R4f-04 仅无下级且无用户的非根部门可删除")
  void departmentDeletion() {
    DepartmentTree singleRoot = new DepartmentTree(List.of(root));
    expectError(ErrorCode.CONFLICT, () -> root.requireDeletable(singleRoot, false));
    expectError(ErrorCode.CONFLICT, () -> c.requireDeletable(tree, false));
    expectError(ErrorCode.CONFLICT, () -> d.requireDeletable(tree, true));
    d.requireDeletable(tree, false);
  }

  @Test
  @DisplayName("BE-R5a-02、BE-R5a-03、BE-R5a-04、BE-R5a-05 查询用户时区分直属、下级和越界部门")
  void userQueryScope() {
    assertThat(tree.userQueryScope(root.getId(), null, false)).containsExactlyInAnyOrder(1L, 2L, 3L, 4L, 5L);
    assertThat(tree.userQueryScope(a.getId(), null, false)).containsExactlyInAnyOrder(2L, 4L, 5L);
    assertThat(tree.userQueryScope(a.getId(), a.getId(), false)).containsExactly(2L);
    assertThat(tree.userQueryScope(a.getId(), c.getId(), true)).containsExactlyInAnyOrder(4L, 5L);
    for (Department outside : List.of(root, b)) {
      expectError(ErrorCode.FORBIDDEN, () -> tree.userQueryScope(a.getId(), outside.getId(), true));
    }
  }

  @Test
  @DisplayName("BE-R5e-01、BE-R5e-02、BE-R5e-03、BE-R5e-04 调动校验调出和调入范围，保留全部直接角色")
  void transferUser() {
    User inside = member(11L, c);
    User outside = member(12L, b);
    expectError(ErrorCode.FORBIDDEN, () -> outside.transferTo(a.getId(), a.getId(), tree));
    assertThat(outside.getDepartmentId()).isEqualTo(b.getId());
    expectError(ErrorCode.FORBIDDEN, () -> inside.transferTo(b.getId(), a.getId(), tree));
    assertThat(inside.getDepartmentId()).isEqualTo(c.getId());
    expectError(ErrorCode.NOT_FOUND, () -> inside.transferTo(99L, a.getId(), tree));
    assertThat(inside.getDepartmentId()).isEqualTo(c.getId());
    inside.transferTo(d.getId(), a.getId(), tree);
    assertThat(inside.getDepartmentId()).isEqualTo(d.getId());
    assertThat(inside.getRoleIds()).containsExactlyInAnyOrder(41L, 42L);
  }

  @Test
  @DisplayName("BE-R5g-03 用户撤销最后一个直接角色后才可删除")
  void userDeletion() {
    User user = member(11L, c);
    assertThat(user.revokeRoles(Set.of(41L))).isTrue();
    expectError(ErrorCode.CONFLICT, user::requireDeletable);
    assertThat(user.getRoleIds()).containsExactly(42L);
    assertThat(user.revokeRoles(Set.of(42L))).isTrue();
    assertThat(user.getRoleIds()).isEmpty();
    user.requireDeletable();
  }

  @Test
  @DisplayName("BE-R5h-01、BE-R5h-02、BE-R5h-03 首次授权、全量替换和清空后重新判断有效权限")
  void replaceDirectRoles() {
    BusinessApplication app = BusinessApplication.restore(7L, "courses", "课程", ResourceStatus.ACTIVE);
    PermissionCatalog catalog = coursePermissions(app);
    RoleHierarchy roles = new RoleHierarchy(List.of(
        Role.restore(41L, "编辑", "", ResourceStatus.ACTIVE, Set.of(), Set.of(51L)),
        Role.restore(42L, "查阅", "", ResourceStatus.ACTIVE, Set.of(), Set.of(52L)),
        Role.restore(43L, "发布", "", ResourceStatus.ACTIVE, Set.of(), Set.of(53L))));
    User user = User.create("member", "成员", "123", "test", c.getId());
    assertThat(user.getRoleIds()).isEmpty();
    assertThat(user.replaceRoles(Set.of(41L))).isTrue();
    assertThat(user.getRoleIds()).containsExactly(41L);
    assertThat(user.effectivePermissions(app, roles, catalog)).containsExactly(51L);

    assertThat(user.replaceRoles(Set.of(41L, 42L))).isTrue();
    assertThat(user.getRoleIds()).containsExactlyInAnyOrder(41L, 42L);
    assertThat(user.replaceRoles(Set.of(42L, 43L))).isTrue();
    assertThat(user.replaceRoles(Set.of(43L, 42L))).isFalse();
    assertThat(user.getRoleIds()).containsExactlyInAnyOrder(42L, 43L);
    assertThat(user.effectivePermissions(app, roles, catalog)).containsExactlyInAnyOrder(52L, 53L);

    assertThat(user.replaceRoles(Set.of())).isTrue();
    assertThat(user.getRoleIds()).isEmpty();
    assertThat(user.effectivePermissions(app, roles, catalog)).isEmpty();
  }

  @Test
  @DisplayName("BE-R5h-04 撤销查阅角色的直接分配后，仍可通过编辑角色继承查阅权限")
  void retainInheritedRole() {
    BusinessApplication app = BusinessApplication.restore(7L, "courses", "课程", ResourceStatus.ACTIVE);
    PermissionCatalog catalog = coursePermissions(app);
    RoleHierarchy roles = new RoleHierarchy(List.of(
        Role.restore(41L, "编辑", "", ResourceStatus.ACTIVE, Set.of(42L), Set.of(51L)),
        Role.restore(42L, "查阅", "", ResourceStatus.ACTIVE, Set.of(), Set.of(52L))));
    User user = member(11L, c);
    assertThat(user.getRoleIds()).containsExactlyInAnyOrder(41L, 42L);
    assertThat(user.replaceRoles(Set.of(41L))).isTrue();

    assertThat(user.getRoleIds()).containsExactly(41L);
    assertThat(roles.effectiveRoles(user.getRoleIds())).containsExactlyInAnyOrder(41L, 42L);
    assertThat(user.effectivePermissions(app, roles, catalog)).containsExactlyInAnyOrder(51L, 52L);
  }

  @Test
  @DisplayName("BE-R5i-03、BE-R5i-04 批量增授仅更新缺少该角色的用户，重复提交无变化")
  void grantOnlyMissingRole() {
    UserRoleJpaRepository links = mock(UserRoleJpaRepository.class);
    StructuredConstraints constraints = mock(StructuredConstraints.class);
    StructuredUserService service = batchService(links, constraints, d);
    List<UserRoleEntity> assigned = new ArrayList<>();
    assigned.add(new UserRoleEntity(11L, 41L));
    when(links.findByUserIdIn(Set.of(11L, 12L))).thenReturn(assigned);
    when(links.save(any(UserRoleEntity.class))).thenAnswer(call -> {
      UserRoleEntity saved = call.getArgument(0);
      assigned.add(saved);
      return saved;
    });
    BatchAssignRolesCommand grant = new BatchAssignRolesCommand(
        List.of(11L, 12L), List.of(41L), AssignmentAction.GRANT);

    assertThat(service.batchAssignRoles(grant).changedUserIds()).containsExactly(12L);
    assertThat(service.batchAssignRoles(grant).changedUserIds()).isEmpty();
    verify(constraints).validateUserRoleChanges(Map.of(12L, Set.of(41L)));
    assertThat(assigned).extracting(UserRoleEntity::getUserId, UserRoleEntity::getRoleId)
        .containsExactlyInAnyOrder(tuple(11L, 41L), tuple(12L, 41L));
    verify(links, never()).deleteById(any());
  }

  @Test
  @DisplayName("BE-R5i-08 批次中第二人越界，增授和撤销均不写入第一人的变更")
  void rejectMixedScopeBatch() {
    UserRoleJpaRepository links = mock(UserRoleJpaRepository.class);
    StructuredUserService service = batchService(links, mock(StructuredConstraints.class), b);
    List<Long> ids = List.of(11L, 12L);
    when(links.findByUserIdIn(Set.copyOf(ids))).thenReturn(
        List.of(new UserRoleEntity(11L, 41L), new UserRoleEntity(12L, 41L)));
    BatchAssignRolesCommand grant = new BatchAssignRolesCommand(ids, List.of(42L), AssignmentAction.GRANT);
    BatchAssignRolesCommand revoke = new BatchAssignRolesCommand(ids, List.of(41L), AssignmentAction.REVOKE);

    expectError(ErrorCode.FORBIDDEN, () -> service.batchAssignRoles(grant));
    expectError(ErrorCode.FORBIDDEN, () -> service.batchAssignRoles(revoke));
    verify(links, never()).save(any(UserRoleEntity.class));
    verify(links, never()).deleteById(any());
  }

  /** 建立已分配两个直接角色的用户。 */
  private User member(long id, Department department) {
    return User.restore(id, "member" + id, "成员", "123", "test", department.getId(),
        ResourceStatus.ACTIVE, Set.of(41L, 42L));
  }

  /** 编辑、查阅和发布分别配置为独立按钮，便于核对每次授权变化。 */
  private PermissionCatalog coursePermissions(BusinessApplication app) {
    Long appId = app.getId();
    return PermissionCatalog.forApplications(List.of(
        Permission.restore(51L, appId, null, "编辑", "course:edit", PermissionType.BUTTON, ResourceStatus.ACTIVE),
        Permission.restore(52L, appId, null, "查阅", "course:view", PermissionType.BUTTON, ResourceStatus.ACTIVE),
        Permission.restore(53L, appId, null, "发布", "course:publish", PermissionType.BUTTON, ResourceStatus.ACTIVE)),
        List.of(app));
  }

  /** 甲部门管理者发起批量授权，首名用户属于丙，第二名用户可来自丁或乙。 */
  private StructuredUserService batchService(UserRoleJpaRepository links, StructuredConstraints constraints,
      Department secondDepartment) {
    DepartmentJpaRepository departments = mock(DepartmentJpaRepository.class);
    when(departments.findAll()).thenReturn(nodes.stream().map(node -> {
      DepartmentEntity entity = new DepartmentEntity();
      entity.setId(node.getId());
      entity.setParentId(node.getParentId());
      return entity;
    }).toList());
    when(departments.existsById(b.getId())).thenReturn(true);
    UserJpaRepository users = mock(UserJpaRepository.class);
    when(users.findById(10L)).thenReturn(Optional.of(account(10L, a)));
    when(users.findAllById(List.of(11L, 12L))).thenReturn(List.of(account(11L, c), account(12L, secondDepartment)));
    return new StructuredUserService(new DepartmentScope(departments),
        () -> new CurrentIdentity(10L, "permission-center"), users, links, departments,
        mock(SessionJpaRepository.class), mock(PasswordHasher.class), mock(ProtectedData.class),
        mock(StructuredGrants.class), constraints);
  }

  /** 仅提供批量授权计算所需的用户、部门和启停状态。 */
  private UserEntity account(long id, Department department) {
    UserEntity user = new UserEntity();
    user.setId(id);
    user.setDepartmentId(department.getId());
    user.setStatus(ResourceStatus.ACTIVE);
    return user;
  }

  /** 区分越界、目标不存在和业务冲突。 */
  private void expectError(ErrorCode expected, Executable operation) {
    assertThat(assertThrows(BusinessException.class, operation).errorCode()).isEqualTo(expected);
  }

  /** 单独改变一项条件，区分名称或账号命中与直接角色、状态必须同时满足的规则。 */
  @Test
  @DisplayName("BE-R5a-13 用户名和姓名均忽略大小写，状态或直接角色不符时排除")
  void combinedUserFilter() {
    User member = User.restore(11L, "Student2026", "Alice Chen", "分机A", "hash", c.getId(),
        ResourceStatus.ACTIVE, Set.of(41L));
    Role parent = Role.restore(42L, "上级", "", ResourceStatus.ACTIVE, Set.of(), Set.of());
    Role child = Role.restore(41L, "下级", "", ResourceStatus.ACTIVE, Set.of(42L), Set.of());
    RoleHierarchy roles = new RoleHierarchy(List.of(parent, child));
    assertThat(roles.effectiveRoles(member.getRoleIds())).containsExactlyInAnyOrder(41L, 42L);
    assertThat(member.matchesQuery(ResourceStatus.ACTIVE, 41L, "sTuDeNt")).isTrue();
    assertThat(member.matchesQuery(ResourceStatus.ACTIVE, 41L, "CHEN")).isTrue();
    assertThat(member.matchesQuery(ResourceStatus.DISABLED, 41L, "CHEN")).isFalse();
    assertThat(member.matchesQuery(ResourceStatus.ACTIVE, 42L, "CHEN")).isFalse();
    assertThat(member.matchesQuery(ResourceStatus.ACTIVE, 41L, "other")).isFalse();
  }

  /** 撤销只能改变直接分配，不能拆掉下级角色的继承边。 */
  @Test
  @DisplayName("BE-R5i-13 撤销仅继承的角色或重复撤销时不报告变化")
  void revokeOnlyDirectRole() {
    User user = member(11L, c);
    RoleHierarchy roles = new RoleHierarchy(List.of(
        Role.restore(41L, "编辑", "", ResourceStatus.ACTIVE, Set.of(42L), Set.of()),
        Role.restore(42L, "查阅", "", ResourceStatus.ACTIVE, Set.of(), Set.of())));
    assertThat(user.revokeRoles(Set.of(42L))).isTrue();
    assertThat(user.revokeRoles(Set.of(42L))).isFalse();
    assertThat(user.getRoleIds()).containsExactly(41L);
    assertThat(roles.effectiveRoles(user.getRoleIds())).containsExactlyInAnyOrder(41L, 42L);
  }
}
