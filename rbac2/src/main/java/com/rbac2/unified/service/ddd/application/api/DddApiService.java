package com.rbac2.unified.service.ddd.application.api;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;

import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.PermissionDefinition;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.api.command.RegisterApiCommand;
import com.rbac2.unified.service.port.api.command.UpdateApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter;
import com.rbac2.unified.service.port.shared.result.PageResult;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 应用服务：应用 API 清单的查询、登记、编辑和移除，仅限总管理员。
 *
 * <p>只负责编排。operationId 和路由在应用内唯一由仓储翻译；移除接口时先让关联它的权限各自解除关联，
 * 再删除接口登记，权限本身保留。
 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddApiService implements ApiUseCase {

  private final BusinessApplicationRepository applications;
  private final ApiRepository apis;
  private final PermissionRepository permissions;
  private final OperationLogWriter recorder;

  /** 按关键字分页查询应用下的接口，按 ID 升序。 */
  @Override
  @Transactional(readOnly = true)
  public PageResult<ApiResult> list(SessionUser actor, ListApisQuery query) {
    long applicationId = query.app();
    String keyword = query.keyword();
    int page = query.page();
    int pageSize = query.pageSize();
    actor.requireTotalAdmin();
    requireApplication(applicationId);
    DomainPage<Api> found = apis.search(applicationId, keyword, page, pageSize);
    return new PageResult<>(results(found.items()), page, pageSize, found.total());
  }

  /** 在应用下登记接口，写入全局操作记录。 */
  @Override
  @Transactional
  public ApiResult create(SessionUser actor, long applicationId, RegisterApiCommand input) {
    actor.requireTotalAdmin();
    requireApplication(applicationId);
    Api api =
        Api.register(applicationId, input.getOperationId(), input.getHttpMethod(), input.getPath());
    apis.save(api);
    recorder.recordGlobal(actor, "登记API", api.route(), new Target("API", api.getId(), api.getOperationId()));
    return result(api);
  }

  /** 修改接口资料，只修改填写的项。每次修改都写操作记录。 */
  @Override
  @Transactional
  public ApiResult update(SessionUser actor, long applicationId, long apiId, UpdateApiCommand input) {
    actor.requireTotalAdmin();
    Api api = requireApi(applicationId, apiId);
    if (input.getOperationId() == null && input.getHttpMethod() == null && input.getPath() == null) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写要修改的接口资料。");
    }
    api.revise(input.getOperationId(), input.getHttpMethod(), input.getPath());
    apis.save(api);
    recorder.recordGlobal(actor, "编辑API", api.route(), new Target("API", api.getId(), api.getOperationId()));
    return result(api);
  }

  /** 移除接口登记及其全部权限关联，关联的权限保留，写入全局操作记录。 */
  @Override
  @Transactional
  public void delete(SessionUser actor, long applicationId, long apiId) {
    actor.requireTotalAdmin();
    Api api = requireApi(applicationId, apiId);
    for (PermissionDefinition permission : permissions.findLinkedToApis(List.of(apiId))) {
      permission.unlinkApi(apiId);
      permissions.save(permission);
    }
    apis.delete(api);
    recorder.recordGlobal(
        actor, "移除API", "移除接口登记及全部权限关联", new Target("API", api.getId(), api.getOperationId()));
  }

  /** 要求应用存在。 */
  private void requireApplication(long applicationId) {
    if (applications.findById(applicationId).isEmpty())
      throw new ManagementFailure(NOT_FOUND, "应用不存在。");
  }

  /** 读取应用下的接口；应用或接口不存在时都提示接口不存在。 */
  private Api requireApi(long applicationId, long apiId) {
    return apis.findInApplication(applicationId, apiId)
        .orElseThrow(() -> new ManagementFailure(NOT_FOUND, "API不存在。"));
  }

  /** 批量查询接口关联的权限，供接口和应用详情共用。 */
  public List<ApiResult> results(Collection<Api> apis) {
    List<Long> apiIds = apis.stream().map(Api::getId).toList();
    Map<Long, List<Long>> permissionIds = new HashMap<>();
    for (PermissionDefinition permission : permissions.findLinkedToApis(apiIds)) {
      for (Long apiId : permission.getApiIds()) {
        permissionIds.computeIfAbsent(apiId, key -> new ArrayList<>()).add(permission.getId());
      }
    }
    return apis.stream()
        .map(api -> result(api, permissionIds.getOrDefault(api.getId(), List.of())))
        .toList();
  }

  /**
   * 组装单个接口的结果。
   *
   * @param api 接口聚合
   * @return 接口及其关联权限 ID
   */
  private ApiResult result(Api api) {
    return results(List.of(api)).getFirst();
  }

  /** 接口聚合 → 结果；权限仓储按 ID 升序返回，因此关联权限 ID 已是升序。 */
  private static ApiResult result(Api api, List<Long> permissionIds) {
    return new ApiResult(
        api.getId(),
        api.getApplicationId(),
        api.getOperationId(),
        api.getHttpMethod(),
        api.getPath(),
        List.copyOf(permissionIds));
  }
}
