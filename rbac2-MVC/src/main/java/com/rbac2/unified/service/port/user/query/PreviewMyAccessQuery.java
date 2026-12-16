package com.rbac2.unified.service.port.user.query;

/** 预览本人应用访问资格的筛选条件。 */
public record PreviewMyAccessQuery(String applicationCode, String operationId) {
}
