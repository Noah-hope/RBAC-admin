package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.AuthenticationFailure.Reason.ACCOUNT_DISABLED;
import static com.rbac2.unified.service.shared.AuthenticationFailure.Reason.UNAUTHENTICATED;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.NOT_FOUND;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.OUTSIDE_MANAGEMENT_SCOPE;

import com.rbac2.unified.service.fullpower.domain.collaboration.UserDependencies;
import com.rbac2.unified.service.fullpower.domain.repository.UserRoleRepository;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.Target;
import com.rbac2.unified.service.port.audit.gateway.OperationLogWriter.UserTarget;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.Getter;

/**
 * FullPower 聚合根：用户及其持有的角色（业务角色和预置管理员角色）。
 *
 * <p>与 DDD 版本保持完全一致的业务状态字段（{@code id}、{@code username}、{@code name}、{@code phone}、
 * {@code departmentId}、{@code passwordHash}、{@code status}、{@code roleIds}）；
 * 区别在于额外持有 {@link UserDependencies} 协作依赖包，全部业务判断与写操作均由用户领域对象自身执行
 * （GRASP 信息专家、创建者）。
 */
public final class User {
  private static final Duration SESSION_LIFETIME = Duration.ofHours(2);

  @Getter
  private Long id;

  @Getter
  private String username;

  @Getter
  private String name;

  @Getter
  private String phone;

  @Getter
  private Long departmentId;

  @Getter
  private String passwordHash;

  @Getter
  private UserStatus status;

  private Set<Long> roleIds;

  private transient UserDependencies dependencies;

  /** 已签发并登记的访问令牌及有效期。 */
  public record AccessToken(String value, long expiresIn) {}

  /** 领域内完成范围校验与关键字过滤后的用户分页结果。 */
  public record SearchPage(List<User> items, Map<Long, Department> departments, long total) {}

  private User(
      Long id,
      String username,
      String name,
      String phone,
      Long departmentId,
      String passwordHash,
      UserStatus status,
      Set<Long> roleIds,
      UserDependencies dependencies) {
    this.id = id;
    this.username = username;
    this.name = name;
    this.phone = phone;
    this.departmentId = departmentId;
    this.passwordHash = passwordHash;
    this.status = status;
    this.roleIds = new TreeSet<>(roleIds);
    this.dependencies = dependencies;
  }

  /**
   * 工厂方法：创建尚未持久化的组织用户，由目录服务注入协作依赖。
   *
   * @param username 登录账号
   * @param name 姓名
   * @param phone 手机号，可为 null
   * @param departmentId 所属部门 ID
   * @param status 初始状态
   * @param dependencies 协作依赖集合
   * @return 尚未保存、ID 为 null 的用户对象
   */
  public static User create(
      String username,
      String name,
      String phone,
      long departmentId,
      UserStatus status,
      UserDependencies dependencies) {
    return new User(null, username, name, phone, departmentId, null, status, Set.of(), dependencies);
  }

  /**
   * 从持久化状态恢复 FullPower 用户聚合；仓储恢复时 {@code dependencies} 为 null，
   * 交由目录服务调用 {@link #attach} 装配协作依赖。
   *
   * @param id 用户 ID
   * @param username 登录账号
   * @param name 姓名
   * @param phone 手机号
   * @param departmentId 所属部门 ID
   * @param passwordHash 密码摘要
   * @param status 账号状态
   * @param roleIds 持有的全部直接角色 ID
   * @param dependencies 协作依赖集合，可为 null
   * @return 恢复后的用户对象
   */
  public static User restore(
      Long id,
      String username,
      String name,
      String phone,
      Long departmentId,
      String passwordHash,
      UserStatus status,
      Set<Long> roleIds,
      UserDependencies dependencies) {
    return new User(id, username, name, phone, departmentId, passwordHash, status, roleIds, dependencies);
  }

  /** 为恢复后的用户对象附加协作依赖。 */
  public User attach(UserDependencies dependencies) {
    this.dependencies = dependencies;
    return this;
  }

  /** 返回持有角色的只读视图，防止外部绕过业务方法修改角色。 */
  public Set<Long> getRoleIds() {
    return Collections.unmodifiableSet(roleIds);
  }

  /** 判断账号是否处于启用状态。 */
  public boolean isActive() {
    return status == UserStatus.ACTIVE;
  }

  /** 新用户保存后回填数据库生成的 ID，只能回填一次。 */
  public void assignId(long generatedId) {
    if (id != null) {
      throw new IllegalStateException("用户 ID 已存在：" + id);
    }
    id = generatedId;
  }

