package com.rbac2.unified.service.structured.auth;

import com.rbac2.unified.infrastructure.persistence.entity.DepartmentEntity;
import com.rbac2.unified.infrastructure.persistence.entity.UserEntity;
import com.rbac2.unified.infrastructure.persistence.repository.DepartmentJpaRepository;
import com.rbac2.unified.infrastructure.persistence.repository.UserJpaRepository;
import com.rbac2.unified.infrastructure.security.ProtectedData;
import com.rbac2.unified.service.port.auth.IdentityDirectoryUseCase;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentUsersQuery;
import com.rbac2.unified.service.port.auth.query.ListIdentityDepartmentsQuery;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentResult;
import com.rbac2.unified.service.port.auth.result.IdentityDepartmentUserResult;
import com.rbac2.unified.service.port.auth.result.IdentityUserResult;
import com.rbac2.unified.service.port.common.Authorization;
import com.rbac2.unified.service.port.common.PageResult;
import com.rbac2.unified.service.port.error.BusinessException;
import com.rbac2.unified.service.structured.common.StructuredPages;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 为接入应用提供部门与用户目录。 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "structured", matchIfMissing = true)
public class StructuredIdentityDirectoryService implements IdentityDirectoryUseCase {
  private final Authorization authorization;
  private final DepartmentJpaRepository departments;
  private final UserJpaRepository users;
  private final ProtectedData protection;

  @Override
  public PageResult<IdentityDepartmentResult> listIdentityDepartments(ListIdentityDepartmentsQuery query) {
    if (!authorization.canAccessApi("listIdentityDepartments")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    List<DepartmentEntity> all = departments.findAll();
    Set<Long> parents = all.stream().map(DepartmentEntity::getParentId).collect(Collectors.toSet());
    List<IdentityDepartmentResult> items = all.stream()
        .filter(d -> Objects.equals(d.getParentId(), query.parentId()))
        .filter(d -> StructuredPages.matches(query.keyword(), d.getName(), d.getId().toString()))
        .sorted(Comparator.comparing(DepartmentEntity::getId))
        .map(d -> new IdentityDepartmentResult(d.getId(), d.getId().toString(), d.getName(),
            d.getParentId(), parents.contains(d.getId()))).toList();
    return StructuredPages.page(items, query.page(), query.pageSize());
  }

  @Override
  public PageResult<IdentityDepartmentUserResult> listIdentityDepartmentUsers(Long departmentId, ListIdentityDepartmentUsersQuery query) {
    if (!authorization.canAccessApi("listIdentityDepartmentUsers")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    DepartmentEntity department = departments.findById(departmentId)
        .orElseThrow(() -> BusinessException.notFound("部门不存在"));
    List<IdentityDepartmentUserResult> items = users.findByDepartmentIdInOrderByIdAsc(List.of(departmentId)).stream()
        .map(this::identityOf)
        .filter(user -> StructuredPages.matches(query.keyword(), user.name(), user.no()))
        .map(user -> new IdentityDepartmentUserResult(user.userId(), user.no(), user.name(),
            departmentId, department.getName())).toList();
    return StructuredPages.page(items, query.page(), query.pageSize());
  }

  @Override
  public IdentityUserResult lookupIdentityUser(Long userId) {
    if (!authorization.canAccessApi("lookupIdentityUser")) {
      throw BusinessException.forbidden("无权执行该操作");
    }
    return identityOf(users.findById(userId).orElseThrow(() -> BusinessException.notFound("用户不存在")));
  }

  private IdentityUserResult identityOf(UserEntity user) {
    protection.verify(user.getProfileMac(), protection.profile(user));
    return new IdentityUserResult(user.getId().toString(), user.getUsername(), protection.decrypt(user.getNameCiphertext()));
  }
}
