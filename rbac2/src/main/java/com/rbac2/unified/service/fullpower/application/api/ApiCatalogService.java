package com.rbac2.unified.service.fullpower.application.api;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.fullpower.domain.collaboration.ApiDependencies;
import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.model.Api.Entry;
import com.rbac2.unified.service.fullpower.domain.model.Api.Listing;
import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 接口目录按应用加载登记并装配仓储。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class ApiCatalogService {
  private final ApiRepository registry;
  private final OperationLogWriter audit;

  /** 组装登记接口所需端口。 */
  public ApiDependencies dependencies() {
    return new ApiDependencies(registry, audit);
  }

  /** 加载应用下的接口。 */
  public Api registration(long app, long id) {
    return registry.find(app, id)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "API不存在。")).attach(dependencies());
  }

  /** 创建未登记的接口。 */
  public Api draft(long app, String operation, String method, String path) {
    return Api.create(app, operation, method, path, dependencies());
  }

  /** 按页加载接口和关联权限。 */
  public PageResult<ApiResult> list(ListApisQuery query) {
    Listing found = registry.list(query.app(), query.keyword(), query.page(), query.pageSize());
    return new PageResult<>(found.entries().stream().map(this::toResult).toList(), query.page(), query.pageSize(),
        found.total());
  }

  /** 映射接口登记和权限标识。 */
  public ApiResult toResult(Entry entry) {
    Api api = entry.api();
    return new ApiResult(api.id(), api.applicationId(), api.operationId(), api.httpMethod(), api.path(),
        entry.permissionIds());
  }
}
