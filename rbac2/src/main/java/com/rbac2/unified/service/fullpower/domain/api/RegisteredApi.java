package com.rbac2.unified.service.fullpower.domain.api;

import com.rbac2.unified.service.fullpower.domain.api.ApiRegistry.Entry;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import lombok.RequiredArgsConstructor;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

/** 应用 API 登记维护自己的资料，以及移除登记时的权限关联。 */
@RequiredArgsConstructor
public final class RegisteredApi {
  private final State state;
  private final ApiRegistry registry;

  /** 接口登记及唯一标识、路由。 */
  public record State(Long id, long applicationId, String operationId, String httpMethod, String path) {
    /** 审计中记录实际登记的路由。 */
    public String route() {
      return httpMethod + " " + path;
    }
  }

  /** 确认所属应用后保存新接口。 */
  public Entry register() {
    requireApplication(registry, state.applicationId());
    return new Entry(registry.save(state), List.of());
  }

  /** 修改提交的字段，保留原有应用和权限关联。 */
  public Entry revise(String operationId, String httpMethod, String path) {
    if (operationId == null && httpMethod == null && path == null) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写要修改的接口资料。");
    }
    State edited = registry.save(new State(state.id(), state.applicationId(),
        operationId == null ? state.operationId() : operationId,
        httpMethod == null ? state.httpMethod() : httpMethod,
        path == null ? state.path() : path));
    return new Entry(edited, registry.permissionIds(edited.id()));
  }

  /** 在同一个事务内先解绑权限，再撤销登记。 */
  public State remove() {
    registry.detachPermissions(state.id());
    registry.delete(state.id());
    return state;
  }

  /** 接口登记及清单均要求应用存在。 */
  public static void requireApplication(ApiRegistry registry, long app) {
    if (!registry.applicationExists(app)) {
      throw new ManagementFailure(NOT_FOUND, "应用不存在。");
    }
  }
}
