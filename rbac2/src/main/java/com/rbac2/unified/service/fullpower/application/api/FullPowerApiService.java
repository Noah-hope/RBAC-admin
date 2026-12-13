package com.rbac2.unified.service.fullpower.application.api;

import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.model.Api.Entry;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.api.command.RegisterApiCommand;
import com.rbac2.unified.service.port.api.command.UpdateApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 接口管理事务入口，负责共享结果映射。 */
@Service
@Profile("fullpower")
@Primary
@RequiredArgsConstructor
public class FullPowerApiService implements ApiUseCase {
  private final ApiCatalogService catalog;

  /** 分页查看应用已登记接口。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<ApiResult> list(SessionUser actor, ListApisQuery query) {
    Api.requireListing(actor, query.app(), catalog.dependencies());
    return catalog.list(query);
  }

  /** 登记接口并保存成功审计。 */
  @Override
  @Transactional
  public ApiResult create(SessionUser actor, long app, RegisterApiCommand input) {
    Entry created = catalog.draft(app, input.getOperationId(), input.getHttpMethod(), input.getPath()).register(actor);
    return catalog.toResult(created);
  }

  /** 仅编辑请求中提供的字段。 */
  @Override
  @Transactional
  public ApiResult update(SessionUser actor, long app, long id, UpdateApiCommand input) {
    Api.requireManagement(actor);
    Entry updated = catalog.registration(app, id).revise(actor, input.getOperationId(), input.getHttpMethod(), input.getPath());
    return catalog.toResult(updated);
  }

  /** 撤销登记及权限关联。 */
  @Override
  @Transactional
  public void delete(SessionUser actor, long app, long id) {
    Api.requireManagement(actor);
    catalog.registration(app, id).remove(actor);
  }
}