  /** 修改登录账号，实际变化时返回 true。 */
  public boolean changeUsername(String newUsername) {
    if (newUsername.equals(username)) {
      return false;
    }
    username = newUsername;
    return true;
  }

  /** 修改姓名，实际变化时返回 true。 */
  public boolean rename(String newName) {
    if (newName.equals(name)) {
      return false;
    }
    name = newName;
    return true;
  }

  /** 修改或清空手机号，实际变化时返回 true。 */
  public boolean changePhone(String newPhone) {
    if (Objects.equals(phone, newPhone)) {
      return false;
    }
    phone = newPhone;
    return true;
  }

  /** 修改账号状态，实际变化时返回 true。 */
  public boolean changeStatus(UserStatus newStatus) {
    if (newStatus == status) {
      return false;
    }
    status = newStatus;
    return true;
  }

  /** 跨部门调动，实际变化时返回 true。 */
  public boolean transferTo(long newDepartmentId) {
    if (Objects.equals(departmentId, newDepartmentId)) {
      return false;
    }
    departmentId = newDepartmentId;
    return true;
  }

  /** 验证旧密码成功后更新当前对象的密码摘要。 */
  public void upgradePassword(String newDigest) {
    passwordHash = newDigest;
  }

  /** 判断当前用户是否命中管理端列表的关键字检索条件。 */
  public boolean matchesKeyword(String keyword, String departmentName, boolean includeDepartmentName) {
    return keyword.isEmpty()
        || username.contains(keyword)
        || name.contains(keyword)
        || (includeDepartmentName && departmentName.contains(keyword));
  }

  /**
   * 完整登录流程：先检查来源限流，再通过用户仓储加载用户并附加依赖；校验密码、账号状态与全部目标应用准入后，
   * 按需升级旧密码摘要并签发会话令牌。
   *
   * @param username 登录账号
   * @param password 明文密码
   * @param systems 目标应用编码列表
   * @param address 来源地址，用于限流与记录登录成败
   * @param dependencies 协作依赖集合
   * @return 已签发并登记的访问令牌
   */
  public static AccessToken login(
      String username,
      String password,
      List<String> systems,
      String address,
      UserDependencies dependencies) {
    dependencies.attempts().requireAvailable(address);
    Optional<User> found = dependencies.users().findByUsername(username);
    if (found.isEmpty()) {
      dependencies.attempts().recordFailure(address);
      throw new AuthenticationFailure(UNAUTHENTICATED);
    }
    User user = found.get().attach(dependencies);
    if (!dependencies.identity().matches(password, user.passwordHash)) {
      dependencies.attempts().recordFailure(address);
      throw new AuthenticationFailure(UNAUTHENTICATED);
    }
    if (!user.isActive()) {
      throw new AuthenticationFailure(ACCOUNT_DISABLED);
    }
    dependencies.admission().require(systems, List.copyOf(user.roleIds));
    Optional<String> upgraded = dependencies.identity().upgradedDigest(password, user.passwordHash);
    if (upgraded.isPresent()) {
      user.upgradePassword(upgraded.get());
      dependencies.users().upgradePassword(user.id, upgraded.get());
    }
    String token = dependencies.identity().openSession(
        user.id, systems, Instant.now().plus(SESSION_LIFETIME));
    dependencies.attempts().recordSuccess(address);
    return new AccessToken(token, SESSION_LIFETIME.toSeconds());
  }

  /**
   * 按管理员管理范围与关键字检索用户并分页，范围授权与匹配规则均在领域层执行。
   *
   * @param actor 当前操作管理员
   * @param departmentId 可选筛选部门 ID
   * @param keyword 检索关键字
   * @param includeDepartmentName 是否包含部门名匹配
   * @param page 页码（从 1 开始）
   * @param pageSize 每页条数
   * @param dependencies 协作依赖集合
   * @return 当前页用户列表、部门映射及总数
   */
  public static SearchPage search(
      SessionUser actor,
      Long departmentId,
      String keyword,
      boolean includeDepartmentName,
      int page,
      int pageSize,
      UserDependencies dependencies) {
    List<Department> visibleDepartments = dependencies.departments().scope(actor, departmentId);
    Map<Long, Department> scope = new HashMap<>();
    for (Department department : visibleDepartments) {
      scope.put(department.id(), department);
    }
    List<User> allUsers = dependencies.users().inDepartments(scope.keySet());
    List<User> matches = new ArrayList<>();
    for (User user : allUsers) {
      String departmentName = scope.get(user.getDepartmentId()).name();
      if (user.matchesKeyword(keyword, departmentName, includeDepartmentName)) {
        matches.add(user.attach(dependencies));
      }
    }
    int fromIndex = Math.min((page - 1) * pageSize, matches.size());
    int toIndex = Math.min(fromIndex + pageSize, matches.size());
    return new SearchPage(List.copyOf(matches.subList(fromIndex, toIndex)), scope, matches.size());
  }

