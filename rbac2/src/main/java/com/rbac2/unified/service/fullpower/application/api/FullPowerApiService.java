package com.rbac2.unified.service.fullpower.application.api;

import com.rbac2.unified.service.fullpower.domain.api.ApiRegistry.Entry;
import com.rbac2.unified.service.fullpower.domain.api.ApiRegistry.Listing;
import com.rbac2.unified.service.fullpower.domain.api.RegisteredApi.State;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.api.command.RegisterApiCommand;
import com.rbac2.unified.service.port.api.command.UpdateApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;

/** 接口管理事务入口，负责审计与共享结果映射。 */
@Service
@Profile("fullpower")
@Primary
@RequiredArgsConstructor
public class FullPowerApiService implements ApiUseCase {
  private final ApiCatalogService catalog;
  private final OperationLogWriter audit;

  /** 分页查看应用已登记接口。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<ApiResult> list(SessionUser actor, ListApisQuery query) {
    requireTotalAdmin(actor);
    Listing found = catalog.search(query.app(), query.keyword(), query.page(), query.pageSize());
    return new PageResult<>(found.entries().stream().map(this::result).toList(), query.page(), query.pageSize(),
        found.total());
  }

  /** 登记接口并保存成功审计。 */
  @Override
  @Transactional
  public ApiResult create(SessionUser actor, long app, RegisterApiCommand input) {
    requireTotalAdmin(actor);
    Entry created = catalog.draft(app, input.getOperationId(), input.getHttpMethod(), input.getPath()).register();
    record(actor, "登记API", created.api().route(), created.api());
    return result(created);
  }

  /** 仅编辑请求中提供的字段。 */
  @Override
  @Transactional
  public ApiResult update(SessionUser actor, long app, long id, UpdateApiCommand input) {
    requireTotalAdmin(actor);
    Entry updated = catalog.find(app, id).revise(input.getOperationId(), input.getHttpMethod(), input.getPath());
    record(actor, "编辑API", updated.api().route(), updated.api());
    return result(updated);
  }

  /** 撤销登记及权限关联。 */
  @Override
  @Transactional
  public void delete(SessionUser actor, long app, long id) {
    requireTotalAdmin(actor);
    State removed = catalog.find(app, id).remove();
    record(actor, "移除API", "移除接口登记及全部权限关联", removed);
  }

  private void record(SessionUser actor, String action, String detail, State state) {
    audit.recordGlobal(actor, action, detail, new Target("API", state.id(), state.operationId()));
  }

  private ApiResult result(Entry entry) {
    State api = entry.api();
    return new ApiResult(api.id(), api.applicationId(), api.operationId(), api.httpMethod(), api.path(),
        entry.permissionIds());
  }

  private void requireTotalAdmin(SessionUser actor) {
    if (!"TOTAL_ADMIN".equals(actor.managementRole())) {
      throw new ManagementFailure(FORBIDDEN, "当前操作仅限总管理员。");
    }
  }
}
