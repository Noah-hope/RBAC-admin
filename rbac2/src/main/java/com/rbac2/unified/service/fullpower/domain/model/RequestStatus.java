package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.CONFLICT;

import com.rbac2.unified.service.shared.ManagementFailure;

/** 两类待审核申请共用的状态规则。 */
public enum RequestStatus {
  PENDING, APPROVED, REJECTED, SATISFIED, WITHDRAWN;

  /** 已处理申请拒绝再次变更。 */
  public static void requirePending(RequestStatus status) {
    if (status != PENDING) {
      throw new ManagementFailure(CONFLICT, "申请已处理。");
    }
  }
}
