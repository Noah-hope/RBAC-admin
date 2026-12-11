package com.rbac2.unified.service.port.permission.result;

import java.util.List;

/**
 * 当前用户在一个应用内的有效权限。
 *
 * @param applicationId 应用 ID
 * @param applicationName 应用名称
 * @param applicationCode 应用标识
 * @param menus 拥有的菜单及其按钮
 */
public record MyApplicationPermissionsResult(
    long applicationId, String applicationName, String applicationCode, List<MyMenuResult> menus) {}
