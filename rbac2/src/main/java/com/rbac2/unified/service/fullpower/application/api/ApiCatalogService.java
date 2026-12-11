package com.rbac2.unified.service.fullpower.application.api;

import com.rbac2.unified.service.fullpower.domain.api.ApiRegistry;
import com.rbac2.unified.service.fullpower.domain.api.ApiRegistry.Listing;
import com.rbac2.unified.service.fullpower.domain.api.RegisteredApi;
import com.rbac2.unified.service.fullpower.domain.api.RegisteredApi.State;
import com.rbac2.unified.service.shared.ManagementFailure;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

/** 接口目录按应用加载登记并装配仓储。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class ApiCatalogService {
  private final ApiRegistry registry;

  /** 为指定应用装配待登记接口。 */
  public RegisteredApi draft(long app, String operationId, String httpMethod, String path) {
    return new RegisteredApi(new State(null, app, operationId, httpMethod, path), registry);
  }

  /** 以应用和接口 ID 定位登记。 */
  public RegisteredApi find(long app, long id) {
    State state = registry.find(app, id)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "API不存在。"));
    return new RegisteredApi(state, registry);
  }

  /** 清单使用分页读取，不建立整页领域对象。 */
  public Listing search(long app, String keyword, int page, int pageSize) {
    RegisteredApi.requireApplication(registry, app);
    return registry.list(app, keyword, page, pageSize);
  }
}
