package com.rbac2.webflux.api.auth;

import com.rbac2.webflux.service.port.auth.SessionUseCase;
import com.rbac2.webflux.service.port.common.CurrentIdentity;
import com.rbac2.webflux.service.port.error.BusinessException;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.MethodNotAllowedException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/** 会话认证先于四个查询和授权结果缓存，不叠加管理端操作鉴权。 */
@Component
@RequiredArgsConstructor
public class SessionAuthenticationFilter implements WebFilter {
  private final SessionUseCase sessions;

  /** 【GRASP 13.8 间接性】过滤器将请求令牌交给会话用例认证，只把核实后的身份写入本次订阅的上下文。 */
  @Override
  public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
    ServerHttpRequest request = exchange.getRequest();
    if (!AuthRoutes.matches(request.getPath().pathWithinApplication())) {
      return chain.filter(exchange);
    }
    if (request.getMethod() != HttpMethod.GET) {
      return Mono.error(new MethodNotAllowedException(request.getMethod(), Set.of(HttpMethod.GET)));
    }
    return Mono.defer(() -> sessions.authenticate(requireToken(request)))
        .map(session -> new CurrentIdentity(session.userId(), session.applicationCode()))
        .flatMap(identity -> chain.filter(exchange)
            .contextWrite(context -> context.put(CurrentIdentity.class, identity)));
  }

  /** 只接受非空的 Bearer 凭据。 */
  private String requireToken(ServerHttpRequest request) {
    String header = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
    String token = header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)
        ? header.substring(7).strip() : "";
    if (token.isEmpty()) {
      throw BusinessException.unauthenticated("缺少有效的 Bearer 令牌");
    }
    return token;
  }
}
