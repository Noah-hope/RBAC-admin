package com.rbac2.webflux.api.auth.vo;

import java.util.List;

/** 当前会话的鉴权响应。 */
public record ApiAuthorityListVO(List<String> operationIds) {
}
