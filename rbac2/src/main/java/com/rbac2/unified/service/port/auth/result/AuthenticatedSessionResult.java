package com.rbac2.unified.service.port.auth.result;

import com.rbac2.unified.service.shared.SessionUser;
import java.util.List;

/**
 * 会话认证通过后返回的操作人和应用范围。
 *
 * @param actor 当前操作人
 * @param audience 令牌适用的应用编码
 */
public record AuthenticatedSessionResult(SessionUser actor, List<String> audience) {}
