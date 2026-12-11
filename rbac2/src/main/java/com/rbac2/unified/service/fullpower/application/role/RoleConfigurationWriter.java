package com.rbac2.unified.service.fullpower.application.role;

import com.rbac2.unified.service.fullpower.application.constraint.AuthorizationConstraintChecks;
import com.rbac2.unified.service.fullpower.application.request.FullPowerPermissionRequestSettlement;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.State;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import static com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy.ACTIVE;
import static com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy.BUSINESS;

/** 单一配置事务流程，供角色管理和角色创建审核使用。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class RoleConfigurationWriter {
  private final RoleRepository roles;
  private final AuthorizationConstraintChecks constraints;
  private final FullPowerPermissionRequestSettlement requests;
  private final OperationLogWriter audit;

  /** 保存前后的角色配置、用于审计和读取的原关系图。 */
  public record Change(State before, State proposed, long id, RoleHierarchy original) {}

  /** 验证待提交的角色申请配置。 */
  public void validateNew(ConfigureRoleCommand input) {
    new RoleHierarchy(roles.snapshot()).validateNew(proposed(null, ACTIVE, input));
  }

  /** 新增后在调用方事务内验证两类授权关系。 */
  @Transactional(propagation = Propagation.MANDATORY)
  public Change create(ConfigureRoleCommand input) {
    constraints.lockChanges();
    RoleHierarchy graph = new RoleHierarchy(roles.snapshot());
    State draft = proposed(null, ACTIVE, input);
    graph.validateNew(draft);
    long id = roles.save(draft);
    constraints.validateRoleConfiguration();
    return new Change(null, draft, id, graph);
  }

  /** 更新角色时同步后代的权限及受影响用户的待审核申请。 */
  @Transactional(propagation = Propagation.MANDATORY)
  public Change update(long id, ConfigureRoleCommand input) {
    constraints.lockChanges();
    RoleHierarchy graph = new RoleHierarchy(roles.snapshot());
    State before = graph.editable(id);
    State draft = proposed(id, before.status(), input);
    graph.validateUpdate(draft);
    roles.save(draft);
    constraints.validateRoleConfiguration();
    requests.settle(roles.assignedUsers(graph.descendants(id)));
    return new Change(before, draft, id, graph);
  }

  /** 两个角色创建入口保留相同的角色审计。 */
  public void recordCreation(SessionUser actor, Change change, ConfigureRoleCommand input) {
    String parents = input.getInheritedRoleIds().stream().sorted()
        .map(id -> change.original().require(id).name() + "（ID=" + id + "）")
        .collect(Collectors.joining("、"));
    audit.recordGlobal(actor, "新增角色", "配置直接权限 ID " + input.getPermissionIds()
        + "，继承角色 " + (parents.isEmpty() ? "无" : parents), new Target("ROLE", change.id(), input.getName()));
  }

  private State proposed(Long id, String status, ConfigureRoleCommand input) {
    return new State(id, input.getName(), input.getDescription(), BUSINESS, status,
        Set.copyOf(input.getPermissionIds()), Set.copyOf(input.getInheritedRoleIds()));
  }
}
