package com.rbac2.unified.infrastructure.persistence.adapter.fullpower;

import com.rbac2.unified.infrastructure.persistence.entity.SessionEntity;
import com.rbac2.unified.infrastructure.persistence.repository.SessionJpaRepository;
import com.rbac2.unified.service.fullpower.domain.model.LoginSession;
import com.rbac2.unified.service.fullpower.domain.repository.LoginSessionRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** 登录会话聚合与共享数据表之间的转换。 */
@Repository("fullpowerLoginSessionRepository")
@RequiredArgsConstructor
public class JpaLoginSessionRepositoryAdapter implements LoginSessionRepository {
  private final SessionJpaRepository session;

  @Override
  public Optional<LoginSession> findByTokenHash(byte[] hash) {
    return session.findById(hash).map(this::restore);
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
    session.save(row);
    return value;
  }

  @Override
  @Transactional
  public void delete(LoginSession value) {
    session.deleteById(value.getTokenHash());
  }

  @Override
  @Transactional
  public void deleteByUserId(Long userId) {
    session.deleteByUserId(userId);
  }

  @Override
  @Transactional
  public void deleteByApplicationId(Long applicationId) {
    session.deleteByApplicationId(applicationId);
  }
}
