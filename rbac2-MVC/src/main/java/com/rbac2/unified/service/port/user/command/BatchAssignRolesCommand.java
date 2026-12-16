package com.rbac2.unified.service.port.user.command;

import com.rbac2.unified.service.port.user.AssignmentAction;
import java.util.List;

/** 按整批最终状态校验，任一用户违规时整体回滚。 */
public record BatchAssignRolesCommand(
    List<Long> userIds,
    List<Long> roleIds,
    AssignmentAction action) {
}
