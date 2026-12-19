package com.rbac2.unified.service.fullpower.application.app;

import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.port.app.ApplicationUseCase;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.common.ResourceStatus;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 接入应用用例的事务入口。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class FullPowerBusinessApplicationService implements ApplicationUseCase {

  private final BusinessApplicationCatalogService catalog;

  /** 列出全部接入应用。 */
  @Override
  public List<ApplicationResult> listApplications() {
    return catalog.listApplications();
  }

  /** 查询应用详情。 */
  @Override
  public ApplicationResult getApplication(Long id) {
    return catalog.getApplication(id);
  }

  /** 按唯一编码登记应用，登录权限由管理员另行配置。 */
  @Override
  @Transactional
  public ApplicationResult createApplication(CreateApplicationCommand command) {
    return catalog.toResult(catalog.createApplication(command));
  }

  /** 修改应用名称，保留接入编码。 */
  @Override
  @Transactional
  public ApplicationResult updateApplication(Long id, String name) {
    BusinessApplication application = catalog.load(id);
    return catalog.toResult(application.update(name));
  }

  /** 在同一事务中校验启停后的角色权限。 */
  @Override
  @Transactional
  public ApplicationResult changeApplicationStatus(Long id, ResourceStatus status) {
    return catalog.toResult(catalog.load(id).changeStatus(status));
  }

  /** 删除无权限和接口的应用，同时清除它的全部会话。 */
  @Override
  @Transactional
  public void deleteApplication(Long id) {
    catalog.load(id).delete();
  }
}
