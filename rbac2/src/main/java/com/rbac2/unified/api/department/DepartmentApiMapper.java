package com.rbac2.unified.api.department;

import com.rbac2.unified.api.department.dto.DepartmentDTO;
import com.rbac2.unified.api.department.dto.DepartmentUpdateDTO;
import com.rbac2.unified.api.department.vo.DepartmentNodeVO;
import com.rbac2.unified.api.department.vo.DepartmentRefVO;
import com.rbac2.unified.api.department.vo.DepartmentTreeVO;
import com.rbac2.unified.api.department.vo.DepartmentVO;
import com.rbac2.unified.service.port.department.command.CreateDepartmentCommand;
import com.rbac2.unified.service.port.department.command.UpdateDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentNodeResult;
import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import com.rbac2.unified.service.port.department.result.DepartmentTreeResult;
import java.util.List;
import java.util.function.Function;

/** 在 HTTP 接口模型与共用业务契约之间转换。 */
public final class DepartmentApiMapper {

  private DepartmentApiMapper() {}

  /** 将已校验的请求转换为CreateDepartment用例命令。 */
  public static CreateDepartmentCommand toCommand(DepartmentDTO request) {
    return new CreateDepartmentCommand(
        request.getName(),
        request.getParentId());
  }

  /** 将已校验的请求转换为UpdateDepartment用例命令。 */
  public static UpdateDepartmentCommand toCommand(DepartmentUpdateDTO request) {
    return new UpdateDepartmentCommand(
        request.getName(),
        request.getParentId(),
        request.isParentProvided());
  }

  /** 将DepartmentNode用例结果转换为 HTTP 响应。 */
  public static DepartmentNodeVO toVO(DepartmentNodeResult result) {
    if (result == null) {
      return null;
    }
    return new DepartmentNodeVO(
        result.id(),
        result.name(),
        result.parentId(),
        mapList(result.children(), item -> toVO(item)));
  }

  /** 将DepartmentRef用例结果转换为 HTTP 响应。 */
  public static DepartmentRefVO toVO(DepartmentRefResult result) {
    if (result == null) {
      return null;
    }
    return new DepartmentRefVO(
        result.id(),
        result.name());
  }

  /** 将DepartmentTree用例结果转换为 HTTP 响应。 */
  public static DepartmentTreeVO toVO(DepartmentTreeResult result) {
    if (result == null) {
      return null;
    }
    return new DepartmentTreeVO(
        mapList(result.departments(), item -> toVO(item)));
  }

  /** 将Department用例结果转换为 HTTP 响应。 */
  public static DepartmentVO toVO(DepartmentResult result) {
    if (result == null) {
      return null;
    }
    return new DepartmentVO(
        result.id(),
        result.name(),
        result.parentId());
  }


  /** 映射列表中的对象并保留未提供的可选列表。 */
  private static <R, V> List<V> mapList(List<R> items, Function<R, V> mapper) {
    return items == null ? null : items.stream().map(mapper).toList();
  }

}
