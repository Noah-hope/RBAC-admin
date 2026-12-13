package com.rbac2.unified.infrastructure.persistence;

import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMember.Kind;
import com.rbac2.unified.infrastructure.persistence.entity.ConstraintMember;
import com.rbac2.unified.infrastructure.persistence.mapper.ConstraintMemberMapper;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Relation;
import com.rbac2.unified.service.shared.Cooccurrence;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** 在共用成员表中读写普通组和共现关系。 */
@Repository
@RequiredArgsConstructor
public class ConstraintMemberStore {
  private final ConstraintMemberMapper members;

  /** 从数据库独立还原普通成员和有向关系。 */
  public record Selection(List<Long> memberIds, Cooccurrence dependency) {
    /** 返回所有引用的角色或权限 ID。 */
    public List<Long> referencedIds() {
      return dependency == null ? memberIds : dependency.referencedIds();
    }
  }

  /** 加载单条规则的成员。 */
  public Selection get(long ruleId) {
    return selection(members.findByConstraintIdOrderByIdAsc(ruleId));
  }

  /** 一次加载多条规则，用于分页、授权校验及依赖图。 */
  public Map<Long, Selection> getAll(Collection<Long> ruleIds) {
    if (ruleIds.isEmpty()) {
      return Map.of();
    }
    return members.findByConstraintIdInOrderByIdAsc(ruleIds).stream()
        .collect(Collectors.groupingBy(ConstraintMember::getConstraintId,
            Collectors.collectingAndThen(Collectors.toList(), ConstraintMemberStore::selection)));
  }

  /** 保留同一资源对应的成员行，依赖项和前置项互换时只变更类型。 */
  public void replace(long ruleId, Relation relation, Selection selection) {
    Map<Long, Kind> desired = new LinkedHashMap<>();
    if (selection.dependency() == null) {
      selection.memberIds().forEach(id -> desired.put(id, Kind.MEMBER));
    } else {
      desired.put(selection.dependency().dependentMemberId(), Kind.DEPENDENT);
      selection.dependency().prerequisiteMemberIds().forEach(id -> desired.put(id, Kind.PREREQUISITE));
    }
    boolean roleMembers = relation == Relation.USER_ROLE;
    List<ConstraintMember> removed = new ArrayList<>();
    for (ConstraintMember row : members.findByConstraintIdOrderByIdAsc(ruleId)) {
      Kind kind = roleMembers == (row.getRoleId() != null) ? desired.remove(row.memberId()) : null;
      if (kind == null) {
        removed.add(row);
      } else {
        row.setMemberKind(kind);
      }
    }
    members.deleteAll(removed);
    desired.forEach((id, kind) -> {
      ConstraintMember row = new ConstraintMember();
      row.setConstraintId(ruleId);
      row.setRoleId(roleMembers ? id : null);
      row.setPermissionId(roleMembers ? null : id);
      row.setMemberKind(kind);
      members.save(row);
    });
  }

  /** 先移除成员，再由调用方删除规则。 */
  public void delete(long ruleId) {
    members.deleteAll(members.findByConstraintIdOrderByIdAsc(ruleId));
  }

  private static Selection selection(List<ConstraintMember> rows) {
    List<Long> ordinary = new ArrayList<>();
    List<Long> prerequisites = new ArrayList<>();
    Long dependent = null;
    for (ConstraintMember row : rows) {
      switch (row.getMemberKind()) {
        case MEMBER -> ordinary.add(row.memberId());
        case DEPENDENT -> dependent = row.memberId();
        case PREREQUISITE -> prerequisites.add(row.memberId());
      }
    }
    return new Selection(ordinary, dependent == null ? null : new Cooccurrence(dependent, prerequisites));
  }
}
