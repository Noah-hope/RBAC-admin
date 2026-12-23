package com.rbac2.unified.api.shared.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** 统一错误响应。 */
public record ProblemVO(String type, String title, int status, String code,
                        String detail, List<Violation> violations) {
  /** 一条授权约束的违规原因。 */
  public record Violation(
      Long ruleId,
      String ruleName,
      String reason,
      @JsonInclude(JsonInclude.Include.NON_NULL)
      Conflicts conflicts) {
  }

  /** 设置规则时的全局冲突数和可见对象。 */
  public record Conflicts(String targetType, int count, List<Holder> holders) {
  }

  /** UR 返回用户，RP 返回角色。 */
  public record Holder(Long id, String name) {
    /** 避免打印个人信息。 */
    @Override
    public String toString() {
      return "Holder[已隐藏]";
    }
  }
}
