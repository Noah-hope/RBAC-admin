package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.ApiDependencies;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.experimental.Accessors;

/** 应用下登记的接口，维护路由和权限关联。 */
@Getter
@Accessors(fluent = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class Api {
  private final Long id;
  private final Long applicationId;
  private final String operationId;
  private final String httpMethod;
  private final String path;

  @Getter(AccessLevel.NONE)
  private transient ApiDependencies dependencies;

  /** 还原持久化状态，仓储传入空依赖，加载后由目录装配。 */
  public static Api restore(
      Long id,
      Long applicationId,
      String operationId,
      String httpMethod,
      String path,
      ApiDependencies dependencies) {
    return new Api(id, applicationId, operationId, httpMethod, path, dependencies);
  }

  /** 在当前用例内绑定协作端口。 */
  public Api attach(ApiDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 创建待登记的接口。 */
  public static Api create(long app, String operationId, String method, String path, ApiDependencies dependencies) {
    return new Api(null, app, operationId, method, path, dependencies);
  }

  /** 校验应用存在后才允许列出接口。 */
  public static void requireListing(SessionUser actor, long app, ApiDependencies dependencies) {
    actor.requireTotalAdmin();
    if (!dependencies.registry().applicationExists(app)) {
      throw new ManagementFailure(NOT_FOUND, "应用不存在。");
    }
  }

  /** 登记路由并记录审计。 */
  public Entry register(SessionUser actor) {
    requireListing(actor, applicationId, dependencies);
    Api saved = dependencies.registry().save(this);
    saved.attach(dependencies).record(actor, "登记API", saved.httpMethod + " " + saved.path);
    return new Entry(saved, List.of());
  }

  /** 未指定的路由属性保持原值。 */
  public Entry revise(SessionUser actor, String operation, String method, String newPath) {
    if (operation == null && method == null && newPath == null) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写要修改的接口资料。");
    }
    Api edited = new Api(id, applicationId, operation == null ? operationId : operation,
        method == null ? httpMethod : method, newPath == null ? path : newPath, dependencies);
    Api saved = dependencies.registry().save(edited);
    saved.attach(dependencies).record(actor, "编辑API", saved.httpMethod + " " + saved.path);
    return new Entry(saved, dependencies.registry().permissionIds(id));
  }

  /** 解除所有权限关联后移除接口。 */
  public void remove(SessionUser actor) {
    dependencies.registry().detachPermissions(id);
    dependencies.registry().delete(id);
    record(actor, "移除API", "移除接口登记及全部权限关联");
  }

  private void record(SessionUser actor, String action, String detail) {
    dependencies.audit().recordGlobal(actor, action, detail, new Target("API", id, operationId));
  }

  /** 在读取受保护资源前校验总管理员身份。 */
  public static void requireManagement(SessionUser actor) {
    actor.requireTotalAdmin();
  }

  /** 一项登记及其当前关联的权限。 */
  public record Entry(Api api, List<Long> permissionIds) {}

  /** 接口清单的一页。 */
  public record Listing(List<Entry> entries, long total) {}
}
