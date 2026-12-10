package com.rbac.rbac1unified.service.ddd;

import static com.rbac.rbac1unified.service.ddd.DddBoundary.call;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.operator;
import static com.rbac.rbac1unified.service.ddd.DddBoundary.run;
import static com.rbac.rbac1unified.service.ddd.DddResponses.api;
import static com.rbac.rbac1unified.service.ddd.DddResponses.page;

import com.rbac.rbac1unified.dto.ApiDTO;
import com.rbac.rbac1unified.dto.ApiUpdateDTO;
import com.rbac.rbac1unified.service.ApiService;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ddd.application.app.ApiApplicationService;
import com.rbac.rbac1unified.service.ddd.application.app.ApiCommand;
import com.rbac.rbac1unified.vo.ApiVO;
import com.rbac.rbac1unified.vo.PageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接入 DDD 业务用例，保持 ApiService 的共用接口契约。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddApiService implements ApiService {

  private final ApiApplicationService apis;

  /** {@inheritDoc} */
  @Override
  public PageVO<ApiVO> list(SessionUser actor, long app, String keyword, int page, int pageSize) {
    return call(() -> page(apis.list(operator(actor), app, keyword, page, pageSize), DddResponses::api));
  }

  /** {@inheritDoc} */
  @Override
  public ApiVO create(SessionUser actor, long app, ApiDTO input) {
    ApiCommand command =
        new ApiCommand(
            input.getOperationId(),
            input.getHttpMethod(),
            input.getPath());
    return call(() -> api(apis.create(operator(actor), app, command)));
  }

  /** {@inheritDoc} */
  @Override
  public ApiVO update(SessionUser actor, long app, long id, ApiUpdateDTO input) {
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
