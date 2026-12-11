package com.rbac2.unified.service.port.app.result;

/**
 * 业务应用的用例结果。
 *
 * @param id 应用 ID
 * @param name 应用名称
 * @param code 应用标识
 */
public record ApplicationResult(long id, String name, String code, String status) {
  public ApplicationResult(long id, String name, String code) {
    this(id, name, code, "ACTIVE");
  }
}
