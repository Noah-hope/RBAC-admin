package com.rbac2.unified.api.department;

import com.rbac2.unified.api.department.dto.ConfigureDepartmentDTO;
import com.rbac2.unified.api.department.vo.DepartmentVO;
import com.rbac2.unified.api.shared.security.ApiPermission;
import com.rbac2.unified.service.port.department.DepartmentUseCase;
import com.rbac2.unified.service.port.department.command.ConfigureDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 部门组织入口。 */
@RestController
@RequiredArgsConstructor
public class DepartmentController {
  private final DepartmentUseCase useCase;

  /** 查询部门树。 */
  @ApiPermission("listDepartments")
  @GetMapping("/api/v1/departments")
  public List<DepartmentVO> listDepartments() {
    List<DepartmentResult> results = useCase.listDepartments();
    return results.stream().map(DepartmentApiMapper::toVO).toList();
  }

  /** 新增部门。 */
  @ApiPermission("createDepartment")
  @PostMapping("/api/v1/departments")
  @ResponseStatus(HttpStatus.CREATED)
  public DepartmentVO createDepartment(
      @Valid
      @RequestBody
      ConfigureDepartmentDTO input) {
    ConfigureDepartmentCommand command = DepartmentApiMapper.toCommand(input);
    DepartmentResult result = useCase.createDepartment(command);
    return DepartmentApiMapper.toVO(result);
  }

  /** 查询部门详情。 */
  @ApiPermission("getDepartment")
  @GetMapping("/api/v1/departments/{departmentId}")
  public DepartmentVO getDepartment(
      @PathVariable
      @Positive(message = "departmentId 必须大于 0")
      Long departmentId) {
    DepartmentResult result = useCase.getDepartment(departmentId);
    return DepartmentApiMapper.toVO(result);
  }

  /** 修改部门。 */
  @ApiPermission("updateDepartment")
  @PutMapping("/api/v1/departments/{departmentId}")
  public DepartmentVO updateDepartment(
      @PathVariable
      @Positive(message = "departmentId 必须大于 0")
      Long departmentId,
      @Valid
      @RequestBody
      ConfigureDepartmentDTO input) {
    ConfigureDepartmentCommand command = DepartmentApiMapper.toCommand(input);
    DepartmentResult result = useCase.updateDepartment(departmentId, command);
    return DepartmentApiMapper.toVO(result);
  }

  /** 删除部门。 */
  @ApiPermission("deleteDepartment")
  @DeleteMapping("/api/v1/departments/{departmentId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteDepartment(
      @PathVariable
      @Positive(message = "departmentId 必须大于 0")
      Long departmentId) {
    useCase.deleteDepartment(departmentId);
  }
}
