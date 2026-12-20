package com.rbac2.unified.api.constraint;

import com.rbac2.unified.api.constraint.dto.ConstraintDTO;
import com.rbac2.unified.api.constraint.vo.ConstraintVO;
import com.rbac2.unified.api.shared.PageApiMapper;
import com.rbac2.unified.api.shared.dto.StatusChangeDTO;
import com.rbac2.unified.api.shared.security.ApiPermission;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.constraint.ConstraintUseCase;
import com.rbac2.unified.service.port.constraint.TargetType;
import com.rbac2.unified.service.port.constraint.command.ConfigureConstraintCommand;
import com.rbac2.unified.service.port.constraint.query.ListConstraintsQuery;
import com.rbac2.unified.service.port.constraint.result.ConstraintResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 授权约束入口。 */
@RestController
@RequiredArgsConstructor
public class ConstraintController {
  private final ConstraintUseCase useCase;

  /** 查询授权约束列表。 */
  @ApiPermission("listConstraints")
  @GetMapping("/api/v1/constraints")
  public PageVO<ConstraintVO> listConstraints(
      @RequestParam(required = false)
      @Size(min = 1, max = 128, message = "keyword 长度须为 {min} 至 {max} 个字符")
      String keyword,
      @RequestParam(required = false)
      TargetType targetType,
      @RequestParam(required = false)
      @Pattern(regexp = "CARDINALITY|MUTEX|COOCCURRENCE", message = "kind 必须为 CARDINALITY、MUTEX 或 COOCCURRENCE")
      String kind,
      @RequestParam(required = false)
      ResourceStatus status,
      @RequestParam(defaultValue = "1")
      @Positive(message = "page 必须大于 0")
      long page,
      @RequestParam(defaultValue = "20")
      @Positive(message = "pageSize 必须大于 0")
      @Max(value = 100, message = "pageSize 不能超过 {value}")
      int pageSize) {
    ListConstraintsQuery query = ConstraintApiMapper.toListConstraintsQuery(keyword, targetType, kind, status, page, pageSize);
    PageResult<ConstraintResult> result = useCase.listConstraints(query);
    return PageApiMapper.toVO(result, ConstraintApiMapper::toVO);
  }

  /** 新增授权约束。 */
  @ApiPermission("createConstraint")
  @PostMapping("/api/v1/constraints")
  @ResponseStatus(HttpStatus.CREATED)
  public ConstraintVO createConstraint(
      @Valid
      @RequestBody
      ConstraintDTO input) {
    ConfigureConstraintCommand command = ConstraintApiMapper.toCommand(input);
    ConstraintResult result = useCase.createConstraint(command);
    return ConstraintApiMapper.toVO(result);
  }

  /** 查询授权约束详情。 */
  @ApiPermission("getConstraint")
  @GetMapping("/api/v1/constraints/{constraintId}")
  public ConstraintVO getConstraint(
      @PathVariable
      @Positive(message = "constraintId 必须大于 0")
      Long constraintId) {
    ConstraintResult result = useCase.getConstraint(constraintId);
    return ConstraintApiMapper.toVO(result);
  }

  /** 修改授权约束。 */
  @ApiPermission("updateConstraint")
  @PutMapping("/api/v1/constraints/{constraintId}")
  public ConstraintVO updateConstraint(
      @PathVariable
      @Positive(message = "constraintId 必须大于 0")
      Long constraintId,
      @Valid
      @RequestBody
      ConstraintDTO input) {
    ConfigureConstraintCommand command = ConstraintApiMapper.toCommand(input);
    ConstraintResult result = useCase.updateConstraint(constraintId, command);
    return ConstraintApiMapper.toVO(result);
  }

  /** 删除授权约束。 */
  @ApiPermission("deleteConstraint")
  @DeleteMapping("/api/v1/constraints/{constraintId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteConstraint(
      @PathVariable
      @Positive(message = "constraintId 必须大于 0")
      Long constraintId) {
    useCase.deleteConstraint(constraintId);
  }

  /** 启停授权约束。 */
  @ApiPermission("changeConstraintStatus")
  @PatchMapping("/api/v1/constraints/{constraintId}/status")
  public ConstraintVO changeConstraintStatus(
      @PathVariable
      @Positive(message = "constraintId 必须大于 0")
      Long constraintId,
      @Valid
      @RequestBody
      StatusChangeDTO input) {
    ResourceStatus status = input.status();
    ConstraintResult result = useCase.changeConstraintStatus(constraintId, status);
    return ConstraintApiMapper.toVO(result);
  }
}
