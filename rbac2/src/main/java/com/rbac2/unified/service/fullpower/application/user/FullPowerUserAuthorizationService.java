package com.rbac2.unified.service.fullpower.application.user;

import com.rbac2.unified.service.fullpower.domain.model.User;
import com.rbac2.unified.service.port.user.UserAuthorizationUseCase;
import com.rbac2.unified.service.port.user.command.ChangeUserRolesCommand;
import com.rbac2.unified.service.port.user.result.BatchRoleResult;
import com.rbac2.unified.service.port.user.result.UserRoleResult;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FullPower 用户业务角色变更服务，只负责事务边界与领域对象转发。 */
@Service
@Primary
@Profile("fullpower")
@RequiredArgsConstructor
public class FullPowerUserAuthorizationService implements UserAuthorizationUseCase {
  private final UserCatalogService catalog;

  /** 替换单个用户的业务角色并在领域对象内完成范围校验、约束校验、申请结算与审计。 */
  @Override
  @Transactional
  public UserRoleResult replace(SessionUser actor, long userId, List<Long> roleIds) {
    catalog.lockForRoleChange(userId).replaceBusinessRoles(actor, Set.copyOf(roleIds));
    return catalog.toResult(userId, roleIds);
  }

  /** 批量分配或撤销业务角色，存在性、范围、约束与审计均在领域对象内执行。 */
  @Override
  @Transactional
  public BatchRoleResult batch(SessionUser actor, ChangeUserRolesCommand input) {
    int changed = User.batchChangeRoles(
        catalog.lockAllForRoleChange(input.userIds()),
        input.userIds(),
        actor,
        Set.copyOf(input.roleIds()),
        input.action(),
        catalog.dependencies());
    return catalog.toResult(input.action(), changed);
  }
}
