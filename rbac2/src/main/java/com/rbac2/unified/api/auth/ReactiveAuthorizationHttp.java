package com.rbac2.unified.api.auth;

import com.rbac2.unified.api.shared.SharedApiMapper;
import com.rbac2.unified.service.port.audit.OperationLogUseCase;
import com.rbac2.unified.service.port.auth.ReactivePermissionCheckUseCase;
import com.rbac2.unified.service.port.auth.gateway.TokenVerifier;
import com.rbac2.unified.service.port.auth.gateway.VerifiedToken;
import com.rbac2.unified.service.port.auth.query.SessionAccessQuery;
import com.rbac2.unified.service.shared.AuthenticationFailure;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.ProtectedDataFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.Map;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import static com.rbac2.unified.api.auth.SessionController.APPLICATION_HEADER;
import static com.rbac2.unified.api.auth.SessionInterceptor.bearerToken;

/** 高频只读路由使用 WebFlux，沿用 MVC 接口的身份、响应及错误契约。 */
@RequiredArgsConstructor
public final class ReactiveAuthorizationHttp {
  private static final SessionUser SYSTEM = new SessionUser(0, "system", "系统", null, "NONE");

  private final ReactivePermissionCheckUseCase useCase;
  private final TokenVerifier tokens;
  private final OperationLogUseCase logs;

  /**
   * 注册响应式身份查询和两个权限检查端点。
   *
   * @return WebFlux 路由表
   */
  public RouterFunction<ServerResponse> routes() {
    return RouterFunctions.route().GET("/auth/me", this::current)
        .GET("/auth/permissions/{permission}", this::permission)
        .GET("/auth/api-permissions/{operationId}", this::api)
        .build();
  }

  private Mono<ServerResponse> current(ServerRequest request) {
    return secured(request, query -> useCase.current(query).map(AuthApiMapper::toVO));
  }

  private Mono<ServerResponse> permission(ServerRequest request) {
    return secured(request, query -> useCase.permission(query, pathValue(request, "permission", 64))
        .map(SharedApiMapper::toVO));
  }

  private Mono<ServerResponse> api(ServerRequest request) {
    return secured(request, query -> useCase.api(query, pathValue(request, "operationId", 128))
        .map(SharedApiMapper::toVO));
  }

  /** 验签后交给响应式用例，以共享状态和错误响应返回结果。 */
  private Mono<ServerResponse> secured(ServerRequest request, Function<SessionAccessQuery, Mono<?>> load) {
    return Mono.defer(() -> {
      String bearer = bearerToken(request.headers().firstHeader(HttpHeaders.AUTHORIZATION));
      VerifiedToken verified = tokens.verify(bearer);
      return load.apply(new SessionAccessQuery(bearer, verified.subject(), verified.audience(),
          request.headers().firstHeader(APPLICATION_HEADER)));
    }).flatMap(result -> ServerResponse.ok().cacheControl(CacheControl.noStore())
        .contentType(MediaType.APPLICATION_JSON).bodyValue(result)).onErrorResume(error -> problem(request, error));
  }

  private String pathValue(ServerRequest request, String name, int maximum) {
    String input = request.pathVariable(name);
    if (input.isEmpty() || input.length() > maximum) {
      throw new ManagementFailure(ManagementFailure.Reason.INVALID_REQUEST, "请求参数长度不符合要求。");
    }
    return input;
  }

  private Mono<ServerResponse> problem(ServerRequest request, Throwable error) {
    if (error instanceof AuthenticationFailure) {
      return problem(HttpStatus.UNAUTHORIZED, "unauthenticated", "UNAUTHENTICATED", "身份校验失败",
          "请检查登录信息或访问凭据。");
    }
    if (error instanceof ManagementFailure failure) {
      return authorizationProblem(failure.reason().name(), failure.getMessage());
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

  private Mono<ServerResponse> authorizationProblem(String code, String detail) {
    return switch (code) {
      case "INVALID_REQUEST" -> problem(HttpStatus.BAD_REQUEST, "invalid-request", code, "请求不符合要求", detail);
      case "NOT_FOUND" -> problem(HttpStatus.NOT_FOUND, "not-found", code, "对象不存在", detail);
      case "APPLICATION_MISMATCH" -> problem(HttpStatus.FORBIDDEN, "application-mismatch", code, "应用不匹配", detail);
      case "APPLICATION_DISABLED", "APPLICATION_LOGIN_FORBIDDEN" ->
          problem(HttpStatus.FORBIDDEN, "application-access", code, "应用登录被拒绝", detail);
      default -> problem(HttpStatus.FORBIDDEN, "forbidden", code, "操作不被允许", detail);
    };
  }

  private Mono<ServerResponse> problem(HttpStatus status, String type, String code, String title, String detail) {
    return ServerResponse.status(status).cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .bodyValue(Map.of("type", "urn:rbac-admin:problem:" + type, "status", status.value(),
            "title", title, "detail", detail, "code", code));
  }
}
