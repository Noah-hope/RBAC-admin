package com.rbac2.unified.service.port.app;

import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import java.util.List;

/** 【GRASP 13.9 防止变化】三套 MVC 实现通过同一契约管理权限中心及各业务应用。内部查重和保存方式的差异不影响调用方。 */
public interface ApplicationUseCase {

  /** 一次返回全部接入应用，包含已停用的应用。 */
  List<ApplicationResult> listApplications();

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
