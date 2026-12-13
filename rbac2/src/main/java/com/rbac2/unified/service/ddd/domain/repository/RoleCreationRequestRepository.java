package com.rbac2.unified.service.ddd.domain.repository;

import com.rbac2.unified.service.ddd.domain.model.DomainPage;
import com.rbac2.unified.service.ddd.domain.model.RequestStatus;
import com.rbac2.unified.service.ddd.domain.model.RoleCreationRequest;
import java.util.Optional;

/** RoleCreationRequest 聚合及其领域视图的仓储端口。 */
public interface RoleCreationRequestRepository {
  /** 按 ID 读取申请聚合。 */
  Optional<RoleCreationRequest> findById(long id);

  /** 分页查询申请，按提交时间和 ID 倒序。 */
  DomainPage<RoleCreationRequest> search(
      Long applicantUserId, RequestStatus status, int page, int pageSize);

  /** 新申请连同直接权限和父角色快照一起插入；已有申请只回写状态和审核结果。 */
  void save(RoleCreationRequest request);
}
