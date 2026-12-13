package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;

import com.rbac2.unified.service.fullpower.domain.collaboration.AuthorizationRuleDependencies;
import com.rbac2.unified.service.fullpower.domain.gateway.ConstraintAuthorizationGateway.Snapshot;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.Member;
import com.rbac2.unified.service.fullpower.domain.model.AuthorizationConstraints.Subject;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.shared.Cooccurrence;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.experimental.Accessors;

/** 授权规则负责配置校验、存量授权判定和保存。 */
@Getter
@Accessors(fluent = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuthorizationRule {
  private final Long id;
  private final String name;
  private final Type type;
  private final Relation relation;
  private final ResourceStatus status;
  private final List<Long> memberIds;
  private final Integer limit;
  private final Cooccurrence dependency;

  @Getter(AccessLevel.NONE)
  private transient AuthorizationRuleDependencies dependencies;

  /** 还原持久化状态，仓储传入空依赖，加载后由目录装配。 */
  public static AuthorizationRule restore(
      Long id,
      String name,
      Type type,
      Relation relation,
      ResourceStatus status,
      List<Long> memberIds,
      Integer limit,
      Cooccurrence dependency,
      AuthorizationRuleDependencies dependencies) {
    return new AuthorizationRule(id, name, type, relation, status, List.copyOf(memberIds), limit, dependency, dependencies);
  }

  /** 在当前用例内绑定协作端口。 */
  public AuthorizationRule attach(AuthorizationRuleDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 装配新建或编辑时提交的候选配置。 */
  public static AuthorizationRule create(Long id, String name, Type type, Relation relation,
      ResourceStatus status, List<Long> memberIds, Integer limit, Cooccurrence dependency,
      AuthorizationRuleDependencies dependencies) {
    return restore(id, name, type, relation, status, memberIds, limit, dependency, dependencies);
  }

  /** 规则约束的两类授权关系。 */
  public enum Relation {
    USER_ROLE, ROLE_PERMISSION
  }

  /** 规则支持人数上限、互斥组和有向前置关系。 */
  public enum Type {
    CARDINALITY, MUTUAL_EXCLUSION, CO_OCCURRENCE
  }

  /** 配置涉及的所有成员。 */
  public List<Long> references() {
    return dependency == null ? memberIds : dependency.referencedIds();
  }

  /** 判断是否参与授权校验。 */
  public boolean enabled() {
    return status == ResourceStatus.ACTIVE;
  }

  /** 详情读取所需的成员名称与基数占用人。 */
  public record Details(AuthorizationRule state, Map<Long, Member> members, List<Subject> holders) {}

  /** 一次失败所涉及的主体、已拥有的互斥项或缺失的前置项。 */
  public record Violation(List<Subject> subjects, List<Long> present, List<Long> missing, Integer actual) {
    /** 部门管理员只能看到管理范围内的冲突主体。 */
    public List<Subject> visibleTo(Set<Long> departments) {
      return departments == null ? subjects : subjects.stream()
          .filter(subject -> subject.departmentId() != null && departments.contains(subject.departmentId())).toList();
    }
  }

  /** 在事务内验证新配置并保存，编辑保留原有规则类型。 */
  private Details configure(AuthorizationRule proposed) {
    if (this.type() != proposed.type()) {
      throw new ManagementFailure(INVALID_REQUEST, "约束类型不能修改。");
    }
    Map<Long, Member> members = dependencies.authorization().members(proposed.relation(), proposed.references());
    if (members.size() != proposed.references().size()) {
      throw new ManagementFailure(INVALID_REQUEST, "成员不存在或不适用于该约束关系。");
    }
    if (proposed.dependency() != null
        && proposed.dependency().createsCycle(dependencies.rules().dependencies(proposed.relation(), proposed.id()))) {
      throw new ManagementFailure(INVALID_REQUEST, "共现约束不能形成循环依赖。");
    }
    List<Subject> holders = holders(proposed);
    if (proposed.enabled()) {
      requireSatisfied(proposed, holders);
    }
    return new Details(dependencies.rules().save(proposed), members, holders);
  }

  /** 启用前检验存量授权，关闭时保留配置和成员。 */
  public Details changeStatus(SessionUser actor, ResourceStatus status) {
    boolean enabled = status == ResourceStatus.ACTIVE;
    AuthorizationRule updated = new AuthorizationRule(this.id(), this.name(), this.type(), this.relation(),
        status, memberIds, limit, dependency, dependencies);
    List<Subject> holders = holders(updated);
    if (enabled) {
      requireSatisfied(updated, holders);
    }
    dependencies.rules().updateStatus(this.id(), enabled);
    record(actor, "修改约束状态", status.name(), updated);
    return describe(updated, holders);
  }

  /** 删除规则本身和其成员引用。 */
  public void remove(SessionUser actor) {
    dependencies.rules().delete(this.id());
    record(actor, "删除约束", name, this);
  }

  /** 查询详情时只对基数规则读取占用人数。 */
  public Details details() {
    return describe(this, holders(this));
  }

  private Details describe(AuthorizationRule rule, List<Subject> holders) {
    return new Details(rule, dependencies.authorization().members(rule.relation(), rule.references()), holders);
  }

  private List<Subject> holders(AuthorizationRule rule) {
    return rule.type() == Type.CARDINALITY
        ? dependencies.authorization().snapshot().holders(rule.relation(), rule.memberIds().getFirst()) : List.of();
  }

  private void requireSatisfied(AuthorizationRule rule, List<Subject> holders) {
    List<Violation> violations = rule.type() == Type.CARDINALITY
        ? checkLimit(rule, holders) : checkGroups(rule, dependencies.authorization().snapshot(), false);
    if (!violations.isEmpty()) {
      dependencies.changes().reject(rule, violations);
    }
  }

  /** 使用拟提交的授权验证已有规则。用户角色变更不需要复查角色图配置。 */
  public List<Violation> violations(Snapshot snapshot, boolean assignmentsOnly) {
    return this.type() == Type.CARDINALITY
        ? checkLimit(this, snapshot.holders(this.relation(), this.memberIds().getFirst()))
        : checkGroups(this, snapshot, assignmentsOnly);
  }

  private List<Violation> checkLimit(AuthorizationRule rule, List<Subject> holders) {
    return holders.size() > rule.limit()
        ? List.of(new Violation(holders, null, null, holders.size())) : List.of();
  }

  private List<Violation> checkGroups(AuthorizationRule rule, Snapshot snapshot, boolean assignmentsOnly) {
    boolean checkInheritance = !assignmentsOnly && rule.type() == Type.MUTUAL_EXCLUSION;
    return snapshot.grants(rule.relation(), checkInheritance).stream()
        .map(grant -> violation(rule, grant.subject(), grant.members()))
        .flatMap(java.util.Optional::stream).toList();
  }

  private java.util.Optional<Violation> violation(AuthorizationRule rule, Subject subject, Set<Long> effective) {
    List<Long> missing = rule.dependency() == null ? List.of() : rule.dependency().missingFrom(effective);
    if (!missing.isEmpty()) {
      return java.util.Optional.of(new Violation(List.of(subject), null, missing, null));
    }
    if (rule.type() == Type.MUTUAL_EXCLUSION) {
      List<Long> present = rule.memberIds().stream().filter(effective::contains).toList();
      if (present.size() > 1) {
        return java.util.Optional.of(new Violation(List.of(subject), present, null, null));
      }
    }
    return java.util.Optional.empty();
  }

  /** 在读取受保护资源前校验总管理员身份。 */
  public static void requireManagement(SessionUser actor) {
    actor.requireTotalAdmin();
  }

  /** 校验并保存候选配置，审计记录使用数据库生成的规则标识。 */
  public Details save(SessionUser actor, AuthorizationRule draft) {
    Details saved = configure(draft);
    AuthorizationRule rule = saved.state();
    record(actor, id == null ? "新增约束" : "编辑约束", rule.name, rule);
    return saved;
  }

  private void record(SessionUser actor, String action, String detail, AuthorizationRule rule) {
    dependencies.audit().recordGlobal(actor, action, detail, new Target("CONSTRAINT", rule.id, rule.name));
  }
}
