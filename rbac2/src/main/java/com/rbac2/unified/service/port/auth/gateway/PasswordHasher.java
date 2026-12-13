package com.rbac2.unified.service.port.auth.gateway;

/** 定义密码摘要生成、验证及历史摘要升级的技术端口。 */
public interface PasswordHasher {
  /**
   * 判断已通过验证的密码摘要是否需要升级。
   *
   * @param digest 当前保存的密码摘要
   * @return 摘要算法或参数过旧时为 true
   */
  boolean needsUpgrade(String digest);

  /**
   * 计算密码摘要，每次使用新的随机盐。
   *
   * @param rawPassword 明文密码
   * @return 可直接保存的摘要字符串
   */
  String hash(String rawPassword);

  /**
   * 判断明文密码与保存的摘要是否匹配。
   *
   * @param rawPassword 明文密码
   * @param passwordHash 保存的摘要
   * @return 匹配时为 true；摘要格式不正确时为 false
   */
  boolean matches(String rawPassword, String passwordHash);
}
