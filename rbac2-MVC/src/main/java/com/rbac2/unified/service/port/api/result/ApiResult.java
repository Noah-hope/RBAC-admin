package com.rbac2.unified.service.port.api.result;

import com.rbac2.unified.service.port.common.RequestMethod;
import java.util.List;

/** 接入应用内登记的接口及其关联权限。 */
public record ApiResult(
    Long id,
    Long applicationId,
    String operationId,
    RequestMethod httpMethod,
    String path,
    List<Long> permissionIds) {
}
