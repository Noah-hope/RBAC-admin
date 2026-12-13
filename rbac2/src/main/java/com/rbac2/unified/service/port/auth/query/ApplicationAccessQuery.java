package com.rbac2.unified.service.port.auth.query;

/**
 * 预览应用登录权和接口访问资格的查询条件。
 *
 * @param applicationCode 目标应用编码
 * @param operationId 待检查的接口标识，为空时查询可选接口
 * @param page 页码，从 1 开始
 * @param pageSize 每页条数
 */
public record ApplicationAccessQuery(
    String applicationCode,
    String operationId,
    int page,
    int pageSize) {}
