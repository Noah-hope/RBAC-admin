package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;

import com.rbac2.unified.service.fullpower.domain.collaboration.ApplicationDependencies;
import com.rbac2.unified.service.fullpower.domain.repository.ApplicationRepository;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Set;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.experimental.Accessors;

/** 应用内的权限定义，维护菜单层级和保留登录权限。 */
@Getter
@Accessors(fluent = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class PermissionDefinition {
  private final Long id;
  private final Long applicationId;
  private final Long parentId;
  private final String name;
  private final String code;
  private final PermissionType type;
  private final ResourceStatus status;
  private final Set<Long> apiIds;

  @Getter(AccessLevel.NONE)
  private transient ApplicationDependencies dependencies;

  /** 还原持久化状态，仓储传入空依赖，加载后由目录装配。 */
  public static PermissionDefinition restore(
      Long id,
      Long applicationId,
      Long parentId,
      String name,
      String code,
      PermissionType type,
      ResourceStatus status,
      Set<Long> apiIds,
      ApplicationDependencies dependencies) {
    return new PermissionDefinition(id, applicationId, parentId, name, code, type, status, Set.copyOf(apiIds), dependencies);
  }

  /** 在当前用例内绑定协作端口。 */
  public PermissionDefinition attach(ApplicationDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 创建应用下的权限和接口关联。 */
  public static PermissionDefinition create(long applicationId, String name, String code, PermissionType type,
      Long parentId, List<Long> apiIds, ApplicationDependencies dependencies) {
    return new PermissionDefinition(null, applicationId, parentId, name, code, type, ResourceStatus.ACTIVE,
        apiIds == null ? Set.of() : Set.copyOf(apiIds), dependencies);
  }

  /** 菜单只能位于顶层，按钮须从属于本应用的菜单。 */
  public void requireParent(List<PermissionDefinition> entries) {
    if (type == PermissionType.MENU) {
      if (parentId != null) {
        throw new ManagementFailure(INVALID_REQUEST, "菜单权限的上级必须为空。");
      }
    } else if (entries.stream().noneMatch(entry -> entry.id.equals(parentId) && entry.type == PermissionType.MENU)) {
      throw new ManagementFailure(INVALID_REQUEST, "按钮权限的上级必须是同一应用的菜单。");
    }
  }

  /** 新增时先保存权限，让标识冲突优先于接口归属错误返回。 */
  public PermissionDefinition register() {
    PermissionDefinition saved = dependencies.applications().savePermission(this).attach(dependencies);
    if (!apiIds.isEmpty()) {
      link(saved.id);
    }
    return saved;
  }

  /** 编辑时先核对接口归属，再写入新的权限标识。 */
  public PermissionDefinition update(boolean replaceRoutes) {
    if (replaceRoutes) {
      link(id);
    }
    return dependencies.applications().savePermission(this).attach(dependencies);
  }

  private void link(long permission) {
    ApplicationRepository repository = dependencies.applications();
    List<Long> routes = List.copyOf(apiIds);
    if (!repository.containsRoutes(applicationId, routes)) {
      throw new ManagementFailure(INVALID_REQUEST, "请选择同一应用下已登记的API。");
    }
    repository.replaceRoutes(permission, routes);
  }

  /** 保留未变更的接口关联。 */
  public PermissionDefinition revise(String name, String code, ResourceStatus status, List<Long> routes) {
    return new PermissionDefinition(id, applicationId, parentId, name, code, type, status,
        routes == null ? apiIds : Set.copyOf(routes), dependencies);
  }

  /** 登录权限映射固定入口。 */
  public boolean login() {
    return type == PermissionType.LOGIN;
  }

  /** 禁止重定义固定登录权或关闭权限中心的登录入口。 */
  public void requireEditable(String name, String code, String status, List<Long> apiIds, boolean center) {
    if (name == null && code == null && status == null && apiIds == null) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写要修改的权限名称或标识。");
    }
    if (type == PermissionType.LOGIN && (code != null || apiIds != null
        || status != null && center && !ResourceStatus.ACTIVE.name().equals(status))) {
      throw new ManagementFailure(INVALID_REQUEST, "固定登录权限不允许修改编码、接口或受保护的状态。");
    }
  }

  /** 权限、应用和上级菜单均启用时，授权才生效。 */
  public boolean available(boolean applicationActive, List<PermissionDefinition> entries) {
    return applicationActive && status == ResourceStatus.ACTIVE && (parentId == null || entries.stream()
        .anyMatch(entry -> entry.id().equals(parentId) && entry.status() == ResourceStatus.ACTIVE));
  }
}
