package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.AuthorizationRuleDependencies;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 授权规则聚合根。 */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuthorizationRule {
  private final Long id;
  private String name;
  private String kind;
  private TargetType targetType;
  private ResourceStatus status;
  private Integer maxCount;
  private Set<Member> members;

  @Getter(AccessLevel.NONE)
  private transient AuthorizationRuleDependencies dependencies;

  /** 由目录注入本次调用使用的协作者。 */
  public AuthorizationRule attach(AuthorizationRuleDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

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
        id, name, kind, targetType, status, maxCount, Set.copyOf(members), null);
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
    return create(name, "CARDINALITY", target, limit, Set.of(new Member(member, MemberKind.MEMBER)));
  }

  /** 创建互斥组。 */
  public static AuthorizationRule mutex(String name, TargetType target, Set<Long> ids) {
    return create(name, "MUTEX", target, null,
        ids.stream().map(id -> new Member(id, MemberKind.MEMBER)).collect(Collectors.toSet()));
  }

  /** 建立有方向的共现关系。 */
  public static AuthorizationRule requires(String name, TargetType target, Long dependent, Set<Long> required) {
    Set<Member> members = new HashSet<>();
    members.add(new Member(dependent, MemberKind.DEPENDENT));
    required.forEach(id -> members.add(new Member(id, MemberKind.REQUIRED)));
    return create(name, "COOCCURRENCE", target, null, members);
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

  /** 保存最终状态，重新装配持久化后的聚合。 */
  public AuthorizationRule save() {
    return dependencies.rules().save(this).attach(dependencies);
  }

  /** 解除引用后删除。 */
  public void delete() {
    requireDeletable();
    dependencies.rules().delete(this);
  }
}
