package com.rbac2.unified.api.department;

import com.rbac2.unified.api.department.dto.DepartmentDTO;
import com.rbac2.unified.api.department.dto.DepartmentUpdateDTO;
import com.rbac2.unified.api.department.vo.DepartmentTreeVO;
import com.rbac2.unified.api.department.vo.DepartmentVO;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.shared.SessionUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import static com.rbac2.unified.api.auth.SessionInterceptor.ACTOR;
import static com.rbac2.unified.api.shared.dto.Formats.MAX_ID;

/** 部门接口：部门树查询、新增和修改部门。 */
@RestController
@RequestMapping("/api/v1/departments")
@RequiredArgsConstructor
public class DepartmentController {

  private final DepartmentUseCase departments;

  /** 按操作者的管理范围返回部门树。 */
  @GetMapping
  public DepartmentTreeVO list(
      @RequestAttribute(ACTOR)
      SessionUser actor) {
    return DepartmentApiMapper.toVO(departments.listTree(actor));
  }

  /** 新增部门，成功返回 201。 */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public DepartmentVO create(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @Valid
      @RequestBody
      DepartmentDTO request) {
    return DepartmentApiMapper.toVO(departments.create(actor, DepartmentApiMapper.toCommand(request)));
  }

  /** 修改部门名称或上级部门，只修改请求中出现的字段。 */
  @PatchMapping("/{departmentId}")
  public DepartmentVO update(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long departmentId,
      @Valid
      @RequestBody
      DepartmentUpdateDTO request) {
    return DepartmentApiMapper.toVO(departments.update(actor, departmentId, DepartmentApiMapper.toCommand(request)));
  }
}
