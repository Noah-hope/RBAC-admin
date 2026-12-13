package com.rbac2.unified.service.port.shared.result;

/**
 * 被引用的角色。
 *
 * @param id 角色 ID
 * @param name 角色名称
 */
public record RoleRefResult(long id, String name) {}
