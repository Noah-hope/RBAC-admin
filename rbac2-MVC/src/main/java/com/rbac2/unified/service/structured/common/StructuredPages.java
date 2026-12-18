package com.rbac2.unified.service.structured.common;

import com.rbac2.unified.service.port.common.PageResult;
import java.util.List;
import java.util.Locale;

/** 需要组合多表或解密后筛选的列表统一按一基页码截取。 */
public final class StructuredPages {
  private StructuredPages() {
  }

  public static <T> PageResult<T> page(List<T> items, long page, int size) {
    long offset = Math.min(page - 1, items.size()) * size;
    return new PageResult<>(page, size, items.size(), items.stream().skip(offset).limit(size).toList());
  }

  public static boolean matches(String keyword, String... values) {
    if (keyword == null) {
      return true;
    }
    for (String value : values) {
      if (value != null && value.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT))) {
        return true;
      }
    }
    return false;
  }
}
