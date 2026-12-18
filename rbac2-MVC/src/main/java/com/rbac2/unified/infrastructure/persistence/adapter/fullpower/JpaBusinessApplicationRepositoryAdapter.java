package com.rbac2.unified.infrastructure.persistence.adapter.fullpower;

import com.rbac2.unified.infrastructure.persistence.entity.ApplicationEntity;
import com.rbac2.unified.infrastructure.persistence.repository.ApiJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.ApplicationJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.PermissionJpaRepository;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 接入应用聚合与共享数据表之间的转换。 */
@Repository("fullpowerBusinessApplicationRepository")
@RequiredArgsConstructor
public class JpaBusinessApplicationRepositoryAdapter implements BusinessApplicationRepository {
  private final ApplicationJpaRepository application;
  private final PermissionJpaRepository permission;
  private final ApiJpaRepository api;

  @Override
  public Optional<BusinessApplication> findById(Long id) {
    return application.findById(id).map(this::restore);
  }

  @Override
  public List<BusinessApplication> findAll() {
    return application.findAll().stream().map(this::restore).toList();
  }

  @Override
  public Optional<BusinessApplication> findByCode(String code) {
    return application.findByCode(code).map(this::restore);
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
    ApplicationEntity row;
    if (value.getId() == null) {
      row = new ApplicationEntity();
      row.setCode(value.getCode());
    } else {
      row = application.findById(value.getId())
          .orElseThrow(() -> BusinessException.notFound("接入应用不存在"));
    }
    row.setName(value.getName());
    row.setStatus(value.getStatus());
    application.save(row);
    return restore(row);
  }

  @Override
  @Transactional
  public void delete(BusinessApplication value) {
    application.deleteById(value.getId());
  }
}
