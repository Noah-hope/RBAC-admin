package com.rbac2.unified.service.port.department.command;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 新增部门的业务命令；名称和上级与 {@link Department} 同名。
 *
 * <p>上级部门必须显式提交（顶层部门提交 null），因此用构造器绑定并声明 required，
 * 缺少该字段时返回请求不合法。
 */
@Getter
@AllArgsConstructor
public final class CreateDepartmentCommand {
  private String name;
  private Long parentId;
}
