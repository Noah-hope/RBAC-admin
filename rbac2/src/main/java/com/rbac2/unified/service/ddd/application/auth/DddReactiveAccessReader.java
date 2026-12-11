package com.rbac2.unified.service.ddd.application.auth;

import com.rbac2.unified.service.ddd.domain.app.BusinessApplication;
import com.rbac2.unified.service.ddd.domain.permission.ManagementApi;
import com.rbac2.unified.service.ddd.domain.permission.PermissionCatalog;
import com.rbac2.unified.service.ddd.domain.role.RoleHierarchy;
import com.rbac2.unified.service.ddd.domain.user.User;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import reactor.core.publisher.Mono;

/** 在同一个只读快照内查询 DDD 鉴权所用的数据。 */
public interface DddReactiveAccessReader {

  /**
   * 当前会话及目标应用所需的授权数据。
   *
   * @param user 已认证的用户
   * @param app 目标应用
   * @param hierarchy 角色及继承关系
   * @param catalog 应用权限目录
   * @param revision 授权缓存对应的数据版本
   */
  record Snapshot(User user, BusinessApplication app, RoleHierarchy hierarchy,
                  PermissionCatalog catalog, long revision) {}

  /**
   * 按已验签令牌查找会话，并读取目标应用授权快照。
   *
   * @param token 令牌原文
   * @param subject 令牌主体
   * @param selectApplication 会话校验通过后解析目标应用编码
   * @return 当前请求的授权快照
   */
  Mono<Snapshot> read(String token, String subject, Supplier<String> selectApplication);

  /**
   * 按应用和角色读取对应的外部角色码。
   *
   * @param applicationId 目标应用 ID
   * @param roles 参与映射的角色 ID
   * @return 已配置的角色码
   */
  Mono<List<String>> roleCodes(long applicationId, Set<Long> roles);

  /**
   * 查询目标应用已登记的接口及关联权限。
   *
   * @param app 目标应用
   * @param operation 接口标识
   * @return 接口登记信息
   */
  Mono<ManagementApi> api(BusinessApplication app, String operation);

  /**
   * 将会话、授权和接口查询放在同一个一致性读取边界内。
   *
   * @param read 待读取的任务
   * @param <T> 读取结果类型
   * @return 同一快照内的读取结果
   */
  <T> Mono<T> consistent(Mono<T> read);
}
