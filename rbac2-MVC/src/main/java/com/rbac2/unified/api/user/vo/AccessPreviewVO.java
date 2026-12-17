package com.rbac2.unified.api.user.vo;

import java.util.List;

/** 本人在指定应用的登录资格与可调用接口，不签发令牌。 */
public record AccessPreviewVO(
    boolean loginAllowed,
    List<String> operationIds) {
}
