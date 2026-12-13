package com.rbac2.unified.service.fullpower.domain.model;

/** 申请提交时的父角色标识和名称，角色删除后仍可展示。 */
public record ParentRoleSnapshot(long id, String name) {}
