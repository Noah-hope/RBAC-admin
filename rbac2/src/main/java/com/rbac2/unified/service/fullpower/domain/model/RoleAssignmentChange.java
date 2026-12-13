package com.rbac2.unified.service.fullpower.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** 只记录存在变化的配置。 */
public record RoleAssignmentChange(Set<Long> added, Set<Long> removed) {
  /** 保持变更不可变，按角色标识排序供审计使用。 */
  public RoleAssignmentChange {
    added = Collections.unmodifiableSet(new TreeSet<>(added));
    removed = Collections.unmodifiableSet(new TreeSet<>(removed));
  }

  /** 只有实际发生变化时才需要写回角色和更新签名。 */
  public boolean isEmpty() {
    return added.isEmpty() && removed.isEmpty();
  }

  /** 生成用户授权变更的审计说明文本。 */
  public String description() {
    List<String> detail = new ArrayList<>();
    if (!added.isEmpty()) {
      detail.add("分配角色 ID " + added);
    }
    if (!removed.isEmpty()) {
      detail.add("撤销角色 ID " + removed);
    }
    return String.join("，", detail);
  }
}
