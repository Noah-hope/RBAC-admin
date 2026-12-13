package com.rbac2.unified.infrastructure.fullpower.api;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.DUPLICATE;

import com.rbac2.unified.infrastructure.persistence.UniqueConstraints;
import com.rbac2.unified.infrastructure.persistence.entity.ApiPermission;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiPermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.model.Api.Entry;
import com.rbac2.unified.service.fullpower.domain.model.Api.Listing;
import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** 通过共享 JPA 持久化接口登记和权限关联。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaApiRepository implements ApiRepository {
  private final ApiMapper apis;
  private final ApiPermissionMapper links;
  private final ApplicationMapper applications;

  /** 检查登记所属的应用。 */
  @Override
  public boolean applicationExists(long app) {
    return applications.existsById(app);
  }

  /** 只从所属应用读取接口。 */
  @Override
  public Optional<Api> find(long app, long id) {
    return apis.findByIdAndApplicationId(id, app).map(this::state);
  }

  /** 批量加载同页接口的权限关联。 */
  @Override
  public Listing list(long app, String keyword, int page, int pageSize) {
    Page<com.rbac2.unified.infrastructure.persistence.entity.Api> rows = apis.search(app, keyword, PageRequest.of(page - 1, pageSize));
    Map<Long, List<Long>> permissionIds = links.findByApiIdIn(rows.stream().map(com.rbac2.unified.infrastructure.persistence.entity.Api::getId).toList()).stream()
        .collect(Collectors.groupingBy(ApiPermission::getApiId,
            Collectors.mapping(ApiPermission::getPermissionId, Collectors.toList())));
    return new Listing(rows.stream().map(row -> new Entry(state(row),
        permissionIds.getOrDefault(row.getId(), List.of()).stream().sorted().toList())).toList(),
        rows.getTotalElements());
  }

  /** 在仓储边界将接口标识、路由冲突转换为统一错误。 */
  @Override
  public Api save(Api state) {
    com.rbac2.unified.infrastructure.persistence.entity.Api row = state.id() == null ? new com.rbac2.unified.infrastructure.persistence.entity.Api() : apis.findById(state.id()).orElseThrow();
    row.setApplicationId(state.applicationId());
    row.setOperationId(state.operationId());
    row.setHttpMethod(state.httpMethod());
    row.setPath(state.path());
    try {
      return state(apis.saveAndFlush(row));
    } catch (DataIntegrityViolationException error) {
      if (UniqueConstraints.violated(error, "uq_api_operation") || UniqueConstraints.violated(error, "uq_api_route")) {
        throw new ManagementFailure(DUPLICATE, UniqueConstraints.GENERIC_DUPLICATE);
      }
      throw error;
    }
  }

  /** 返回已关联的权限 ID。 */
  @Override
  public List<Long> permissionIds(long apiId) {
    return links.findByApiId(apiId).stream().map(ApiPermission::getPermissionId).sorted().toList();
  }

  /** 解除接口登记的关联记录。 */
  @Override
  public void detachPermissions(long id) {
    links.deleteByApiId(id);
  }

  /** 移除接口登记。 */
  @Override
  public void delete(long id) {
    apis.deleteById(id);
  }

  private Api state(com.rbac2.unified.infrastructure.persistence.entity.Api row) {
    return Api.restore(row.getId(), row.getApplicationId(), row.getOperationId(), row.getHttpMethod(), row.getPath(), null);
  }
}
