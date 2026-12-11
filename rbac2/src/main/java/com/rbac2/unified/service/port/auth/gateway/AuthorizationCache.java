package com.rbac2.unified.service.port.auth.gateway;

import java.util.function.Supplier;

/** 从同一授权快照读取缓存，未命中时计算结果。 */
public interface AuthorizationCache {
  /** 在当前数据库快照对应的缓存版本下查找结果。 */
  <T> T read(String query, Class<T> resultType, Supplier<T> compute, Object... arguments);
}
