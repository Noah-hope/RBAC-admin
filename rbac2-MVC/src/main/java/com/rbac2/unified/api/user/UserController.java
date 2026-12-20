package com.rbac2.unified.api.user;

import com.rbac2.unified.api.shared.PageApiMapper;
import com.rbac2.unified.api.shared.dto.StatusChangeDTO;
import com.rbac2.unified.api.shared.request.IdentifierPatterns;
import com.rbac2.unified.api.shared.security.ApiPermission;
import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.api.user.dto.BatchAssignRolesDTO;
import com.rbac2.unified.api.user.dto.CreateUserDTO;
import com.rbac2.unified.api.user.dto.RoleAssignmentDTO;
import com.rbac2.unified.api.user.dto.UpdateUserDTO;
import com.rbac2.unified.api.user.vo.AccessPreviewVO;
import com.rbac2.unified.api.user.vo.AssignmentVO;
import com.rbac2.unified.api.user.vo.UserAuthorizationVO;
import com.rbac2.unified.api.user.vo.UserVO;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import com.rbac2.unified.service.port.user.UserUseCase;
import com.rbac2.unified.service.port.user.command.BatchAssignRolesCommand;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import com.rbac2.unified.service.port.user.query.ListUsersQuery;
import com.rbac2.unified.service.port.user.query.PreviewMyAccessQuery;
import com.rbac2.unified.service.port.user.result.AccessPreviewResult;
import com.rbac2.unified.service.port.user.result.AssignmentResult;
import com.rbac2.unified.service.port.user.result.UserAuthorizationResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 用户与授权入口。 */
@RestController
@RequiredArgsConstructor
public class UserController {
  private final UserUseCase useCase;

  /** 查询用户列表。 */
  @ApiPermission("listUsers")
  @GetMapping("/api/v1/users")
  public PageVO<UserVO> listUsers(
      @RequestParam(required = false)
      @Size(min = 1, max = 128, message = "keyword 长度须为 {min} 至 {max} 个字符")
      String keyword,
      @RequestParam(required = false)
      @Positive(message = "departmentId 必须大于 0")
      Long departmentId,
      @RequestParam(defaultValue = "false")
      boolean includeChildren,
      @RequestParam(required = false)
      @Positive(message = "roleId 必须大于 0")
      Long roleId,
      @RequestParam(required = false)
      ResourceStatus status,
      @RequestParam(defaultValue = "1")
      @Positive(message = "page 必须大于 0")
      long page,
      @RequestParam(defaultValue = "20")
      @Positive(message = "pageSize 必须大于 0")
      @Max(value = 100, message = "pageSize 不能超过 {value}")
      int pageSize) {
    ListUsersQuery query = UserApiMapper.toListUsersQuery(keyword, departmentId, includeChildren, roleId, status, page, pageSize);
    PageResult<UserResult> result = useCase.listUsers(query);
    return PageApiMapper.toVO(result, UserApiMapper::toVO);
  }

  /** 新增用户。 */
  @ApiPermission("createUser")
  @PostMapping("/api/v1/users")
  @ResponseStatus(HttpStatus.CREATED)
  public UserVO createUser(
      @Valid
      @RequestBody
      CreateUserDTO input) {
    CreateUserCommand command = UserApiMapper.toCommand(input);
    UserResult result = useCase.createUser(command);
    return UserApiMapper.toVO(result);
  }

  /** 查询用户详情。 */
  @ApiPermission("getUser")
  @GetMapping("/api/v1/users/{userId}")
  public UserVO getUser(
      @PathVariable
      @Positive(message = "userId 必须大于 0")
      Long userId) {
    UserResult result = useCase.getUser(userId);
    return UserApiMapper.toVO(result);
  }

