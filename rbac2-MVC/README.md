# RBAC2 权限管理工程

使用 Java 21。在本目录执行 `mvn clean test`。通过 `app.backend-strategy` 选择 `structured`（默认）、`ddd` 或 `fullpower`。每套实现均覆盖 10 个 UseCase、55 个公开接口和内部会话校验。会话有效期由 `app.session.ttl-seconds` 配置，默认 3600 秒。

`StructuredFlowTest`、`DddFlowTest` 和 `FullPowerFlowTest` 运行相同的业务流程，使用 H2 和 V2 初始数据验证真实用例、JPA、身份认证、授权隔离与事务回滚。Redis 和 MongoDB 使用测试替身。

## 初始化共享 MySQL 数据库

MVC 和 WebFlux 共用 MySQL 8.4 的 `rbac` 库。仅 MVC 运行 Flyway，Hibernate 只校验表结构。业务库由管理员预先创建，首次迁移使用空库。

1. 设置环境变量 `RBAC_DB_USERNAME` 和 `RBAC_DB_PASSWORD`。默认连接本机 3306 端口的 `rbac` 库，其他地址通过 `RBAC_DB_URL` 指定。
2. 在独立测试库上设置 `RBAC_MYSQL_MIGRATION_TEST=true` 后执行 `mvn -Dtest=MySqlMigrationTest test`，可单独运行迁移和校验。测试会实际写入该库，保留迁移结果。完成后取消该变量。
3. [V1 和 V2](src/main/resources/db/migration) 创建 13 张业务表、根部门、权限管理系统（`permission-center`）、权限与接口目录。初始用户和角色需要使用部署环境的密码和加密、签名密钥另行创建。迁移脚本不包含默认账号或密码。
4. [V3](src/main/resources/db/migration/V3__unique_role_name.sql) 为角色名称建立全局唯一索引。已有库升级前用 `SELECT TRIM(name), COUNT(*) FROM sys_role GROUP BY TRIM(name) HAVING COUNT(*) > 1` 检查重名，先处理重名和名称首尾空白。迁移不会自动合并或删除角色。

## 领域实现审查

在 `src/main/java/com/rbac2/unified` 下，先按同一个 UseCase 找到两套应用服务，再对照领域对象和仓储。接入应用对应 `DddBusinessApplicationService` 和 `FullPowerBusinessApplicationService`。

| 审查内容 | DDD | FullPower |
|---|---|---|
| 用例入口 | `service/ddd/application` 下的 `DddXxxApplicationService` | `service/fullpower/application` 下的 `FullPowerXxxApplicationService` |
| 领域对象与规则 | `service/ddd/domain/model` | `service/fullpower/domain/model` |
| 聚合仓储端口 | `service/ddd/domain/repository` | `service/fullpower/domain/repository` |
| JPA 适配器 | `infrastructure/persistence/adapter/ddd` | `infrastructure/persistence/adapter/fullpower` |
| 依赖装配 | 应用服务加载相关事实并保存 | Catalog 加载初始领域对象并装配 Dependencies，应用服务调用对象的实例方法，领域对象负责校验与持久化 |

三套 Service 仅共用 `service.port` 的接口与数据契约。两套领域仓储适配器共用 `infrastructure/persistence` 下的实体和 JPA 仓储接口。FullPower 从仓储恢复对象时只恢复业务数据。领域对象通过 `domain/collaboration` 中的 Dependencies 获取协作能力，应用服务控制用例事务。

MVC 请求由 `SessionAuthentication` 先认证会话并确认应用，再由 [ApiPermissionInterceptor](src/main/java/com/rbac2/unified/infrastructure/security/ApiPermissionInterceptor.java) 按 Controller 方法上的 `@ApiPermission` 调用 `PermissionCheckUseCase.getApiAuthority`。登录、退出、四个高频查询和两个本人查询免操作鉴权，其中仅登录免会话认证。身份目录查询需要操作鉴权。直接调用 UseCase 不经过 MVC，三套实现继续校验部门范围、资源归属和业务约束。

