package com.rbac2.unified.service.fullpower.application.role;

import com.rbac2.unified.service.fullpower.domain.collaboration.RoleDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationChanges;
import com.rbac2.unified.service.fullpower.domain.gateway.PendingPermissionRequests;
import com.rbac2.unified.service.fullpower.domain.model.Permission;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.Review;
import com.rbac2.unified.service.fullpower.domain.model.PermissionSettlement;
import com.rbac2.unified.service.fullpower.domain.model.Role;
import com.rbac2.unified.service.fullpower.domain.model.RoleConfiguration;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Authorization;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Details;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Page;
import com.rbac2.unified.service.fullpower.domain.model.RoleHierarchy.Selection;
import com.rbac2.unified.service.fullpower.domain.repository.RoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Application;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.AssignedRole;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Endpoint;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.Grant;
import com.rbac2.unified.service.port.request.result.ApprovalOptionResult;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.port.role.result.EffectivePermissionResult;
import com.rbac2.unified.service.port.role.result.RoleApplicationSummaryResult;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.role.result.RoleSummaryResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 为角色管理和审批装配同一套角色配置能力。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class RoleCatalogService {
  private final RoleRepository roles;
  private final AuthorizationChanges constraints;
  private final PendingPermissionRequests pending;
  private final OperationLogWriter audit;

  /** 组装当前事务的角色协作者。 */
  public RoleDependencies dependencies() {
    return new RoleDependencies(roles, constraints, new PermissionSettlement(pending), audit);
  }

  /** 创建业务角色草案。 */
  public Role draft(RoleConfiguration input) {
    return Role.create(input, dependencies());
  }

  /** 加载一致的角色和权限快照。 */
  public RoleHierarchy hierarchy() {
    return RoleHierarchy.from(roles.snapshot());
  }

  /** 在授权锁内读取角色关系。 */
  public RoleHierarchy lockHierarchy() {
    constraints.lockChanges();
    return hierarchy();
  }

  /** 绑定本次修改的目标角色。 */
  public Role load(RoleHierarchy graph, long id) {
    return graph.require(id).attach(dependencies());
  }

  /** 加载匹配的角色并映射继承摘要。 */
  public PageResult<RoleSummaryResult> list(ListRolesQuery query, String type) {
    Selection selection = roles.search(query.keyword(), type, query.page(), query.pageSize());
    Page page = hierarchy().summaries(selection);
    return new PageResult<>(page.roles().stream().map(row -> summary(page.graph(), row)).toList(),
        query.page(), query.pageSize(), page.total());
  }

  /** 汇总角色有效权限和直接继承关系。 */
  RoleSummaryResult summary(RoleHierarchy graph, RoleHierarchy.Summary summary) {
    Role role = summary.role();
    Set<Long> effective = summary.effective();
    return new RoleSummaryResult(role.id(), role.name(), role.description(), applications(graph, effective), role.type().name(),
        references(graph, role.parentRoleIds()), references(graph, summary.children()), role.directPermissionIds().size(), effective.size(),
        role.status().name());
  }

  /** 展示直接权限、有效权限来源和保留的配置记录。 */
  public RoleDetailsResult toResult(Details details) {
    RoleHierarchy graph = details.graph();
    Role role = details.summary().role();
    RoleSummaryResult summary = summary(graph, details.summary());
    List<EffectivePermissionResult> effective = details.effectivePermissions().stream().map(entry -> {
      Permission p = graph.permission(entry.permissionId());
      return new EffectivePermissionResult(p.id(), p.applicationId(), p.name(), p.code(), p.type(), p.parentId(),
          entry.acquisition().name(), references(graph, entry.sourceRoleIds()));
    }).toList();
    return new RoleDetailsResult(role.id(), role.name(), role.description(), summary.applications(), role.type().name(),
        summary.inheritedRoles(), summary.inheritedByRoles(), summary.directPermissionCount(),
        summary.effectivePermissionCount(), role.directPermissionIds().stream().sorted().toList(), effective,
        details.assigned(), role.status().name(),
        applications(graph, details.grants()));
  }

  /** 按角色标识顺序生成引用。 */
  List<RoleRefResult> references(RoleHierarchy graph, Collection<Long> ids) {
    return ids.stream().sorted().map(id -> new RoleRefResult(id, graph.require(id).name())).toList();
  }

  private List<RoleApplicationSummaryResult> applications(RoleHierarchy graph, Set<Long> permissionIds) {
    Map<Long, List<Permission>> byApp = new TreeMap<>();
    permissionIds.stream().map(graph::permission)
        .forEach(permission -> byApp.computeIfAbsent(permission.applicationId(), ignored -> new ArrayList<>()).add(permission));
    return byApp.entrySet().stream().map(entry -> new RoleApplicationSummaryResult(entry.getKey(),
        entry.getValue().getFirst().applicationName(), entry.getValue().size())).toList();
  }

  /** 使用统一权限视图，账号缺省权限与角色来源分别记录。 */
  public AuthorizationResult toResult(Authorization authorization) {
    List<AssignedRole> roles = authorization.roles().stream().map(item -> new AssignedRole(item.role().id(),
        item.role().name(), item.direct(), item.inherited(), item.effectiveInherited(), item.effective())).toList();
    return new AuthorizationResult(roles, applications(authorization.graph(), authorization.grants()));
  }

  private List<Application> applications(RoleHierarchy graph, List<RoleHierarchy.Grant> authorizations) {
    Map<Long, List<Grant>> grants = new TreeMap<>();
    Map<Long, Permission> applications = new TreeMap<>();
    authorizations.forEach(item -> {
      Permission permission = item.permission();
      List<Endpoint> routes = permission.login() ? List.of(Endpoint.login())
          : item.endpoints().stream()
              .map(route -> new Endpoint("BUSINESS", route.operationId(), route.method(), route.path(), route.id())).toList();
      Grant grant = new Grant(permission.id(), permission.name(), permission.code(), permission.type(), permission.parentId(),
          item.enabled(), references(graph, item.direct()), references(graph, item.inherited()), item.accountDefault(), routes);
      grants.computeIfAbsent(permission.applicationId(), ignored -> new ArrayList<>()).add(grant);
      applications.put(permission.applicationId(), permission);
    });
    return grants.entrySet().stream().map(entry -> {
      Permission app = applications.get(entry.getKey());
      return new Application(entry.getKey(), app.applicationCode(), app.applicationName(), entry.getValue());
    }).toList();
  }

  /** 按审核快照展示候选角色、额外权限和可选状态。 */
  public List<ApprovalOptionResult> toOptions(Review review) {
    return review.candidates() == null ? null : review.candidates().stream()
        .map(candidate -> new ApprovalOptionResult(toResult(candidate.role()),
            candidate.selectable(), candidate.extra())).toList();
  }
}
