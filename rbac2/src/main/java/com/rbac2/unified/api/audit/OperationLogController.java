package com.rbac2.unified.api.audit;

import com.rbac2.unified.api.audit.vo.OperationLogVO;
import com.rbac2.unified.api.shared.SharedApiMapper;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.audit.OperationLogQueryUseCase;
import com.rbac2.unified.service.port.audit.query.ListOperationLogsQuery;
import com.rbac2.unified.service.shared.SessionUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.hibernate.validator.constraints.CodePointLength;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import static com.rbac2.unified.api.auth.SessionInterceptor.ACTOR;

/** 操作日志查询接口。 */
@RestController
@RequiredArgsConstructor
public class OperationLogController {

  private final OperationLogQueryUseCase logs;

  /** 按操作者可见范围分页查询操作日志；关键字长度按 Unicode 码点计算。 */
  @GetMapping("/api/v1/operation-logs")
  public PageVO<OperationLogVO> list(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @RequestParam(defaultValue = "1")
      @Positive
      int page,
      @RequestParam(defaultValue = "20")
      @Positive
      @Max(100)
      int pageSize,
      @RequestParam(defaultValue = "")
      @CodePointLength(max = 100)
      String keyword) {
    return SharedApiMapper.toVO(logs.list(actor, new ListOperationLogsQuery(page, pageSize, keyword)), AuditApiMapper::toVO);
  }
}