对比批量授权时，可从 `UserUseCase.batchAssignRoles` 开始。[DddUserApplicationService](src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java) 逐人检查管理范围并组织整批校验。[FullPowerUserApplicationService](src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java) 通过 `UserCatalogService` 装配当前管理者，管理者通过 `User.batchAssignRoles` 修改目标用户的直接角色。两套实现都按整批变更后的结果校验用户与角色约束，校验通过后只保存发生变化的用户。

## 待处理的基数约束并发风险

当 UR 或 RP 基数只剩一个名额时，两个管理员可能同时向不同用户分配同一角色，或向不同角色直接授予同一权限。两个事务若都按变更前的持有量校验，可能分别通过并在提交后超过上限。当前仅记录该风险，尚未调整并发控制。

后续用两个独立事务争用最后一个名额，分别验证 UR 按有效用户去重、RP 按直接获权角色计数，确认最终持有量不超过上限，失败的授权整批回滚。

## 运行配置

- 分别提供 `RBAC_AES_KEY`、`RBAC_MAC_KEY`、`RBAC_JWT_KEY`，各自使用独立的 32 字节随机密钥的 Base64 编码。两工程使用相同配置，已有数据需要原加密和签名密钥才能读取。
- `RBAC_REDIS_URL` 默认为 `redis://localhost:6379`，`RBAC_MONGO_URI` 默认为 `mongodb://localhost:27017/rbac`。四个高频查询在会话认证后读取 Redis，缓存条目保留五分钟，管理写入成功后切换授权缓存版本。MongoDB 的 `operation_logs` 保存操作人、方法名、时间和结果。
- 可在首次启动时显式设置 `RBAC_BOOTSTRAP_ENABLED=true`、`RBAC_ADMIN_PHONE` 和 `RBAC_ADMIN_PASSWORD`。仅当用户表为空时在根部门创建 admin 并授予权限中心初始权限。完成后移除初始化开关及初始账号配置。

## 从登录开始阅读

从 `src/main/java/com/rbac2/unified/service/port` 进入。三套服务直接实现相同的 UseCase，公开业务方法名与 [OpenAPI](../docs/03-api/RBAC2-双工程.openapi.yaml) 的 operationId 对应。

1. `auth/SessionUseCase.login` 接收 LoginCommand。HTTP 边界校验 systems 恰好一个元素，映射为 applicationCode。业务返回 LoginResult。
2. 内部方法 authenticate 校验令牌并返回 AuthenticatedSessionResult。认证结果不传给其他用例。CurrentIdentityGateway 提供可信的调用人和会话所属应用。退出只处理当前令牌。
3. `auth/PermissionCheckUseCase` 提供身份和权限检查。单接口检查返回布尔值，API 层将输入的 operationId 与判定结果一起装入响应。

## 契约分组

| 业务 | 入口 |
| --- | --- |
| 用户与身份认证 | auth 下的 SessionUseCase、PermissionCheckUseCase、IdentityDirectoryUseCase 和 user 下的 UserUseCase |
| 部门组织 | department 下的 DepartmentUseCase |
| 角色与继承 | role 下的 RoleUseCase 负责角色授权查询，user 下的 UserUseCase 负责用户授权查询与本人访问预览 |
| 应用、权限与 API | app、permission、api 下的 ApplicationUseCase、PermissionUseCase、ApiUseCase |
| 授权约束 | constraint 下的 ConstraintUseCase，规则参数按 RuleSpec 子类型区分 |

写入完整配置时复用 Command，状态单独传入。查询筛选条件放入 Query，简单标识直接传参。分页共用 PageResult。创建和更新用户时手机号均必填。

在仓库内运行测试会核对 OpenAPI 操作名。单独复制工程且没有契约时只跳过此项。该测试不验证 HTTP 字段映射或业务行为。
