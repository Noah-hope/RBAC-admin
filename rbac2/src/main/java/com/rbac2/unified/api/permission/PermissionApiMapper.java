package com.rbac2.unified.api.permission;

import com.rbac2.unified.api.api.ApiApiMapper;
import com.rbac2.unified.api.department.DepartmentApiMapper;
import com.rbac2.unified.api.permission.dto.PermissionCreateDTO;
import com.rbac2.unified.api.permission.dto.PermissionUpdateDTO;
import com.rbac2.unified.api.permission.vo.AuthorizationVO;
import com.rbac2.unified.api.permission.vo.CatalogApplicationVO;
import com.rbac2.unified.api.permission.vo.MenuNodeVO;
import com.rbac2.unified.api.permission.vo.MyApplicationPermissionsVO;
import com.rbac2.unified.api.permission.vo.MyMenuVO;
import com.rbac2.unified.api.permission.vo.MyPermissionRefVO;
import com.rbac2.unified.api.permission.vo.MyPermissionsVO;
import com.rbac2.unified.api.permission.vo.PermissionCatalogVO;
import com.rbac2.unified.api.permission.vo.PermissionRefVO;
import com.rbac2.unified.api.permission.vo.PermissionSummaryVO;
import com.rbac2.unified.api.permission.vo.PermissionVO;
import com.rbac2.unified.api.shared.SharedApiMapper;
import com.rbac2.unified.service.port.auth.result.ApplicationAccessResult;
import com.rbac2.unified.service.port.permission.command.CreatePermissionCommand;
import com.rbac2.unified.service.port.permission.command.UpdatePermissionCommand;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.permission.result.CatalogApplicationResult;
import com.rbac2.unified.service.port.permission.result.MenuNodeResult;
import com.rbac2.unified.service.port.permission.result.MyApplicationPermissionsResult;
import com.rbac2.unified.service.port.permission.result.MyMenuResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionRefResult;
import com.rbac2.unified.service.port.permission.result.MyPermissionsResult;
import com.rbac2.unified.service.port.permission.result.PermissionCatalogResult;
import com.rbac2.unified.service.port.permission.result.PermissionRefResult;
import com.rbac2.unified.service.port.permission.result.PermissionResult;
import com.rbac2.unified.service.port.permission.result.PermissionSummaryResult;
import java.util.List;
import java.util.function.Function;

/** 在 HTTP 接口模型与共用业务契约之间转换。 */
public final class PermissionApiMapper {

  private PermissionApiMapper() {}

  /** 将已校验的请求转换为CreatePermission用例命令。 */
  public static CreatePermissionCommand toCommand(PermissionCreateDTO request) {
    return new CreatePermissionCommand(
        request.getName(),
        request.getCode(),
        request.getType(),
        request.getParentId(),
        request.getApiIds());
  }

  /** 将已校验的请求转换为UpdatePermission用例命令。 */
  public static UpdatePermissionCommand toCommand(PermissionUpdateDTO request) {
    return new UpdatePermissionCommand(
        request.getStatus(),
        request.getApiIds(),
        request.getName(),
        request.getCode());
  }

  /** 将Authorization用例结果转换为 HTTP 响应。 */
  public static AuthorizationVO toVO(AuthorizationResult result) {
    if (result == null) {
      return null;
    }
    return new AuthorizationVO(
        mapList(result.roles(), item -> toVO(item)),
        mapList(result.applications(), item -> toVO(item)));
  }

  /** 将AssignedRole用例结果转换为 HTTP 响应。 */
  public static AuthorizationVO.AssignedRole toVO(AuthorizationResult.AssignedRole result) {
    if (result == null) {
      return null;
    }
    return new AuthorizationVO.AssignedRole(
        result.id(),
        result.name(),
        result.directAssigned(),
        result.inherited(),
        result.inheritanceEffective(),
        result.effective());
  }

  /** 将Application用例结果转换为 HTTP 响应。 */
  public static AuthorizationVO.Application toVO(AuthorizationResult.Application result) {
    if (result == null) {
      return null;
    }
    return new AuthorizationVO.Application(
        result.applicationId(),
        result.applicationCode(),
        result.applicationName(),
        mapList(result.permissions(), item -> toVO(item)));
  }

  /** 将Grant用例结果转换为 HTTP 响应。 */
  public static AuthorizationVO.Grant toVO(AuthorizationResult.Grant result) {
    if (result == null) {
      return null;
    }
    return new AuthorizationVO.Grant(
        result.id(),
        result.name(),
        result.code(),
        result.type(),
        result.parentId(),
        result.effective(),
        mapList(result.directSourceRoles(), SharedApiMapper::toVO),
        mapList(result.inheritedSourceRoles(), SharedApiMapper::toVO),
        result.accountDefault(),
        mapList(result.apis(), item -> toVO(item)));
  }

  /** 将Endpoint用例结果转换为 HTTP 响应。 */
  public static AuthorizationVO.Endpoint toVO(AuthorizationResult.Endpoint result) {
    if (result == null) {
      return null;
    }
    return new AuthorizationVO.Endpoint(
        result.kind(),
        result.operationId(),
        result.httpMethod(),
        result.path(),
        result.apiId());
  }

