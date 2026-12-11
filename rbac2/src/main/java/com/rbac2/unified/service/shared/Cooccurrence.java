package com.rbac2.unified.service.shared;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 同一授权关系下的有向依赖。前置项可以独立拥有。 */
public record Cooccurrence(long dependentMemberId, List<Long> prerequisiteMemberIds) {
  public Cooccurrence {
    prerequisiteMemberIds = List.copyOf(prerequisiteMemberIds);
  }

  /** 返回规则引用的全部成员，用于验证配置所引用的资源。 */
  public List<Long> referencedIds() {
    List<Long> ids = new ArrayList<>(prerequisiteMemberIds);
    ids.add(dependentMemberId);
    return ids;
  }

  /** 只有拥有依赖项的主体才需要补齐前置项。 */
  public List<Long> missingFrom(Collection<Long> effective) {
    return effective.contains(dependentMemberId)
        ? prerequisiteMemberIds.stream().filter(id -> !effective.contains(id)).toList() : List.of();
  }

  /** 任一新前置项已能沿依赖关系抵达依赖项时，加入新边会形成环。 */
  public boolean createsCycle(Collection<Cooccurrence> existing) {
    Map<Long, List<Long>> prerequisites = new HashMap<>();
    for (Cooccurrence rule : existing) {
      prerequisites.computeIfAbsent(rule.dependentMemberId(), id -> new ArrayList<>())
          .addAll(rule.prerequisiteMemberIds());
    }
    Set<Long> visited = new HashSet<>();
    Deque<Long> pending = new ArrayDeque<>(prerequisiteMemberIds);
    while (!pending.isEmpty()) {
      long current = pending.pop();
      if (current == dependentMemberId) {
        return true;
      }
      if (visited.add(current)) {
        pending.addAll(prerequisites.getOrDefault(current, List.of()));
      }
    }
    return false;
  }
}
