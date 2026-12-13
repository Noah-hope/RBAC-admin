package com.rbac2.unified.service.ddd.domain.repository;

import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.PermissionRequest;
import com.rbac2.unified.service.ddd.domain.model.RequestStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** PermissionRequest 聚合及其领域视图的仓储端口。 */
public interface PermissionRequestRepository {
  /** 按 ID 读取申请。 */
  Optional<PermissionRequest> findById(long id);

  /** 判断申请人是否已有该权限的待审核申请。 */
  boolean existsPending(long applicantUserId, long permissionId);

  /** 分页查询本人的申请，按提交时间和 ID 倒序。 */
  DomainPage<PermissionRequest> findByApplicant(
      long applicantUserId, RequestStatus status, int page, int pageSize);

  /** 分页查询待审核范围内的申请，按提交时间和 ID 倒序；部门为 null 表示不限部门。 */
  DomainPage<PermissionRequest> findForReview(
      Set<Long> applicantDepartmentIds, RequestStatus status, int page, int pageSize);

  /** 查询指定申请人的全部待审核申请。 */
  List<PermissionRequest> findPendingByApplicants(Collection<Long> applicantUserIds);

  /** 新申请插入并回填 ID；已有申请整体回写，由事务提交时统一更新。 */
  void save(PermissionRequest request);

  /** 只回写申请状态；修改托管实体，由事务提交时统一更新。 */
  void saveStatuses(Collection<PermissionRequest> changed);
}
