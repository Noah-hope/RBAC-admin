package com.rbac2.unified.service.port.common;

import java.util.List;

/** 分页从 1 开始，total 为符合条件的总条数。 */
public record PageResult<T>(long page, int pageSize, long total, List<T> items) {
}
