package com.rbac2.unified.service.fullpower.application.api;

import com.rbac2.unified.service.fullpower.domain.collaboration.ApiDependencies;
import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.port.api.command.ConfigureApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 按应用装配接口并查询接口目录。 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class ApiCatalogService {

  private final ApiDependencies dependencies;
  private final BusinessApplicationRepository applications;

  /** 查询接口详情，向调用方返回只读结果。 */
  public ApiResult getApi(Long applicationId, Long apiId) {
    return toResult(load(applicationId, apiId));
  }

  /** 加载所属应用内的接口并装配协作者。 */
  public Api load(Long applicationId, Long apiId) {
    return dependencies.apis().findById(apiId)
        .filter(item -> item.belongsTo(applicationId))
        .orElseThrow(() -> BusinessException.notFound("接口不存在"))
        .attach(dependencies);
  }

  /** 在已有应用中登记接口，由接口校验路由和关联权限。 */
  public Api createApi(Long applicationId, ConfigureApiCommand command) {
    requireApplication(applicationId);
    Api api = Api.register(applicationId, command.operationId(), command.httpMethod(), command.path());
    return api.attach(dependencies).saveWithPermissions(Set.copyOf(command.permissionIds()));
  }

  /** 确认目标应用存在。 */
  private void requireApplication(Long applicationId) {
    applications.findById(applicationId).orElseThrow(() -> BusinessException.notFound("应用不存在"));
  }

  /** 在应用内筛选并分页。 */
  public PageResult<ApiResult> listApis(Long applicationId, ListApisQuery query) {
    requireApplication(applicationId);
    String keyword = Objects.toString(query.keyword(), "").toLowerCase(Locale.ROOT);
    List<Api> matches = dependencies.apis().findByApplicationId(applicationId).stream()
        .filter(api -> query.httpMethod() == null || api.getHttpMethod() == query.httpMethod())
        .filter(api -> query.permissionId() == null || api.getPermissionIds().contains(query.permissionId()))
        .filter(api -> api.getOperationId().toLowerCase(Locale.ROOT).contains(keyword)
            || api.getPath().toLowerCase(Locale.ROOT).contains(keyword))
        .sorted(Comparator.comparing(Api::getId)).toList();
    long offset = Math.min(query.page() - 1, matches.size()) * query.pageSize();
    List<ApiResult> items = matches.stream().skip(offset).limit(query.pageSize())
        .map(this::toResult).toList();
    return new PageResult<>(query.page(), query.pageSize(), matches.size(), items);
  }

  /** 转换接口和直接关联的权限。 */
  public ApiResult toResult(Api api) {
    return new ApiResult(api.getId(), api.getApplicationId(), api.getOperationId(), api.getHttpMethod(),
        api.getPath(), api.getPermissionIds().stream().sorted().toList());
  }
}
