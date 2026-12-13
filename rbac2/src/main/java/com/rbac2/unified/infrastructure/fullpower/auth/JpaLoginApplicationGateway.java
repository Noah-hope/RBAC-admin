package com.rbac2.unified.infrastructure.fullpower.auth;

import static com.rbac2.unified.infrastructure.persistence.entity.Permission.LOGIN_CODE;
import static com.rbac2.unified.infrastructure.persistence.entity.UserAccount.ACTIVE;

import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph;
import com.rbac2.unified.infrastructure.persistence.JpaAuthorizationGraph.Graph;
import com.rbac2.unified.infrastructure.persistence.entity.Permission;
import com.rbac2.unified.infrastructure.persistence.mapper.ApplicationMapper;
import com.rbac2.unified.service.fullpower.domain.gateway.LoginApplicationGateway;
import com.rbac2.unified.service.fullpower.domain.model.ApplicationAdmission.Application;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** 使用共享应用登记和有效授权图支持登录准入。 */
@Repository
@Profile("fullpower")
@RequiredArgsConstructor
public class JpaLoginApplicationGateway implements LoginApplicationGateway {
  private final ApplicationMapper applications;
  private final JpaAuthorizationGraph authorization;

  /** 按应用编码读取当前登记状态。 */
  @Override
  public Optional<Application> findByCode(String code) {
    return applications.findByCode(code).map(app -> new Application(app.getId(), ACTIVE.equals(app.getStatus())));
  }

  /** 从有效权限中提取固定登录权，包含继承获得的权限。 */
  @Override
  public Set<Long> allowedApplicationIds(List<Long> roleIds) {
    Graph graph = authorization.load();
    return graph.effective().sources(roleIds).keySet().stream().map(graph.permissions()::get)
        .filter(permission -> LOGIN_CODE.equals(permission.getCode()))
        .map(Permission::getApplicationId).collect(Collectors.toSet());
  }
}
