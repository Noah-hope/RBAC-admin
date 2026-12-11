package com.rbac2.unified.service.fullpower.domain.request;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 角色创建申请及原始继承配置的存取端口。 */
public interface RoleRequestRepository {
  /** 申请时的父角色快照，当前配置可以独立变化。 */
  record Parent(long id, String name) {}

  /** 共用的申请状态与审核结果。 */
  record Request(long id, long applicant, String applicantName, String name, String description,
                 List<Long> permissionIds, List<Parent> parents, String status, Long reviewer,
                 Long createdRoleId, Instant createdAt, Instant reviewedAt) {}

  /** 匹配的申请及总量。 */
  record Selection(List<Request> items, long total) {}

  /** 保存待新建角色及父角色快照。 */
  Request submit(long applicant, String name, String description, List<Long> permissions, List<Parent> parents);

  /** 按 ID 查找申请。 */
  Optional<Request> find(long id);

  /** 分页查询指定申请人或全部申请。 */
  Selection search(Long applicant, String status, int page, int size);

  /** 写入审核结果，保留原始申请配置。 */
  Request finish(long id, long reviewer, String status, Long createdRoleId);
}
