# RBAC2 权限管理工程

使用 Java 21。用 IDEA 打开本目录的 pom.xml，或在本目录执行 `mvn clean package`。当前只提供 Spring MVC 启动入口、分层包结构及共享契约，尚未注册业务路由。

## 从登录开始阅读

从 `src/main/java/com/rbac2/unified/service/port` 进入。三个实现将直接实现相同的 UseCase，业务方法名与 [OpenAPI](../docs/03-api/RBAC2-双工程.openapi.yaml) 的 operationId 对应。

1. `auth/SessionUseCase.login` 接收 LoginCommand。HTTP 边界校验 systems 恰好一个元素，映射为 applicationCode。业务返回 LoginResult。
2. 内部方法 authenticate 校验令牌并返回 AuthenticatedSessionResult。认证结果不传给其他用例。后续由 CurrentIdentityGateway 提供可信的调用人和会话所属应用。退出只处理当前令牌。
3. `auth/PermissionCheckUseCase` 提供身份和权限检查。单接口检查返回布尔值，API 层将输入的 operationId 与判定结果一起装入响应。

## 契约分组

| 业务 | 入口 |
| --- | --- |
| 用户与身份认证 | auth 下的 SessionUseCase、PermissionCheckUseCase、IdentityDirectoryUseCase 和 user 下的 UserUseCase |
| 部门组织 | department 下的 DepartmentUseCase |
| 角色与继承 | role 下的 RoleUseCase 负责角色授权查询，user 下的 UserUseCase 负责用户授权查询与本人访问预览 |
| 应用、权限与 API | app、permission、api 下的 ApplicationUseCase、PermissionUseCase、ApiUseCase |
| 授权约束 | constraint 下的 ConstraintUseCase，规则参数按 RuleSpec 子类型区分 |

写入完整配置时复用 Command，状态单独传入。查询筛选条件放入 Query，简单标识直接传参。分页共用 PageResult。更新用户时，省略电话映射为 phoneSpecified=false，显式清空映射为 true 和空值。

在仓库内运行测试会核对 OpenAPI 操作名。单独复制工程且没有契约时只跳过此项。该测试不验证 HTTP 字段映射或业务行为。
