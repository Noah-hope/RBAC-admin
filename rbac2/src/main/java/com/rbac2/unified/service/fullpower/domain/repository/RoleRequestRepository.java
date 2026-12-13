package com.rbac2.unified.service.fullpower.domain.repository;

import com.rbac2.unified.service.fullpower.domain.model.RequestStatus;
import com.rbac2.unified.service.fullpower.domain.model.RoleCreationRequest;
import com.rbac2.unified.service.fullpower.domain.model.RoleCreationRequest.Selection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 角色创建申请及原始继承配置的存取端口。 */
public interface RoleRequestRepository {

  /** 保存待新建角色及父角色快照。 */
  RoleCreationRequest submit(RoleCreationRequest request);

  /** 按 ID 查找申请。 */
  Optional<RoleCreationRequest> find(long id);

  /** 分页查询指定申请人或全部申请。 */
  Selection search(Long applicant, String status, int page, int size);

  /** 写入审核结果，保留原始申请配置。 */
  RoleCreationRequest finish(long id, long reviewer, RequestStatus status, Long createdRoleId);

  /** 批量读取本页申请人姓名。 */
  Map<Long, String> applicantNames(List<Long> ids);
}