  /**
   * 校验当前操作者具备管理身份且本用户在其管理部门范围内，通过后返回自身。
   *
   * @param actor 当前操作管理员
   * @return 当前用户对象
   */
  public User requireReadableBy(SessionUser actor) {
    actor.requireAdministrator();
    dependencies.departments().scope(actor, departmentId);
    return this;
  }

  /**
   * 登记新用户：校验部门范围与管理权限、计算密码摘要、持久化并记录事务内审计。
   *
   * @param actor 当前操作管理员
   * @param initialPassword 初始明文密码
   * @param administrator 是否同时任命为部门管理员，可为 null
   * @return 已持久化的当前用户对象
   */
  public User register(SessionUser actor, String initialPassword, Boolean administrator) {
    Department department = dependencies.departments().scope(actor, departmentId).getFirst();
    requireManagementAuthority(actor, administrator != null);
    passwordHash = dependencies.passwords().hash(initialPassword);
    long generatedId = dependencies.users().create(this);
    assignId(generatedId);
    scopedAudit(actor, "新增用户", "初始状态为" + status, department.id());
    if (Boolean.TRUE.equals(administrator)) {
      changeDepartmentAdministrator(actor, true);
    }
    return this;
  }

  /**
   * 修改用户资料、状态、所属部门或部门管理员身份，并与约束校验、会话撤销和审计同事务完成。
   *
   * @param actor 当前操作管理员
   * @param newUsername 新用户名，null 表示不改
   * @param newName 新姓名，null 表示不改
   * @param newPhone 新手机号
   * @param phoneProvided 请求是否显式携带了手机号字段
   * @param newDepartmentId 新部门 ID，null 表示不调动
   * @param newStatus 新状态，null 表示不改
   * @param administrator 是否任命/撤销部门管理员，null 表示不改
   * @return 更新后的当前用户对象
   */
  public User update(
      SessionUser actor,
      String newUsername,
      String newName,
      String newPhone,
      boolean phoneProvided,
      Long newDepartmentId,
      UserStatus newStatus,
      Boolean administrator) {
    actor.requireAdministrator();
    Department original = dependencies.departments().scope(actor, departmentId).getFirst();
    requireManagementAuthority(actor, newDepartmentId != null || administrator != null);
    if (newUsername == null
        && newName == null
        && !phoneProvided
        && newDepartmentId == null
        && newStatus == null
        && administrator == null) {
      throw new ManagementFailure(INVALID_REQUEST, "请填写要修改的用户信息。");
    }
    Department destination = newDepartmentId == null || newDepartmentId.equals(original.id())
        ? original
        : dependencies.departments().scope(actor, newDepartmentId).getFirst();

    List<String> profileChanges = new ArrayList<>();
    String oldUsername = username;
    if (newUsername != null && changeUsername(newUsername)) {
      profileChanges.add("用户名从「" + oldUsername + "」改为「" + username + "」");
    }
    if (newName != null && rename(newName)) {
      profileChanges.add("修改姓名");
    }
    if (phoneProvided && changePhone(newPhone)) {
      profileChanges.add("修改手机号");
    }
    UserStatus oldStatus = status;
    boolean statusChanged = newStatus != null && changeStatus(newStatus);
    boolean transferred = transferTo(destination.id());

    if (!profileChanges.isEmpty() || statusChanged || transferred) {
      dependencies.users().save(this);
      auditProfileChanges(actor, profileChanges, oldStatus, statusChanged, original, destination, transferred);
    }
    if (administrator != null) {
      changeDepartmentAdministrator(actor, administrator);
    }
    return this;
  }

