package com.rbac2.unified.service.port.api.query;

/** 按应用和关键词查询接口登记。 */
public record ListApisQuery(
    long app,
    String keyword,
    int page,
    int pageSize) {}
