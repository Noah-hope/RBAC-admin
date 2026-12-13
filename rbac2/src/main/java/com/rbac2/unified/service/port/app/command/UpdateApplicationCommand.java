package com.rbac2.unified.service.port.app.command;

/**
 * 修改应用名称的业务命令。
 *
 * @param name 新名称，必填且不超过 24 个字符
 */
public record UpdateApplicationCommand(
    String name,
    String status) {}
