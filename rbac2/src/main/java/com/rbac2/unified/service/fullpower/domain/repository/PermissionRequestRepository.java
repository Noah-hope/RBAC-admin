package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.App;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.Applicant;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.Selection;
import com.rbac2.unified.service.fullpower.domain.model.RequestStatus;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** 权限申请、审核结果和授权持久化端口。 */
public interface PermissionRequestRepository {

  /** 读取申请。 */
  Optional<PermissionRequest> find(long id);

  /** 查询本人申请、全局审核或部门范围审核。 */
  Selection search(Long applicant, Set<Long> departments, String status, int page, int size);

  /** 批量读取受保护的申请人资料。 */
  Map<Long, Applicant> applicants(List<Long> ids);

  /** 返回构建目录所需的应用。 */
  List<App> applications();

  /** 查询同一用户、权限的待审核申请。 */
  boolean pendingExists(long applicant, long permission);

  /** 保存待审核申请。 */
  PermissionRequest submit(PermissionRequest request);

  /** 修改申请状态及可选审核结果。 */
  PermissionRequest finish(long id, RequestStatus status, Long reviewer, Long approvedRole);

  /** 为申请人分配选定角色，并维护完整性签名。 */
  void assignRole(long applicant, long roleId);
}
