package com.rbac2.unified.service.port.request.command;

import com.rbac2.unified.service.port.role.command.ConfigureRoleCommand;

/**
 * 审核角色创建申请的业务命令。
 *
 * @param decision APPROVE 表示通过，REJECT 表示拒绝
 * @param role 通过时最终采用的角色配置，拒绝时不提交
 */
public record ReviewRoleCreationCommand(
    String decision,
    ConfigureRoleCommand role) {}
