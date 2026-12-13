package com.rbac2.unified.service.fullpower.domain.app;

import com.rbac2.unified.service.fullpower.domain.app.ApplicationRepository.Permission;
import com.rbac2.unified.service.fullpower.domain.app.ApplicationRepository.Route;
import com.rbac2.unified.service.fullpower.domain.app.ApplicationRepository.State;
import com.rbac2.unified.service.fullpower.domain.constraint.AuthorizationChanges;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

/** 应用登记及其权限目录，负责维护登录权限、菜单关系和接口归属。 */
@RequiredArgsConstructor
public final class ManagedApplication {
  private static final String ACTIVE = "ACTIVE";
  private static final String MENU = "MENU";
  private static final String LOGIN = "LOGIN";
  private static final String CENTER = "permission-center";

  private final State state;
  private final ApplicationRepository applications;
  private final AuthorizationChanges constraints;
  private final OperationLogWriter audit;

  public record PermissionView(Permission permission, boolean available, List<Route> routes) {}

  public record Menu(PermissionView permission, List<PermissionView> buttons) {}

  public record Tree(State app, List<Menu> menus, PermissionView login) {}

  /** 登记应用并建立独立的登录权限。 */
  public static State register(SessionUser actor, String name, String code,
      ApplicationRepository applications, OperationLogWriter audit) {
    State created = applications.save(new State(null, name,
        code == null ? "app-" + UUID.randomUUID() : code, ACTIVE));
    applications.savePermission(created.id(), new Permission(null, "登录应用", "application:login", LOGIN, null, ACTIVE));
    audit.recordGlobal(actor, "新增应用", "登记应用「" + name + "」", applicationTarget(created));
    return created;
  }

  /** 应用状态变更在同一事务内验证有效授权。 */
  public State update(SessionUser actor, String name, String status) {
    String nextName = name == null ? state.name() : name;
    String nextStatus = status == null ? state.status() : status;
    boolean statusChanged = !nextStatus.equals(state.status());
    boolean nameChanged = !nextName.equals(state.name());
    if (statusChanged && CENTER.equals(state.code())) {
      throw new ManagementFailure(FORBIDDEN, "权限中心应用保持启用。");
    }
    if (!statusChanged && !nameChanged) {
      return state;
    }
    State updated = applications.save(new State(state.id(), nextName, state.code(), nextStatus));
    if (statusChanged) {
      constraints.validateRoleConfiguration();
      audit.recordGlobal(actor, "修改应用状态", nextStatus, applicationTarget(updated));
    }
    if (nameChanged) {
      audit.recordGlobal(actor, "修改应用", "名称从「" + state.name() + "」改为「" + nextName + "」",
          applicationTarget(updated));
    }
    return updated;
  }

  /** 新增权限时验证上级菜单及接口归属，并给总管理员补齐权限中心许可。 */
  public PermissionView addPermission(SessionUser actor, String name, String code, String type,
      Long parentId, List<Long> apiIds) {
    List<Permission> entries = applications.permissions(state.id());
    if (MENU.equals(type)) {
      if (parentId != null) {
        throw new ManagementFailure(INVALID_REQUEST, "菜单权限的上级必须为空。");
      }
    } else if (entries.stream().noneMatch(entry -> entry.id().equals(parentId) && MENU.equals(entry.type()))) {
      throw new ManagementFailure(INVALID_REQUEST, "按钮权限的上级必须是同一应用的菜单。");
    }
    Permission saved = applications.savePermission(state.id(), new Permission(null, name, code, type, parentId, ACTIVE));
    link(saved.id(), apiIds == null ? List.of() : apiIds);
    if (CENTER.equals(state.code())) {
      applications.grantToTotalAdministrator(saved.id());
    }
    audit.recordGlobal(actor, "新增权限", "应用「" + state.name() + "」，权限标识 " + code, permissionTarget(saved));
    return detail(saved, entries);
  }

