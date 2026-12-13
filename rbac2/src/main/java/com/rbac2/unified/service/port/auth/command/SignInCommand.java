package com.rbac2.unified.service.port.auth.command;

import java.util.List;

/**
 * 登录业务命令。
 *
 * <p>所选应用是否已登记、是否重复属于业务规则，在验证账号密码之后由 Service 检查。
 *
 * @param username 登录账号，不超过 32 个字符，兼容课程系统提交的整数形式学号
 * @param password 明文密码
 * @param systems 本次登录要访问的应用编码，至少一个
 */
public record SignInCommand(
    String username,
    String password,
    List<  String> systems) {}