  /** 修改用户。 */
  @ApiPermission("updateUser")
  @PutMapping("/api/v1/users/{userId}")
  public UserVO updateUser(
      @PathVariable
      @Positive(message = "userId 必须大于 0")
      Long userId,
      @Valid
      @RequestBody
      UpdateUserDTO input) {
    UpdateUserCommand command = UserApiMapper.toCommand(input);
    UserResult result = useCase.updateUser(userId, command);
    return UserApiMapper.toVO(result);
  }

  /** 删除用户。 */
  @ApiPermission("deleteUser")
  @DeleteMapping("/api/v1/users/{userId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteUser(
      @PathVariable
      @Positive(message = "userId 必须大于 0")
      Long userId) {
    useCase.deleteUser(userId);
  }

  /** 启停用户。 */
  @ApiPermission("changeUserStatus")
  @PatchMapping("/api/v1/users/{userId}/status")
  public UserVO changeUserStatus(
      @PathVariable
      @Positive(message = "userId 必须大于 0")
      Long userId,
      @Valid
      @RequestBody
      StatusChangeDTO input) {
    ResourceStatus status = input.status();
    UserResult result = useCase.changeUserStatus(userId, status);
    return UserApiMapper.toVO(result);
  }

  /** 设置用户直接角色。 */
  @ApiPermission("replaceUserRoles")
  @PutMapping("/api/v1/users/{userId}/roles")
  public UserVO replaceUserRoles(
      @PathVariable
      @Positive(message = "userId 必须大于 0")
      Long userId,
      @Valid
      @RequestBody
      RoleAssignmentDTO input) {
    List<Long> roleIds = input.roleIds();
    UserResult result = useCase.replaceUserRoles(userId, roleIds);
    return UserApiMapper.toVO(result);
  }

  /** 批量分配或撤销角色。 */
  @ApiPermission("batchAssignRoles")
  @PostMapping("/api/v1/user-role-assignments")
  public AssignmentVO batchAssignRoles(
      @Valid
      @RequestBody
      BatchAssignRolesDTO input) {
    BatchAssignRolesCommand command = UserApiMapper.toCommand(input);
    AssignmentResult result = useCase.batchAssignRoles(command);
    return UserApiMapper.toVO(result);
  }

  /** 查看用户有效权限与来源。 */
  @ApiPermission("getUserAuthorization")
  @GetMapping("/api/v1/users/{userId}/authorization")
  public UserAuthorizationVO getUserAuthorization(
      @PathVariable
      @Positive(message = "userId 必须大于 0")
      Long userId,
      @RequestParam(required = false)
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId) {
    UserAuthorizationResult result = useCase.getUserAuthorization(userId, applicationId);
    return UserApiMapper.toVO(result);
  }

  /** 查看本人有效权限与来源。 */
  @ApiPermission("getMyAuthorization")
  @GetMapping("/api/v1/me/permissions")
  public UserAuthorizationVO getMyAuthorization(
      @RequestParam(required = false)
      @Positive(message = "applicationId 必须大于 0")
      Long applicationId) {
    UserAuthorizationResult result = useCase.getMyAuthorization(applicationId);
    return UserApiMapper.toVO(result);
  }

  /** 预览本人应用访问资格。 */
  @ApiPermission("previewMyAccess")
  @GetMapping("/api/v1/me/application-access")
  public AccessPreviewVO previewMyAccess(
      @RequestParam
      @Size(min = 1, max = 64, message = "applicationCode 长度须为 {min} 至 {max} 个字符")
      @Pattern(regexp = "^[a-z][a-z0-9-]*$", message = "applicationCode 格式不正确")
      String applicationCode,
      @RequestParam(required = false)
      @Size(min = 1, max = 128, message = "operationId 长度须为 {min} 至 {max} 个字符")
      @Pattern(regexp = IdentifierPatterns.PATH_IDENTIFIER, message = "接口标识格式不正确")
      String operationId) {
    PreviewMyAccessQuery query = UserApiMapper.toPreviewMyAccessQuery(applicationCode, operationId);
    AccessPreviewResult result = useCase.previewMyAccess(query);
    return UserApiMapper.toVO(result);
  }
}
