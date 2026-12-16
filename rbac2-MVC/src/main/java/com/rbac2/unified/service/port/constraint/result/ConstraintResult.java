package com.rbac2.unified.service.port.constraint.result;

import com.rbac2.unified.service.port.constraint.RuleSpec;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.common.ResourceStatus;
import java.util.List;

/** 规则详情，只有基数规则返回 usage。 */
public record ConstraintResult(
    Long id,
    ResourceStatus status,
    String name,
    TargetType targetType,
    RuleSpec rule,
    Usage usage) {
  /** 总数包含管理范围外的用户，明细仅列出可见持有人。 */
  public record Usage(long count, List<Holder> holders) {
  }

  /** UR 返回用户，RP 返回直接持有权限的角色。 */
  public record Holder(Long id, String name) {
    /** 避免日志输出个人信息。 */
    @Override
    public String toString() {
      return "Holder[已隐藏]";
    }
  }
}
