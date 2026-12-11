package com.rbac2.unified.infrastructure.reactive;

import com.rbac2.unified.api.auth.vo.CurrentUserVO;
import com.rbac2.unified.api.shared.vo.ApiCheckVO;
import com.rbac2.unified.api.shared.vo.PermissionCheckVO;
import com.rbac2.unified.infrastructure.cache.AuthorizationCacheStore;
import com.rbac2.unified.infrastructure.reactive.ReactiveAuthorizationData.Snapshot;
import com.rbac2.unified.infrastructure.security.JwtTokens;
import com.rbac2.unified.service.ddd.application.auth.AccessApplicationService.Codes;
import com.rbac2.unified.service.ddd.application.auth.AuthenticatedSession;
import com.rbac2.unified.service.ddd.domain.app.ApplicationAdmission;
import com.rbac2.unified.service.ddd.domain.shared.DomainException;
import com.rbac2.unified.service.ddd.domain.user.User;
import com.rbac2.unified.service.port.audit.OperationLogUseCase;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import com.rbac2.unified.service.shared.ProtectedDataFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** 高频只读路由使用 WebFlux，沿用 MVC 接口的身份、响应及错误契约。 */
final class ReactiveAuthorizationHttp {
  private static final String AUTH_AUDIENCE = "X-Application-Code";
  private static final SessionUser SYSTEM = new SessionUser(0, "system", "系统", null, "NONE");

  private final ReactiveAuthorizationData data;
  private final JwtTokens tokens;
  private final AuthorizationCacheStore cache;
  private final OperationLogUseCase logs;

  ReactiveAuthorizationHttp(ReactiveAuthorizationData data, JwtTokens tokens, AuthorizationCacheStore cache,
      OperationLogUseCase logs) {
    this.data = data;
    this.tokens = tokens;
    this.cache = cache;
    this.logs = logs;
  }

  RouterFunction<ServerResponse> routes() {
    return RouterFunctions.route().GET("/auth/me", this::current)
        .GET("/auth/permissions/{permission}", this::permission)
        .GET("/auth/api-permissions/{operationId}", this::api)
        .build();
  }

  private Mono<ServerResponse> current(ServerRequest request) {
    return secured(request, snapshot -> {
      ApplicationAdmission.require(snapshot.app(), snapshot.catalog(), snapshot.grants());
      return data.roleCodes(snapshot).flatMap(roles ->
          cached(snapshot, "current", Codes.class, () -> new Codes(
              snapshot.catalog().codesIn(snapshot.app().getId(), snapshot.grants())))
              .map(codes -> {
                User user = snapshot.user();
                return new CurrentUserVO(user.getId().toString(), roles, codes.values(), user.getName(),
                    user.getUsername(), user.getId(), user.getDepartmentId(),
                    user.managementRole(snapshot.hierarchy()).name());
              }));
    });
  }

  private Mono<ServerResponse> permission(ServerRequest request) {
    String code = request.pathVariable("permission");
    return secured(request, snapshot -> {
      requireLength(code, 64);
      if (!ApplicationAdmission.allows(snapshot.app(), snapshot.catalog(), snapshot.grants())) {
        return Mono.just(new PermissionCheckVO(false));
      }
      return cached(snapshot, "permission", PermissionCheckVO.class, () -> new PermissionCheckVO(
          snapshot.catalog().codesIn(snapshot.app().getId(), snapshot.grants()).contains(code)), code);
    });
  }

  private Mono<ServerResponse> api(ServerRequest request) {
    String operation = request.pathVariable("operationId");
    return secured(request, snapshot -> {
      requireLength(operation, 128);
      return data.api(snapshot, operation).flatMap(api -> {
        if (!ApplicationAdmission.allows(snapshot.app(), snapshot.catalog(), snapshot.grants())) {
          return Mono.just(new ApiCheckVO(operation, false));
        }
        return cached(snapshot, "api", ApiCheckVO.class,
            () -> new ApiCheckVO(operation, api.allows(snapshot.grants())), operation);
      });
    });
  }

