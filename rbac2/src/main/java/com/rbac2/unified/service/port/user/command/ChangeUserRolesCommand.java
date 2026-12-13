package com.rbac2.unified.service.port.user.command;

import java.util.List;

/**
 * 批量分配或撤销业务角色的业务命令。
 *
 * @param action GRANT 表示分配，REVOKE 表示撤销
 * @param userIds 所选用户，至少一个且不重复
 * @param roleIds 所选业务角色，至少一个且不重复
 */
public record ChangeUserRolesCommand(
    String action,
    List<   Long> userIds,
    List<   Long> roleIds) {}
