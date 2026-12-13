package com.rbac2.unified.service.port.permission.result;

/**
 * 权限的摘要信息，用于权限目录、权限申请等响应。
 *
 * @param id 权限 ID
 * @param applicationId 所属应用 ID
 * @param name 权限名称
 * @param code 权限标识
 * @param type 权限类型：MENU 或 BUTTON
 * @param parentId 按钮所属菜单的 ID，菜单为 null
 */
public record PermissionSummaryResult(
    long id, long applicationId, String name, String code, String type, Long parentId) {}
