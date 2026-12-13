package com.rbac2.unified.service.ddd.application.app;

import static com.rbac2.unified.service.ddd.domain.shared.DomainException.Reason.NOT_FOUND;

import com.rbac2.unified.service.ddd.application.auth.Operator;
import com.rbac2.unified.service.ddd.application.constraint.ConstraintApplicationService;
import com.rbac2.unified.service.ddd.application.shared.OperationRecorder;
import com.rbac2.unified.service.ddd.application.shared.OperationTarget;
import com.rbac2.unified.service.ddd.domain.app.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.app.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.permission.PermissionDefinition;
import com.rbac2.unified.service.ddd.domain.permission.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.shared.DomainException;
import com.rbac2.unified.service.ddd.domain.shared.DomainPage;
import com.rbac2.unified.service.ddd.domain.shared.ResourceStatus;
import com.rbac2.unified.service.port.app.result.ApplicationResult;
import com.rbac2.unified.service.port.shared.result.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 应用服务：业务应用的查询、登记和改名，仅限总管理员。
 *
 * <p>只负责编排：检查操作者身份、读取应用、调用应用聚合的业务方法、保存、写全局操作记录。
 * 编码生成和改名规则在 {@link BusinessApplication}，名称和编码重复由仓储翻译。
 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class BusinessApplicationService {

  private final BusinessApplicationRepository applications;
  private final PermissionRepository permissions;
  private final OperationRecorder recorder;
  private final ConstraintApplicationService constraints;

  /** 按 ID 升序分页查询应用。 */
  @Transactional(readOnly = true)
  public PageResult<ApplicationResult> list(Operator operator, int page, int pageSize) {
    operator.requireTotalAdmin();
    DomainPage<BusinessApplication> found = applications.findPage(page, pageSize);
    return new PageResult<>(
        found.items().stream().map(BusinessApplicationService::applicationResult).toList(), page, pageSize, found.total());
  }

  /** 登记应用，未填写编码时由应用聚合生成，写入全局操作记录。 */
  @Transactional
  public ApplicationResult create(Operator operator, String name, String code) {
    operator.requireTotalAdmin();
    BusinessApplication application = BusinessApplication.register(name, code);
    applications.save(application);
    permissions.save(PermissionDefinition.loginFor(application.getId()));
    recorder.recordGlobal(
        operator,
        "新增应用",
        "登记应用「" + application.getName() + "」",
        OperationTarget.application(application));
    return applicationResult(application);
  }

  /** 修改应用名称，编码不变；名称有实际变化才写操作记录。 */
  @Transactional
  public ApplicationResult rename(Operator operator, long applicationId, String name, ResourceStatus status) {
    operator.requireTotalAdmin();
    constraints.lockChanges();
    BusinessApplication application =
        applications
            .findById(applicationId)
            .orElseThrow(() -> new DomainException(NOT_FOUND, "应用不存在。"));
    String oldName = application.getName();
    boolean renamed = application.rename(name);
    boolean statusChanged = application.changeStatus(status);
    if (statusChanged || renamed) {
      applications.save(application);
      if (statusChanged) {
        constraints.validate(operator, false);
      }
      recorder.recordGlobal(
          operator,
          statusChanged ? "修改应用状态" : "修改应用",
          statusChanged ? status.name() : "名称从「" + oldName + "」改为「" + name + "」",
          OperationTarget.application(application));
    }
    return applicationResult(application);
  }

  /** 由应用聚合逐字段转换。 */
  private static ApplicationResult applicationResult(BusinessApplication application) {
    return new ApplicationResult(application.getId(), application.getName(), application.getCode(), application.getStatus().name());
  }
}