  /** 将UserDetails用例结果转换为 HTTP 响应。 */
  public static AuthorizationVO.UserDetails toVO(AuthorizationResult.UserDetails result) {
    if (result == null) {
      return null;
    }
    return new AuthorizationVO.UserDetails(
        toVO(result.user()),
        toVO(result.authorization()));
  }

  /** 将User用例结果转换为 HTTP 响应。 */
  public static AuthorizationVO.User toVO(AuthorizationResult.User result) {
    if (result == null) {
      return null;
    }
    return new AuthorizationVO.User(
        result.id(),
        result.username(),
        result.name(),
        DepartmentApiMapper.toVO(result.department()),
        result.status());
  }

  /**
   * 将应用访问预览转换为 HTTP 响应。
   *
   * @param result 应用登录权与接口授权结果
   * @return 应用访问预览响应
   */
  public static AuthorizationVO.Access toVO(ApplicationAccessResult result) {
    if (result == null) {
      return null;
    }
    return new AuthorizationVO.Access(
        result.applicationCode(),
        result.loginAllowed(),
        SharedApiMapper.toVO(result.apiOptions(), item -> toVO(item)),
        result.operationId(),
        result.apiAllowed());
  }

  /**
   * 将登记接口转换为前端可选项。
   *
   * @param result 接口标识和 HTTP 方法
   * @return 接口选项
   */
  public static AuthorizationVO.ApiOption toVO(ApplicationAccessResult.ApiOption result) {
    if (result == null) {
      return null;
    }
    return new AuthorizationVO.ApiOption(
        result.operationId(),
        result.httpMethod());
  }

  /** 将CatalogApplication用例结果转换为 HTTP 响应。 */
  public static CatalogApplicationVO toVO(CatalogApplicationResult result) {
    if (result == null) {
      return null;
    }
    return new CatalogApplicationVO(
        result.id(),
        result.name(),
        result.code(),
        mapList(result.permissions(), PermissionApiMapper::toVO));
  }

  /** 将MenuNode用例结果转换为 HTTP 响应。 */
  public static MenuNodeVO toVO(MenuNodeResult result) {
    if (result == null) {
      return null;
    }
    return new MenuNodeVO(
        result.id(),
        result.name(),
        result.code(),
        mapList(result.buttons(), item -> toVO(item)),
        result.status(),
        result.available());
  }

  /** 将MyApplicationPermissions用例结果转换为 HTTP 响应。 */
  public static MyApplicationPermissionsVO toVO(MyApplicationPermissionsResult result) {
    if (result == null) {
      return null;
    }
    return new MyApplicationPermissionsVO(
        result.applicationId(),
        result.applicationName(),
        result.applicationCode(),
        mapList(result.menus(), item -> toVO(item)));
  }

  /** 将MyMenu用例结果转换为 HTTP 响应。 */
  public static MyMenuVO toVO(MyMenuResult result) {
    if (result == null) {
      return null;
    }
    return new MyMenuVO(
        result.id(),
        result.name(),
        result.code(),
        mapList(result.sourceRoles(), SharedApiMapper::toVO),
        mapList(result.buttons(), item -> toVO(item)));
  }

  /** 将MyPermissionRef用例结果转换为 HTTP 响应。 */
  public static MyPermissionRefVO toVO(MyPermissionRefResult result) {
    if (result == null) {
      return null;
    }
    return new MyPermissionRefVO(
        result.id(),
        result.name(),
        result.code(),
        mapList(result.sourceRoles(), SharedApiMapper::toVO));
  }

  /** 将MyPermissions用例结果转换为 HTTP 响应。 */
  public static MyPermissionsVO toVO(MyPermissionsResult result) {
    if (result == null) {
      return null;
    }
    return new MyPermissionsVO(
        mapList(result.businessRoles(), SharedApiMapper::toVO),
        mapList(result.applications(), item -> toVO(item)),
        toVO(result.authorization()));
  }

  /** 将PermissionCatalog用例结果转换为 HTTP 响应。 */
  public static PermissionCatalogVO toVO(PermissionCatalogResult result) {
    if (result == null) {
      return null;
    }
    return new PermissionCatalogVO(
        mapList(result.applications(), item -> toVO(item)));
  }

  /** 将PermissionRef用例结果转换为 HTTP 响应。 */
  public static PermissionRefVO toVO(PermissionRefResult result) {
    if (result == null) {
      return null;
    }
    return new PermissionRefVO(
        result.id(),
        result.name(),
        result.code(),
        result.status(),
        result.available());
  }

  /** 将Permission用例结果转换为 HTTP 响应。 */
  public static PermissionVO toVO(PermissionResult result) {
    if (result == null) {
      return null;
    }
    return new PermissionVO(
        result.id(),
        result.applicationId(),
        result.name(),
        result.code(),
        result.type(),
        result.parentId(),
        mapList(result.apis(), item -> ApiApiMapper.toVO(item)),
        result.status(),
        result.available(),
        toVO(result.loginEndpoint()));
  }


  /** 映射列表中的对象并保留未提供的可选列表。 */
  private static <R, V> List<V> mapList(List<R> items, Function<R, V> mapper) {
    return items == null ? null : items.stream().map(mapper).toList();
  }

  /** 将权限目录和申请共用的权限摘要映射为响应。 */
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
}
