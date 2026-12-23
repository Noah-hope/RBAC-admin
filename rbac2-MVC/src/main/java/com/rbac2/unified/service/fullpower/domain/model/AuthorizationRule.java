package com.rbac2.unified.service.fullpower.domain.model;

import com.rbac2.unified.service.fullpower.domain.collaboration.AuthorizationRuleDependencies;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Holder;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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

  @Getter(AccessLevel.NONE)
  private transient AuthorizationRuleDependencies dependencies;

  /** 装配本次操作需要的仓储与授权能力。 */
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

  /** 保留规则编号、启停状态并替换配置。 */
  public AuthorizationRule update(AuthorizationRule candidate) {
    update(candidate.name, candidate.kind, candidate.targetType, candidate.maxCount, candidate.members);
    return saveConfiguration();
  }

  /** 先验证成员和配置，保存后用真实规则编号报告存量授权冲突。 */
  public AuthorizationRule saveConfiguration() {
    List<AuthorizationRule> proposed = new ArrayList<>(dependencies.rules().findAll());
    proposed.removeIf(existing -> existing.id.equals(id));
    proposed.add(this);
    if (targetType == TargetType.UR) {
      RoleHierarchy hierarchy = new RoleHierarchy(dependencies.roles().findAll());
      dependencies.constraints().requireValidMembers(this, hierarchy);
    } else {
      PermissionCatalog catalog = dependencies.permissionCatalogGateway().loadAll();
      dependencies.constraints().requireValidMembers(this, catalog);
    }
    dependencies.constraints().validateConfiguration(proposed);
    AuthorizationRule saved = dependencies.rules().save(this).attach(dependencies);
    saved.checkAssignments();
    return saved;
  }

  /** 重新启用时校验当前授权。 */
  public AuthorizationRule changeStatus(ResourceStatus status) {
    this.status = status;
    checkAssignments();
    return dependencies.rules().save(this).attach(dependencies);
  }

  private void checkAssignments() {
    if (!isActive()) {
      return;
    }
    if (targetType == TargetType.UR) {
      RoleHierarchy hierarchy = new RoleHierarchy(dependencies.roles().findAll());
      List<User> users = dependencies.users().findAll();
      dependencies.constraints().checkUserRule(this, users, hierarchy, ids -> visibleUserHolders(ids, users));
    } else {
      dependencies.constraints().checkRoleRule(
          this, dependencies.roles().findAll(), dependencies.permissionCatalogGateway().loadAll());
    }
  }

  /** 按当前管理范围筛选基数明细和规则冲突用户。 */
  public List<Holder> visibleUserHolders(Set<Long> ids, List<User> users) {
    User manager = dependencies.users().findById(dependencies.identity().currentIdentity().userId())
        .orElseThrow(() -> BusinessException.unauthenticated("用户不存在"));
    DepartmentTree tree = new DepartmentTree(dependencies.departments().findAll());
    return dependencies.constraints().visibleUserHolders(ids, users, tree, manager.getDepartmentId());
  }


  /** 删除已经停用的规则。 */
  public void delete() {
    requireDeletable();
    dependencies.rules().delete(this);
  }
}
