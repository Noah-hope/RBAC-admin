package com.rbac2.unified.service.fullpower.domain.user;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** 管理账户的资料、直属角色及会话持久化端口。 */
public interface ManagedUserRepository {
  record UserProfile(Long id, String username, String name, String phone, long departmentId, String status) {}

  record Assignment(long id, String name, String type) {}

  List<UserProfile> inDepartments(Set<Long> departmentIds);

  Optional<UserProfile> find(long id);

  Optional<UserProfile> lock(long id);

  Map<Long, List<Assignment>> assignments(List<Long> userIds);

  UserProfile create(UserProfile profile, String passwordHash);

  void save(UserProfile profile);

  void setDepartmentAdministrator(long id, boolean enabled);

  void revokeSessions(long id);
}
