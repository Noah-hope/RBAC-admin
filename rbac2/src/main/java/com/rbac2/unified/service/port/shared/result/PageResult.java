package com.rbac2.unified.service.port.shared.result;

import java.util.List;

/**
 * 分页列表的用例结果。
 *
 * @param items 当前页的记录
 * @param page 页码，从 1 开始
 * @param pageSize 每页条数
 * @param total 符合条件的记录总数
 * @param <T> 记录类型
 */
public record PageResult<T>(List<T> items, int page, int pageSize, long total) {}
