package com.rbac2.unified.service.fullpower.application.api;

import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.api.command.ConfigureApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.common.PageResult;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 接口登记及权限关联的事务入口。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class FullPowerApiApplicationService implements ApiUseCase {

  private final ApiCatalogService catalog;

  /** 按方法、关联权限及关键词筛选接口。 */
  @Override
  public PageResult<ApiResult> listApis(Long applicationId, ListApisQuery query) {
    return catalog.listApis(applicationId, query);
  }

  /** 查询当前应用内的接口和关联权限。 */
  @Override
  public ApiResult getApi(Long applicationId, Long apiId) {
    return catalog.getApi(applicationId, apiId);
  }

  /** 登记接口并配置初始权限。 */
  @Override
  @Transactional
  public ApiResult createApi(Long applicationId, ConfigureApiCommand command) {
    return catalog.toResult(catalog.createApi(applicationId, command));
  }

  /** 同时修改接口定义和授权关联。 */
  @Override
  @Transactional
  public ApiResult updateApi(Long applicationId, Long apiId, ConfigureApiCommand command) {
    Api api = catalog.load(applicationId, apiId);
    return catalog.toResult(api.update(command.operationId(), command.httpMethod(), command.path(),
        Set.copyOf(command.permissionIds())));
  }

  /** 删除已解除权限关联的接口。 */
  @Override
  @Transactional
  public void deleteApi(Long applicationId, Long apiId) {
    catalog.load(applicationId, apiId).delete();
  }
}