  /** 修改权限资料，保护固定登录许可并审查变更后的授权。 */
  public PermissionView updatePermission(SessionUser actor, long id, String name, String code,
      String status, List<Long> apiIds) {
    List<Permission> entries = applications.permissions(state.id());
    Permission before = find(entries, id, "该应用下不存在此权限。");
    if (name == null && code == null && status == null && apiIds == null) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写要修改的权限名称或标识。");
    }
    if (LOGIN.equals(before.type()) && (code != null || apiIds != null
        || status != null && CENTER.equals(state.code()) && !ACTIVE.equals(status))) {
      throw new ManagementFailure(INVALID_REQUEST, "固定登录权限不允许修改编码、接口或受保护的状态。");
    }
    String nextName = name == null ? before.name() : name;
    String nextCode = code == null ? before.code() : code;
    String nextStatus = status == null ? before.status() : status;
    List<String> changes = new ArrayList<>();
    boolean statusChanged = !nextStatus.equals(before.status());
    if (statusChanged) {
      changes.add("状态改为 " + nextStatus);
    }
    if (apiIds != null) {
      link(id, apiIds);
      changes.add("更新API关联");
    }
    if (!nextName.equals(before.name())) {
      changes.add("名称从「" + before.name() + "」改为「" + nextName + "」");
    }
    if (!nextCode.equals(before.code())) {
      changes.add("标识从 " + before.code() + " 改为 " + nextCode);
    }
    if (changes.isEmpty()) {
      return detail(before, entries);
    }
    Permission saved = applications.savePermission(state.id(),
        new Permission(id, nextName, nextCode, before.type(), before.parentId(), nextStatus));
    if (statusChanged) {
      constraints.validateRoleConfiguration();
    }
    audit.recordGlobal(actor, "修改权限", "应用「" + state.name() + "」，" + String.join("，", changes),
        permissionTarget(saved));
    return detail(saved, entries);
  }

  /** 读取菜单、按钮和独立登录权限，并计算当前可用状态。 */
  public Tree tree() {
    List<Permission> entries = applications.permissions(state.id());
    List<Menu> menus = entries.stream().filter(entry -> MENU.equals(entry.type()))
        .map(menu -> new Menu(summary(menu, entries), entries.stream()
            .filter(entry -> menu.id().equals(entry.parentId())).map(entry -> summary(entry, entries)).toList()))
        .toList();
    PermissionView login = entries.stream().filter(entry -> LOGIN.equals(entry.type()))
        .findFirst().map(entry -> detail(entry, entries)).orElse(null);
    return new Tree(state, menus, login);
  }

  /** 读取本应用下的一项权限和已登记的关联接口。 */
  public PermissionView permission(long id) {
    List<Permission> entries = applications.permissions(state.id());
    return detail(find(entries, id, "权限不存在。"), entries);
  }

  private void link(long permission, List<Long> apiIds) {
    if (!applications.containsRoutes(state.id(), apiIds)) {
      throw new ManagementFailure(INVALID_REQUEST, "请选择同一应用下已登记的API。");
    }
    applications.replaceRoutes(permission, apiIds);
  }

  private Permission find(List<Permission> entries, long id, String message) {
    return entries.stream().filter(entry -> entry.id() == id).findFirst()
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, message));
  }

  private PermissionView summary(Permission permission, List<Permission> entries) {
    return new PermissionView(permission, available(permission, entries), List.of());
  }

  private PermissionView detail(Permission permission, List<Permission> entries) {
    return new PermissionView(permission, available(permission, entries), applications.routes(permission.id()));
  }

  private boolean available(Permission permission, List<Permission> entries) {
    return ACTIVE.equals(state.status()) && ACTIVE.equals(permission.status())
        && (permission.parentId() == null || entries.stream().anyMatch(entry ->
            entry.id().equals(permission.parentId()) && ACTIVE.equals(entry.status())));
  }

  private static Target applicationTarget(State app) {
    return new Target("APPLICATION", app.id(), app.name());
  }

  private Target permissionTarget(Permission permission) {
    return new Target("PERMISSION", permission.id(), permission.name());
  }
}
