package com.rbac2.unified.service.port.error;

import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Holder;
import java.util.List;
import java.util.Objects;

/** 统一业务异常，由 API 边界转换为标准 Problem 响应。 */
public final class BusinessException extends RuntimeException {

  private final ErrorCode errorCode;
  private final List<ConstraintViolation> violations;

  private BusinessException(ErrorCode errorCode, String message) {
    this(errorCode, message, List.of());
  }

  private BusinessException(
      ErrorCode errorCode,
      String message,
      List<ConstraintViolation> violations
  ) {
    super(message);
    this.errorCode = Objects.requireNonNull(errorCode, "errorCode must not be null");
    this.violations = violations == null ? List.of() : List.copyOf(violations);
  }

  /** 返回业务错误码。 */
  public ErrorCode errorCode() {
    return errorCode;
  }

  /** 返回只读违规明细，普通错误返回空列表。 */
  public List<ConstraintViolation> violations() {
    return violations;
  }

  /** 输入不符合业务要求。 */
  public static BusinessException invalidInput(String message) {
    return new BusinessException(ErrorCode.INVALID_INPUT, message);
  }

  /** 当前请求未通过认证。 */
  public static BusinessException unauthenticated(String message) {
    return new BusinessException(ErrorCode.UNAUTHENTICATED, message);
  }

  /** 调用人无权执行操作。 */
  public static BusinessException forbidden(String message) {
    return new BusinessException(ErrorCode.FORBIDDEN, message);
  }

  /** 目标资源不存在。 */
  public static BusinessException notFound(String message) {
    return new BusinessException(ErrorCode.NOT_FOUND, message);
  }

  /** 资源当前状态与操作冲突。 */
  public static BusinessException conflict(String message) {
    return new BusinessException(ErrorCode.CONFLICT, message);
  }

  /** 操作日志服务暂时无法接受写入或查询。 */
  public static BusinessException auditLogUnavailable() {
    return new BusinessException(ErrorCode.IDENTITY_SERVICE_UNAVAILABLE, "操作日志服务暂时不可用，请稍后重试。");
  }

  /** 授权变更违反约束，保留具体规则及原因。 */
  public static BusinessException constraintViolation(
      String message,
      List<ConstraintViolation> violations
  ) {
    return new BusinessException(ErrorCode.CONSTRAINT_VIOLATION, message, violations);
  }

  /** 冲突涉及的角色或权限。名称相同时用编号区分。 */
  public record ConstraintMember(Long id, String name) {
  }

  /** 仅设置规则时提供可见持有人，空名单表示冲突用户都在管理范围外。 */
  public record ConstraintViolation(
      Long ruleId,
      String ruleName,
      TargetType targetType,
      String kind,
      int count,
      Integer maxCount,
      ConstraintMember dependent,
      List<ConstraintMember> members,
      List<Holder> visibleHolders
  ) {
  }
}
