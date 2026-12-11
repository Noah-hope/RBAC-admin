package com.rbac2.unified.infrastructure.ddd;

import com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequestInheritance;
import com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequestPermission;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleCreationRequestInheritanceMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleCreationRequestMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleCreationRequestPermissionMapper;
import com.rbac2.unified.service.ddd.domain.request.ParentRoleSnapshot;
import com.rbac2.unified.service.ddd.domain.request.RequestStatus;
import com.rbac2.unified.service.ddd.domain.request.RoleCreationRequest;
import com.rbac2.unified.service.ddd.domain.request.RoleCreationRequestRepository;
import com.rbac2.unified.service.ddd.domain.shared.DomainPage;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toSet;

/**
 * 角色创建申请仓储的 JPA 实现：一个申请聚合对应 sys_role_create_request、
 * sys_role_create_request_permission、sys_role_create_request_inheritance 三张表。
 */
@Component
@Profile("ddd")
@RequiredArgsConstructor
public class RoleCreationRequestData implements RoleCreationRequestRepository {
  private final RoleCreationRequestMapper requests;
  private final RoleCreationRequestPermissionMapper permissions;
  private final RoleCreationRequestInheritanceMapper parents;

  /** 按 ID 读取申请聚合。 */
  public Optional<RoleCreationRequest> findById(long id) {
    return requests.findById(id).map(po -> toDomain(List.of(po)).getFirst());
  }

  /** 分页查询申请，按提交时间和 ID 倒序。 */
  public DomainPage<RoleCreationRequest> search(
      Long applicantUserId, RequestStatus status, int page, int pageSize) {
    Page<com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequest> found =
        requests.search(
            applicantUserId,
            status == null ? null : status.name(),
            PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
    return new DomainPage<>(toDomain(found.getContent()), found.getTotalElements());
  }

  /** 新申请连同直接权限和父角色快照一起插入；已有申请只回写状态和审核结果。 */
  public void save(RoleCreationRequest request) {
    boolean created = request.getId() == null;
    com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequest po =
        created ? new com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequest() : requests.findById(request.getId()).orElseThrow();
    po.setCreatedRoleId(request.getCreatedRoleId());
    po.setApplicantUserId(request.getApplicantUserId());
    po.setRoleDescription(request.getRoleDescription());
    po.setCreatedAt(request.getCreatedAt());
    po.setReviewedAt(request.getReviewedAt());
    po.setRoleName(request.getRoleName());
    po.setReviewerUserId(request.getReviewerUserId());
    po.setStatus(request.getStatus().name());
    requests.save(po);
    if (!created) return;
    request.assignId(po.getId());
    permissions.saveAll(
        request.getPermissionIds().stream()
            .map(id -> {
              RoleCreationRequestPermission row = new RoleCreationRequestPermission();
              row.setRequestId(po.getId());
              row.setPermissionId(id);
              return row;
            })
            .toList());
    parents.saveAll(
        request.getParentRoles().stream()
            .map(p -> {
              RoleCreationRequestInheritance row = new RoleCreationRequestInheritance();
              row.setRequestId(po.getId());
              row.setInheritedRoleId(p.roleId());
              row.setInheritedRoleName(p.name());
              return row;
            })
            .toList());
  }

  /** 批量重建申请聚合：按申请 ID 一次查出直接权限和父角色快照。 */
  private List<RoleCreationRequest> toDomain(Collection<com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequest> pos) {
    List<Long> ids = pos.stream().map(com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequest::getId).toList();
    Map<Long, Set<Long>> direct =
        permissions.findByRequestIdInOrderByPermissionId(ids).stream()
            .collect(
                groupingBy(
                    RoleCreationRequestPermission::getRequestId,
                    mapping(RoleCreationRequestPermission::getPermissionId, toSet())));
    Map<Long, List<ParentRoleSnapshot>> snapshots =
        parents.findByRequestIdInOrderByInheritedRoleId(ids).stream()
            .collect(
                groupingBy(
                    RoleCreationRequestInheritance::getRequestId,
                    mapping(
                        link ->
                            new ParentRoleSnapshot(
                                link.getInheritedRoleId(), link.getInheritedRoleName()),
                        toList())));
    return pos.stream()
        .map(
            po ->
                new RoleCreationRequest(
                    po.getId(),
                    po.getApplicantUserId(),
                    po.getRoleName(),
                    po.getRoleDescription(),
                    direct.getOrDefault(po.getId(), Set.of()),
                    snapshots.getOrDefault(po.getId(), List.of()),
                    RequestStatus.valueOf(po.getStatus()),
                    po.getReviewerUserId(),
                    po.getCreatedRoleId(),
                    po.getCreatedAt(),
                    po.getReviewedAt()))
        .toList();
  }
}
