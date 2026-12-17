package com.rbac2.unified.api.constraint.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.TargetType;
import java.util.List;

/** 授权约束响应，各类型只暴露自身的规则参数。 */
public interface ConstraintVO {
  /** 规则类型由具体响应确定。 */
  @JsonProperty("kind")
  String kind();

  /** 基数约束。 */
  record CardinalityVO(
      Long id,
      ResourceStatus status,
      String name,
      TargetType targetType,
      Long memberId,
      Integer maxCount,
      UsageVO usage) implements ConstraintVO {
    @Override
    public String kind() {
      return "CARDINALITY";
    }
  }

  /** 互斥约束。 */
  record MutexVO(
      Long id,
      ResourceStatus status,
      String name,
      TargetType targetType,
      List<Long> memberIds) implements ConstraintVO {
    @Override
    public String kind() {
      return "MUTEX";
    }
  }

  /** 共现约束。 */
  record CooccurrenceVO(
      Long id,
      ResourceStatus status,
      String name,
      TargetType targetType,
      Long dependentId,
      List<Long> requiredIds) implements ConstraintVO {
    @Override
    public String kind() {
      return "COOCCURRENCE";
    }
  }

  /** 基数约束的占用总数与可见持有人。 */
  record UsageVO(long count, List<HolderVO> holders) {
  }

  /** 持有人信息。 */
  record HolderVO(Long id, String name) {
    @Override
    public String toString() {
      return "HolderVO[已隐藏]";
    }
  }
}
