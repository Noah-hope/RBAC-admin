package com.rbac2.unified.api.shared;

import com.rbac2.unified.api.shared.vo.ProblemVO;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult.Holder;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintMember;
import com.rbac2.unified.service.port.error.BusinessException.ConstraintViolation;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 【GRASP 13.7 纯虚构】映射器将业务错误和约束违规明细转换为统一的 HTTP 错误响应，领域对象无须依赖响应格式。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ProblemApiMapper {

  /** 将安全的错误说明和约束违规明细转换为统一响应。 */
  public static ProblemVO toVO(int status, String title, ErrorCode code, String detail,
      List<BusinessException.ConstraintViolation> violations) {
    return new ProblemVO("about:blank", title, status, code.name(),
        detail == null || detail.isBlank() ? title : detail,
        violations.stream().map(ProblemApiMapper::toViolation).toList());
  }

  /** 授权时只解释规则，设置规则时另列出与现有授权冲突的用户或角色。 */
  private static ProblemVO.Violation toViolation(ConstraintViolation item) {
    ProblemVO.Conflicts conflicts = null;
    if (item.visibleHolders() != null) {
      List<ProblemVO.Holder> visible = item.visibleHolders().stream()
          .sorted(Comparator.comparing(Holder::id))
          .map(holder -> new ProblemVO.Holder(holder.id(), holder.name())).toList();
      conflicts = new ProblemVO.Conflicts(item.targetType().name(), item.count(), visible);
    }
    return new ProblemVO.Violation(item.ruleId(), item.ruleName(), reason(item), conflicts);
  }

  /** 三套实现共用同一提示。只列出实际冲突或缺少的成员，长列表保留总数。 */
  private static String reason(ConstraintViolation item) {
    boolean userRoles = item.targetType() == TargetType.UR;
    String type = userRoles ? "角色" : "权限";
    Map<String, Long> counts = item.members().stream()
        .collect(Collectors.groupingBy(ConstraintMember::name, Collectors.counting()));
    if (item.dependent() != null) {
      counts.merge(item.dependent().name(), 1L, Long::sum);
    }
    String names = item.members().stream().limit(5)
        .map(member -> label(member, counts)).collect(Collectors.joining("、"));
    if (item.members().size() > 5) {
      names += "等 " + item.members().size() + " 项";
    }
    return switch (item.kind()) {
      case "CARDINALITY" -> userRoles
          ? "角色" + names + "的人数上限为 " + item.maxCount() + " 人，本次配置下有 " + item.count() + " 人持有。"
          : "权限" + names + "最多可直接授予 " + item.maxCount() + " 个角色，本次配置下有 " + item.count() + " 个角色直接持有。";
      case "MUTEX" -> "互斥" + type + names + "中最多只能同时拥有一项。";
      case "COOCCURRENCE" -> "持有" + type + label(item.dependent(), counts)
          + "时，缺少前置" + type + names + "。";
      default -> "不满足该约束的授权条件。";
    };
  }

  private static String label(ConstraintMember member, Map<String, Long> counts) {
    String suffix = counts.get(member.name()) > 1 ? " #" + member.id() : "";
    return "「" + member.name() + suffix + "」";
  }
}
