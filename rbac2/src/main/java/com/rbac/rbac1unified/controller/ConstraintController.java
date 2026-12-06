package com.rbac.rbac1unified.controller;

import static com.rbac.rbac1unified.controller.SessionInterceptor.ACTOR;
import static com.rbac.rbac1unified.dto.Formats.MAX_ID;

import com.rbac.rbac1unified.dto.ConstraintDTO;
import com.rbac.rbac1unified.dto.StatusUpdateDTO;
import com.rbac.rbac1unified.entity.ConstraintRule.Relation;
import com.rbac.rbac1unified.entity.ConstraintRule.Type;
import com.rbac.rbac1unified.service.SessionUser;
import com.rbac.rbac1unified.service.ConstraintService;
import com.rbac.rbac1unified.vo.ConstraintVO;
import com.rbac.rbac1unified.vo.PageVO;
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
  private final ConstraintService constraints;

  /** 分页返回规则概要。 */
  @GetMapping
  public PageVO<ConstraintVO.Summary> list(
      @RequestAttribute(ACTOR) SessionUser actor,
      @RequestParam(required = false) Type type,
      @RequestParam(required = false) Relation relation,
      @RequestParam(required = false) @Pattern(regexp = "ACTIVE|DISABLED") String status,
      @RequestParam(defaultValue = "1") @Positive int page,
      @RequestParam(defaultValue = "20") @Positive @Max(100) int pageSize) {
    return constraints.list(actor, type, relation, status, page, pageSize);
  }

  /** 新建规则，并返回该条规则的地址。 */
  @PostMapping
  public ResponseEntity<ConstraintVO> create(
      @RequestAttribute(ACTOR) SessionUser actor, @Valid @RequestBody ConstraintDTO request) {
    ConstraintVO result = constraints.save(actor, null, request);
    return ResponseEntity.created(URI.create("/api/v1/constraints/" + result.id())).body(result);
  }

  /** 返回规则详情，可分页查看占用对象。 */
  @GetMapping("/{constraintId}")
  public ConstraintVO get(
      @RequestAttribute(ACTOR) SessionUser actor,
      @PathVariable @Positive @Max(MAX_ID) long constraintId,
      @RequestParam(defaultValue = "1") @Positive int page,
      @RequestParam(defaultValue = "20") @Positive @Max(100) int pageSize) {
    return constraints.get(actor, constraintId, page, pageSize);
  }

  /** 替换规则配置。 */
  @PutMapping("/{constraintId}")
  public ConstraintVO update(
      @RequestAttribute(ACTOR) SessionUser actor,
      @PathVariable @Positive @Max(MAX_ID) long constraintId,
      @Valid @RequestBody ConstraintDTO input) {
    return constraints.save(actor, constraintId, input);
  }

  /** 启用或停用规则。 */
  @PatchMapping("/{constraintId}")
  public ConstraintVO changeStatus(
      @RequestAttribute(ACTOR) SessionUser actor,
      @PathVariable @Positive @Max(MAX_ID) long constraintId,
      @Valid @RequestBody StatusUpdateDTO input) {
    return constraints.changeStatus(actor, constraintId, input.status());
  }

  /** 删除规则。 */
  @DeleteMapping("/{constraintId}")
  public ResponseEntity<Void> delete(
      @RequestAttribute(ACTOR) SessionUser actor,
      @PathVariable @Positive @Max(MAX_ID) long constraintId) {
    constraints.delete(actor, constraintId);
    return ResponseEntity.noContent().build();
  }
}
