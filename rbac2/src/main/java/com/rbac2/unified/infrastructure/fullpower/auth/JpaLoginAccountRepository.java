package com.rbac2.unified.infrastructure.fullpower.auth;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.fullpower.domain.auth.LoginAccount.Credentials;
import com.rbac2.unified.service.fullpower.domain.auth.LoginAccountRepository;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.ACTIVE;

/** 从共享用户表与角色分配表存取 FullPower 登录状态。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaLoginAccountRepository implements LoginAccountRepository {
  private final UserMapper users;
  private final UserRoleMapper assignments;
  private final DataProtection protection;
  private final AuthorizationIntegrity integrity;

  /** 历史删除记录不参加登录，停用账号仍按统一密码校验顺序处理。 */
  @Override
  public Optional<Credentials> findByUsername(String username) {
    return users.findByUsername(username).filter(row -> row.getDeletedAt() == null)
        .map(row -> new Credentials(row.getId(), row.getPasswordHash(), ACTIVE.equals(row.getStatus())));
  }

  /** 复用资料 HMAC 和直接授权签名校验，再交给领域对象判断准入。 */
  @Override
  public List<Long> verifiedRoleIds(long userId) {
    UserAccount row = users.findById(userId).orElseThrow();
    protection.name(row);
    List<Long> direct = assignments.findByUserId(userId).stream().map(UserRole::getRoleId).toList();
    integrity.verifyUser(row, direct);
    return direct;
  }

  /** 在原账号行替换摘要，重新计算包含密码摘要的资料签名。 */
  @Override
  public void upgradePassword(long userId, String digest) {
    UserAccount row = users.findById(userId).orElseThrow();
    row.setPasswordHash(digest);
    protection.signProfile(row);
  }
}
