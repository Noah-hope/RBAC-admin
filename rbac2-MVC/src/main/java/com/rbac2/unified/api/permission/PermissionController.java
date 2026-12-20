package com.rbac2.unified.api.permission;

import com.rbac2.unified.api.permission.dto.ConfigurePermissionDTO;
import com.rbac2.unified.api.permission.vo.PermissionVO;
import com.rbac2.unified.api.shared.dto.StatusChangeDTO;
import com.rbac2.unified.api.shared.security.ApiPermission;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.permission.PermissionUseCase;
import com.rbac2.unified.service.port.permission.command.ConfigurePermissionCommand;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 权限管理入口。 */
@RestController
@RequiredArgsConstructor
public class PermissionController {
  private final PermissionUseCase useCase;

  /** 查询权限树。 */
  @ApiPermission("listPermissions")
  @GetMapping("/api/v1/applications/{applicationId}/permissions")
  public List<PermissionVO> listPermissions(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId) {
    List<PermissionResult> results = useCase.listPermissions(applicationId);
    return results.stream().map(PermissionApiMapper::toVO).toList();
  }

  /** 新增权限。 */
  @ApiPermission("createPermission")
  @PostMapping("/api/v1/applications/{applicationId}/permissions")
  @ResponseStatus(HttpStatus.CREATED)
  public PermissionVO createPermission(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId,
      @Valid
      @RequestBody
      ConfigurePermissionDTO input) {
    ConfigurePermissionCommand command = PermissionApiMapper.toCommand(input);
    PermissionResult result = useCase.createPermission(applicationId, command);
    return PermissionApiMapper.toVO(result);
  }

  /** 查询权限详情。 */
  @ApiPermission("getPermission")
  @GetMapping("/api/v1/applications/{applicationId}/permissions/{permissionId}")
  public PermissionVO getPermission(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId,
      @PathVariable
      @Positive(message = "permissionId 必须大于 0")
      Long permissionId) {
    PermissionResult result = useCase.getPermission(applicationId, permissionId);
    return PermissionApiMapper.toVO(result);
  }

  /** 修改权限。 */
  @ApiPermission("updatePermission")
  @PutMapping("/api/v1/applications/{applicationId}/permissions/{permissionId}")
  public PermissionVO updatePermission(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId,
      @PathVariable
      @Positive(message = "permissionId 必须大于 0")
      Long permissionId,
      @Valid
      @RequestBody
      ConfigurePermissionDTO input) {
    ConfigurePermissionCommand command = PermissionApiMapper.toCommand(input);
    PermissionResult result = useCase.updatePermission(applicationId, permissionId, command);
    return PermissionApiMapper.toVO(result);
  }

  /** 删除权限。 */
  @ApiPermission("deletePermission")
  @DeleteMapping("/api/v1/applications/{applicationId}/permissions/{permissionId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deletePermission(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId,
      @PathVariable
      @Positive(message = "permissionId 必须大于 0")
      Long permissionId) {
    useCase.deletePermission(applicationId, permissionId);
  }

  /** 启停权限。 */
  @ApiPermission("changePermissionStatus")
  @PatchMapping("/api/v1/applications/{applicationId}/permissions/{permissionId}/status")
  public PermissionVO changePermissionStatus(
      @PathVariable
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId,
      @PathVariable
      @Positive(message = "permissionId 必须大于 0")
      Long permissionId,
      @Valid
      @RequestBody
      StatusChangeDTO input) {
    ResourceStatus status = input.status();
    PermissionResult result = useCase.changePermissionStatus(applicationId, permissionId, status);
    return PermissionApiMapper.toVO(result);
  }
}
