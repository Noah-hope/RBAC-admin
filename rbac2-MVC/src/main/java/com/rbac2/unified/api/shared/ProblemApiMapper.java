package com.rbac2.unified.api.shared;

import com.rbac2.unified.api.shared.vo.ProblemVO;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 统一错误响应映射。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ProblemApiMapper {

  /** 将安全的错误说明和约束违规明细转换为统一响应。 */
  public static ProblemVO toVO(int status, String title, ErrorCode code, String detail,
      List<BusinessException.ConstraintViolation> violations) {
    return new ProblemVO("about:blank", title, status, code.name(),
        detail == null || detail.isBlank() ? title : detail,
        violations.stream()
            .map(v -> new ProblemVO.Violation(v.ruleId(), v.ruleName(), v.reason()))
            .toList());
  }
}
