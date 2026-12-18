package com.rbac2.unified.service.ddd.application.api;

import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.api.command.ConfigureApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.common.Authorization;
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
import org.springframework.transaction.annotation.Transactional;

/** 在所属应用内登记接口和配置关联权限。 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "ddd")
public class ApiApplicationService implements ApiUseCase {

  private final Authorization authorization;
  private final ApiRepository apis;
  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;

  /** 按方法、关联权限及关键词筛选接口。 */
  @Override
  public PageResult<ApiResult> listApis(Long applicationId, ListApisQuery query) {
    if (!authorization.canAccessApi("listApis")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    requireApplication(applicationId);
    String keyword = Objects.toString(query.keyword(), "").toLowerCase(Locale.ROOT);
    List<Api> matches = apis.findByApplicationId(applicationId).stream()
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

  /** 查询当前应用内的接口和关联权限。 */
  @Override
  public ApiResult getApi(Long applicationId, Long apiId) {
    if (!authorization.canAccessApi("getApi")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return toResult(requireApi(applicationId, apiId));
  }

  /** 登记接口并配置初始权限。 */
  @Override
  @Transactional
  public ApiResult createApi(Long applicationId, ConfigureApiCommand command) {
    if (!authorization.canAccessApi("createApi")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    requireApplication(applicationId);
    Api api = Api.register(applicationId, command.operationId(), command.httpMethod(), command.path());
    return configureAndSave(api, command);
  }

  /** 同时修改接口定义和授权关联。 */
  @Override
  @Transactional
  public ApiResult updateApi(Long applicationId, Long apiId, ConfigureApiCommand command) {
    if (!authorization.canAccessApi("updateApi")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    Api api = requireApi(applicationId, apiId);
    api.update(command.operationId(), command.httpMethod(), command.path());
    return configureAndSave(api, command);
  }

  /** 删除已解除权限关联的接口。 */
  @Override
  @Transactional
  public void deleteApi(Long applicationId, Long apiId) {
    if (!authorization.canAccessApi("deleteApi")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    Api api = requireApi(applicationId, apiId);
    api.requireDeletable();
    apis.delete(api);
  }

  /** 提供同应用接口和权限目录，由接口聚合校验唯一性与权限归属。 */
  private ApiResult configureAndSave(Api api, ConfigureApiCommand command) {
    api.requireUniqueAmong(apis.findByApplicationId(api.getApplicationId()));
    PermissionCatalog catalog = PermissionCatalog.forApplications(permissions.findAll(), applications.findAll());
    api.configurePermissions(Set.copyOf(command.permissionIds()), catalog);
    return toResult(apis.save(api));
  }

  private void requireApplication(Long id) {
    applications.findById(id).orElseThrow(() -> BusinessException.notFound("应用不存在"));
  }

  private Api requireApi(Long applicationId, Long id) {
    return apis.findById(id).filter(api -> api.belongsTo(applicationId))
        .orElseThrow(() -> BusinessException.notFound("接口不存在"));
  }

  private ApiResult toResult(Api api) {
    return new ApiResult(api.getId(), api.getApplicationId(), api.getOperationId(), api.getHttpMethod(),
        api.getPath(), api.getPermissionIds().stream().sorted().toList());
  }
}
