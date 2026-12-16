package com.rbac2.unified.service.port.app.command;

/** 登记应用及唯一编码。 */
public record CreateApplicationCommand(String name, String code) {
}
