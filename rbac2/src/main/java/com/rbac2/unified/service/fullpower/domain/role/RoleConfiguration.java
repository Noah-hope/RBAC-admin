package com.rbac2.unified.service.fullpower.domain.role;

import static com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy.ACTIVE;
import static com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy.BUSINESS;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;

import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.permission.PermissionSettlement;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.State;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;

/** 在同一授权写事务中维护业务角色、继承关系和受影响用户的申请。 */
@RequiredArgsConstructor
public final class RoleConfiguration {
  private final RoleRepository roles;
  private final AuthorizationChanges constraints;
  private final PermissionSettlement requests;
  private final OperationLogWriter audit;

  /** 保留提交顺序用于申请快照，实际配置按集合处理。 */
  public record Draft(String name, String description, List<Long> permissions, List<Long> parents) {
    /** 新建业务角色默认启用。 */
    public State newRole() {
      return state(null, ACTIVE);
    }

    private State state(Long id, String status) {
      return new State(id, name, description, BUSINESS, status, Set.copyOf(permissions), Set.copyOf(parents));
    }
  }

  /** 审计所需的原配置、实际配置和变更前继承图。 */
  public record Change(State before, State proposed, RoleHierarchy original) {}

  /** 直接创建与审批创建使用同一校验顺序，并在校验成功后记录角色。 */
  public long create(SessionUser actor, Draft input) {
    RoleHierarchy graph = new RoleHierarchy(roles.snapshot());
    State draft = input.newRole();
    graph.validateNew(draft);
    long id = roles.save(draft);
    constraints.validateRoleConfiguration();
    String parents = input.parents().stream().sorted()
        .map(parent -> graph.require(parent).name() + "（ID=" + parent + "）")
        .collect(Collectors.joining("、"));
    audit.recordGlobal(actor, "新增角色", "配置直接权限 ID " + input.permissions()
        + "，继承角色 " + (parents.isEmpty() ? "无" : parents), new Target("ROLE", id, input.name()));
    return id;
  }

  /** 保留原状态，验证角色和后代后同步已满足的申请。 */
  public Change update(long id, Draft input) {
    RoleHierarchy graph = new RoleHierarchy(roles.snapshot());
    State before = graph.editable(id);
    State draft = input.state(id, before.status());
    graph.validateUpdate(draft);
    roles.save(draft);
    constraints.validateRoleConfiguration();
    requests.settle(roles.assignedUsers(graph.descendants(id)));
    return new Change(before, draft, graph);
  }

  /** 启停仅适用于业务角色，重复提交原状态时不写入或重复审计。 */
  public RoleHierarchy changeStatus(SessionUser actor, long id, String status) {
    RoleHierarchy graph = new RoleHierarchy(roles.snapshot());
    State role = graph.require(id);
    if (!BUSINESS.equals(role.type())) {
      throw new ManagementFailure(FORBIDDEN, "预置管理角色不可停用。");
    }
    if (role.status().equals(status)) {
      return graph;
    }
    roles.changeStatus(id, status);
    constraints.validateRoleConfiguration();
    audit.recordGlobal(actor, "修改角色状态", status, new Target("ROLE", id, role.name()));
    return new RoleHierarchy(roles.snapshot());
  }

  /** 删除前校验用户、继承与约束引用。 */
  public State remove(long id) {
    RoleHierarchy graph = new RoleHierarchy(roles.snapshot());
    State role = graph.editable(id);
    graph.validateRemoval(role, roles.assignedCount(id), roles.referencedByConstraint(id));
    roles.delete(id);
    return role;
  }
}
