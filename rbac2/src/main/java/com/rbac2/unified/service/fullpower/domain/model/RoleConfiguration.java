package com.rbac2.unified.service.fullpower.domain.model;

import java.util.List;

/** 保留提交顺序用于申请快照，实际配置按集合处理。 */
public record RoleConfiguration(String name, String description, List<Long> permissions, List<Long> parents) {
}
