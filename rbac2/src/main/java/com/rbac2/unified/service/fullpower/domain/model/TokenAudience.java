package com.rbac2.unified.service.fullpower.domain.model;

import static com.rbac2.unified.service.shared.ManagementFailure.Reason.APPLICATION_MISMATCH;
import static com.rbac2.unified.service.shared.ManagementFailure.Reason.INVALID_REQUEST;

import com.rbac2.unified.service.shared.ManagementFailure;
import java.util.List;

/** 限制会话可访问的应用范围。 */
public record TokenAudience(List<String> audience) {
  /** 多个受众须明确目标应用，目标必须在令牌受众内。 */
  public String application(String code) {
    if (code == null) {
      if (audience.size() != 1) {
        throw new ManagementFailure(INVALID_REQUEST, "请指定目标应用。");
      }
      return audience.getFirst();
    }
    if (!audience.contains(code)) {
      throw new ManagementFailure(APPLICATION_MISMATCH, "令牌不适用于该应用。");
    }
    return code;
  }
}
