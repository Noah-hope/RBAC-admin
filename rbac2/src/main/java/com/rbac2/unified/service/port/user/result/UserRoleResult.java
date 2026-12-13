package com.rbac2.unified.service.port.user.result;

import java.util.List;

/**
 * 替换用户业务角色后的用例结果。
 *
 * @param userId 用户 ID
 * @param roleIds 用户现有的业务角色 ID
 */
public record UserRoleResult(long userId, List<Long> roleIds) {}
