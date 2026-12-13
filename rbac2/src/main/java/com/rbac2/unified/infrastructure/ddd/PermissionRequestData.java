package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.infrastructure.persistence.mapper.PermissionRequestMapper;
import com.rbac2.unified.service.ddd.domain.request.PermissionRequest;
import com.rbac2.unified.service.ddd.domain.request.PermissionRequestRepository;
import com.rbac2.unified.service.ddd.domain.request.RequestStatus;
import com.rbac2.unified.service.ddd.domain.shared.DomainPage;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

/** 权限申请仓储的 JPA 实现：读写 sys_permission_request。 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class PermissionRequestData implements PermissionRequestRepository {
  private final PermissionRequestMapper requests;

  /** 按 ID 读取申请。 */
  public Optional<PermissionRequest> findById(long id) {
    return requests.findById(id).map(PermissionRequestData::toDomain);
  }

  /** 判断申请人是否已有该权限的待审核申请。 */
  public boolean existsPending(long applicantUserId, long permissionId) {
    return requests.existsByApplicantUserIdAndPermissionIdAndStatus(
        applicantUserId, permissionId, RequestStatus.PENDING.name());
  }

  /** 分页查询本人的申请，按提交时间和 ID 倒序。 */
  public DomainPage<PermissionRequest> findByApplicant(
      long applicantUserId, RequestStatus status, int page, int pageSize) {
    return toPage(requests.searchByApplicant(applicantUserId, name(status), newestFirst(page, pageSize)));
  }

  /** 分页查询待审核范围内的申请，按提交时间和 ID 倒序；部门为 null 表示不限部门。 */
  public DomainPage<PermissionRequest> findForReview(
      Set<Long> applicantDepartmentIds, RequestStatus status, int page, int pageSize) {
    Pageable pageable = newestFirst(page, pageSize);
    return toPage(
        applicantDepartmentIds == null
            ? requests.searchAll(name(status), pageable)
            : requests.searchInDepartments(applicantDepartmentIds, name(status), pageable));
  }

  /** 查询指定申请人的全部待审核申请。 */
  public List<PermissionRequest> findPendingByApplicants(Collection<Long> applicantUserIds) {
    return requests
        .findByStatusAndApplicantUserIdIn(RequestStatus.PENDING.name(), applicantUserIds)
        .stream()
        .map(PermissionRequestData::toDomain)
        .toList();
  }

  /** 新申请插入并回填 ID；已有申请整体回写，由事务提交时统一更新。 */
  public void save(PermissionRequest request) {
    com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest po =
        request.getId() == null
            ? new com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest()
            : requests.findById(request.getId()).orElseThrow();
    po.setApprovedRoleId(request.getApprovedRoleId());
    po.setReason(request.getReason());
    po.setReviewedAt(request.getReviewedAt());
    po.setCreatedAt(request.getCreatedAt());
    po.setPermissionId(request.getPermissionId());
    po.setApplicantUserId(request.getApplicantUserId());
    po.setReviewerUserId(request.getReviewerUserId());
    po.setStatus(request.getStatus().name());
    requests.save(po);
    if (request.getId() == null) {
      request.assignId(po.getId());
    }
  }

  /** 只回写申请状态；修改托管实体，由事务提交时统一更新。 */
  public void saveStatuses(Collection<PermissionRequest> changed) {
    Map<Long, PermissionRequest> byId =
        changed.stream()
            .collect(Collectors.toMap(PermissionRequest::getId, Function.identity()));
    requests
        .findAllById(byId.keySet())
        .forEach(po -> po.setStatus(byId.get(po.getId()).getStatus().name()));
  }

  /** 列表排序与 rbac1-structured 相同：提交时间倒序，同一时间按 ID 倒序。 */
  private static Pageable newestFirst(int page, int pageSize) {
    return PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
  }

  /** 状态筛选条件，null 表示不筛选。 */
  private static String name(RequestStatus status) {
    return status == null ? null : status.name();
  }

  /** Spring Data 分页 → 领域分页。 */
  private static DomainPage<PermissionRequest> toPage(Page<com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest> found) {
    return new DomainPage<>(
        found.getContent().stream().map(PermissionRequestData::toDomain).toList(),
        found.getTotalElements());
  }

  /** 持久化对象 → 领域对象。 */
  private static PermissionRequest toDomain(com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest po) {
    return new PermissionRequest(
        po.getId(),
        po.getApplicantUserId(),
        po.getPermissionId(),
        po.getReason(),
        RequestStatus.valueOf(po.getStatus()),
        po.getReviewerUserId(),
        po.getApprovedRoleId(),
        po.getCreatedAt(),
        po.getReviewedAt());
  }
}
