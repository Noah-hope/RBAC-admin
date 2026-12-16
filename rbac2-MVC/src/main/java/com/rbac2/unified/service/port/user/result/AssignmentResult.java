package com.rbac2.unified.service.port.user.result;

import java.util.List;

/** 本次实际发生角色变动的用户。 */
public record AssignmentResult(List<Long> changedUserIds) {
}
