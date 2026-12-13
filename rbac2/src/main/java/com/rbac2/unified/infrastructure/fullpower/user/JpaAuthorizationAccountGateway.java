package com.rbac2.unified.infrastructure.fullpower.user;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.DepartmentMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.fullpower.domain.gateway.AuthorizationAccountGateway;
import com.rbac2.unified.service.fullpower.domain.model.AccountAuthorization.Account;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** 利用共享用户、部门和角色表读取管理侧授权详情。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaAuthorizationAccountGateway implements AuthorizationAccountGateway {
  private final UserMapper users;
  private final DepartmentMapper departments;
  private final UserRoleMapper assignments;
  private final DataProtection protection;
  private final AuthorizationIntegrity integrity;

  /** 读取仍在组织内的用户所属部门。 */
  @Override
  public Optional<Long> department(long id) {
    return users.findById(id).filter(user -> user.getDeletedAt() == null).map(UserAccount::getDepartmentId);
  }

  /** 读取受保护资料及当前部门名称。 */
  @Override
  public Account account(long id) {
    UserAccount user = users.findById(id).orElseThrow();
    return new Account(id, user.getUsername(), protection.name(user), user.getDepartmentId(),
        departments.findById(user.getDepartmentId()).orElseThrow().getName(), user.getStatus());
  }

  /** 读取并校验全部直接角色。 */
  @Override
  public Set<Long> directRoles(long id) {
    Set<Long> direct = assignments.findByUserId(id).stream().map(UserRole::getRoleId)
        .collect(Collectors.toCollection(TreeSet::new));
    integrity.verifyUser(users.findById(id).orElseThrow(), direct);
    return direct;
  }
}
