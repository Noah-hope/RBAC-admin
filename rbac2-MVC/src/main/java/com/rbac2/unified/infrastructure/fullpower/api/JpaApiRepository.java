package com.rbac2.unified.infrastructure.fullpower.api;

import com.rbac2.unified.infrastructure.persistence.entity.ApiEntity;
import com.rbac2.unified.infrastructure.persistence.entity.ApiPermissionEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApiPermissionRepository;
import com.rbac2.unified.service.fullpower.domain.model.Api;
import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 接口聚合与共享数据表之间的转换。 */
@Repository("fullpowerApiRepository")
@RequiredArgsConstructor
public class JpaApiRepository implements ApiRepository {
  private final com.rbac2.unified.infrastructure.persistence.repository.ApiRepository rows;
  private final ApiPermissionRepository apiPermission;

  @Override
  public Optional<Api> findById(Long id) {
    return rows.findById(id).map(this::restore);
  }

  @Override
  public List<Api> findAll() {
    List<ApiEntity> values = rows.findAll();
    if (values.isEmpty()) {
      return List.of();
    }
    List<Long> ids = values.stream().map(ApiEntity::getId).toList();
    Map<Long, Set<Long>> permissionIds = apiPermission.findByApiIdIn(ids).stream()
        .collect(Collectors.groupingBy(ApiPermissionEntity::getApiId,
            Collectors.mapping(ApiPermissionEntity::getPermissionId, Collectors.toSet())));
    return values.stream().map(row -> restore(row,
        permissionIds.getOrDefault(row.getId(), Set.of()))).toList();
  }

  private Api restore(ApiEntity row) {
    return restore(row,
        apiPermission.findByApiIdIn(List.of(row.getId())).stream()
            .map(ApiPermissionEntity::getPermissionId).collect(Collectors.toSet()));
  }

  private Api restore(ApiEntity row, Set<Long> permissionIds) {
    return Api.restore(
        row.getId(),
        row.getApplicationId(),
        row.getOperationId(),
        row.getHttpMethod(),
        row.getPath(),
        permissionIds);
  }

  @Override
  @Transactional
  public Api save(Api value) {
    ApiEntity row = value.getId() == null ? new ApiEntity() : rows.findById(value.getId())
        .orElseThrow(() -> BusinessException.notFound("接口不存在"));
    Api previous = value.getId() == null ? null : restore(row);
    row.setApplicationId(value.getApplicationId());
    row.setOperationId(value.getOperationId());
    row.setHttpMethod(value.getHttpMethod());
    row.setPath(value.getPath());
    rows.save(row);
    syncPermissionIds(row.getId(), previous == null ? Set.of() : previous.getPermissionIds(), value.getPermissionIds());
    return restore(row);
  }

  private void syncPermissionIds(Long id, Set<Long> before, Set<Long> after) {
    before.stream().filter(item -> !after.contains(item))
        .forEach(item -> apiPermission.deleteById(new ApiPermissionEntity.Key(id, item)));
    after.stream().filter(item -> !before.contains(item))
        .forEach(item -> apiPermission.save(new ApiPermissionEntity(id, item)));
  }

  @Override
  @Transactional
  public void delete(Api value) {
    rows.deleteById(value.getId());
  }
}
