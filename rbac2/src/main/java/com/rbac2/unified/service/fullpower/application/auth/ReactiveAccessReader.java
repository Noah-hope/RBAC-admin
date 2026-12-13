package com.rbac2.unified.service.fullpower.application.auth;

import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory.App;
import com.rbac2.unified.service.fullpower.domain.auth.AccessDirectory.Route;
import com.rbac2.unified.service.fullpower.domain.role.RoleRepository.Snapshot;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import reactor.core.publisher.Mono;

/** 非阻塞查询端口，在一致的只读快照内查询账户、授权和应用配置。 */
public interface ReactiveAccessReader {
  record Account(long id, String username, String name, Long department, Set<Long> roles) {}

  record Access(App app, Account account, Snapshot graph, long revision) {}

  Mono<Access> read(String token, String subject, Supplier<String> applicationCode);

  Mono<Route> operation(long app, String operation);

  Mono<List<String>> roleCodes(long app, Set<Long> roles);

  <T> Mono<T> consistent(Mono<T> work);
}
