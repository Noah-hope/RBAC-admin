package com.rbac2.unified.service.fullpower.application.app;

import com.rbac2.unified.service.fullpower.domain.collaboration.BusinessApplicationDependencies;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.port.app.command.CreateApplicationCommand;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.error.BusinessException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 登记、加载和查询接入应用。 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class BusinessApplicationCatalogService {

  private final BusinessApplicationDependencies dependencies;

  /** 查询应用详情，向调用方返回只读结果。 */
  public ApplicationResult getApplication(Long applicationId) {
    return toResult(load(applicationId));
  }

  /** 加载应用并装配协作者。 */
  public BusinessApplication load(Long applicationId) {
    return dependencies.applications().findById(applicationId)
        .orElseThrow(() -> BusinessException.notFound("应用不存在"))
        .attach(dependencies);
  }

  /** 以唯一编码登记应用，登录权限由管理员另行配置。 */
  public BusinessApplication createApplication(CreateApplicationCommand command) {
    if (dependencies.applications().findByCode(command.code()).isPresent()) {
      throw BusinessException.conflict("应用编码已存在");
    }
    return BusinessApplication.register(command.code(), command.name()).attach(dependencies).save();
  }

  /** 列出全部接入应用。 */
  public List<ApplicationResult> listApplications() {
    return dependencies.applications().findAll().stream().map(this::toResult).toList();
  }

  /** 映射接入应用资料。 */
  public ApplicationResult toResult(BusinessApplication app) {
    return new ApplicationResult(app.getId(), app.getStatus(), app.getName(), app.getCode());
  }
}
