package com.rbac2.unified.service.fullpower.domain.gateway;

import com.rbac2.unified.service.fullpower.domain.model.AccountAccess.Route;
import com.rbac2.unified.service.fullpower.domain.model.ReactiveAccountAccess.Access;
import com.rbac2.unified.service.fullpower.domain.model.TokenAudience;
import java.util.List;
import java.util.Set;
import reactor.core.publisher.Mono;

/** 非阻塞查询端口，在一致的只读快照内查询账户、授权和应用配置。 */
public interface ReactiveAccessReader {

  /** 校验账号后加载目标应用和授权图。 */
  Mono<Access> read(String token, String subject, TokenAudience audience, String applicationCode);

  /** 查找指定应用的操作。 */
  Mono<Route> operation(long app, String operation);

  /** 读取业务角色映射。 */
  Mono<List<String>> roleCodes(long app, Set<Long> roles);

  /** 将读取限制在同一事务快照内。 */
  <T> Mono<T> consistent(Mono<T> work);
}
