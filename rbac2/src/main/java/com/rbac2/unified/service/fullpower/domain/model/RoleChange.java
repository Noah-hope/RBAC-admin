package com.rbac2.unified.service.fullpower.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** 记录角色配置差异，继承关系使用变更前的角色名称。 */
public record RoleChange(Role before, Role after, RoleHierarchy original) {

  /** 按名称、说明、权限和父角色的顺序生成审计明细。 */
  public List<String> describe() {
    List<String> changes = new ArrayList<>();
    if (!before.name().equals(after.name())) {
      changes.add("名称从「" + before.name() + "」改为「" + after.name() + "」");
    }
    if (!Objects.equals(before.description(), after.description())) {
      changes.add("说明从「" + before.description() + "」改为「" + after.description() + "」");
    }
    if (!before.directPermissionIds().equals(after.directPermissionIds())) {
      changes.add("直接权限从 " + sorted(before.directPermissionIds()) + " 改为 " + sorted(after.directPermissionIds()));
    }
    if (!before.parentRoleIds().equals(after.parentRoleIds())) {
      changes.add("继承角色从 " + names(original, before.parentRoleIds()) + " 改为 "
          + names(original, after.parentRoleIds()));
    }
    return changes;
  }

  private Set<Long> sorted(Set<Long> ids) {
    return new TreeSet<>(ids);
  }

  private String names(RoleHierarchy graph, Set<Long> ids) {
    return ids.isEmpty() ? "无" : ids.stream().sorted().map(graph::require)
        .map(role -> role.name() + "（ID=" + role.id() + "）").collect(Collectors.joining("、"));
  }
}
