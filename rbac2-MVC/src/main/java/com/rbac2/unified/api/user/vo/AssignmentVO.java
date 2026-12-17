package com.rbac2.unified.api.user.vo;

import java.util.List;

/** 本次实际发生角色变动的用户。 */
public record AssignmentVO(
    List<Long> changedUserIds) {
}
