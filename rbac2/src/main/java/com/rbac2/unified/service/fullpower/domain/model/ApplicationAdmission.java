package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.APPLICATION_DISABLED;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.APPLICATION_LOGIN_FORBIDDEN;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;

import com.rbac2.unified.service.fullpower.domain.gateway.LoginApplicationGateway;
import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;

/** 检查登录请求中的应用及当前用户的有效登录权限。 */
@RequiredArgsConstructor
public final class ApplicationAdmission {
  private final LoginApplicationGateway applications;

  /** 先确定所有应用已登记，再依请求顺序检查状态和登录权。 */
  public void require(List<String> systems, List<Long> directRoles) {
    if (new HashSet<>(systems).size() != systems.size()) {
      throw invalidSelection();
    }
    List<Application> selected = systems.stream()
        .map(code -> applications.findByCode(code).orElseThrow(this::invalidSelection))
        .toList();
    Set<Long> allowed = applications.allowedApplicationIds(directRoles);
    for (Application app : selected) {
      if (!app.active()) {
        throw new ManagementFailure(APPLICATION_DISABLED, "该应用已停用。");
      }
      if (!allowed.contains(app.id())) {
        throw new ManagementFailure(APPLICATION_LOGIN_FORBIDDEN, "当前账号没有该应用的登录权。");
      }
    }
  }

  private ManagementFailure invalidSelection() {
    return new ManagementFailure(INVALID_REQUEST, "请选择已登记的应用。");
  }

  /** 已登记应用的登录配置。 */
  public record Application(long id, boolean active) {}
}
