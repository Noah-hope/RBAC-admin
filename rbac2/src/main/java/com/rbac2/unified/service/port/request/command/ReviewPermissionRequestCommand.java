package com.rbac2.unified.service.port.request.command;

/**
 * 审核权限申请的业务命令。
 *
 * @param decision APPROVE 表示通过，REJECT 表示拒绝
 * @param roleId 通过时选择的业务角色，拒绝时不提交
 */
public record ReviewPermissionRequestCommand(
    String decision,
    Long roleId) {}
