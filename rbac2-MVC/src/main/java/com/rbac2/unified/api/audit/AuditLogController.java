package com.rbac2.unified.api.audit;

import com.rbac2.unified.api.audit.dto.WriteAuditLogDTO;
import com.rbac2.unified.api.audit.vo.AuditLogVO;
import com.rbac2.unified.api.shared.PageApiMapper;
import com.rbac2.unified.api.shared.security.ApiPermission;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.audit.AuditLogUseCase;
import com.rbac2.unified.service.port.audit.command.WriteAuditLogCommand;
import com.rbac2.unified.service.port.audit.query.ListAuditLogsQuery;
import com.rbac2.unified.service.port.audit.result.AuditLogResult;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.error.BusinessException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 接入应用的操作日志入口。 */
@RestController
@RequestMapping("/auth/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {
  private final AuditLogUseCase useCase;

  /** 首次写入和同一请求的重复提交均返回 201 和原日志。 */
  @ApiPermission("writeAuditLog")
  @PostMapping
  public ResponseEntity<AuditLogVO> writeAuditLog(
      @Valid
      @RequestBody
      WriteAuditLogDTO input) {
    WriteAuditLogCommand command = AuditLogApiMapper.toCommand(input);
    AuditLogResult result = useCase.writeAuditLog(command);
    return ResponseEntity.status(HttpStatus.CREATED)
        .cacheControl(CacheControl.noStore())
        .body(AuditLogApiMapper.toVO(result));
  }

  /** 组合筛选本应用的操作日志，起止时间均包含在查询范围内。 */
  @ApiPermission("listAuditLogs")
  @GetMapping
  public ResponseEntity<PageVO<AuditLogVO>> listAuditLogs(
      @RequestParam(required = false)
      @Size(min = 1, message = "actor 不能为空")
      String actor,
      @RequestParam(required = false)
      @Positive(message = "actorId 必须大于 0")
      Long actorId,
      @RequestParam(required = false)
      @Size(min = 1, message = "target 不能为空")
      String target,
      @RequestParam(required = false)
      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
      OffsetDateTime from,
      @RequestParam(required = false)
      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
      OffsetDateTime to,
      @RequestParam(defaultValue = "1")
      @Positive(message = "page 必须大于 0")
      long page,
      @RequestParam(defaultValue = "20")
      @Positive(message = "pageSize 必须大于 0")
      @Max(value = 100, message = "pageSize 不能超过 {value}")
      int pageSize) {
    if (from != null && to != null && from.isAfter(to)) {
      throw BusinessException.invalidInput("起始时间不能晚于结束时间");
    }
    ListAuditLogsQuery query = AuditLogApiMapper.toListAuditLogsQuery(actor, actorId, target, from, to, page, pageSize);
    PageResult<AuditLogResult> result = useCase.listAuditLogs(query);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(PageApiMapper.toVO(result, AuditLogApiMapper::toVO));
  }
}
