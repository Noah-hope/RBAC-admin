package com.rbac2.unified.infrastructure.fullpower.request;

import com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequest;
import com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequestInheritance;
import com.rbac2.unified.infrastructure.persistence.entity.RoleCreationRequestPermission;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleCreationRequestInheritanceMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleCreationRequestMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleCreationRequestPermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.fullpower.domain.request.RoleRequestRepository;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

/** 复用角色创建申请及其父角色、权限快照表。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaRoleRequestRepository implements RoleRequestRepository {
  private final RoleCreationRequestMapper requests;
  private final RoleCreationRequestPermissionMapper permissions;
  private final RoleCreationRequestInheritanceMapper parents;
  private final UserMapper users;
  private final DataProtection protection;

  /** 写入主记录和申请时的角色配置。 */
  @Override
  public Request submit(long applicant, String name, String description, List<Long> permissionIds,
                        List<Parent> selectedParents) {
    RoleCreationRequest row = new RoleCreationRequest();
    row.setApplicantUserId(applicant);
    row.setRoleName(name);
    row.setRoleDescription(description);
    row.setStatus(RoleCreationRequest.PENDING);
    row.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
    long id = requests.save(row).getId();
    permissions.saveAll(permissionIds.stream().map(permission -> {
      RoleCreationRequestPermission link = new RoleCreationRequestPermission();
      link.setRequestId(id);
      link.setPermissionId(permission);
      return link;
    }).toList());
    parents.saveAll(selectedParents.stream().map(parent -> {
      RoleCreationRequestInheritance link = new RoleCreationRequestInheritance();
      link.setRequestId(id);
      link.setInheritedRoleId(parent.id());
      link.setInheritedRoleName(parent.name());
      return link;
    }).toList());
    return results(List.of(row)).getFirst();
  }

  /** 读取一个完整申请。 */
  @Override
  public Optional<Request> find(long id) {
    return requests.findById(id).map(row -> results(List.of(row)).getFirst());
  }

  /** 分页并批量装配快照。 */
  @Override
  public Selection search(Long applicant, String status, int page, int size) {
    Page<RoleCreationRequest> rows = requests.search(applicant, status,
        PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
    return new Selection(results(rows.getContent()), rows.getTotalElements());
  }

  /** 写入审核人与处理时间，批准时关联新角色。 */
  @Override
  public Request finish(long id, long reviewer, String status, Long createdRoleId) {
    RoleCreationRequest row = requests.findById(id).orElseThrow();
    row.setReviewerUserId(reviewer);
    row.setStatus(status);
    row.setCreatedRoleId(createdRoleId);
    row.setReviewedAt(LocalDateTime.now(ZoneOffset.UTC));
    return results(List.of(row)).getFirst();
  }

  private List<Request> results(List<RoleCreationRequest> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    List<Long> ids = rows.stream().map(RoleCreationRequest::getId).toList();
    Map<Long, List<Long>> grants = permissions.findByRequestIdInOrderByPermissionId(ids).stream()
        .collect(Collectors.groupingBy(RoleCreationRequestPermission::getRequestId,
            Collectors.mapping(RoleCreationRequestPermission::getPermissionId, Collectors.toList())));
    Map<Long, List<Parent>> inherited = parents.findByRequestIdInOrderByInheritedRoleId(ids).stream()
        .collect(Collectors.groupingBy(RoleCreationRequestInheritance::getRequestId,
            Collectors.mapping(link -> new Parent(link.getInheritedRoleId(), link.getInheritedRoleName()),
                Collectors.toList())));
    Map<Long, String> names = users.findAllById(rows.stream().map(RoleCreationRequest::getApplicantUserId)
        .distinct().toList()).stream().collect(Collectors.toMap(user -> user.getId(), protection::name));
    return rows.stream().map(row -> new Request(row.getId(), row.getApplicantUserId(),
        names.get(row.getApplicantUserId()), row.getRoleName(), row.getRoleDescription(),
        grants.getOrDefault(row.getId(), List.of()), inherited.getOrDefault(row.getId(), List.of()),
        row.getStatus(), row.getReviewerUserId(), row.getCreatedRoleId(), row.getCreatedAt().toInstant(ZoneOffset.UTC),
        row.getReviewedAt() == null ? null : row.getReviewedAt().toInstant(ZoneOffset.UTC))).toList();
  }
}
