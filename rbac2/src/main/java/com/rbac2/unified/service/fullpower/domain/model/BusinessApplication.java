package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.ApplicationDependencies;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.experimental.Accessors;

/** 应用登记及其权限目录，维护登录权限和授权约束。 */
@Getter
@Accessors(fluent = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class BusinessApplication {
  private static final String CENTER = "permission-center";

  private final Long id;
  private final String code;
  private final String name;
  private final boolean roleCodesEnabled;
  private final ResourceStatus status;

  @Getter(AccessLevel.NONE)
  private transient ApplicationDependencies dependencies;

  /** 还原持久化状态，仓储传入空依赖，加载后由目录装配。 */
  public static BusinessApplication restore(
      Long id,
      String code,
      String name,
      boolean roleCodesEnabled,
      ResourceStatus status,
      ApplicationDependencies dependencies) {
    return new BusinessApplication(id, code, name, roleCodesEnabled, status, dependencies);
  }

  /** 在当前用例内绑定协作端口。 */
  public BusinessApplication attach(ApplicationDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 生成新应用标识，默认启用。 */
  public static BusinessApplication create(String name, String code, ApplicationDependencies dependencies) {
    return new BusinessApplication(null, code == null ? "app-" + UUID.randomUUID() : code,
        name, false, ResourceStatus.ACTIVE, dependencies);
  }

  /** 新应用同时登记固定登录权限。 */
  public BusinessApplication register(SessionUser actor) {
    BusinessApplication saved = dependencies.applications().save(this).attach(dependencies);
    PermissionDefinition.create(saved.id, "登录应用", "application:login", PermissionType.LOGIN,
        null, List.of(), dependencies).register();
    dependencies.audit().recordGlobal(actor, "新增应用", "登记应用「" + name + "」", applicationTarget(saved));
    return saved;
  }

  /** 权限及其可用性和关联接口。 */
  public record PermissionView(PermissionDefinition permission, boolean available, List<Route> routes) {}

  /** 菜单与直属按钮。 */
  public record Menu(PermissionView permission, List<PermissionView> buttons) {}

  /** 应用下的菜单树及固定登录权限。 */
  public record Tree(BusinessApplication app, List<Menu> menus, PermissionView login) {}

  /** 应用状态变更在同一事务内验证有效授权。 */
  public BusinessApplication update(SessionUser actor, String name, String status) {
    String nextName = name == null ? this.name : name;
    ResourceStatus nextStatus = status == null ? this.status : ResourceStatus.valueOf(status);
    boolean statusChanged = !nextStatus.equals(this.status);
    boolean nameChanged = !nextName.equals(this.name);
    if (statusChanged && CENTER.equals(this.code)) {
      throw new ManagementFailure(FORBIDDEN, "权限中心应用保持启用。");
    }
    if (!statusChanged && !nameChanged) {
      return this;
    }
    BusinessApplication updated = dependencies.applications()
        .save(new BusinessApplication(id, code, nextName, roleCodesEnabled, nextStatus, dependencies))
        .attach(dependencies);
    if (statusChanged) {
      dependencies.constraints().validateRoleConfiguration();
      dependencies.audit().recordGlobal(actor, "修改应用状态", nextStatus.name(), applicationTarget(updated));
    }
    if (nameChanged) {
      dependencies.audit().recordGlobal(actor, "修改应用", "名称从「" + this.name + "」改为「" + nextName + "」",
          applicationTarget(updated));
    }
    return updated;
  }

  /** 新增权限时验证上级菜单及接口归属，并给总管理员补齐权限中心许可。 */
  public PermissionView addPermission(SessionUser actor, PermissionDefinition draft) {
    List<PermissionDefinition> entries = dependencies.applications().permissions(id);
    draft.requireParent(entries);
    PermissionDefinition saved = draft.register();
    if (CENTER.equals(this.code)) {
      dependencies.applications().grantToTotalAdministrator(saved.id());
    }
    dependencies.audit().recordGlobal(actor, "新增权限", "应用「" + this.name + "」，权限标识 " + saved.code(), permissionTarget(saved));
    return detail(saved, entries);
  }

  /** 修改权限资料，保护固定登录许可并审查变更后的授权。 */
  public PermissionView updatePermission(SessionUser actor, long id,
      String name, String code, String status, List<Long> apiIds) {
    List<PermissionDefinition> entries = dependencies.applications().permissions(this.id);
    PermissionDefinition before = find(entries, id, "该应用下不存在此权限。");
    before.requireEditable(name, code, status, apiIds, CENTER.equals(this.code));
    String nextName = name == null ? before.name() : name;
    String nextCode = code == null ? before.code() : code;
    ResourceStatus nextStatus = status == null ? before.status() : ResourceStatus.valueOf(status);
    List<String> changes = new ArrayList<>();
    boolean statusChanged = !nextStatus.equals(before.status());
    if (statusChanged) {
      changes.add("状态改为 " + nextStatus);
    }
    if (apiIds != null) {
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
    PermissionDefinition saved = before.attach(dependencies).revise(nextName, nextCode, nextStatus, apiIds)
        .update(apiIds != null);
    if (statusChanged) {
      dependencies.constraints().validateRoleConfiguration();
    }
    dependencies.audit().recordGlobal(actor, "修改权限", "应用「" + this.name + "」，" + String.join("，", changes),
        permissionTarget(saved));
    List<PermissionDefinition> updatedEntries = entries.stream()
        .map(entry -> entry.id() == id ? saved : entry).toList();
    return detail(saved, updatedEntries);
  }

  /** 读取菜单、按钮和独立登录权限，并计算当前可用状态。 */
  public Tree tree() {
    List<PermissionDefinition> entries = dependencies.applications().permissions(this.id);
    List<Menu> menus = entries.stream().filter(entry -> entry.type() == PermissionType.MENU)
        .map(menu -> new Menu(summary(menu, entries), entries.stream()
            .filter(entry -> menu.id().equals(entry.parentId())).map(entry -> summary(entry, entries)).toList()))
        .toList();
    PermissionView login = entries.stream().filter(entry -> entry.login())
        .findFirst().map(entry -> detail(entry, entries)).orElse(null);
    return new Tree(this, menus, login);
  }

  /** 读取本应用下的一项权限和已登记的关联接口。 */
  public PermissionView permission(long id) {
    List<PermissionDefinition> entries = dependencies.applications().permissions(this.id);
    return detail(find(entries, id, "权限不存在。"), entries);
  }

  private PermissionDefinition find(List<PermissionDefinition> entries, long id, String message) {
    return entries.stream().filter(entry -> entry.id() == id).findFirst()
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, message));
  }

  private PermissionView summary(PermissionDefinition permission, List<PermissionDefinition> entries) {
    return new PermissionView(permission, available(permission, entries), List.of());
  }

  private PermissionView detail(PermissionDefinition permission, List<PermissionDefinition> entries) {
    return new PermissionView(permission, available(permission, entries), dependencies.applications().routes(permission.id()));
  }

  private boolean available(PermissionDefinition permission, List<PermissionDefinition> entries) {
    return permission.available(status == ResourceStatus.ACTIVE, entries);
  }

  static Target applicationTarget(BusinessApplication app) {
    return new Target("APPLICATION", app.id(), app.name());
  }

  private Target permissionTarget(PermissionDefinition permission) {
    return new Target("PERMISSION", permission.id(), permission.name());
  }

  /** 在读取受保护资源前校验总管理员身份。 */
  public static void requireManagement(SessionUser actor) {
    actor.requireTotalAdmin();
  }

  /** 权限关联的接口及全部关联权限。 */
  public record Route(long id, String operationId, String method, String path, List<Long> permissionIds) {}
}
