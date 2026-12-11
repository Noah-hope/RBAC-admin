package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory;
import com.rbac2.unified.service.fullpower.domain.auth.AccountAccess;
import com.rbac2.unified.service.fullpower.domain.role.RoleHierarchy;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** 为单次授权查询装配账户和角色图。 */
@Service
@Profile("fullpower")
@RequiredArgsConstructor
public class AccessCatalogService {
  private final AccessDirectory directory;
  private final RoleRepository roles;

  public AccountAccess access(long user) {
    return access(user, new RoleHierarchy(roles.snapshot()));
  }

  public AccountAccess access(long user, RoleHierarchy graph) {
    return new AccountAccess(user, directory, graph);
  }
}
