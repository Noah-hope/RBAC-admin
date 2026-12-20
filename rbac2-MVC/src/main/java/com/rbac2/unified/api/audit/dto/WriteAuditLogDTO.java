package com.rbac2.unified.api.audit.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rbac2.unified.service.port.audit.AuditOutcome;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** 接入应用提交的业务操作，不接收调用方指定的应用、操作人和记录时间。 */
public record WriteAuditLogDTO(
    @NotNull(message = "requestId 不能为空")
    UUID requestId,
    @NotBlank(message = "操作类型不能为空")
    String type,
    @NotBlank(message = "操作对象类型不能为空")
    String objectType,
    @NotBlank(message = "操作对象标识不能为空")
    String objectId,
    @NotBlank(message = "操作对象摘要不能为空")
    @Size(max = 500, message = "操作对象摘要不能超过 {max} 个字符")
    String target,
    Map<String, Object> before,
    Map<String, Object> after,
    AuditOutcome result,
    Map<String, Object> context) {
  private static final String CREDENTIAL_NAME =
      "(?:password|passwd|token|secret|api[-_]?key|private[-_]?key|authorization|密码|令牌|密钥)";
  private static final Pattern CREDENTIAL_FIELD = Pattern.compile("(?i)" + CREDENTIAL_NAME + "$");
  private static final Pattern CREDENTIAL_TEXT = Pattern.compile(
      "(?i)\\bBearer\\s+\\S+|" + CREDENTIAL_NAME + "\\s*[:：=]\\s*\\S+");

  /** 拒绝操作描述、业务快照和扩展信息中的常见凭据字段及明文凭据。 */
  @JsonIgnore
  @AssertTrue(message = "操作日志不能包含密码、令牌或密钥")
  public boolean isCredentialFree() {
    return !containsCredential(type) && !containsCredential(objectType) && !containsCredential(objectId)
        && !containsCredential(target) && !containsCredential(before)
        && !containsCredential(after) && !containsCredential(context);
  }

  /** JSON 对象和数组都可能嵌套业务字段。 */
  private static boolean containsCredential(Object value) {
    return switch (value) {
      case Map<?, ?> fields -> fields.entrySet().stream().anyMatch(entry ->
          CREDENTIAL_FIELD.matcher(entry.getKey().toString()).find() || containsCredential(entry.getValue()));
      case List<?> items -> items.stream().anyMatch(WriteAuditLogDTO::containsCredential);
      case String text -> CREDENTIAL_TEXT.matcher(text).find();
      case null, default -> false;
    };
  }

  /** 避免输出业务数据和操作对象。 */
  @Override
  public String toString() {
    return "WriteAuditLogDTO[已隐藏]";
  }
}
