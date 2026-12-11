package com.rbac2.unified.infrastructure.cache;

import com.rbac2.unified.service.port.auth.gateway.AuthorizationCache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.OperationLogMapper;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.infrastructure.security.TokenHash;
import com.rbac2.unified.service.shared.ProtectedDataFailure;
import java.net.URI;
import java.time.Duration;
import java.util.HexFormat;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** 缓存经过实时会话和授权图校验后的查询结果。 */
@Service
public class AuthorizationCacheStore implements AuthorizationCache {
  private final RedisAuthorizationCache redis;
  private final OperationLogMapper logs;
  private final DataProtection protection;
  private final ObjectMapper json;

  /** 只有配置 Redis 时启用缓存，审计序号来自同事务保存的操作记录。 */
  public AuthorizationCacheStore(OperationLogMapper logs, DataProtection protection,
      ObjectMapper json, ObjectProvider<RedisAuthorizationCache.Connector> connectors, @Value("${rbac.cache.redis.uri:${RBAC2_REDIS_URI:}}") String uri,
      @Value("${RBAC2_REDIS_PREFIX:rbac2:authorization:}") String prefix) {
    this.logs = logs;
    this.protection = protection;
    this.json = json;
    redis = uri.isBlank() ? null : new RedisAuthorizationCache(URI.create(uri), prefix, Duration.ofMinutes(2), connectors.getIfAvailable());
  }

  /** 在当前数据库快照的版本下读取或构造返回值。 */
  @Override
  public <T> T read(String query, Class<T> type, Supplier<T> load, Object... arguments) {
    if (redis == null) {
      return load.get();
    }
    return readAtRevision(logs.count(), query, type, load, arguments);
  }

  /** 允许非阻塞查询提供从同一数据库事务读取的快照版本。 */
  @Override
  public <T> T readAtRevision(long revision, String query, Class<T> type, Supplier<T> load, Object... arguments) {
    if (redis == null) {
      return load.get();
    }
    String key = key(revision, query, arguments);
    String data = redis.get(key, String.class);
    if (data != null) {
      return decode(key, data, type);
    }
    T current = load.get();
    redis.put(key, encode(key, current));
    return current;
  }

  private String key(long revision, String query, Object[] arguments) {
    try {
      String digest = HexFormat.of().formatHex(TokenHash.sha256(json.writeValueAsString(arguments)));
      return query + ':' + revision + ':' + digest;
    } catch (JsonProcessingException error) {
      throw new ProtectedDataFailure(error);
    }
  }

  private String encode(String key, Object value) {
    try {
      return java.util.Base64.getEncoder().encodeToString(protection.encrypt(key, json.writeValueAsString(value)));
    } catch (JsonProcessingException error) {
      throw new ProtectedDataFailure(error);
    }
  }

  private <T> T decode(String key, String data, Class<T> type) {
    try {
      return json.readValue(protection.decrypt(key, java.util.Base64.getDecoder().decode(data)), type);
    } catch (JsonProcessingException | IllegalArgumentException error) {
      throw new ProtectedDataFailure(error);
    }
  }
}
