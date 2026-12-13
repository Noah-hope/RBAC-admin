package com.rbac2.unified.infrastructure.fullpower.app;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.DUPLICATE;

import com.rbac2.unified.infrastructure.persistence.UniqueConstraints;
import com.rbac2.unified.infrastructure.persistence.entity.Api;
import com.rbac2.unified.infrastructure.persistence.entity.ApiPermission;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.entity.Role;
import com.rbac2.unified.infrastructure.persistence.entity.RolePermission;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApiPermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.PermissionMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RoleMapper;
import com.rbac2.unified.infrastructure.persistence.mapper.RolePermissionMapper;
import com.rbac2.unified.infrastructure.security.AuthorizationIntegrity;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication;
import com.rbac2.unified.service.fullpower.domain.model.BusinessApplication.Route;
import com.rbac2.unified.service.fullpower.domain.model.DomainPage;
import com.rbac2.unified.service.fullpower.domain.model.PermissionDefinition;
import com.rbac2.unified.service.fullpower.domain.model.PermissionType;
import com.rbac2.unified.service.fullpower.domain.model.ResourceStatus;
import com.rbac2.unified.service.fullpower.domain.repository.ApplicationRepository;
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

  /** 按标识升序分页加载应用。 */
  @Override
  public DomainPage<BusinessApplication> list(int page, int pageSize) {
    Page<com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication> result = applications.findAll(PageRequest.of(page - 1, pageSize, Sort.by("id")));
    return new DomainPage<>(result.stream().map(this::state).toList(), result.getTotalElements());
  }

  /** 按标识还原应用。 */
  @Override
  public Optional<BusinessApplication> find(long id) {
    return applications.findById(id).map(this::state);
  }

  /** 保存应用资料和角色码配置。 */
  @Override
  public BusinessApplication save(BusinessApplication state) {
    com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication row = state.id() == null ? new com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication()
        : applications.findById(state.id()).orElseThrow();
    row.setName(state.name());
    row.setCode(state.code());
    row.setRoleCodesEnabled(state.roleCodesEnabled());
    row.setStatus(state.status().name());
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

  /** 一次读取应用权限和接口关联。 */
  @Override
  public List<PermissionDefinition> permissions(long app) {
    List<Permission> rows = permissions.findByApplicationIdOrderByIdAsc(app);
    Map<Long, Set<Long>> routes = links.findByPermissionIdIn(rows.stream().map(Permission::getId).toList())
        .stream().collect(Collectors.groupingBy(ApiPermission::getPermissionId,
            Collectors.mapping(ApiPermission::getApiId, Collectors.toSet())));
    return rows.stream().map(row -> permission(row, routes.getOrDefault(row.getId(), Set.of()))).toList();
  }

  /** 保存权限基本资料。 */
  @Override
  public PermissionDefinition savePermission(PermissionDefinition state) {
    com.rbac2.unified.infrastructure.persistence.entity.Permission row = state.id() == null
        ? new com.rbac2.unified.infrastructure.persistence.entity.Permission() : permissions.findById(state.id()).orElseThrow();
    row.setApplicationId(state.applicationId());
    row.setName(state.name());
    row.setCode(state.code());
    row.setType(state.type().name());
    row.setParentId(state.parentId());
    row.setStatus(state.status().name());
    try {
      return permission(permissions.saveAndFlush(row), state.apiIds());
    } catch (DataIntegrityViolationException error) {
      if (UniqueConstraints.violated(error, "uq_permission_application_code")) {
        throw new ManagementFailure(DUPLICATE, "该应用内已存在相同的权限标识。");
      }
      throw error;
    }
  }

  /** 加载关联接口及其全部权限。 */
  @Override
  public List<Route> routes(long permission) {
    List<Long> ids = links.findByPermissionId(permission).stream().map(ApiPermission::getApiId).toList();
    Map<Long, List<Long>> byApi = links.findByApiIdIn(ids).stream().collect(Collectors.groupingBy(
        ApiPermission::getApiId, Collectors.mapping(ApiPermission::getPermissionId, Collectors.toList())));
    return apis.findAllById(ids).stream().sorted(Comparator.comparing(Api::getId))
        .map(row -> new Route(row.getId(), row.getOperationId(), row.getHttpMethod(), row.getPath(),
            byApi.get(row.getId()).stream().sorted().toList())).toList();
  }

  /** 核对接口是否全部属于指定应用。 */
  @Override
  public boolean containsRoutes(long app, List<Long> ids) {
    return apis.findAllById(ids).stream().filter(api -> api.getApplicationId().equals(app)).count() == ids.size();
  }

  /** 按差异更新权限与接口的关联。 */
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

  /** 为总管理员补齐权限中心新增权限。 */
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

  private BusinessApplication state(com.rbac2.unified.infrastructure.persistence.entity.BusinessApplication row) {
    return BusinessApplication.restore(row.getId(), row.getCode(), row.getName(), row.isRoleCodesEnabled(),
        ResourceStatus.valueOf(row.getStatus()), null);
  }

  private PermissionDefinition permission(com.rbac2.unified.infrastructure.persistence.entity.Permission row, Set<Long> apiIds) {
    return PermissionDefinition.restore(row.getId(), row.getApplicationId(), row.getParentId(), row.getName(),
        row.getCode(), PermissionType.valueOf(row.getType()), ResourceStatus.valueOf(row.getStatus()), apiIds, null);
  }
}
