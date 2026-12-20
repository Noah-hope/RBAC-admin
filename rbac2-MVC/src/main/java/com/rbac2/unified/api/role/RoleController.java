package com.rbac2.unified.api.role;

import com.rbac2.unified.api.role.dto.ConfigureRoleDTO;
import com.rbac2.unified.api.role.vo.RoleAuthorizationVO;
import com.rbac2.unified.api.role.vo.RoleVO;
import com.rbac2.unified.api.shared.PageApiMapper;
import com.rbac2.unified.api.shared.dto.StatusChangeDTO;
import com.rbac2.unified.api.shared.security.ApiPermission;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.role.RoleUseCase;
import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;
import com.rbac2.unified.service.port.role.query.ListRolesQuery;
import com.rbac2.unified.service.port.role.result.RoleAuthorizationResult;
import com.rbac2.unified.service.port.role.result.RoleResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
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

/** 角色及继承入口。 */
@RestController
@RequiredArgsConstructor
public class RoleController {
  private final RoleUseCase useCase;

  /** 查询角色列表。 */
  @ApiPermission("listRoles")
  @GetMapping("/api/v1/roles")
  public PageVO<RoleVO> listRoles(
      @RequestParam(required = false)
      @Size(min = 1, max = 128, message = "keyword 长度须为 {min} 至 {max} 个字符")
      String keyword,
      @RequestParam(required = false)
      ResourceStatus status,
      @RequestParam(defaultValue = "1")
      @Positive(message = "page 必须大于 0")
      long page,
      @RequestParam(defaultValue = "20")
      @Positive(message = "pageSize 必须大于 0")
      @Max(value = 100, message = "pageSize 不能超过 {value}")
      int pageSize) {
    ListRolesQuery query = RoleApiMapper.toListRolesQuery(keyword, status, page, pageSize);
    PageResult<RoleResult> result = useCase.listRoles(query);
    return PageApiMapper.toVO(result, RoleApiMapper::toVO);
  }

  /** 新增角色。 */
  @ApiPermission("createRole")
  @PostMapping("/api/v1/roles")
  @ResponseStatus(HttpStatus.CREATED)
  public RoleVO createRole(
      @Valid
      @RequestBody
      ConfigureRoleDTO input) {
    ConfigureRoleCommand command = RoleApiMapper.toCommand(input);
    RoleResult result = useCase.createRole(command);
    return RoleApiMapper.toVO(result);
  }

  /** 查询角色详情。 */
  @ApiPermission("getRole")
  @GetMapping("/api/v1/roles/{roleId}")
  public RoleVO getRole(
      @PathVariable
      @Positive(message = "roleId 必须大于 0")
      Long roleId) {
    RoleResult result = useCase.getRole(roleId);
    return RoleApiMapper.toVO(result);
  }

  /** 修改角色。 */
  @ApiPermission("updateRole")
  @PutMapping("/api/v1/roles/{roleId}")
  public RoleVO updateRole(
      @PathVariable
      @Positive(message = "roleId 必须大于 0")
      Long roleId,
      @Valid
      @RequestBody
      ConfigureRoleDTO input) {
    ConfigureRoleCommand command = RoleApiMapper.toCommand(input);
    RoleResult result = useCase.updateRole(roleId, command);
    return RoleApiMapper.toVO(result);
  }

  /** 删除角色。 */
  @ApiPermission("deleteRole")
  @DeleteMapping("/api/v1/roles/{roleId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteRole(
      @PathVariable
      @Positive(message = "roleId 必须大于 0")
      Long roleId) {
    useCase.deleteRole(roleId);
  }

  /** 启停角色。 */
  @ApiPermission("changeRoleStatus")
  @PatchMapping("/api/v1/roles/{roleId}/status")
  public RoleVO changeRoleStatus(
      @PathVariable
      @Positive(message = "roleId 必须大于 0")
      Long roleId,
      @Valid
      @RequestBody
      StatusChangeDTO input) {
    ResourceStatus status = input.status();
    RoleResult result = useCase.changeRoleStatus(roleId, status);
    return RoleApiMapper.toVO(result);
  }

  /** 查看角色有效权限与来源。 */
  @ApiPermission("getRoleAuthorization")
  @GetMapping("/api/v1/roles/{roleId}/authorization")
  public RoleAuthorizationVO getRoleAuthorization(
      @PathVariable
      @Positive(message = "roleId 必须大于 0")
      Long roleId,
      @RequestParam(required = false)
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId) {
    RoleAuthorizationResult result = useCase.getRoleAuthorization(roleId, applicationId);
    return RoleApiMapper.toVO(result);
  }
}
