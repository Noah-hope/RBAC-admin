package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.infrastructure.persistence.mapper.ResourceReferenceMapper;
import com.rbac2.unified.service.ddd.application.lifecycle.ResourceReferences;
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

  @Override
  public boolean userReferenced(long id) {
    return references.userReferenced(id);
  }

  @Override
  public boolean permissionsReferenced(Collection<Long> ids) {
    return references.permissionsReferenced(ids);
  }
}
