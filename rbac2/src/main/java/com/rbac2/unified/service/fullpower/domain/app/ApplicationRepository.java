package com.rbac2.unified.service.fullpower.domain.app;

import java.util.List;
import java.util.Optional;

/** 应用及其权限配置的持久化端口。 */
public interface ApplicationRepository {
  record State(Long id, String name, String code, String status) {}

  record Listing(List<State> applications, long total) {}

  record Permission(Long id, String name, String code, String type, Long parentId, String status) {}

  record Route(long id, String operationId, String method, String path, List<Long> permissionIds) {}

  Listing list(int page, int pageSize);

  Optional<State> find(long id);

  State save(State state);

  List<Permission> permissions(long app);

  Permission savePermission(long app, Permission permission);

  List<Route> routes(long permission);

  boolean containsRoutes(long app, List<Long> ids);

  void replaceRoutes(long permission, List<Long> ids);

  void grantToTotalAdministrator(long permission);
}
