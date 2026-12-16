package com.rbac2.unified.service.port.app;

import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.query.ListApplicationsQuery;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.common.ResourceStatus;

/** 接入应用管理（含权限管理系统自身及业务应用）。 */
public interface ApplicationUseCase {

  /** 按关键字和状态分页查询接入应用。 */
  PageResult<ApplicationResult> listApplications(ListApplicationsQuery query);

  /** 应用编码全局唯一，创建后不可修改。 */
  ApplicationResult createApplication(CreateApplicationCommand command);

  /** 查询单个接入应用详情。 */
  ApplicationResult getApplication(Long applicationId);

  /** 仅修改应用名称，保留原有应用编码。 */
  ApplicationResult updateApplication(Long applicationId, String name);

  /** 删除前须确保该应用下无任何权限和 API。 */
  void deleteApplication(Long applicationId);

  /** 应用停用后禁止登录该应用，其下权限随之失效。 */
  ApplicationResult changeApplicationStatus(Long applicationId, ResourceStatus status);
}
