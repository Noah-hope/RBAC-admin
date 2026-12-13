package com.rbac2.unified.service.port.auth.result;

/**
 * 登录成功的用例结果。
 *
 * @param accessToken 访问令牌
 * @param tokenType 令牌类型
 * @param expiresIn 有效期（秒）
 */
public record LoginResult(String accessToken, String tokenType, long expiresIn) {}
