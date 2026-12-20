package com.rbac2.unified.api.department;

import com.rbac2.unified.api.department.dto.ConfigureDepartmentDTO;
import com.rbac2.unified.api.department.vo.DepartmentVO;
import com.rbac2.unified.service.port.department.command.ConfigureDepartmentCommand;
import com.rbac2.unified.service.port.department.result.DepartmentResult;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 部门模块的请求与响应映射。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DepartmentApiMapper {

  /** 将请求转换为部门配置命令。 */
  public static ConfigureDepartmentCommand toCommand(ConfigureDepartmentDTO input) {
    return new ConfigureDepartmentCommand(
        input.name(), input.parentId());
  }

  /** 将用例结果转换为响应。 */
  public static DepartmentVO toVO(DepartmentResult result) {
    return new DepartmentVO(
        result.id(),
        result.name(),
        result.parentId());
  }
}
