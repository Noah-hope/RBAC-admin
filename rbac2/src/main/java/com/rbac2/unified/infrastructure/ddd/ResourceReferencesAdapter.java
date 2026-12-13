package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.infrastructure.persistence.mapper.ResourceReferenceMapper;
import com.rbac2.unified.service.ddd.domain.repository.ResourceReferences;
import java.util.Collection;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 使用共享查询检查资源的外部引用。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
class ResourceReferencesAdapter implements ResourceReferences {
  private final ResourceReferenceMapper references;

  /** 检查用户是否仍被其他资源引用。 */
  @Override
  public boolean userReferenced(long id) {
    return references.userReferenced(id);
  }

  /** 检查待删除权限是否仍被引用。 */
  @Override
  public boolean permissionsReferenced(Collection<Long> ids) {
    return references.permissionsReferenced(ids);
  }
}
