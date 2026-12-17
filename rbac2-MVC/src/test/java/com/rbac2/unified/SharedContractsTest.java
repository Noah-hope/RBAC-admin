package com.rbac2.unified;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rbac2.unified.service.port.auth.TokenService;
import com.rbac2.unified.service.port.common.AuthorizationCacheInvalidator;
import com.rbac2.unified.service.port.common.CurrentIdentity;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 核对共享错误码、异常契约及令牌脱敏行为。 */
class SharedContractsTest {

  @Test
  @DisplayName("保留七种标准错误码")
  void standardErrorCodes() {
    assertThat(ErrorCode.values()).extracting(ErrorCode::name).containsExactlyInAnyOrder(
        "INVALID_INPUT", "UNAUTHENTICATED", "FORBIDDEN", "NOT_FOUND", "CONFLICT",
        "CONSTRAINT_VIOLATION", "INTERNAL_ERROR");
  }

  @Test
  @DisplayName("业务异常通过工厂创建，普通错误保留消息且无违规明细")
  void businessExceptionFactories() {
    assertThat(BusinessException.class.getConstructors()).isEmpty();
    List<BusinessException> failures = List.of(
        BusinessException.invalidInput("提示"),
        BusinessException.unauthenticated("提示"),
        BusinessException.forbidden("提示"),
        BusinessException.notFound("提示"),
        BusinessException.conflict("提示"));
    assertThat(failures).extracting(BusinessException::errorCode).containsExactly(
        ErrorCode.INVALID_INPUT, ErrorCode.UNAUTHENTICATED, ErrorCode.FORBIDDEN,
        ErrorCode.NOT_FOUND, ErrorCode.CONFLICT);
    assertThat(failures).allSatisfy(failure -> {
      assertThat(failure.getMessage()).isEqualTo("提示");
      assertThat(failure.violations()).isEmpty();
    });
  }

  @Test
  @DisplayName("约束违规异常保存独立的只读明细")
  void constraintViolationDetails() {
    BusinessException.ConstraintViolation violation =
        new BusinessException.ConstraintViolation(10L, "互斥规则", "角色 A 与角色 B 互斥");
    List<BusinessException.ConstraintViolation> details = new ArrayList<>(List.of(violation));
    BusinessException failure = BusinessException.constraintViolation("违反 RBAC2 约束", details);
    details.clear();
    assertThat(failure.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_VIOLATION);
    assertThat(failure.violations()).containsExactly(violation);
    assertThatThrownBy(() -> failure.violations().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  @DisplayName("签发令牌指定用户、应用和到期时间，定位会话和清理缓存使用二进制摘要")
  void tokenContracts() throws NoSuchMethodException {
    assertThat(TokenService.class.getMethod("issueToken", Long.class, String.class, Instant.class)
        .getReturnType()).isEqualTo(TokenService.IssuedToken.class);
    assertThat(TokenService.class.getMethod("verifyToken", String.class).getReturnType())
        .isEqualTo(void.class);
    assertThat(TokenService.class.getMethod("hashToken", String.class).getReturnType())
        .isEqualTo(byte[].class);
    assertThat(AuthorizationCacheInvalidator.class.getMethod("invalidateSession", byte[].class)
        .getReturnType()).isEqualTo(void.class);
  }

  @Test
  @DisplayName("令牌隐藏明文和摘要，外部修改数组不影响原始摘要")
  void issuedTokenHidesSecrets() {
    String rawToken = "secret-raw-token-value";
    byte[] tokenHash = new byte[32];
    TokenService.IssuedToken issuedToken = new TokenService.IssuedToken(rawToken, tokenHash);
    assertThat(issuedToken.toString()).isEqualTo("IssuedToken[rawToken=***, tokenHash=***]");
    tokenHash[0] = 1;
    issuedToken.tokenHash()[1] = 2;
    assertThat(issuedToken.tokenHash()).containsExactly(new byte[32]);
  }

  @Test
  @DisplayName("当前身份保存用户和应用编码")
  void currentIdentityContainsUserAndApplication() {
    CurrentIdentity identity = new CurrentIdentity(1L, "rbac-admin");
    assertThat(identity.userId()).isEqualTo(1L);
    assertThat(identity.applicationCode()).isEqualTo("rbac-admin");
  }
}
