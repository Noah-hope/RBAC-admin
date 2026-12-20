package com.rbac2.unified.api.shared;

import com.rbac2.unified.api.shared.vo.PageVO;
import com.rbac2.unified.service.port.common.PageResult;
import java.util.function.Function;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 通用分页响应映射。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PageApiMapper {

  /** 保留分页信息并逐项转换。 */
  public static <S, T> PageVO<T> toVO(PageResult<S> page, Function<S, T> mapper) {
    return new PageVO<>(page.page(), page.pageSize(), page.total(),
        page.items().stream().map(mapper).toList());
  }
}
