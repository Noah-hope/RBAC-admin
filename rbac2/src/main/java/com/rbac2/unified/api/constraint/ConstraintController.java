package com.rbac2.unified.api.constraint;

import static com.rbac2.unified.api.auth.SessionInterceptor.ACTOR;
import static com.rbac2.unified.api.shared.dto.Formats.MAX_ID;

import com.rbac2.unified.api.constraint.dto.ConstraintDTO;
import com.rbac2.unified.api.constraint.vo.ConstraintVO;
import com.rbac2.unified.api.lifecycle.dto.StatusUpdateDTO;
import com.rbac2.unified.api.shared.SharedApiMapper;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.constraint.query.GetConstraintQuery;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Relation;
import com.rbac2.unified.service.port.constraint.type.ConstraintType.Type;
import com.rbac2.unified.service.shared.SessionUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** 结构化实现的授权约束管理接口。 */
@RestController
@RequestMapping("/api/v1/constraints")
@RequiredArgsConstructor
public class ConstraintController {
  private final ConstraintUseCase constraints;

  /** 分页返回规则概要。 */
  @GetMapping
  public PageVO<ConstraintVO.Summary> list(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @RequestParam(required = false)
      Type type,
      @RequestParam(required = false)
      Relation relation,
      @RequestParam(required = false)
      @Pattern(regexp = "ACTIVE|DISABLED")
      String status,
      @RequestParam(defaultValue = "1")
      @Positive
      int page,
      @RequestParam(defaultValue = "20")
      @Positive
      @Max(100)
      int pageSize) {
    return SharedApiMapper.toVO(constraints.list(actor, new ListConstraintsQuery(type, relation, status, page, pageSize)), ConstraintApiMapper::toVO);
  }

  /** 新建规则，并返回该条规则的地址。 */
  @PostMapping
  public ResponseEntity<ConstraintVO> create(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @Valid
      @RequestBody
      ConstraintDTO request) {
    ConstraintVO result = ConstraintApiMapper.toVO(constraints.save(actor, null, ConstraintApiMapper.toCommand(request)));
    return ResponseEntity.created(URI.create("/api/v1/constraints/" + result.id())).body(result);
  }

  /** 返回规则详情，可分页查看占用对象。 */
  @GetMapping("/{constraintId}")
  public ConstraintVO get(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long constraintId,
      @RequestParam(defaultValue = "1")
      @Positive
      int page,
      @RequestParam(defaultValue = "20")
      @Positive
      @Max(100)
      int pageSize) {
    return ConstraintApiMapper.toVO(constraints.get(actor, new GetConstraintQuery(constraintId, page, pageSize)));
  }

  /** 替换规则配置。 */
  @PutMapping("/{constraintId}")
  public ConstraintVO update(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long constraintId,
      @Valid
      @RequestBody
      ConstraintDTO input) {
    return ConstraintApiMapper.toVO(constraints.save(actor, constraintId, ConstraintApiMapper.toCommand(input)));
  }

  /** 启用或停用规则。 */
  @PatchMapping("/{constraintId}")
  public ConstraintVO changeStatus(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long constraintId,
      @Valid
      @RequestBody
      StatusUpdateDTO input) {
    return ConstraintApiMapper.toVO(constraints.changeStatus(actor, constraintId, input.status()));
  }

  /** 删除规则。 */
  @DeleteMapping("/{constraintId}")
  public ResponseEntity<Void> delete(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long constraintId) {
    constraints.delete(actor, constraintId);
    return ResponseEntity.noContent().build();
  }
}
