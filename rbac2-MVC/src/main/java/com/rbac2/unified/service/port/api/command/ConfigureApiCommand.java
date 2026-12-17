package com.rbac2.unified.service.port.api.command;

import com.rbac2.unified.service.port.common.RequestMethod;
import java.util.List;

/** 登记或修改接口，permissionIds 为同应用完整关联集合。 */
public record ConfigureApiCommand(
    String operationId,
    RequestMethod httpMethod,
    String path,
    List<Long> permissionIds) {
}
