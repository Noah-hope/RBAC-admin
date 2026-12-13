package com.rbac2.unified.infrastructure.persistence.mapper;

import com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

/** sys_permission_request 表的数据访问接口；列表的组合筛选条件由 Service 用 Specification 拼装。 */
public interface PermissionRequestMapper
    extends JpaRepository<PermissionRequest, Long>, JpaSpecificationExecutor<PermissionRequest> {

  /**
   * 判断用户对同一权限是否已有指定状态的申请，用于阻止重复提交待审核申请。
   *
   * @param user 申请人 ID
   * @param permission 权限 ID
   * @param status 申请状态
   * @return 已存在时为 true
   */
  boolean existsByApplicantUserIdAndPermissionIdAndStatus(
      long user, long permission, String status);

  /**
   * 查询一批用户处于指定状态的申请；用户权限变化后据此把已满足的待审核申请自动结束。
   *
   * @param status 申请状态
   * @param userIds 申请人 ID
   * @return 匹配的申请
   */
  List<PermissionRequest> findByStatusAndApplicantUserIdIn(
      String status, Collection<Long> userIds);

  /** 分页查询本人的申请；status 为 null 时不按状态筛选，排序由分页参数决定。 */
  @Query(
      """
      select request from PermissionRequest request
      where request.applicantUserId = :applicantUserId
        and (:status is null or request.status = :status)
      """)
  Page<PermissionRequest> searchByApplicant(
      long applicantUserId, String status, Pageable pageable);

  /** 分页查询全部申请；status 为 null 时不按状态筛选。 */
  @Query(
      """
      select request from PermissionRequest request
      where (:status is null or request.status = :status)
      """)
  Page<PermissionRequest> searchAll(String status, Pageable pageable);

  /** 分页查询申请人当前属于指定部门的申请；status 为 null 时不按状态筛选。 */
  @Query(
      """
      select request from PermissionRequest request
      where request.applicantUserId in
            (select account.id from UserAccount account where account.departmentId in :departmentIds)
        and (:status is null or request.status = :status)
      """)
  Page<PermissionRequest> searchInDepartments(
      Collection<Long> departmentIds, String status, Pageable pageable);
}