  /**
   * 任命或撤销部门管理员：仅增删预置部门管理员角色，实际变化时持久化并写全局审计。
   *
   * @param actor 当前操作总管理员
   * @param appointed true 表示任命，false 表示撤销
   * @return 身份实际发生变化时为 true
   */
  public boolean changeDepartmentAdministrator(SessionUser actor, boolean appointed) {
    long adminRoleId = dependencies.users().departmentAdminRoleId();
    boolean changed = appointed ? roleIds.add(adminRoleId) : roleIds.remove(adminRoleId);
    if (!changed) {
      return false;
    }
    dependencies.users().setDepartmentAdministrator(id, appointed);
    String action = appointed ? "任命部门管理员" : "撤销部门管理员";
    dependencies.audit().recordGlobal(actor, action, action, new Target("USER", id, name));
    return true;
  }

  /**
   * 整体替换当前用户的业务角色（保留预置管理角色），校验管理范围与约束、结算申请并写入审计。
   *
   * @param actor 当前操作管理员
   * @param selected 最终选定的业务角色 ID 集合
   */
  public void replaceBusinessRoles(SessionUser actor, Set<Long> selected) {
    actor.requireAdministrator();
    Set<Long> scope = actor.totalAdmin() ? null : dependencies.departments().managedDepartmentIds(actor);
    if (scope != null && !scope.contains(departmentId)) {
      throw new ManagementFailure(OUTSIDE_MANAGEMENT_SCOPE, "请选择本部门或下级部门内的用户。");
    }
    requireBusinessRoles(selected, dependencies.assignments());
    Set<Long> currentBusiness = currentBusinessRoleIds();
    RoleAssignmentChange change = applyBusinessRoleDifference(currentBusiness, selected);
    if (!change.isEmpty()) {
      dependencies.constraints().validateAssignments(scope);
    }
    dependencies.settlement().settle(List.of(id));
    if (!change.isEmpty()) {
      dependencies.audit().recordUserScope(
          actor, "修改用户授权", change.description(), List.of(new UserTarget(id, name, departmentId)));
    }
  }

  /**
   * 在原有业务角色上追加授权并直接写回差异。
   *
   * @param selected 待追加的业务角色 ID 集合
   * @return 实际新增与撤销的角色差异
   */
  public RoleAssignmentChange grantBusinessRoles(Set<Long> selected) {
    Set<Long> added = new HashSet<>(selected);
    added.removeAll(roleIds);
    RoleAssignmentChange change = new RoleAssignmentChange(added, Set.of());
    if (!change.isEmpty()) {
      dependencies.assignments().replace(id, change);
      roleIds.addAll(added);
    }
    return change;
  }

  /**
   * 仅撤销指定的业务角色并直接写回差异。
   *
   * @param selected 待撤销的业务角色 ID 集合
   * @return 实际新增与撤销的角色差异
   */
  public RoleAssignmentChange revokeBusinessRoles(Set<Long> selected) {
    Set<Long> removed = new HashSet<>(selected);
    removed.retainAll(roleIds);
    RoleAssignmentChange change = new RoleAssignmentChange(Set.of(), removed);
    if (!change.isEmpty()) {
      dependencies.assignments().replace(id, change);
      roleIds.removeAll(removed);
    }
    return change;
  }

  /**
   * 批量为已锁定的目标用户校验存在性、管理范围与业务角色，整批通过约束后一并结算与审计。
   *
   * @param targets 目录加锁加载的目标用户列表
   * @param requestedUserIds 请求中的全部目标用户 ID
   * @param actor 当前操作管理员
   * @param selection 待分配或撤销的业务角色 ID 集合
   * @param action 批量分配或撤销操作
   * @param dependencies 协作依赖集合
   * @return 角色实际发生变化的用户数量
   */
  public static int batchChangeRoles(
      List<User> targets,
      List<Long> requestedUserIds,
      SessionUser actor,
      Set<Long> selection,
      String action,
      UserDependencies dependencies) {
    boolean grant = "GRANT".equals(action);
    actor.requireAdministrator();
    Set<Long> scope = actor.totalAdmin() ? null : dependencies.departments().managedDepartmentIds(actor);
    if (targets.size() != requestedUserIds.size()) {
      throw new ManagementFailure(NOT_FOUND, "所选用户中有用户不存在。");
    }
    if (scope != null && targets.stream().anyMatch(user -> !scope.contains(user.getDepartmentId()))) {
      throw new ManagementFailure(OUTSIDE_MANAGEMENT_SCOPE, "请选择本部门或下级部门内的用户。");
    }
    List<User.AssignedRole> roles = requireBusinessRoles(selection, dependencies.assignments());
    List<User> affected = new ArrayList<>();
    for (User user : targets) {
      RoleAssignmentChange change = grant
          ? user.grantBusinessRoles(selection)
          : user.revokeBusinessRoles(selection);
      if (!change.isEmpty()) {
        affected.add(user);
      }
    }
    if (!affected.isEmpty()) {
      dependencies.constraints().validateAssignments(scope);
      dependencies.settlement().settle(affected.stream().map(User::getId).toList());
      dependencies.audit().recordUserScope(
          actor,
          grant ? "批量分配角色" : "批量撤销角色",
          "所选角色：" + String.join("、", roles.stream().map(User.AssignedRole::name).sorted().toList()),
          affected.stream().map(user -> new UserTarget(user.getId(), user.getName(), user.getDepartmentId())).toList());
    }
    return affected.size();
  }

