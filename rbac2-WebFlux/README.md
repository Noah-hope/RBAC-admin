# RBAC2 高频查询与鉴权工程

`rbac2-WebFlux` 是独立的 Java 21、Maven、Spring Boot 3.5.15 应用。它使用 FullPower 领域模型、WebFlux 函数式路由、Spring Data R2DBC 和 Spring Cache。默认端口为 8081。

## 启动

先由 MVC 在同一个 MySQL 业务库完成迁移和初始账号创建。登录、退出、权限配置及授权变更也由 MVC 处理。高频工程运行时只访问 MySQL 和 Redis。已有有效会话可以在 MVC 离线时继续查询。

在进程环境中提供以下配置。使用与该数据库对应的密钥，切勿将真实凭据写入仓库或命令行。

| 变量 | 配置 |
| --- | --- |
| `RBAC_R2DBC_URL` | 默认 `r2dbc:mysql://127.0.0.1:3306/rbac`，指向 MVC 所用的库，使用 R2DBC 连接串 |
| `RBAC_DB_USERNAME`、`RBAC_DB_PASSWORD` | 必填，运行账号只需读取相关表 |
| `RBAC_REDIS_URL` | 默认 `redis://localhost:6379`，与 MVC 共用实例及逻辑库 |
| `RBAC_AES_KEY`、`RBAC_MAC_KEY` | 必填，分别与 MVC 的加密及签名密钥一致，各为独立 32 字节随机值的 Base64 编码 |
| `RBAC_JWT_KEY` | 必填，与 MVC 的 HS256 密钥一致，Base64 解码后至少 32 字节 |
| `SERVER_PORT` | 默认 8081 |

在本目录执行以下命令。默认测试使用内存数据库，无须提供真实环境变量。

```shell
mvn clean verify
java -jar target/rbac2-WebFlux-0.1.0-SNAPSHOT.jar
```

开发时也可执行 `mvn spring-boot:run`。部署只需本工程的可执行 JAR、Java 21 和上述环境配置。数据库按 UTC 解释会话到期时间。工程不包含迁移、初始数据或密码登录逻辑。

本机 Windows 联调时，若 JDK 21 报 `Unable to establish loopback connection` 且堆栈指向 `UnixDomainSockets.connect`，可仅对测试进程在 `-jar` 前加 `-Djdk.net.unixdomain.tmpdir=./nonexistent-socket-dir`，保持该目录不存在。本次隔离验证用此设置使 JDK 的选择器改用 TCP 回环。正常环境无需此参数。

## HTTP 契约

四个 GET 请求都携带 `Authorization: Bearer <MVC 签发的令牌>`。成功响应使用 JSON，客户端遵守 `Cache-Control: no-store`。具体契约见 [双工程 OpenAPI](../docs/03-api/RBAC2-双工程.openapi.yaml)。

| 路径 | 返回内容 | 业务入口 |
| --- | --- | --- |
| `/auth/me` | `subject` 为用户 ID 字符串，`no` 为账号，另有 `name`、`roles` 和 `permissions` | `getIdentityCurrentUser` |
| `/auth/permissions/{permission}` | `allowed` | `checkIdentityPermission` |
| `/auth/api-permissions` | `operationIds` 为去重排序的数组，无授权时为空数组 | `listApiAuthorities` |
| `/auth/api-permissions/{operationId}` | 原样返回 `operationId`，另有 `allowed` | `getApiAuthority` |

路径标识允许字母、数字、点、下划线、冒号和连字符，排除单独的点和双点。权限最长 96 字符，接口标识最长 128 字符。未登记和未授权的合法标识都返回 200 和 `allowed=false`。无有效会话返回 401，标识非法返回 400，数据完整性错误返回 500。错误体为 `application/problem+json`，包含 `type`、`title`、`status`、`code`、`detail` 和空的 `violations`。

## 代码导读

根包为 [com.rbac2.webflux](src/main/java/com/rbac2/webflux)。只保留高频读取所需的模型和字段。

```text
api/
  auth/                 AuthRoutes、SessionAuthenticationFilter、PermissionCheckHandler、AuthVoMapper、vo
  shared/               error、vo
service/
  port/                 auth、common、error
  fullpower/
    application/auth/   两个 ApplicationService 和两个 CatalogService
    domain/             model、collaboration、repository、gateway
infrastructure/
  persistence/          entity、repository、adapter、gateway
  security/             JWT、数据保护、Reactor 身份上下文
  cache/                授权查询读缓存
  config/               协作端口装配和 Spring Cache 配置
```

