package com.rbac2.unified.service.fullpower.application.department;

import com.rbac2.unified.service.fullpower.domain.department.DepartmentDirectory;
import com.rbac2.unified.service.fullpower.domain.department.DepartmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 为组织用例和审计查询装配同一个部门目录模型。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class DepartmentCatalogService {
  private final DepartmentRepository departments;

  /** 把部门持久化端口交给目录执行业务。 */
  public DepartmentDirectory directory() {
    return new DepartmentDirectory(departments);
  }
}
