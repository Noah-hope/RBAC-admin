package com.rbac2.unified.infrastructure.fullpower.app;

import com.rbac2.unified.infrastructure.persistence.entity.ApplicationEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRepository;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 接入应用聚合与共享数据表之间的转换。 */
@Repository("fullpowerBusinessApplicationRepository")
@RequiredArgsConstructor
public class JpaBusinessApplicationRepository implements BusinessApplicationRepository {
  private final ApplicationRepository rows;
  private final com.rbac2.unified.infrastructure.persistence.repository.PermissionRepository permission;
  private final com.rbac2.unified.infrastructure.persistence.repository.ApiRepository api;

  @Override
  public Optional<BusinessApplication> findById(Long id) {
    return rows.findById(id).map(this::restore);
  }

  @Override
  public List<BusinessApplication> findAll() {
    return rows.findAll().stream().map(this::restore).toList();
  }

  @Override
  public Optional<BusinessApplication> findByCode(String code) {
    return rows.findByCode(code).map(this::restore);
  }

  @Override
  public boolean hasPermissions(Long id) {
    return permission.existsByApplicationId(id);
  }

  @Override
  public boolean hasApis(Long id) {
    return api.existsByApplicationId(id);
  }

  private BusinessApplication restore(ApplicationEntity row) {
    return BusinessApplication.restore(
        row.getId(),
        row.getCode(),
        row.getName(),
        row.getStatus());
  }

  @Override
  @Transactional
  public BusinessApplication save(BusinessApplication value) {
    ApplicationEntity row = value.getId() == null ? new ApplicationEntity() : rows.findById(value.getId())
        .orElseThrow(() -> BusinessException.notFound("接入应用不存在"));
    row.setCode(value.getCode());
    row.setName(value.getName());
    row.setStatus(value.getStatus());
    rows.save(row);
    return restore(row);
  }

  @Override
  @Transactional
  public void delete(BusinessApplication value) {
    rows.deleteById(value.getId());
  }
}
