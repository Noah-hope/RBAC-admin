package com.rbac2.unified.service.structured.api;

import com.rbac2.unified.infrastructure.persistence.entity.ApiEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ApiPermissionEntity;
import com.rbac2.unified.infrastructure.persistence.entity.PermissionEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApiJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ApiPermissionJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.service.port.api.ApiUseCase;
import com.rbac2.unified.service.port.api.command.ConfigureApiCommand;
import com.rbac2.unified.service.port.api.query.ListApisQuery;
import com.rbac2.unified.service.port.api.result.ApiResult;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.structured.common.StructuredPages;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 维护应用内的接口标识、路由和关联权限。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredApiService implements ApiUseCase {
  private final Authorization authorization;
  private final ApplicationJpaRepository applications;
  private final ApiJpaRepository apis;
  private final PermissionJpaRepository permissions;
  private final ApiPermissionJpaRepository links;

  /** 按筛选条件分页查询应用内的接口和关联权限。 */
  @Override
  public PageResult<ApiResult> listApis(Long applicationId, ListApisQuery query) {
    if (!authorization.canAccessApi("listApis")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    requireApplicationExists(applicationId);
    List<ApiEntity> items = apis.findByApplicationId(applicationId);
    Map<Long, List<Long>> permissionIdsByApi = new HashMap<>();
    links.findByApiIdIn(items.stream().map(ApiEntity::getId).toList()).forEach(link ->
        permissionIdsByApi.computeIfAbsent(link.getApiId(), key -> new ArrayList<>())
            .add(link.getPermissionId()));
    List<ApiResult> matches = items.stream()
        .filter(api -> query.httpMethod() == null || api.getHttpMethod() == query.httpMethod())
        .filter(api -> StructuredPages.matches(query.keyword(), api.getOperationId(), api.getPath()))
        .sorted(Comparator.comparing(ApiEntity::getId))
        .map(api -> toResult(api, permissionIdsByApi.getOrDefault(api.getId(), List.of())))
        .filter(api -> query.permissionId() == null || api.permissionIds().contains(query.permissionId()))
        .toList();
    return StructuredPages.page(matches, query.page(), query.pageSize());
  }

  /** 查询指定应用下的接口详情。 */
  @Override
  public ApiResult getApi(Long applicationId, Long apiId) {
    if (!authorization.canAccessApi("getApi")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return toResult(requireApi(applicationId, apiId), findLinkedPermissionIds(apiId));
  }

  /** 登记接口并关联同应用的权限。 */
  @Override
  @Transactional
  public ApiResult createApi(Long applicationId, ConfigureApiCommand command) {
    if (!authorization.canAccessApi("createApi")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    requireApplicationExists(applicationId);
    ApiEntity api = new ApiEntity();
    api.setApplicationId(applicationId);
    return saveApi(api, command);
  }

  /** 修改接口配置并全量替换关联权限。 */
  @Override
  @Transactional
  public ApiResult updateApi(Long applicationId, Long apiId, ConfigureApiCommand command) {
    if (!authorization.canAccessApi("updateApi")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return saveApi(requireApi(applicationId, apiId), command);
  }

  /** 仅允许删除已解除全部权限关联的接口。 */
  @Override
  @Transactional
  public void deleteApi(Long applicationId, Long apiId) {
    if (!authorization.canAccessApi("deleteApi")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    ApiEntity api = requireApi(applicationId, apiId);
    if (links.existsByApiId(apiId)) {
      throw BusinessException.conflict("请先解除接口关联的权限");
    }
    apis.delete(api);
  }

  /** 新增和修改共用校验流程，校验通过后保存接口及权限关联。 */
  private ApiResult saveApi(ApiEntity api, ConfigureApiCommand command) {
    validateUniqueness(api, command);
    Set<Long> permissionIds = Set.copyOf(command.permissionIds());
    validatePermissions(api.getApplicationId(), permissionIds);

    Set<Long> previousPermissionIds = api.getId() == null
        ? Set.of() : Set.copyOf(findLinkedPermissionIds(api.getId()));
    api.setOperationId(command.operationId());
    api.setHttpMethod(command.httpMethod());
    api.setPath(command.path());
    ApiEntity saved = apis.save(api);
    replacePermissionLinks(saved.getId(), previousPermissionIds, permissionIds);
    return toResult(saved, command.permissionIds());
  }

  /** 同应用内接口标识、请求方法与路径组合各自唯一，修改时排除当前接口。 */
  private void validateUniqueness(ApiEntity api, ConfigureApiCommand command) {
    for (ApiEntity other : apis.findByApplicationId(api.getApplicationId())) {
      if (other.getId().equals(api.getId())) {
        continue;
      }
      boolean sameRoute = other.getHttpMethod() == command.httpMethod() && other.getPath().equals(command.path());
      if (other.getOperationId().equals(command.operationId()) || sameRoute) {
        throw BusinessException.conflict("接口标识或请求方法与路径组合重复");
      }
    }
  }

  /** 所有关联权限均须存在且属于当前应用。 */
  private void validatePermissions(Long applicationId, Set<Long> permissionIds) {
    List<PermissionEntity> linkedPermissions = permissions.findAllById(permissionIds);
    if (linkedPermissions.size() != permissionIds.size()) {
      throw BusinessException.notFound("权限不存在");
    }
    if (linkedPermissions.stream().anyMatch(permission -> !permission.getApplicationId().equals(applicationId))) {
      throw BusinessException.conflict("接口只能关联本应用权限");
    }
  }

  /** 按新旧权限集合的差异增删关联，保留未变化的关联。 */
  private void replacePermissionLinks(Long apiId, Set<Long> before, Set<Long> after) {
    before.stream().filter(permissionId -> !after.contains(permissionId))
        .forEach(permissionId -> links.deleteById(new ApiPermissionEntity.Key(apiId, permissionId)));
    after.stream().filter(permissionId -> !before.contains(permissionId))
        .forEach(permissionId -> links.save(new ApiPermissionEntity(apiId, permissionId)));
  }

  private List<Long> findLinkedPermissionIds(Long apiId) {
    return links.findByApiIdIn(List.of(apiId)).stream().map(ApiPermissionEntity::getPermissionId).toList();
  }

  private void requireApplicationExists(Long applicationId) {
    if (!applications.existsById(applicationId)) {
      throw BusinessException.notFound("应用不存在");
    }
  }

  private ApiEntity requireApi(Long applicationId, Long apiId) {
    return apis.findById(apiId).filter(api -> api.getApplicationId().equals(applicationId))
        .orElseThrow(() -> BusinessException.notFound("接口不存在"));
  }

  private ApiResult toResult(ApiEntity api, List<Long> permissionIds) {
    return new ApiResult(api.getId(), api.getApplicationId(), api.getOperationId(), api.getHttpMethod(),
        api.getPath(), permissionIds.stream().sorted().toList());
  }
}