  /** 记录资料修改、状态启停（含约束复核与会话撤销）和跨部门调动审计。 */
  private void auditProfileChanges(
      SessionUser actor,
      List<String> profileChanges,
      UserStatus oldStatus,
      boolean statusChanged,
      Department original,
      Department destination,
      boolean transferred) {
    if (!profileChanges.isEmpty()) {
      scopedAudit(actor, "修改用户", String.join("，", profileChanges), original.id());
    }
    if (statusChanged) {
      dependencies.constraints().validateAssignments(
          actor.totalAdmin() ? null : dependencies.departments().managedDepartmentIds(actor));
      if (!isActive()) {
        dependencies.users().revokeSessions(id);
      }
      scopedAudit(
          actor,
          isActive() ? "启用账号" : "停用账号",
          "状态从 " + oldStatus + " 改为 " + status,
          original.id());
    }
    if (transferred) {
      dependencies.audit().recordGlobal(
          actor,
          "跨部门调动",
          "从「" + original.name() + "」调至「" + destination.name() + "」",
          new Target("USER", id, name));
    }
  }

  /** 计算当前持有的业务角色（排除预置管理员角色）。 */
  private Set<Long> currentBusinessRoleIds() {
    if (roleIds.isEmpty()) {
      return Set.of();
    }
    return dependencies.assignments().findRoles(roleIds).stream()
        .filter(User.AssignedRole::business)
        .map(User.AssignedRole::id)
        .collect(Collectors.toSet());
  }

  /** 计算业务角色替换差异并持久化，同时保持预置管理角色不变。 */
  private RoleAssignmentChange applyBusinessRoleDifference(Set<Long> currentBusiness, Set<Long> selected) {
    Set<Long> added = new HashSet<>(selected);
    added.removeAll(currentBusiness);
    Set<Long> removed = new HashSet<>(currentBusiness);
    removed.removeAll(selected);
    RoleAssignmentChange change = new RoleAssignmentChange(added, removed);
    if (!change.isEmpty()) {
      dependencies.assignments().replace(id, change);
      roleIds.removeAll(removed);
      roleIds.addAll(added);
    }
    return change;
  }

  /** 校验所选角色全部存在且均为业务角色。 */
  private static List<User.AssignedRole> requireBusinessRoles(Set<Long> ids, UserRoleRepository repository) {
    List<User.AssignedRole> roles = repository.findRoles(ids);
    if (roles.size() != ids.size()) {
      throw new ManagementFailure(NOT_FOUND, "所选角色中有角色不存在。");
    }
    if (roles.stream().anyMatch(role -> !role.business())) {
      throw new ManagementFailure(INVALID_REQUEST, "这里只能分配或撤销业务角色。");
    }
    return roles;
  }

  private void scopedAudit(SessionUser actor, String action, String detail, long originalDepartment) {
    dependencies.audit().recordUserScope(
        actor, action, detail, List.of(new UserTarget(id, name, originalDepartment)));
  }

  private static void requireManagementAuthority(SessionUser actor, boolean changingManagement) {
    if (changingManagement && !actor.totalAdmin()) {
      throw new ManagementFailure(FORBIDDEN, "只有总管理员可以调动用户或任免部门管理员。");
    }
  }

  /** 用户已持有的角色展示项。 */
  public record Assignment(long id, String name, String type) {
    /** 区分部门管理身份和业务授权。 */
    public boolean departmentAdministrator() {
      return ManagementRole.DEPARTMENT_ADMIN.name().equals(type);
    }

    /** 预置管理身份不出现在业务角色列表。 */
    public boolean business() {
      return RoleType.BUSINESS.name().equals(type);
    }
  }

  /** 可选角色及其类型。 */
  public record AssignedRole(long id, String name, boolean business) {}
}
