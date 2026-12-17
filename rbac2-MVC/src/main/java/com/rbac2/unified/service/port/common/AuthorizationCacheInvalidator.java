package com.rbac2.unified.service.port.common;

/** 数据提交成功后使两个工程共享的读缓存失效。清理缓存不代替注销持久化会话。 */
public interface AuthorizationCacheInvalidator {

  /** 用户资料、状态或角色分配变更后，清理该用户跨应用的身份、授权及会话缓存。 */
  void invalidateUser(Long userId);

  /** 应用、权限或接口配置变更后，清理该应用的会话、授权和接口鉴权缓存。 */
  void invalidateApplication(Long applicationId);

  /** 角色继承等变更无法限定到具体用户或应用时，清理全部授权及接口鉴权缓存，保留会话。 */
  void invalidateAllAuthorizations();

  /** 退出登录时仅清理该令牌对应的会话及其专属缓存，不影响同一用户的其他会话。 */
  void invalidateSession(byte[] tokenHash);
}
