package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.infrastructure.persistence.UniqueConstraints;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.service.ddd.domain.model.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.ResourceStatus;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

/** 业务应用仓储的 JPA 实现：一个应用对应 sys_application 的一行。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class BusinessApplicationData implements BusinessApplicationRepository {

  /** 应用名称唯一约束名，与 V1__init_rbac1.sql 一致。 */
  private static final String NAME_CONSTRAINT = "uq_application_name";

  /** 应用编码唯一约束名，与 V1__init_rbac1.sql 一致。 */
  private static final String CODE_CONSTRAINT = "uq_application_code";

  private final ApplicationMapper applications;
  private final com.rbac2.unified.infrastructure.persistence.mapper.ResourceReferenceMapper references;

  /** 按应用编码查找应用。 */
  public Optional<BusinessApplication> findByCode(String code) {
    return applications.findByCode(code).map(BusinessApplicationData::toDomain);
  }

  /** 按 ID 查找应用。 */
  public Optional<BusinessApplication> findById(long id) {
    return applications.findById(id).map(BusinessApplicationData::toDomain);
  }

  /** 按 ID 升序读取全部应用。 */
  public List<BusinessApplication> findAll() {
    return applications.findAll(Sort.by("id")).stream()
        .map(BusinessApplicationData::toDomain)
        .toList();
  }

  /** 按 ID 升序分页查询应用，页码从 1 开始。 */
  public DomainPage<BusinessApplication> findPage(int page, int pageSize) {
    Page<com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication> found =
        applications.findAll(PageRequest.of(page - 1, pageSize, Sort.by("id")));
    return new DomainPage<>(
        found.getContent().stream().map(BusinessApplicationData::toDomain).toList(),
        found.getTotalElements());
  }

  /**
   * 映射到数据行后保存应用，新应用回填 ID；名称或编码重复时就地翻译为业务错误。
   *
   * <p>改名时 UPDATE 在事务提交时才执行，因此用 saveAndFlush 在当前方法内触发约束检查。
   */
  public void save(BusinessApplication application) {
    com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication po =
        application.getId() == null
            ? new com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication()
            : applications.findById(application.getId()).orElseThrow();
    po.setCode(application.getCode());
    po.setName(application.getName());
    po.setStatus(application.getStatus().name());
    try {
      applications.saveAndFlush(po);
    } catch (DataIntegrityViolationException error) {
      if (UniqueConstraints.violated(error, NAME_CONSTRAINT)) {
        throw new ManagementFailure(ManagementFailure.Reason.DUPLICATE, "该应用名称已存在。");
      }
      if (UniqueConstraints.violated(error, CODE_CONSTRAINT)) {
        throw new ManagementFailure(
            ManagementFailure.Reason.DUPLICATE, UniqueConstraints.GENERIC_DUPLICATE);
      }
      throw error;
    }
    if (application.getId() == null) {
      application.assignId(po.getId());
    }
  }

  /** 清理应用角色码后删除应用。 */
  @Override
  public void delete(BusinessApplication application) {
    references.removeRoleCodes(application.getId());
    applications.deleteById(application.getId());
  }

  /** 持久化对象 → 应用聚合。 */
  private static BusinessApplication toDomain(com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication po) {
    return new BusinessApplication(po.getId(), po.getCode(), po.getName(), po.isRoleCodesEnabled(), ResourceStatus.valueOf(po.getStatus()));
  }
}
