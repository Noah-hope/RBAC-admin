package com.rbac2.unified.infrastructure.fullpower.auth;

import com.rbac2.unified.infrastructure.persistence.entity.SessionEntity;
import com.rbac2.unified.infrastructure.persistence.repository.SessionRepository;
import com.rbac2.unified.service.fullpower.domain.model.LoginSession;
import com.rbac2.unified.service.fullpower.domain.repository.LoginSessionRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 登录会话聚合与共享数据表之间的转换。 */
@Repository("fullpowerLoginSessionRepository")
@RequiredArgsConstructor
public class JpaLoginSessionRepository implements LoginSessionRepository {
  private final SessionRepository rows;

  @Override
  public Optional<LoginSession> findByTokenHash(byte[] hash) {
    return rows.findById(hash).map(this::restore);
  }

  private LoginSession restore(SessionEntity row) {
    return LoginSession.restore(
        row.getTokenHash(),
        row.getUserId(),
        row.getApplicationId(),
        row.getExpiresAt());
  }

  @Override
  @Transactional
  public LoginSession save(LoginSession value) {
    SessionEntity row = new SessionEntity();
    row.setTokenHash(value.getTokenHash());
    row.setUserId(value.getUserId());
    row.setApplicationId(value.getApplicationId());
    row.setExpiresAt(value.getExpiresAt());
    rows.save(row);
    return value;
  }

  @Override
  @Transactional
  public void delete(LoginSession value) {
    rows.deleteById(value.getTokenHash());
  }
}
