package com.rbac2.unified.service.port.auth.gateway;

/** 保护用户资料及签名。由调用方指定资料载体，端口不引用持久化类型。 */
public interface ProfileProtection<T> {
  /** 写入姓名、手机号并更新签名。 */
  void protect(T user, String name, String phone);

  /** 账号状态或凭据变更后重签资料。 */
  void signProfile(T user);

  /** 验证资料完整性并读取姓名。 */
  String name(T user);

  /** 验证资料完整性并读取手机号。 */
  String phone(T user);
}
