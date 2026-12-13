package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.service.ddd.domain.repository.ApplicationDirectory;
import com.rbac2.unified.service.ddd.domain.repository.ApplicationRoleCodeReader;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 应用名称目录端口的 JPA 实现：从 sys_application 读取应用 ID 与名称的对照。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class ApplicationDirectoryAdapter implements ApplicationDirectory, ApplicationRoleCodeReader {
  private final ApplicationMapper applications;

  /** 返回全部应用的 ID → 名称映射。 */
  @Override
  public Map<Long, String> namesById() {
    return applications.findAll().stream()
        .collect(Collectors.toMap(BusinessApplication::getId, BusinessApplication::getName));
  }

  /** 读取应用内与授权角色对应的外部角色码。 */
  @Override
  public List<String> findCodes(long applicationId, Collection<Long> roleIds) {
    return roleIds.isEmpty() ? List.of() : applications.findRoleCodes(applicationId, roleIds);
  }
}
