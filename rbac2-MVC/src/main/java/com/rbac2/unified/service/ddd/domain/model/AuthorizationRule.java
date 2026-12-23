package com.rbac2.unified.service.ddd.domain.model;

import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 授权规则聚合根。 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuthorizationRule {
  /** 内置规则的持久化标识，扩展策略可以自行定义新标识。 */
  public static final String CARDINALITY = "CARDINALITY";
  public static final String MUTEX = "MUTEX";
  public static final String COOCCURRENCE = "COOCCURRENCE";

  private final Long id;
  private String name;
  private String kind;
  private TargetType targetType;
  private ResourceStatus status;
  private Integer maxCount;
  private Set<Member> members;

  /** 从持久化状态恢复。 */
  public static AuthorizationRule restore(
      Long id,
      String name,
      String kind,
      TargetType targetType,
      ResourceStatus status,
      Integer maxCount,
      Set<Member> members) {
    return new AuthorizationRule(
        id, name, kind, targetType, status, maxCount, Set.copyOf(members));
  }

  /** 规则内成员用途。 */
  public enum MemberKind {
    MEMBER, DEPENDENT, REQUIRED
  }

  /** 同一规则内成员标识唯一。 */
  public record Member(Long id, MemberKind kind) {
  }

  /** 新规则必须交给对应策略校验。 */
  public static AuthorizationRule create(String name, String kind, TargetType target,
      Integer maxCount, Set<Member> members) {
    return restore(null, name, kind, target, ResourceStatus.ACTIVE, maxCount, members);
  }

  /** 创建基数限制。 */
  public static AuthorizationRule cardinality(String name, TargetType target, Long member, int limit) {
    return create(name, CARDINALITY, target, limit, Set.of(new Member(member, MemberKind.MEMBER)));
  }

  /** 创建互斥组。 */
  public static AuthorizationRule mutex(String name, TargetType target, Set<Long> ids) {
    return create(name, MUTEX, target, null,
        ids.stream().map(id -> new Member(id, MemberKind.MEMBER)).collect(Collectors.toSet()));
  }

  /** 【GRASP 13.2 创建者】共现规则持有成员，也知道依赖方向，因此由规则创建一个依赖项和各个前置项。 */
  public static AuthorizationRule requires(String name, TargetType target, Long dependent, Set<Long> required) {
    Set<Member> members = new HashSet<>();
    members.add(new Member(dependent, MemberKind.DEPENDENT));
    required.forEach(id -> members.add(new Member(id, MemberKind.REQUIRED)));
    return create(name, COOCCURRENCE, target, null, members);
  }

  /** 替换完整规则配置，保留规则 ID 和启停状态。 */
  public void update(String name, String kind, TargetType targetType, Integer maxCount, Set<Member> members) {
    this.name = name;
    this.kind = kind;
    this.targetType = targetType;
    this.maxCount = maxCount;
    this.members = Set.copyOf(members);
  }

  /** 查询规则指定用途的成员。 */
  public Set<Long> ids(MemberKind use) {
    return members.stream().filter(m -> m.kind() == use).map(Member::id).collect(Collectors.toUnmodifiableSet());
  }

  /** 按名称、作用关系、类型和状态筛选规则，未指定状态时也包含停用规则。 */
  public boolean matchesQuery(String keyword, TargetType requestedTarget, String requestedKind,
      ResourceStatus requestedStatus) {
    if (requestedTarget != null && targetType != requestedTarget) {
      return false;
    }
    if (requestedKind != null && !kind.equals(requestedKind)) {
      return false;
    }
    if (requestedStatus != null && status != requestedStatus) {
      return false;
    }
    return keyword == null || keyword.isEmpty()
        || name.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT));
  }

  /** 仅启用的规则参与对应授权关系的校验。 */
  public boolean appliesTo(TargetType target) {
    return isActive() && targetType == target;
  }

  /** 检查指定类型的引用，包含已停用规则。 */
  public boolean references(TargetType target, Long memberId) {
    return targetType == target && members.stream().anyMatch(m -> m.id().equals(memberId));
  }

  /** 仅可删除停用规则。 */
  public void requireDeletable() {
    if (isActive()) {
      throw BusinessException.conflict("请先停用规则");
    }
  }

  /** 判断是否启用。 */
  public boolean isActive() {
    return status == ResourceStatus.ACTIVE;
  }

  /** 更新启停状态。 */
  public void changeStatus(ResourceStatus status) {
    this.status = status;
  }
}