  /** Redis 传输走有界线程池，数据库读取仍使用 R2DBC。 */
  private <T> Mono<T> cached(Snapshot snapshot, String name, Class<T> type, Supplier<T> load, Object... extra) {
    return Mono.fromCallable(() -> cache.readAtRevision(snapshot.revision(), "reactive:" + name,
        type, load, snapshot.user().getId(), snapshot.app().getId(), extra)).subscribeOn(Schedulers.boundedElastic());
  }

  /** 会话、授权图和结果计算共享同一个只读事务快照。 */
  private Mono<ServerResponse> secured(ServerRequest request, Function<Snapshot, Mono<?>> load) {
    Mono<?> response = Mono.defer(() -> {
      String bearer = bearer(request.headers().firstHeader(HttpHeaders.AUTHORIZATION));
      Jwt verified = tokens.verify(bearer);
      return data.read(bearer, verified.getSubject(), () -> AuthenticatedSession.applicationContext(
          verified.getAudience(), request.headers().firstHeader(AUTH_AUDIENCE))).flatMap(load::apply);
    });
    return data.consistent(response).flatMap(result -> ServerResponse.ok().cacheControl(CacheControl.noStore())
        .contentType(MediaType.APPLICATION_JSON).bodyValue(result)).onErrorResume(error -> problem(request, error));
  }

  private String bearer(String header) {
    if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7) || header.substring(7).isBlank()) {
      throw new AuthenticationFailure(AuthenticationFailure.Reason.UNAUTHENTICATED);
    }
    return header.substring(7).strip();
  }

  private void requireLength(String input, int maximum) {
    if (input.isEmpty() || input.length() > maximum) {
      throw new DomainException(DomainException.Reason.INVALID_REQUEST, "请求参数长度不符合要求。");
    }
  }

  private Mono<ServerResponse> problem(ServerRequest request, Throwable error) {
    if (error instanceof AuthenticationFailure) {
      return problem(HttpStatus.UNAUTHORIZED, "unauthenticated", "UNAUTHENTICATED", "身份校验失败",
          "请检查登录信息或访问凭据。");
    }
    if (error instanceof DomainException failure) {
      String code = failure.reason().name();
      String detail = failure.getMessage();
      return switch (failure.reason()) {
        case INVALID_REQUEST -> problem(HttpStatus.BAD_REQUEST, "invalid-request", code, "请求不符合要求", detail);
        case NOT_FOUND -> problem(HttpStatus.NOT_FOUND, "not-found", code, "对象不存在", detail);
        case APPLICATION_MISMATCH -> problem(HttpStatus.FORBIDDEN, "application-mismatch", code, "应用不匹配", detail);
        case APPLICATION_DISABLED, APPLICATION_LOGIN_FORBIDDEN ->
            problem(HttpStatus.FORBIDDEN, "application-access", code, "应用登录被拒绝", detail);
        default -> problem(HttpStatus.FORBIDDEN, "forbidden", code, "操作不被允许", detail);
      };
    }
    Mono<ServerResponse> internal = problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error",
        "INTERNAL_ERROR", "系统暂时不可用", "请稍后重试。");
    if (error instanceof ProtectedDataFailure) {
      return Mono.fromRunnable(() -> logs.recordFailure(SYSTEM, request.method().name(), request.path(),
          "DATA_INTEGRITY_FAILURE")).subscribeOn(Schedulers.boundedElastic()).then(internal);
    }
    if (error instanceof DataAccessResourceFailureException) {
      return problem(HttpStatus.SERVICE_UNAVAILABLE, "dependency-unavailable", "DEPENDENCY_UNAVAILABLE",
          "依赖服务暂不可用", "请稍后重试。");
    }
    return internal;
  }

  private Mono<ServerResponse> problem(HttpStatus status, String type, String code, String title, String detail) {
    return ServerResponse.status(status).cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .bodyValue(Map.of("type", "urn:rbac-admin:problem:" + type, "status", status.value(),
            "title", title, "detail", detail, "code", code));
  }
}
