package com.rbac2.unified.service.ddd.api;

import com.rbac2.unified.service.ddd.application.app.ApiApplicationService;
import com.rbac2.unified.service.ddd.application.app.ApiCommand;
import com.rbac2.unified.service.ddd.shared.DddResponses;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.api.command.RegisterApiCommand;
import com.rbac2.unified.service.port.api.command.UpdateApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.call;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.operator;
import static com.rbac2.unified.service.ddd.shared.DddBoundary.run;
import static com.rbac2.unified.service.ddd.shared.DddResponses.api;
import static com.rbac2.unified.service.ddd.shared.DddResponses.page;

/** 接入 DDD 业务用例，保持 ApiUseCase 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddApiService implements ApiUseCase {

  private final ApiApplicationService apis;

  /** {@inheritDoc} */
  @Override
  public PageResult<ApiResult> list(SessionUser actor, ListApisQuery query) {
    long app = query.app();
    String keyword = query.keyword();
    int page = query.page();
    int pageSize = query.pageSize();
    return call(() -> page(apis.list(operator(actor), app, keyword, page, pageSize), DddResponses::api));
  }

  /** {@inheritDoc} */
  @Override
  public ApiResult create(SessionUser actor, long app, RegisterApiCommand input) {
    ApiCommand command =
        new ApiCommand(
            input.getOperationId(),
            input.getHttpMethod(),
            input.getPath());
    return call(() -> api(apis.create(operator(actor), app, command)));
  }

  /** {@inheritDoc} */
  @Override
  public ApiResult update(SessionUser actor, long app, long id, UpdateApiCommand input) {
    ApiCommand command =
        new ApiCommand(
            input.getOperationId(),
            input.getHttpMethod(),
            input.getPath());
    return call(() -> api(apis.update(operator(actor), app, id, command)));
  }

  /** {@inheritDoc} */
  @Override
  public void delete(SessionUser actor, long app, long id) {
    run(() -> apis.delete(operator(actor), app, id));
  }
}
