package com.rbac2.unified.service.shared;

/** 受保护的数据未通过完整性校验。 */
public final class ProtectedDataFailure extends RuntimeException {
  /** 表示签名缺失或不匹配。 */
  public ProtectedDataFailure() {
    super("受保护的数据未通过完整性校验。");
  }

  /** 保留密码学操作失败的内部原因。 */
  public ProtectedDataFailure(Throwable cause) {
    super("受保护的数据未通过完整性校验。", cause);
  }
}
