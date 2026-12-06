package com.rbac.rbac1unified.service.ddd.data;

import com.rbac.rbac1unified.service.ddd.application.role.ApplicationDirectory;
import com.rbac.rbac1unified.mapper.ApplicationMapper;
import com.rbac.rbac1unified.entity.BusinessApplication;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 应用名称目录端口的 JPA 实现：从 sys_application 读取应用 ID 与名称的对照。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class ApplicationDirectoryAdapter implements ApplicationDirectory {
  private final ApplicationMapper applications;

  /** 返回全部应用的 ID → 名称映射。 */
  @Override
  public Map<Long, String> namesById() {
    return applications.findAll().stream()
        .collect(Collectors.toMap(BusinessApplication::getId, BusinessApplication::getName));
  }
}
