package com.rbac2.unified.service.fullpower.domain.collaboration;

import com.rbac2.unified.service.fullpower.domain.repository.ApiRepository;

/** 由目录装配的接口协作者。 */
public record ApiDependencies(
    ApiRepository apis) {
}
