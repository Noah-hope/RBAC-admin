package com.rbac2.unified.service.port.constraint;

import java.util.Set;

/**
 * 一条规则的校验结果。持有者是用户或角色，成员是超限项、实际互斥项或缺少的前置项。
 * 依赖项仅用于共现，上限仅用于基数。持有者编号只用于在业务层筛选可见名单。
 */
public record RuleConflict(
    Set<Long> holderIds,
    Set<Long> memberIds,
    Long dependentId,
    Integer maxCount) {
}
