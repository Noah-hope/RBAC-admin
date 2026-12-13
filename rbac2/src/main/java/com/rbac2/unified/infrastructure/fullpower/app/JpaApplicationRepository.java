package com.rbac2.unified.infrastructure.fullpower.app;

import com.rbac2.unified.infrastructure.persistence.UniqueConstraints;
import com.rbac2.unified.infrastructure.persistence.entity.Api;
import com.rbac2.unified.infrastructure.persistence.entity.ApiPermission;
import com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.RolePermission;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiPermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RolePermissionMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.service.fullpower.domain.app.ApplicationRepository;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.DUPLICATE;

/** 使用共享 JPA 映射保存应用及其权限目录。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaApplicationRepository implements ApplicationRepository {
  private final ApplicationMapper applications;
  private final PermissionMapper permissions;
  private final ApiMapper apis;
  private final ApiPermissionMapper links;
  private final RoleMapper roles;
  private final RolePermissionMapper grants;
  private final AuthorizationIntegrity integrity;

  @Override
  public Listing list(int page, int pageSize) {
    Page<BusinessApplication> result = applications.findAll(PageRequest.of(page - 1, pageSize, Sort.by("id")));
    return new Listing(result.stream().map(this::state).toList(), result.getTotalElements());
  }

  @Override
  public Optional<State> find(long id) {
    return applications.findById(id).map(this::state);
  }

  @Override
  public State save(State state) {
    BusinessApplication row = state.id() == null ? new BusinessApplication()
        : applications.findById(state.id()).orElseThrow();
    row.setName(state.name());
    row.setCode(state.code());
    row.setStatus(state.status());
    try {
      return state(applications.saveAndFlush(row));
    } catch (DataIntegrityViolationException error) {
      if (UniqueConstraints.violated(error, "uq_application_name")) {
        throw new ManagementFailure(DUPLICATE, "该应用名称已存在。");
      }
      if (UniqueConstraints.violated(error, "uq_application_code")) {
        throw new ManagementFailure(DUPLICATE, UniqueConstraints.GENERIC_DUPLICATE);
      }
      throw error;
    }
  }

  @Override
  public List<Permission> permissions(long app) {
    return permissions.findByApplicationIdOrderByIdAsc(app).stream().map(this::permission).toList();
  }

  @Override
  public Permission savePermission(long app, Permission state) {
    com.rbac2.unified.infrastructure.persistence.entity.Permission row = state.id() == null
        ? new com.rbac2.unified.infrastructure.persistence.entity.Permission() : permissions.findById(state.id()).orElseThrow();
    row.setApplicationId(app);
    row.setName(state.name());
    row.setCode(state.code());
    row.setType(state.type());
    row.setParentId(state.parentId());
    row.setStatus(state.status());
    try {
      return permission(permissions.saveAndFlush(row));
    } catch (DataIntegrityViolationException error) {
      if (UniqueConstraints.violated(error, "uq_permission_application_code")) {
        throw new ManagementFailure(DUPLICATE, "该应用内已存在相同的权限标识。");
      }
      throw error;
    }
  }

  @Override
  public List<Route> routes(long permission) {
    List<Long> ids = links.findByPermissionId(permission).stream().map(ApiPermission::getApiId).toList();
    Map<Long, List<Long>> byApi = links.findByApiIdIn(ids).stream().collect(Collectors.groupingBy(
        ApiPermission::getApiId, Collectors.mapping(ApiPermission::getPermissionId, Collectors.toList())));
    return apis.findAllById(ids).stream().sorted(Comparator.comparing(Api::getId))
        .map(row -> new Route(row.getId(), row.getOperationId(), row.getHttpMethod(), row.getPath(),
            byApi.get(row.getId()).stream().sorted().toList())).toList();
  }

  @Override
  public boolean containsRoutes(long app, List<Long> ids) {
    return apis.findAllById(ids).stream().filter(api -> api.getApplicationId().equals(app)).count() == ids.size();
  }

  @Override
  public void replaceRoutes(long permission, List<Long> ids) {
    List<ApiPermission> current = links.findByPermissionId(permission);
    Set<Long> existing = current.stream().map(ApiPermission::getApiId).collect(Collectors.toSet());
    links.deleteAll(current.stream().filter(link -> !ids.contains(link.getApiId())).toList());
    links.saveAll(ids.stream().filter(id -> !existing.contains(id)).map(id -> {
      ApiPermission link = new ApiPermission();
      link.setApiId(id);
      link.setPermissionId(permission);
      return link;
    }).toList());
  }

  @Override
  public void grantToTotalAdministrator(long permission) {
    Role role = roles.findByRoleType(Role.TOTAL_ADMIN);
    integrity.verifyRole(role, grants.findByRoleIdOrderByPermissionIdAsc(role.getId()).stream()
        .map(RolePermission::getPermissionId).toList());
    RolePermission grant = new RolePermission();
    grant.setRoleId(role.getId());
    grant.setPermissionId(permission);
    grants.save(grant);
    integrity.signRole(role);
  }

  private State state(BusinessApplication row) {
    return new State(row.getId(), row.getName(), row.getCode(), row.getStatus());
  }

  private Permission permission(com.rbac2.unified.infrastructure.persistence.entity.Permission row) {
    return new Permission(row.getId(), row.getName(), row.getCode(), row.getType(), row.getParentId(), row.getStatus());
  }
}
