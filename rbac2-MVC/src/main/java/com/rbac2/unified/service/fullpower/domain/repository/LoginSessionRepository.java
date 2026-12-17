package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.LoginSession;
import java.util.Optional;

/** 登录会话聚合的存取端口。 */
public interface LoginSessionRepository {

  /** 按令牌摘要加载。 */
  Optional<LoginSession> findByTokenHash(byte[] hash);

  /** 保存并返回生效的聚合。 */
  LoginSession save(LoginSession value);

  /** 删除当前聚合。 */
  void delete(LoginSession value);
}
