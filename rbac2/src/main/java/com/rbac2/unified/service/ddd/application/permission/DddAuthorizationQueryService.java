package com.rbac2.unified.service.ddd.application.permission;

import com.rbac2.unified.service.ddd.application.role.RoleResultMapper;
import com.rbac2.unified.service.ddd.domain.model.Api;
import com.rbac2.unified.service.ddd.domain.model.Department;
import com.rbac2.unified.service.ddd.domain.model.PermissionDefinition;
import com.rbac2.unified.service.ddd.domain.model.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.model.User;
import com.rbac2.unified.service.ddd.domain.repository.ApiRepository;
import com.rbac2.unified.service.ddd.domain.repository.BusinessApplicationRepository;
import com.rbac2.unified.service.ddd.domain.repository.DepartmentRepository;
import com.rbac2.unified.service.ddd.domain.repository.PermissionRepository;
import com.rbac2.unified.service.ddd.domain.repository.RoleRepository;
import com.rbac2.unified.service.ddd.domain.repository.UserRepository;
import com.rbac2.unified.service.port.department.result.DepartmentRefResult;
import com.rbac2.unified.service.port.permission.AuthorizationQueryUseCase;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult;
import com.rbac2.unified.service.port.permission.result.AuthorizationResult.UserDetails;
import com.rbac2.unified.service.shared.ManagementFailure;
import com.rbac2.unified.service.shared.SessionUser;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 根据领域授权关系组装用户和角色的授权详情。 */
@Service
@Profile("ddd")
@RequiredArgsConstructor
public class DddAuthorizationQueryService implements AuthorizationQueryUseCase {
  private final RoleResultMapper roleMapper;
  private final UserRepository users;
  private final DepartmentRepository departments;
  private final RoleRepository roles;
  private final PermissionRepository permissions;
  private final BusinessApplicationRepository applications;
  private final ApiRepository apis;

  /** 只允许管理员查询管理范围内的用户。 */
  @Override
  @Transactional(readOnly = true)
  public UserDetails user(SessionUser actor, long userId) {
    actor.requireAdministrator();
    User user = requireUser(userId);
    if (user.getDepartmentId() == null) {
      throw new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "用户不存在。");
    }
    Department department = departments.loadTree().requireManagedDepartment(actor, user.getDepartmentId());
    return new UserDetails(new AuthorizationResult.User(userId, user.getUsername(), user.getName(),
        new DepartmentRefResult(department.getId(), department.getName()), user.getStatus().name()), details(user));
  }

  /** 管理员可查看失效授权，仅为可见应用加载接口绑定。 */
  private AuthorizationResult details(User user) {
    RoleHierarchy hierarchy = roles.loadHierarchy();
    RoleHierarchy.Authorization authorization = hierarchy.userAuthorization(
        user, permissions.loadCatalog(), applications.findAll(), true);
    Map<Long, List<PermissionDefinition>> definitionsByApp = new HashMap<>();
    Map<Long, List<Api>> apisByApp = new HashMap<>();
    for (RoleHierarchy.ApplicationGrants group : authorization.applications()) {
      long appId = group.application().getId();
      definitionsByApp.put(appId, permissions.findByApplication(appId));
      apisByApp.put(appId, apis.findByApplication(appId));
    }
    return roleMapper.toAuthorizationResult(hierarchy, authorization, definitionsByApp, apisByApp);
  }

  /** 将用户缺失转换为统一的查询错误。 */
  private User requireUser(long id) {
    return users.findById(id).orElseThrow(() -> new ManagementFailure(ManagementFailure.Reason.NOT_FOUND, "用户不存在。"));
  }
}
