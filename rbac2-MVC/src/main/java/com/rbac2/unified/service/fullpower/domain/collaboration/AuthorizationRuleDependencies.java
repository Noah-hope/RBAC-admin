package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.AuthorizationRuleRepository;

/** 由目录装配的授权规则协作者。 */
public record AuthorizationRuleDependencies(
    AuthorizationRuleRepository rules) {
}