1. [认证过滤器](src/main/java/com/rbac2/webflux/api/auth/SessionAuthenticationFilter.java) 调用 `FullPowerSessionApplicationService`。目录验签，用 SHA-256 摘要定位会话并装配 `LoginSessionDependencies`。`LoginSession.authenticate` 检查到期时间、用户、所属应用、签名主体和受众。过滤器通过 `contextWrite` 写入可信身份。四个查询均免管理端 API 操作鉴权。
2. [路由](src/main/java/com/rbac2/webflux/api/auth/AuthRoutes.java) 用方法引用绑定 Handler。Handler 校验标识并调用 `PermissionCheckUseCase`。缓存切面只包围这四个用例，身份认证独立于缓存。
3. 缓存未命中时，[应用服务](src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java) 以响应式只读事务调用 [目录](src/main/java/com/rbac2/webflux/service/fullpower/application/auth/PermissionCheckCatalogService.java)。目录读取当前身份，加载用户并装配 `UserDependencies`。应用服务不直接访问仓储或组装依赖。
4. [User](src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java) 通过角色仓储和权限目录 Gateway 装入授权事实。[RoleHierarchy](src/main/java/com/rbac2/webflux/service/fullpower/domain/model/RoleHierarchy.java) 沿启用角色展开多父继承。每个直接角色先在自己的继承范围内验证按钮所需菜单，之后才合并去重。停用路径被截断，独立按钮可单独生效。
5. 身份查询投影角色名和权限标识，单权限查询调用 `Grants.hasPermission`。两个接口查询通过 `User.allowedOperations` 逐项调用 `Api.allows`，只要同应用的任一关联权限生效即可访问。列表用 `distinct` 和 `collectSortedList`，单项用 `any`。Handler 通过 Mapper 输出 VO。
6. R2DBC 适配器把数据库记录转换为聚合。用户资料、直接角色和角色直接权限按 MVC 的顺序验签。尤其要在按应用过滤之前对完整关系集合验签。姓名与手机号使用 AES-GCM 解密，手机号不进入高频接口响应。

MVC 的 FullPower 使用同步 JPA 仓储和请求身份，WebFlux 通过 Reactor Context 读身份，使用 Mono、Flux 串接 R2DBC 查询。在一个事务连接内顺序读取关联，独立的 Redis 版本读取使用 `Mono.zip`。领域集合计算不访问数据库，也不需要包装成异步操作。

依赖树中的 `spring-jdbc` 由 `spring-data-r2dbc:3.5.12` 传递引入。运行包使用 MySQL R2DBC 驱动，项目未配置 JDBC 数据源、JDBC 驱动或 JPA。

## 共享缓存

[AuthorizationCache](src/main/java/com/rbac2/webflux/infrastructure/cache/AuthorizationCache.java) 使用 Spring Cache 的异步 `retrieve(key, loader)` 和 Lettuce。未命中时把原订阅上下文传入异步加载器。键、JSON 结果、Base64 包装的 AES-GCM 密文和五分钟 TTL 均与 MVC 兼容。

- 先查真实会话，再读 `rbac:auth:version:all` 和 `rbac:auth:version:user:{userId}`。版本缺失按 MVC 的字符串 `null` 处理。
- 数据键为 `rbac:auth::{用户ID}:{应用编码}:{全局版本}:{用户版本}:{用例方法名}:{参数JSON数组}`。
- MVC 提交授权写操作后切换版本，后续请求使用新键。已注销、过期或账号及所属应用停用的请求在读取业务缓存前被拒绝。绕过 MVC 直接更新授权关系不会触发版本轮换。

## 验证

`mvn clean verify` 运行领域计算、应用服务、目录、架构、HTTP、身份和完整性测试。使用 StepVerifier 和 WebTestClient。默认集成测试通过 H2 R2DBC 执行真实 SQL，缓存和版本存储用进程内替身，测试表脚本只放在测试资源中。

[MvcParityIT](src/test/java/com/rbac2/webflux/MvcParityIT.java) 单独运行。先启动指向同一隔离库和 Redis 的两个工程，MVC 选择 `fullpower`。在测试进程中配置上述连接及密钥，另提供 `RBAC_PARITY_MVC_PORT`、`RBAC_PARITY_WEBFLUX_PORT` 和 `RBAC_PARITY_TOKEN`。令牌使用本机 MVC 为测试账号签发的原始值，不带 Bearer 前缀。

```shell
mvn -Dtest=MvcParityIT test
```

该测试通过本机回环地址比较两个服务的 HTTP 状态与完整 JSON，并从真实 Redis 检查身份密文、TTL 和重复命中。它不修改业务配置。测试完成后移除临时令牌。

复验跨工程失效时，在隔离环境用有权限的账号分别查询四条路由，再通过 MVC 停用一个已授予且绑定接口的普通按钮，例如初始化数据中的“新增部门”。让 WebFlux 首先读取新版本，确认按钮和相应接口同时失效，再恢复按钮复查。通过 MVC 注销后，原令牌应返回 401。若要分别验证两套授权算法，应让它们在不同的冷缓存版本下独立读取相同数据，避免仅验证同一缓存值。
