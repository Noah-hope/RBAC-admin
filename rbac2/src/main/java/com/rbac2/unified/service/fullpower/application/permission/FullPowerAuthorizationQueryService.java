package com.rbac2.unified.service.fullpower.application.permission;

import com.rbac2.unified.service.fullpower.application.department.DepartmentCatalogService;
import com.rbac2.unified.service.fullpower.application.role.RoleViews;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
import com.rbac2.unified.service.fullpower.domain.user.AuthorizationAccountRepository;
import com.rbac2.unified.service.fullpower.domain.user.AuthorizationAccountRepository.Account;
import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.permission.AuthorizationQueryUseCase;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.AssignedRole;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.User;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.UserDetails;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.OUTSIDE_MANAGEMENT_SCOPE;

/** 查询管理范围内用户的直接角色、继承角色与授权来源。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerAuthorizationQueryService implements AuthorizationQueryUseCase {
  private final AuthorizationAccountRepository users;
  private final RoleRepository roles;
  private final DepartmentCatalogService departments;

  /** 保留已配置但因停用而暂未生效的角色和权限。 */
  @Override
  @Transactional(readOnly = true)
  public UserDetails user(SessionUser actor, long userId) {
    Set<Long> scope = "TOTAL_ADMIN".equals(actor.managementRole()) ? null
        : departments.directory().managedDepartmentIds(actor);
    long department = users.department(userId)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "用户不存在。"));
    if (scope != null && !scope.contains(department)) {
      throw new ManagementFailure(OUTSIDE_MANAGEMENT_SCOPE, "请选择本部门或下级部门内的对象。");
    }
    Account account = users.account(userId);
    Set<Long> direct = users.directRoles(userId);
    RoleHierarchy graph = new RoleHierarchy(roles.snapshot());
    boolean active = RoleHierarchy.ACTIVE.equals(account.status());
    Set<Long> configured = graph.ancestors(direct, false);
    Set<Long> effective = active ? graph.ancestors(direct, true) : Set.of();
    Set<Long> inherited = graph.inherited(direct, false);
    Set<Long> effectiveInherited = active ? graph.inherited(direct, true) : Set.of();
    List<AssignedRole> roleRows = configured.stream().map(id ->
        new AssignedRole(id, graph.require(id).name(), direct.contains(id), inherited.contains(id),
            effectiveInherited.contains(id), effective.contains(id))).toList();
    RoleViews views = new RoleViews(roles, graph);
    AuthorizationResult authorization = new AuthorizationResult(roleRows, views.authorizedApplications(direct,
        graph.sources(direct, false), active ? graph.sources(direct, true) : java.util.Map.of(), active));
    return new UserDetails(new User(account.id(), account.username(), account.name(),
        new DepartmentRefResult(department, account.department()), account.status()), authorization);
  }
}
