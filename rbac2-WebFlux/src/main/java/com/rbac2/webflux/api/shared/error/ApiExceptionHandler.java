package com.rbac2.webflux.api.shared.error;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rbac2.webflux.api.shared.vo.ProblemVO;
import com.rbac2.webflux.service.port.error.BusinessException;
import com.rbac2.webflux.service.port.error.ErrorCode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

/** 统一处理 WebFilter 和函数式路由异常，不返回或记录原始异常消息。 */
@Slf4j
@Component
@Order(-2)
@RequiredArgsConstructor
public class ApiExceptionHandler implements WebExceptionHandler {
  private final ObjectMapper json;

  /** 保留协议响应头并输出双工程共用的 Problem 格式。 */
  @Override
  public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
    ServerHttpResponse response = exchange.getResponse();
    if (response.isCommitted()) {
      return Mono.error(error);
    }
    ProblemVO problem = problem(error, response.getHeaders());
    response.setStatusCode(HttpStatusCode.valueOf(problem.status()));
    response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
    response.getHeaders().setCacheControl("no-store");
    Mono<DataBuffer> body = Mono.fromCallable(() ->
        response.bufferFactory().wrap(json.writeValueAsBytes(problem)));
    return response.writeWith(body);
  }

  /** 只输出业务边界提供的安全提示。 */
  private ProblemVO problem(Throwable error, HttpHeaders headers) {
    if (error instanceof BusinessException business) {
      if (business.getErrorCode() == ErrorCode.UNAUTHENTICATED) {
        return response(401, ErrorCode.UNAUTHENTICATED, "凭据错误、会话过期或已注销", business.getMessage());
      }
      return response(400, ErrorCode.INVALID_INPUT, "参数格式或业务输入不合法", business.getMessage());
    }
    if (error instanceof ResponseStatusException protocol && protocol.getStatusCode().is4xxClientError()) {
      headers.putAll(protocol.getHeaders());
      int status = protocol.getStatusCode().value();
      return switch (status) {
        case 404 -> response(404, ErrorCode.NOT_FOUND, "目标资源不存在", null);
        case 405 -> response(405, ErrorCode.INVALID_INPUT, "不支持该请求方法", null);
        case 415 -> response(415, ErrorCode.INVALID_INPUT, "不支持该请求内容类型", null);
        default -> response(status, ErrorCode.INVALID_INPUT, "参数格式或业务输入不合法", null);
      };
    }
    Throwable safe = new IllegalStateException(error.getClass().getName());
    safe.setStackTrace(error.getStackTrace());
    log.error("高频查询发生内部错误", safe);
    return response(500, ErrorCode.INTERNAL_ERROR, "服务内部错误", null);
  }

  private ProblemVO response(int status, ErrorCode code, String title, String detail) {
    return new ProblemVO("about:blank", title, status, code.name(), detail == null ? title : detail, List.of());
  }
}
