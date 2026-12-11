package com.rbac2.unified.infrastructure.persistence.mapper;

import java.util.Collection;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** 删除资源前检查关联和历史申请，并清理应用级角色码。 */
@Repository
@RequiredArgsConstructor
public class ResourceReferenceMapper {
  private final NamedParameterJdbcTemplate jdbc;

  /** 用户是否仍保有角色或待审批申请。 */
  public boolean userReferenced(long id) {
    return exists("select count(*) from sys_user_role where user_id = :id", Map.of("id", id))
        || exists("select count(*) from sys_permission_request where applicant_user_id = :id and status = 'PENDING'",
            Map.of("id", id))
        || exists("select count(*) from sys_role_create_request where applicant_user_id = :id and status = 'PENDING'",
            Map.of("id", id));
  }

  /** 直接授予、约束或申请记录均阻止删除权限。 */
  public boolean permissionsReferenced(Collection<Long> ids) {
    if (ids.isEmpty()) {
      return false;
    }
    Map<String, Object> parameters = Map.of("ids", ids);
    return exists("select count(*) from sys_role_permission where permission_id in (:ids)", parameters)
        || exists("select count(*) from sys_constraint_member where permission_id in (:ids)", parameters)
        || exists("select count(*) from sys_permission_request where permission_id in (:ids)", parameters)
        || exists("select count(*) from sys_role_create_request_permission where permission_id in (:ids)", parameters);
  }

  /** 删除随应用登记的角色码资料。 */
  public void removeRoleCodes(long applicationId) {
    jdbc.update("delete from sys_application_role_code where application_id = :id", Map.of("id", applicationId));
  }

  private boolean exists(String sql, Map<String, ?> parameters) {
    Long count = jdbc.queryForObject(sql, parameters, Long.class);
    return count != null && count > 0;
  }
}
