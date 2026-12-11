package com.rbac2.unified.api.request;

import com.rbac2.unified.api.request.dto.PermissionRequestDTO;
import com.rbac2.unified.api.request.dto.PermissionReviewDTO;
import com.rbac2.unified.api.request.dto.RoleCreationReviewDTO;
import com.rbac2.unified.api.request.vo.ApprovalOptionVO;
import com.rbac2.unified.api.request.vo.PermissionRequestVO;
import com.rbac2.unified.api.request.vo.PermissionSummaryVO;
import com.rbac2.unified.api.request.vo.RequestApplicationVO;
import com.rbac2.unified.api.request.vo.RequestGroupVO;
import com.rbac2.unified.api.request.vo.RequestInheritedRoleVO;
import com.rbac2.unified.api.request.vo.RequestablePermissionsVO;
import com.rbac2.unified.api.request.vo.RoleCreationDetailsVO;
import com.rbac2.unified.api.request.vo.RoleCreationRequestVO;
import com.rbac2.unified.api.role.RoleApiMapper;
import com.rbac2.unified.service.port.request.command.ReviewPermissionRequestCommand;
import com.rbac2.unified.service.port.request.command.ReviewRoleCreationCommand;
import com.rbac2.unified.service.port.request.command.SubmitPermissionRequestCommand;
import com.rbac2.unified.service.port.request.result.ApprovalOptionResult;
import com.rbac2.unified.service.port.request.result.PermissionRequestResult;
import com.rbac2.unified.service.port.request.result.PermissionSummaryResult;
import com.rbac2.unified.service.port.request.result.RequestApplicationResult;
import com.rbac2.unified.service.port.request.result.RequestGroupResult;
import com.rbac2.unified.service.port.request.result.RequestInheritedRoleResult;
import com.rbac2.unified.service.port.request.result.RequestablePermissionsResult;
import com.rbac2.unified.service.port.request.result.RoleCreationDetailsResult;
import com.rbac2.unified.service.port.request.result.RoleCreationRequestResult;
import java.util.List;
import java.util.function.Function;

/** 在 HTTP 接口模型与共用业务契约之间转换。 */
public final class RequestApiMapper {

  private RequestApiMapper() {}

  /** 将已校验的请求转换为SubmitPermissionRequest用例命令。 */
  public static SubmitPermissionRequestCommand toCommand(PermissionRequestDTO request) {
    return new SubmitPermissionRequestCommand(
        request.getPermissionId(),
        request.getReason());
  }

  /** 将已校验的请求转换为ReviewPermissionRequest用例命令。 */
  public static ReviewPermissionRequestCommand toCommand(PermissionReviewDTO request) {
    return new ReviewPermissionRequestCommand(
        request.decision(),
        request.roleId());
  }

  /** 将已校验的请求转换为ReviewRoleCreation用例命令。 */
  public static ReviewRoleCreationCommand toCommand(RoleCreationReviewDTO request) {
    return new ReviewRoleCreationCommand(
        request.decision(),
        RoleApiMapper.toCommand(request.role()));
  }

  /** 将ApprovalOption用例结果转换为 HTTP 响应。 */
  public static ApprovalOptionVO toVO(ApprovalOptionResult result) {
    if (result == null) {
      return null;
    }
    return new ApprovalOptionVO(
        RoleApiMapper.toVO(result.role()),
        result.selectable(),
        result.extraPermissionIds());
  }

  /** 将PermissionRequest用例结果转换为 HTTP 响应。 */
  public static PermissionRequestVO toVO(PermissionRequestResult result) {
    if (result == null) {
      return null;
    }
    return new PermissionRequestVO(
        result.id(),
        result.applicantUserId(),
        result.applicantName(),
        result.applicantDepartmentId(),
        toVO(result.permission()),
        result.reason(),
        result.status(),
        result.reviewerUserId(),
        result.approvedRoleId(),
        result.createdAt(),
        result.reviewedAt(),
        mapList(result.approvalRoles(), item -> toVO(item)));
  }

  /** 将PermissionSummary用例结果转换为 HTTP 响应。 */
  public static PermissionSummaryVO toVO(PermissionSummaryResult result) {
    if (result == null) {
      return null;
    }
    return new PermissionSummaryVO(
        result.id(),
        result.applicationId(),
        result.name(),
        result.code(),
        result.type(),
        result.parentId());
  }

  /** 将RequestablePermissions用例结果转换为 HTTP 响应。 */
  public static RequestablePermissionsVO toVO(RequestablePermissionsResult result) {
    if (result == null) {
      return null;
    }
    return new RequestablePermissionsVO(
        mapList(result.applications(), item -> toVO(item)));
  }

  /** 将RequestApplication用例结果转换为 HTTP 响应。 */
  public static RequestApplicationVO toVO(RequestApplicationResult result) {
    if (result == null) {
      return null;
    }
    return new RequestApplicationVO(
        result.id(),
        result.name(),
        result.code(),
        mapList(result.groups(), item -> toVO(item)));
  }

  /** 将RequestGroup用例结果转换为 HTTP 响应。 */
  public static RequestGroupVO toVO(RequestGroupResult result) {
    if (result == null) {
      return null;
    }
    return new RequestGroupVO(
        toVO(result.menu()),
        mapList(result.permissions(), item -> toVO(item)));
  }

  /** 将RequestInheritedRole用例结果转换为 HTTP 响应。 */
  public static RequestInheritedRoleVO toVO(RequestInheritedRoleResult result) {
    if (result == null) {
      return null;
    }
    return new RequestInheritedRoleVO(
        result.id(),
        result.name(),
        result.exists());
  }

  /** 将RoleCreationDetails用例结果转换为 HTTP 响应。 */
  public static RoleCreationDetailsVO toVO(RoleCreationDetailsResult result) {
    if (result == null) {
      return null;
    }
    return new RoleCreationDetailsVO(
        toVO(result.request()),
        mapList(result.effectivePermissions(), item -> RoleApiMapper.toVO(item)));
  }

  /** 将RoleCreationRequest用例结果转换为 HTTP 响应。 */
  public static RoleCreationRequestVO toVO(RoleCreationRequestResult result) {
    if (result == null) {
      return null;
    }
    return new RoleCreationRequestVO(
        result.id(),
        result.applicantUserId(),
        result.applicantName(),
        result.name(),
        result.description(),
        result.permissionIds(),
        mapList(result.inheritedRoles(), item -> toVO(item)),
        result.status(),
        result.reviewerUserId(),
        result.createdRoleId(),
        result.createdAt(),
        result.reviewedAt());
  }


  /** 映射列表中的对象并保留未提供的可选列表。 */
  private static <R, V> List<V> mapList(List<R> items, Function<R, V> mapper) {
    return items == null ? null : items.stream().map(mapper).toList();
  }

}
