package com.rbac2.unified.service.port.auth.gateway;

import java.util.function.Supplier;

/** 从同一授权快照读取缓存，未命中时计算结果。 */
public interface AuthorizationCache {
  /** 响应式查询提供从同一读事务取得的授权版本。 */
  <T> T readAtRevision(long revision, String query, Class<T> resultType, Supplier<T> compute, Object... arguments);

  /** 在当前数据库快照对应的缓存版本下查找结果。 */
  <T> T read(String query, Class<T> resultType, Supplier<T> compute, Object... arguments);
}
