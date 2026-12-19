package com.rbac2.webflux.api.shared.vo;

import java.util.List;

/** 统一错误响应。 */
public record ProblemVO(String type, String title, int status, String code,
                        String detail, List<Violation> violations) {
  /** 一条授权约束的违规原因。 */
  public record Violation(Long ruleId, String ruleName, String reason) {
  }
}
