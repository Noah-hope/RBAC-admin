package com.rbac2.unified.api.lifecycle;

import com.rbac2.unified.api.lifecycle.dto.StatusUpdateDTO;
import com.rbac2.unified.api.role.RoleApiMapper;
import com.rbac2.unified.api.role.vo.RoleDetailsVO;
import com.rbac2.unified.service.port.lifecycle.ResourceLifecycleUseCase;
import com.rbac2.unified.service.shared.SessionUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import static com.rbac2.unified.api.auth.SessionInterceptor.ACTOR;
import static com.rbac2.unified.api.shared.dto.Formats.MAX_ID;

/** RBAC2 资源删除和角色状态更新。 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ResourceLifecycleController {
  private final ResourceLifecycleUseCase resources;

  /** 删除可清理的组织用户。 */
  @DeleteMapping("/users/{userId}")
  public ResponseEntity<Void> deleteUser(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long userId) {
    resources.deleteUser(actor, userId);
    return ResponseEntity.noContent().build();
  }

  /** 删除无业务引用的接入应用。 */
  @DeleteMapping("/applications/{applicationId}")
  public ResponseEntity<Void> deleteApplication(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long applicationId) {
    resources.deleteApplication(actor, applicationId);
    return ResponseEntity.noContent().build();
  }

  /** 删除无业务引用的菜单或按钮权限。 */
  @DeleteMapping("/applications/{applicationId}/permissions/{permissionId}")
  public ResponseEntity<Void> deletePermission(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long applicationId,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long permissionId) {
    resources.deletePermission(actor, applicationId, permissionId);
    return ResponseEntity.noContent().build();
  }

  /** 停用或重新启用业务角色。 */
  @PatchMapping("/roles/{roleId}")
  public RoleDetailsVO changeRoleStatus(
      @RequestAttribute(ACTOR)
      SessionUser actor,
      @PathVariable
      @Positive
      @Max(MAX_ID)
      long roleId,
      @Valid
      @RequestBody
      StatusUpdateDTO input) {
    return RoleApiMapper.toVO(resources.changeRoleStatus(actor, roleId, input.status()));
  }
}
