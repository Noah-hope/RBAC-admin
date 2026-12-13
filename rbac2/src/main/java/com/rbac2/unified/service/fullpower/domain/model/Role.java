package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;

import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.experimental.Accessors;

/** 业务角色及其直接权限和父角色。 */
@Getter
@Accessors(fluent = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class Role {
  private final Long id;
  private final RoleType type;
  private final String name;
  private final String description;
  private final ResourceStatus status;
  private final Set<Long> directPermissionIds;
  private final Set<Long> parentRoleIds;

  @Getter(AccessLevel.NONE)
  private transient RoleDependencies dependencies;

  /** 还原持久化状态，仓储传入空依赖，加载后由目录装配。 */
  public static Role restore(
      Long id,
      RoleType type,
      String name,
      String description,
      ResourceStatus status,
      Set<Long> directPermissionIds,
      Set<Long> parentRoleIds,
      RoleDependencies dependencies) {
    return new Role(id, type, name, description, status, Set.copyOf(directPermissionIds), Set.copyOf(parentRoleIds), dependencies);
  }

  /** 在当前用例内绑定协作端口。 */
  public Role attach(RoleDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 创建默认启用的业务角色。 */
  public static Role create(RoleConfiguration input, RoleDependencies dependencies) {
    return new Role(null, RoleType.BUSINESS, input.name(), input.description(), ResourceStatus.ACTIVE,
        Set.copyOf(input.permissions()), Set.copyOf(input.parents()), dependencies);
  }

  /** 在授权锁内保存并读取最新角色详情。 */
  public RoleHierarchy.Details register(SessionUser actor) {
    actor.requireTotalAdmin();
    dependencies.constraints().lockChanges();
    return saved(createUnderLock(actor));
  }

  private RoleHierarchy.Details saved(long id) {
    RoleHierarchy graph = RoleHierarchy.from(dependencies.roles().snapshot());
    return graph.details(graph.require(id), dependencies.roles());
  }

  /** 直接新增和审批通过均在取得授权写锁后保存。 */
  public long createUnderLock(SessionUser actor) {
    RoleHierarchy graph = RoleHierarchy.from(dependencies.roles().snapshot());
    graph.validateNew(this);
    long id = dependencies.roles().save(this);
    dependencies.constraints().validateRoleConfiguration();
    String parents = parentRoleIds.stream().sorted()
        .map(parent -> graph.require(parent).name() + "（ID=" + parent + "）")
        .collect(Collectors.joining("、"));
    dependencies.audit().recordGlobal(actor, "新增角色", "配置直接权限 ID " + directPermissionIds
        + "，继承角色 " + (parents.isEmpty() ? "无" : parents), new Target("ROLE", id, name));
    return id;
  }

  /** 保留原状态，验证角色和后代后同步已满足的申请。 */
  public RoleHierarchy.Details update(SessionUser actor, RoleConfiguration input, RoleHierarchy graph) {
    graph.editable(id);
    Role draft = new Role(id, type, input.name(), input.description(), status,
        Set.copyOf(input.permissions()), Set.copyOf(input.parents()), dependencies);
    graph.validateUpdate(draft);
    dependencies.roles().save(draft);
    dependencies.constraints().validateRoleConfiguration();
    dependencies.requests().settle(dependencies.roles().assignedUsers(graph.descendants(id)));
    List<String> differences = new RoleChange(this, draft, graph).describe();
    if (!differences.isEmpty()) {
      dependencies.audit().recordGlobal(actor, "修改角色", String.join("，", differences), new Target("ROLE", id, input.name()));
    }
    return saved(id);
  }

  /** 启停仅适用于业务角色，重复提交原状态时不写入或重复审计。 */
  public RoleHierarchy.Details changeStatus(SessionUser actor, String status, RoleHierarchy graph) {
    if (type != RoleType.BUSINESS) {
      throw new ManagementFailure(FORBIDDEN, "预置管理角色不可停用。");
    }
    if (this.status.name().equals(status)) {
      return graph.details(this, dependencies.roles());
    }
    dependencies.roles().changeStatus(id, status);
    dependencies.constraints().validateRoleConfiguration();
    dependencies.audit().recordGlobal(actor, "修改角色状态", status, new Target("ROLE", id, name));
    return saved(id);
  }

  /** 删除前校验用户、继承与约束引用。 */
  public void remove(SessionUser actor, RoleHierarchy graph) {
    graph.editable(id);
    graph.validateRemoval(this, dependencies.roles().assignedCount(id), dependencies.roles().referencedByConstraint(id));
    dependencies.roles().delete(id);
    dependencies.audit().recordGlobal(actor, "删除角色", "删除无用户关联且无继承关系的业务角色",
        new Target("ROLE", id, name));
  }

  /** 在读取受保护资源前校验总管理员身份。 */
  public static void requireManagement(SessionUser actor) {
    actor.requireTotalAdmin();
  }
}
