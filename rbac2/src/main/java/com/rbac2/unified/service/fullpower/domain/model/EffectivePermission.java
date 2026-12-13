package com.rbac2.unified.service.fullpower.domain.model;

import java.util.Set;

/** 一项有效权限及所有授予它的角色。 */
public record EffectivePermission(long permissionId, Acquisition acquisition, Set<Long> sourceRoleIds) {
  /** 固定来源集合，避免展示期间被外部修改。 */
  public EffectivePermission {
    sourceRoleIds = Set.copyOf(sourceRoleIds);
  }
}
