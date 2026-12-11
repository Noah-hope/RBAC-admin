package com.rbac2.unified.service.port.role.query;

/** 按关键词和角色类型查询角色。 */
public record ListRolesQuery(
    int page,
    int pageSize,
    String keyword,
    String roleType) {}
