package com.rbac2.unified.service.port.user.result;

import java.util.List;

/** 本人在指定应用的登录资格与可调用接口，不签发令牌。 */
public record AccessPreviewResult(boolean loginAllowed, List<String> operationIds) {
}
