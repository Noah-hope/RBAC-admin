package com.rbac2.unified.infrastructure.fullpower.request;

import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph;
import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph.Graph;
import com.rbac2.unified.infrastructure.persistence.entity.PermissionRequest;
import com.rbac2.unified.infrastructure.persistence.entity.UserAccount;
import com.rbac2.unified.infrastructure.persistence.entity.UserRole;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionRequestMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.UserRoleMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.service.fullpower.domain.gateway.PendingPermissionRequests;
import com.rbac2.unified.service.fullpower.domain.model.PermissionSettlement.Pending;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** 以共享权限图读取用户权限，并持久化申请状态。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaPendingPermissionRequests implements PendingPermissionRequests {
  private final PermissionRequestMapper requests;
  private final UserMapper users;
  private final UserRoleMapper roles;
  private final JpaAuthorizationGraph graph;
  private final AuthorizationIntegrity integrity;

  /** 批量查找受影响用户的待审核申请。 */
  @Override
  public List<Pending> findPending(Collection<Long> userIds) {
    return requests.findByStatusAndApplicantUserIdIn(PermissionRequest.PENDING, userIds).stream()
        .map(row -> new Pending(row.getId(), row.getApplicantUserId(), row.getPermissionId())).toList();
  }

  /** 计算启用用户由直接与继承角色获得的权限。 */
  @Override
  public Map<Long, Set<Long>> effectivePermissions(Collection<Long> userIds) {
    Graph snapshot = graph.load();
    Map<Long, List<Long>> assignments = roles.findByUserIdIn(userIds).stream()
        .collect(Collectors.groupingBy(UserRole::getUserId, Collectors.mapping(UserRole::getRoleId, Collectors.toList())));
    Map<Long, Set<Long>> available = new HashMap<>();
    for (UserAccount user : users.findAllById(userIds)) {
      if (UserAccount.ACTIVE.equals(user.getStatus()) && user.getDeletedAt() == null) {
        List<Long> direct = assignments.getOrDefault(user.getId(), List.of());
        integrity.verifyUser(user, direct);
        available.put(user.getId(), snapshot.effective().sources(direct).keySet());
      }
    }
    return available;
  }

  /** 更新被自然满足的请求。 */
  @Override
  public void satisfy(List<Long> ids) {
    requests.findAllById(ids).forEach(row -> row.setStatus(PermissionRequest.SATISFIED));
  }
}
