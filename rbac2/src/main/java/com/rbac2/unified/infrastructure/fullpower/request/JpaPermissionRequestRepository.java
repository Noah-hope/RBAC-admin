package com.rbac2.unified.infrastructure.fullpower.request;

import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionRequestMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.infrastructure.security.DataProtection;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.App;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.Applicant;
import com.rbac2.unified.service.fullpower.domain.model.PermissionRequest.Selection;
import com.rbac2.unified.service.fullpower.domain.model.RequestStatus;
import com.rbac2.unified.service.fullpower.domain.repository.PermissionRequestRepository;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

/** 持久化权限申请和批准后增量分配的角色。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaPermissionRequestRepository implements PermissionRequestRepository {
  private final PermissionRequestMapper requests;
  private final UserMapper users;
  private final UserRoleMapper roles;
  private final ApplicationMapper applications;
  private final AuthorizationIntegrity integrity;
  private final DataProtection protection;

  /** 读取完整申请状态。 */
  @Override
  public Optional<PermissionRequest> find(long id) {
    return requests.findById(id).map(this::view);
  }

  /** 复用按申请人、按部门或全局的分页查询。 */
  @Override
  public Selection search(Long applicant, Set<Long> departments, String status, int page, int size) {
    PageRequest paging = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    Page<com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest> result;
    if (applicant != null) {
      result = requests.searchByApplicant(applicant, status, paging);
    } else if (departments != null) {
      result = requests.searchInDepartments(departments, status, paging);
    } else {
      result = requests.searchAll(status, paging);
    }
    return new Selection(result.stream().map(this::view).toList(), result.getTotalElements());
  }

  /** 读取当前申请人姓名与部门。 */
  @Override
  public Map<Long, Applicant> applicants(List<Long> ids) {
    return users.findAllById(ids).stream().collect(Collectors.toMap(UserAccount::getId,
        user -> new Applicant(protection.name(user), user.getDepartmentId())));
  }

  /** 按 ID 顺序加载应用目录。 */
  @Override
  public List<App> applications() {
    return applications.findAll(Sort.by("id")).stream()
        .map(app -> new App(app.getId(), app.getName(), app.getCode())).toList();
  }

  /** 查询尚未处理的同权限申请。 */
  @Override
  public boolean pendingExists(long applicant, long permission) {
    return requests.existsByApplicantUserIdAndPermissionIdAndStatus(applicant, permission, com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest.PENDING);
  }

  /** 保存初始申请状态及时间。 */
  @Override
  public PermissionRequest submit(PermissionRequest request) {
    com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest row = new com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest();
    row.setApplicantUserId(request.applicantUserId());
    row.setPermissionId(request.permissionId());
    row.setReason(request.reason());
    row.setStatus(request.status().name());
    row.setCreatedAt(request.createdAt());
    return view(requests.save(row));
  }

  /** 更新处理结果。 */
  @Override
  public PermissionRequest finish(long id, RequestStatus status, Long reviewer, Long approvedRole) {
    com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest row = requests.findById(id).orElseThrow();
    row.setStatus(status.name());
    if (reviewer != null) {
      row.setReviewerUserId(reviewer);
      row.setReviewedAt(LocalDateTime.now(ZoneOffset.UTC));
      row.setApprovedRoleId(approvedRole);
    }
    return view(row);
  }

  /** 验证原角色集合，再添加关联并维护签名。 */
  @Override
  public void assignRole(long applicant, long roleId) {
    UserAccount user = users.findById(applicant).orElseThrow();
    integrity.verifyUser(user);
    UserRole assignment = new UserRole();
    assignment.setUserId(applicant);
    assignment.setRoleId(roleId);
    roles.save(assignment);
    integrity.signUser(user);
  }

  private PermissionRequest view(com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest row) {
    return PermissionRequest.restore(row.getId(), row.getApplicantUserId(), row.getPermissionId(), row.getReason(),
        RequestStatus.valueOf(row.getStatus()), row.getReviewerUserId(), row.getApprovedRoleId(), row.getCreatedAt(),
        row.getReviewedAt(), null);
  }
}
