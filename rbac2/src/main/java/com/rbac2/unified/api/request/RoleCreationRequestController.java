package com.rbac2.unified.api.request;

import com.rbac2.unified.api.request.dto.RoleCreationReviewDTO;
import com.rbac2.unified.api.request.vo.RoleCreationDetailsVO;
import com.rbac2.unified.api.request.vo.RoleCreationRequestVO;
import com.rbac2.unified.api.role.RoleApiMapper;
import com.rbac2.unified.api.role.dto.RoleDTO;
import com.rbac2.unified.api.shared.SharedApiMapper;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.request.RoleCreationRequestUseCase;
import com.rbac2.unified.service.port.request.query.ListRoleCreationRequestsQuery;
import com.rbac2.unified.service.shared.SessionUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import static com.rbac2.unified.api.auth.SessionInterceptor.ACTOR;

/** 角色创建申请接口：提交新角色的创建申请，并由审核人批准或拒绝。 */
@RestController
@RequestMapping("/api/v1/role-creation-requests")
@RequiredArgsConstructor
public class RoleCreationRequestController {

  private final RoleCreationRequestUseCase service;

  /** 分页查询角色创建申请，可按状态筛选。 */
  @GetMapping
  public PageVO<RoleCreationRequestVO> list(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @RequestParam(required = false)
      @Pattern(regexp = "PENDING|APPROVED|REJECTED")
      String status,
      @RequestParam(defaultValue = "1")
      @Positive
      int page,
      @RequestParam(defaultValue = "20")
      @Min(1)
      @Max(100)
      int pageSize) {
    return SharedApiMapper.toVO(service.list(actor, new ListRoleCreationRequestsQuery(status, page, pageSize)), RequestApiMapper::toVO);
  }

  /** 提交角色创建申请，请求体与新增角色相同，成功返回 201。 */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public RoleCreationRequestVO submit(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @Valid
      @RequestBody
      RoleDTO input) {
    return RequestApiMapper.toVO(service.submit(actor, RoleApiMapper.toCommand(input)));
  }

  /** 查询角色创建申请详情。 */
  @GetMapping("/{requestId}")
  public RoleCreationDetailsVO get(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      long requestId) {
    return RequestApiMapper.toVO(service.get(actor, requestId));
  }

  /** 审核角色创建申请：批准后创建角色，拒绝则只记录结果。 */
  @PostMapping("/{requestId}/reviews")
  public RoleCreationRequestVO review(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      long requestId,
      @Valid
      @RequestBody
      RoleCreationReviewDTO input) {
    return RequestApiMapper.toVO(service.review(actor, requestId, RequestApiMapper.toCommand(input)));
  }
}
