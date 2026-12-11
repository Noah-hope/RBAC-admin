package com.rbac2.unified.infrastructure.persistence.mapper;

import com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

/** sys_role_create_request 表的数据访问接口；列表的组合筛选条件由 Service 用 Specification 拼装。 */
public interface RoleCreationRequestMapper
    extends JpaRepository<RoleCreationRequest, Long>,
        JpaSpecificationExecutor<RoleCreationRequest> {

  /** 分页查询申请；申请人或状态为 null 时不按该条件筛选，排序由分页参数决定。 */
  @Query(
      """
      select request from RoleCreationRequest request
      where (:applicantUserId is null or request.applicantUserId = :applicantUserId)
        and (:status is null or request.status = :status)
      """)
  Page<RoleCreationRequest> search(Long applicantUserId, String status, Pageable pageable);
}
