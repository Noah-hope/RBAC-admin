package com.rbac2.unified.service.fullpower.application.role;

import static com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy.BUSINESS;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;

import com.rbac2.unified.service.fullpower.domain.role.RoleConfiguration.Change;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Selection;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.State;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.port.role.result.RoleDetailsResult;
import com.rbac2.unified.service.port.role.result.RoleSummaryResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.port.shared.result.RoleRefResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 角色查询、继承配置和删除的独立用例入口。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerRoleService implements RoleUseCase {
  private final RoleRepository roles;
  private final RoleCatalogService catalog;
  private final OperationLogWriter audit;

  /** 总管理员查看全部角色，部门管理员仅查看业务角色。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<RoleSummaryResult> list(SessionUser actor, ListRolesQuery query) {
    actor.requireAdministrator();
    String type = query.roleType();
    if (!actor.totalAdmin()) {
      requireBusiness(type == null ? BUSINESS : type);
      type = BUSINESS;
    }
    Selection selection = roles.search(query.keyword(), type, query.page(), query.pageSize());
    RoleHierarchy graph = new RoleHierarchy(roles.snapshot());
    RoleViews views = new RoleViews(roles, graph);
    return new PageResult<>(selection.ids().stream().map(graph::require).map(views::summary).toList(),
        query.page(), query.pageSize(), selection.total());
  }

  /** 查询角色和其授权来源。 */
  @Override
  @Transactional(readOnly = true)
  public RoleDetailsResult get(SessionUser actor, long id) {
    actor.requireAdministrator();
    RoleHierarchy graph = new RoleHierarchy(roles.snapshot());
    State role = graph.require(id);
    if (!actor.totalAdmin()) {
      requireBusiness(role.type());
    }
    return new RoleViews(roles, graph).details(role);
  }

  /** 新增角色、校验并记录成功审计。 */
  @Override
  @Transactional
  public RoleDetailsResult create(SessionUser actor, ConfigureRoleCommand input) {
    actor.requireTotalAdmin();
    long id = catalog.forChange().create(actor, RoleViews.draft(input));
    return get(actor, id);
  }

  /** 更新角色后只为实际发生的变化记录审计。 */
  @Override
  @Transactional
  public RoleDetailsResult update(SessionUser actor, long id, ConfigureRoleCommand input) {
    actor.requireTotalAdmin();
    Change change = catalog.forChange().update(id, RoleViews.draft(input));
    List<String> differences = describe(change);
    if (!differences.isEmpty()) {
      audit.recordGlobal(actor, "修改角色", String.join("，", differences), new Target("ROLE", id, input.getName()));
    }
    return get(actor, id);
  }

  /** 在权限中心锁保护下检查引用后删除角色。 */
  @Override
  @Transactional
  public void delete(SessionUser actor, long id) {
    actor.requireTotalAdmin();
    State state = catalog.forChange().remove(id);
    audit.recordGlobal(actor, "删除角色", "删除无用户关联且无继承关系的业务角色",
        new Target("ROLE", id, state.name()));
  }

  private List<String> describe(Change change) {
    State before = change.before();
    State after = change.proposed();
    List<String> changes = new ArrayList<>();
    if (!before.name().equals(after.name())) {
      changes.add("名称从「" + before.name() + "」改为「" + after.name() + "」");
    }
    if (!before.description().equals(after.description())) {
      changes.add("说明从「" + before.description() + "」改为「" + after.description() + "」");
    }
    if (!before.permissions().equals(after.permissions())) {
      changes.add("直接权限从 " + sorted(before.permissions()) + " 改为 " + sorted(after.permissions()));
    }
    if (!before.parents().equals(after.parents())) {
      RoleViews views = new RoleViews(roles, change.original());
      changes.add("继承角色从 " + names(views.references(before.parents())) + " 改为 "
          + names(views.references(after.parents())));
    }
    return changes;
  }

  private Set<Long> sorted(Set<Long> ids) {
    return new TreeSet<>(ids);
  }

  private String names(List<RoleRefResult> roles) {
    return roles.isEmpty() ? "无" : roles.stream()
        .map(role -> role.name() + "（ID=" + role.id() + "）").collect(Collectors.joining("、"));
  }

  private void requireBusiness(String type) {
    if (!BUSINESS.equals(type)) {
      throw new ManagementFailure(FORBIDDEN, "部门管理员只能查询业务角色。");
    }
  }
}
