package com.rbac2.unified.service.fullpower.domain.request;

import com.rbac2.unified.service.shared.ManagementFailure;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.CONFLICT;

/** 两类待审核申请共用的状态规则。 */
public final class RequestWorkflow {
  public static final String PENDING = "PENDING";
  public static final String APPROVED = "APPROVED";
  public static final String REJECTED = "REJECTED";
  public static final String WITHDRAWN = "WITHDRAWN";
  public static final String SATISFIED = "SATISFIED";

  private RequestWorkflow() {}

  /** 已处理申请拒绝再次变更。 */
  public static void requirePending(String status) {
    if (!PENDING.equals(status)) {
      throw new ManagementFailure(CONFLICT, "申请已处理。");
    }
  }
}
