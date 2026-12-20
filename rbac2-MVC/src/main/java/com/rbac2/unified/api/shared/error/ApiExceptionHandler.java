package com.rbac2.unified.api.shared.error;

import com.rbac2.unified.api.shared.ProblemApiMapper;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.port.error.ErrorCode;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** 将业务失败和 MVC 异常转换为 OpenAPI Problem 响应。 */
@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  /** 业务错误只返回对外消息和违规明细。 */
  @ExceptionHandler(BusinessException.class)
  public ResponseEntity<Object> business(BusinessException error) {
    return problem(error.errorCode(), error.getMessage(), error.violations());
  }

  /** 统一常见 MVC 错误，保留 Allow、Accept 等协议响应头。 */
  @Override
  protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body,
      HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    if (status.is5xxServerError()) {
      logFailure(ex);
      return response(status.value(), headers, ErrorCode.INTERNAL_ERROR, "服务内部错误", null, List.of());
    }
    return switch (status.value()) {
      case 400 -> response(400, headers, ErrorCode.INVALID_INPUT, "参数格式或业务输入不合法",
          inputDetail(ex), List.of());
      case 404 -> response(404, headers, ErrorCode.NOT_FOUND, "目标资源不存在", null, List.of());
      case 405 -> response(405, headers, ErrorCode.INVALID_INPUT, "不支持该请求方法", null, List.of());
      case 415 -> response(415, headers, ErrorCode.INVALID_INPUT, "不支持该请求内容类型", null, List.of());
      default -> super.handleExceptionInternal(ex, body, headers, status, request);
    };
  }

  /** 仅使用声明的校验提示和参数名，不回显请求值或底层异常消息。 */
  private String inputDetail(Exception error) {
    return switch (error) {
      case MethodArgumentNotValidException invalid -> {
        FieldError field = invalid.getBindingResult().getFieldError();
        yield field == null || field.isBindingFailure() ? "请求字段格式不正确" : field.getDefaultMessage();
      }
      case HandlerMethodValidationException invalid -> invalid.getParameterValidationResults().stream()
          .flatMap(result -> result.getResolvableErrors().stream())
          .map(message -> message.getDefaultMessage())
          .filter(message -> message != null && !message.isBlank())
          .findFirst().orElse("请求参数不合法");
      case MissingServletRequestParameterException missing -> "缺少参数 " + missing.getParameterName();
      case MethodArgumentTypeMismatchException mismatch -> mismatch.getName() + " 类型不正确";
      case HttpMessageNotReadableException unreadable -> "请求体格式不正确";
      default -> "参数格式或业务输入不合法";
    };
  }

  /** 内部故障保留排查线索，仅向客户端返回通用说明。 */
  @ExceptionHandler(Exception.class)
  public ResponseEntity<Object> internal(Exception error) {
    logFailure(error);
    return problem(ErrorCode.INTERNAL_ERROR, null, List.of());
  }

  /** 记录异常链的类型和调用栈，跳过可能包含敏感数据的异常消息。 */
  private void logFailure(Throwable error) {
    StringBuilder trace = new StringBuilder();
    Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    for (Throwable cause = error; cause != null && seen.add(cause); cause = cause.getCause()) {
      trace.append(cause.getClass().getName()).append('\n');
      for (StackTraceElement frame : cause.getStackTrace()) {
        trace.append("\tat ").append(frame).append('\n');
      }
    }
    log.error("服务内部错误\n{}", trace);
  }

  /** 在 HTTP 边界映射状态码和标题。 */
  private ResponseEntity<Object> problem(ErrorCode code, String detail, List<BusinessException.ConstraintViolation> violations) {
    int status = switch (code) {
      case INVALID_INPUT -> 400;
      case UNAUTHENTICATED -> 401;
      case FORBIDDEN -> 403;
      case NOT_FOUND -> 404;
      case CONFLICT, CONSTRAINT_VIOLATION -> 409;
      case IDENTITY_SERVICE_UNAVAILABLE -> 503;
      case INTERNAL_ERROR -> 500;
    };
    String title = switch (code) {
      case INVALID_INPUT -> "参数格式或业务输入不合法";
      case UNAUTHENTICATED -> "凭据错误、会话过期或已注销";
      case FORBIDDEN -> "权限不足、超出管理范围或账号、应用不可用";
      case NOT_FOUND -> "目标资源不存在";
      case CONFLICT, CONSTRAINT_VIOLATION -> "重复登记、存在引用、继承成环或违反授权约束";
      case IDENTITY_SERVICE_UNAVAILABLE -> "操作日志服务暂时不可用";
      case INTERNAL_ERROR -> "服务内部错误";
    };
    return response(status, HttpHeaders.EMPTY, code, title, detail, violations);
  }

  /** 生成符合 Problem 契约的响应。 */
  private ResponseEntity<Object> response(int status, HttpHeaders headers, ErrorCode code,
      String title, String detail, List<BusinessException.ConstraintViolation> violations) {
    return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(ProblemApiMapper.toVO(status, title, code, detail, violations));
  }
}
