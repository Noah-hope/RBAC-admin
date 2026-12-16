package com.rbac2.unified.service.port.constraint;

import java.util.List;

/** 规则参数按策略区分，新增类型可扩展接口，无需修改现有规则。 */
public interface RuleSpec {

  /** 基数限制单个成员的持有者数量。 */
  record Cardinality(Long memberId, int maxCount) implements RuleSpec {
  }

  /** 同组成员最多持有一项。 */
  record Mutex(List<Long> memberIds) implements RuleSpec {
  }

  /** 持有依赖项时必须同时持有全部前置项。 */
  record Cooccurrence(Long dependentId, List<Long> requiredIds) implements RuleSpec {
  }
}
