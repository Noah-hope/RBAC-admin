package com.rbac2.unified.service.shared;

import java.util.List;

/** 同步与响应式鉴权共用的应用权限编码缓存。 */
public record PermissionCodes(List<String> values) {}
