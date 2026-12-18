package com.rbac2.unified.infrastructure.config;

import com.rbac2.unified.service.ddd.domain.model.AuthorizationConstraints;
import com.rbac2.unified.service.ddd.domain.model.CardinalityPolicy;
import com.rbac2.unified.service.ddd.domain.model.CooccurrencePolicy;
import com.rbac2.unified.service.ddd.domain.model.MutualExclusionPolicy;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** 注册 DDD 的约束策略，由 Spring 将同一实现的策略集合注入领域服务。 */
@Configuration(proxyBeanMethods = false)
@Import({
    CardinalityPolicy.class,
    MutualExclusionPolicy.class,
    CooccurrencePolicy.class,
    AuthorizationConstraints.class
})
public class DddConstraintConfiguration {
}
