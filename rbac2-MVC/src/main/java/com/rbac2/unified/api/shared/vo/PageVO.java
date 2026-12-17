package com.rbac2.unified.api.shared.vo;

import java.util.List;

/** 统一分页响应。 */
public record PageVO<T>(long page, int pageSize, long total, List<T> items) {
}
