package com.rbac2.unified.api.user;

import com.rbac2.unified.api.department.DepartmentApiMapper;
import com.rbac2.unified.api.role.RoleApiMapper;
import com.rbac2.unified.api.user.dto.BatchRoleChangeDTO;
import com.rbac2.unified.api.user.dto.UserCreateDTO;
import com.rbac2.unified.api.user.dto.UserUpdateDTO;
import com.rbac2.unified.api.user.vo.BatchRoleVO;
import com.rbac2.unified.api.user.vo.IdentityDepartmentUserVO;
import com.rbac2.unified.api.user.vo.IdentityDepartmentVO;
import com.rbac2.unified.api.user.vo.IdentityUserVO;
import com.rbac2.unified.api.user.vo.UserCreatedVO;
import com.rbac2.unified.api.user.vo.UserRoleVO;
import com.rbac2.unified.api.user.vo.UserVO;
import com.rbac2.unified.service.port.user.command.ChangeUserRolesCommand;
import com.rbac2.unified.service.port.user.command.CreateUserCommand;
import com.rbac2.unified.service.port.user.command.UpdateUserCommand;
import com.rbac2.unified.service.port.user.result.BatchRoleResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.user.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.user.result.IdentityUserResult;
import com.rbac2.unified.service.port.user.result.UserCreatedResult;
import com.rbac2.unified.service.port.user.result.UserResult;
import com.rbac2.unified.service.port.user.result.UserRoleResult;
import java.util.List;
import java.util.function.Function;

/** 在 HTTP 接口模型与共用业务契约之间转换。 */
public final class UserApiMapper {

  private UserApiMapper() {}

  /** 将已校验的请求转换为ChangeUserRoles用例命令。 */
  public static ChangeUserRolesCommand toCommand(BatchRoleChangeDTO request) {
    return new ChangeUserRolesCommand(
        request.action(),
        request.userIds(),
        request.roleIds());
  }

  /** 将已校验的请求转换为CreateUser用例命令。 */
  public static CreateUserCommand toCommand(UserCreateDTO request) {
    return new CreateUserCommand(
        request.getUsername(),
        request.getInitialPassword(),
        request.getName(),
        request.getPhone(),
        request.getDepartmentId(),
        request.getStatus(),
        request.getDepartmentAdministrator());
  }

  /** 将已校验的请求转换为UpdateUser用例命令。 */
  public static UpdateUserCommand toCommand(UserUpdateDTO request) {
    return new UpdateUserCommand(
        request.getUsername(),
        request.getName(),
        request.getPhone(),
        request.isPhoneProvided(),
        request.getDepartmentId(),
        request.getStatus(),
        request.getDepartmentAdministrator());
  }

  /** 将BatchRole用例结果转换为 HTTP 响应。 */
  public static BatchRoleVO toVO(BatchRoleResult result) {
    if (result == null) {
      return null;
    }
    return new BatchRoleVO(
        result.action(),
        result.affectedUsers());
  }

  /** 将IdentityDepartmentUser用例结果转换为 HTTP 响应。 */
  public static IdentityDepartmentUserVO toVO(IdentityDepartmentUserResult result) {
    if (result == null) {
      return null;
    }
    return new IdentityDepartmentUserVO(
        result.userId(),
        result.no(),
        result.name(),
        result.departmentId(),
        result.departmentName());
  }

  /** 将IdentityDepartment用例结果转换为 HTTP 响应。 */
  public static IdentityDepartmentVO toVO(IdentityDepartmentResult result) {
    if (result == null) {
      return null;
    }
    return new IdentityDepartmentVO(
        result.id(),
        result.code(),
        result.name(),
        result.parentId(),
        result.hasChildren());
  }

  /** 将IdentityUser用例结果转换为 HTTP 响应。 */
  public static IdentityUserVO toVO(IdentityUserResult result) {
    if (result == null) {
      return null;
    }
    return new IdentityUserVO(
        result.userId(),
        result.no(),
        result.name());
  }

  /** 将UserCreated用例结果转换为 HTTP 响应。 */
  public static UserCreatedVO toVO(UserCreatedResult result) {
    if (result == null) {
      return null;
    }
    return new UserCreatedVO(
        toVO(result.user()));
  }

  /** 将UserRole用例结果转换为 HTTP 响应。 */
  public static UserRoleVO toVO(UserRoleResult result) {
    if (result == null) {
      return null;
    }
    return new UserRoleVO(
        result.userId(),
        result.roleIds());
  }

  /** 将User用例结果转换为 HTTP 响应。 */
  public static UserVO toVO(UserResult result) {
    if (result == null) {
      return null;
    }
    return new UserVO(
        result.id(),
        result.username(),
        result.name(),
        DepartmentApiMapper.toVO(result.department()),
        result.status(),
        result.departmentAdministrator(),
        mapList(result.businessRoles(), item -> RoleApiMapper.toVO(item)),
        result.phone());
  }


  /** 映射列表中的对象并保留未提供的可选列表。 */
  private static <R, V> List<V> mapList(List<R> items, Function<R, V> mapper) {
    return items == null ? null : items.stream().map(mapper).toList();
  }

}
