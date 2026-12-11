# RBAC2

`structured`（默认）和 `ddd` Profile 都实现 [RBAC2 接口](../docs/03-api/RBAC2-api.yaml)，涵盖授权约束、资源启停与删除、应用登录权、授权详情、用户资料保护、操作审计和高频权限查询缓存。

| 共用部分 | 位置 | 职责 |
| --- | --- | --- |
| HTTP 适配 | `api.<业务模块>` | Controller 校验 DTO，将请求转换为用例命令或查询，再将结果转换为 VO。 |
| 用例契约 | `service.port.<业务模块>` | 定义共用的 UseCase、Command、Query 和 Result。认证网关也在这里定义。 |
| 数据访问 | `infrastructure.persistence` | 各实现共用 Spring Data JPA Repository、持久化实体和 MySQL 迁移。 |
| 共用设施 | `infrastructure` | 提供 JWT、密码摘要、数据保护、Redis 缓存、MongoDB 审计和 AOP 日志。 |
| 数据库迁移 | `src/main/resources/db/migration` | Flyway 管理 MySQL 表结构。V3–V6 增加资源状态和约束规则、资料及授权签名、操作日志投递状态、共现成员方向。 |

## Service 实现

Java 根包为 `com.rbac2.unified`。`structured` 和 `ddd` 通过 Spring Profile 注册同一组 UseCase 的不同实现。

- `service.structured.<业务模块>` 在 Service 中处理业务规则和事务，并使用共享 JPA Repository。
- `service.ddd.<业务模块>` 接入 DDD 应用服务。`service.ddd.application` 通过仓储和网关端口编排用例，`service.ddd.domain` 维护聚合规则。`infrastructure.ddd` 在领域聚合和共享持久化实体之间转换。
- `service.fullpower` 已有独立的会话、约束管理、部门、接口登记、角色配置权限目录与审计入口。应用服务管理事务，目录装配领域对象，基础设施复用共享 JPA、身份认证和审计设施。[用例覆盖清单](../docs/design/RBAC2-FullPower用例覆盖.md)记录各入口的实现和验收状态。
- 例如修改角色配置，结构化版由 Service 按步骤检查环路和菜单依赖；DDD 版在应用服务中调用 `Role.reconfigure(...)`，让领域对象检查拟保存的配置，再写回同一套表。

## 构建与验证

首次构建在课程提供的 `clonefactory` 源码目录执行 `mvn install -Dmaven.test.skip=true`。安装后，在本项目根目录运行以下命令。

```bash
mvn -f rbac2/pom.xml clean verify
```

两个 Profile 共用 MockMvc 与 H2 功能用例。`Rbac2DddTest` 还通过 WebFlux 读取真实 R2DBC 测试数据，检查缓存、应用停用和退出后的结果。Redis 用例通过内存流验证协议读写与缓存失效。

在隔离的 MySQL 8 实例设定 `RBAC_MYSQL_TEST_URL`、`RBAC_MYSQL_TEST_USER` 和 `RBAC_MYSQL_TEST_PASSWORD` 后，可运行 `DirectionalCooccurrenceMigrationTest` 验证 V5 升级。测试账号需能创建和删除测试临时库。

允许本机回环连接的环境可以运行真实 HTTP 测试，验证 MVC 和 WebFlux 使用同一个端口。

```bash
mvn -f rbac2/pom.xml -Dtest=Rbac2DddServletSmokeTest -Drbac.live-http-test=true test
```

## 本地启动

准备 MySQL 8 数据库 `rbac2`，并授予应用用户在该库内迁移和读写的权限。Flyway 按顺序执行 [V1–V6](src/main/resources/db/migration)。启动时迁移存量用户的姓名并初始化完整性签名。持有旧 Argon2 摘要的账号在成功登录后升级为 BCrypt。

升级旧库前查询 `sys_constraint_rule` 中 `rule_type = 'CO_OCCURRENCE'` 的规则。旧规则须逐条确认依赖方向和全部前置项，再安排切换。V6 发现旧规则时会停止升级并保留数据。处理完旧规则后，若 Flyway 留有 V6 失败记录，先执行 `repair` 再重跑迁移。

以下 PowerShell 命令在仓库根目录执行。JWT 密钥和 RBAC2 数据保护密钥各生成一次，后续启动或多个实例共用已有密钥。`RBAC2_DATA_KEY` 填入 32 字节随机数据的 Base64 编码。

```powershell
java rbac2/tools/GenerateJwtKeys.java rbac2/.local
$env:RBAC1_JWT_PRIVATE_KEY = 'file:' + (Resolve-Path rbac2/.local/jwt-private.pem).Path
$env:RBAC1_JWT_PUBLIC_KEY = 'file:' + (Resolve-Path rbac2/.local/jwt-public.pem).Path
$env:RBAC1_DB_URL = 'jdbc:mysql://127.0.0.1:3306/rbac2'
$env:RBAC1_DB_USERNAME = '<MySQL 用户名>'
$env:RBAC1_DB_PASSWORD = Read-Host 'MySQL 密码' -MaskInput
$env:RBAC1_ADMIN_PASSWORD = Read-Host '首次启动管理员密码' -MaskInput
$env:RBAC2_DATA_KEY = Read-Host 'RBAC2 数据保护密钥' -MaskInput
$env:RBAC2_MONGO_URI = Read-Host 'MongoDB 连接地址' -MaskInput
$env:RBAC2_REDIS_URI = Read-Host 'Redis 连接地址' -MaskInput
java -jar rbac2/target/rbac2-0.1.0-SNAPSHOT.jar --spring.profiles.active=structured
```

通过 `--spring.profiles.active=ddd` 启动 DDD 实现。两个实现使用同一套迁移以及密钥配置。默认端口为 `8081`。默认 JWT 签发者为 `http://localhost:8081`，可用 `RBAC1_JWT_ISSUER` 修改。首次启动按启动配置创建总管理员，默认用户名为 `admin`。

在 `structured` 或 `ddd` 上可用 `--rbac.constraint.fullpower.enabled=true` 验收 FullPower 的基数、互斥、共现规则管理，可用 `--rbac.auth.fullpower.enabled=true` 验收 FullPower 的登录与会话。

角色继承、单人和批量授权、权限和角色创建审批、资源生命周期以及授权明细已加入 FullPower 模块。混合 Profile 的 HTTP 验收由 Structured 或 DDD 提供其余业务入口。独立 FullPower 启动仍需补齐应用、用户、身份目录和权限检查。

两个 Profile 默认由共享 Spring MVC 接口处理请求。已有 WebFlux/R2DBC 适配器可以在 `ddd` 下通过 `--rbac.authorization.reactive.enabled=true` 显式启用，接管 `GET /auth/me`、`GET /auth/permissions/{permission}` 和 `GET /auth/api-permissions/{operationId}`。R2DBC 默认复用 JDBC 数据库位置和账号，可用 `RBAC2_R2DBC_URL` 指定驱动专用的连接地址。

MongoDB 默认连接 `mongodb://localhost:27017/rbac2`，操作记录写入 `operation_logs`。配置 `RBAC2_REDIS_URI` 后启用高频权限查询缓存，支持 `redis://` 和 `rediss://`。

每个应用独立配置 `application:login`。给用户的角色授予目标应用的登录权限后，用户才能登录该应用。权限中心启动时给总管理员和部门管理员的预置角色授予权限中心的登录权限。

打包后可在仓库根目录执行 `docker build -t rbac2:local rbac2` 构建镜像。[RBAC1 Swarm 部署参考](../deploy/README.md)

## 课程系统统一身份接入

### 配置应用角色码

需要对接旧课程系统时可以选择配置应用角色码。应用启用映射后，`GET /auth/me` 从直接分配的业务角色及全部父角色中找出该应用的角色码。角色无需配置应用权限即可映射。已有应用默认沿用数字角色 ID。角色码只表示应用身份，具体操作仍按应用权限码校验。

在权限中心登记 `course-project-management`，创建业务角色「课程教师」「课程学生」「课程管理员」。在 Flyway 迁移完成后，由部署方在 RBAC2 使用的数据库执行以下配置。若角色已按其他名称创建，将查询条件替换为现有角色名称。确认应用和三个业务角色都存在后再执行，执行失败时回滚事务。

```sql
START TRANSACTION;

SET @course_app = (SELECT id FROM sys_application WHERE code = 'course-project-management');
SET @teacher_role = (SELECT id FROM sys_role WHERE name = '课程教师' AND role_type = 'BUSINESS');
SET @student_role = (SELECT id FROM sys_role WHERE name = '课程学生' AND role_type = 'BUSINESS');
SET @admin_role = (SELECT id FROM sys_role WHERE name = '课程管理员' AND role_type = 'BUSINESS');

INSERT INTO sys_application_role_code (application_id, role_id, role_code)
VALUES (@course_app, @teacher_role, 'teacher'),
       (@course_app, @student_role, 'student'),
       (@course_app, @admin_role, 'admin');

UPDATE sys_application SET role_codes_enabled = TRUE WHERE id = @course_app;
COMMIT;
```

给学生分配「课程学生」，给教师分配「课程教师」或继承它的业务角色。需要使用管理功能的教师可同时分配「课程管理员」，再在该角色上配置课程系统使用的权限码，例如添加教师的 `TEC`。测试账号的工号或学号须在课程系统对应名单中。其他应用以自己的应用 ID 配置角色码，可以复用 `admin` 等值。映射使用角色 ID，角色改名后继续有效。

### 配置目录授权和跨域来源

在课程应用 `course-project-management` 下按下表登记 GET 接口，将这些 API 关联到课程系统用于选部门、选人的权限，再把权限授予需要使用目录的业务角色。调用人登录时将课程应用加入 `systems`，之后使用同一个 Bearer 令牌调用；多个受众时继续使用 `X-Application-Code`。没有目录授权时返回 403。

| 路径 | operationId | 返回数据 |
| --- | --- | --- |
| `/auth/departments` | `listIdentityDepartments` | 根部门或指定父部门的直接下级，含 `hasChildren` |
| `/auth/departments/{departmentId}/users` | `listIdentityDepartmentUsers` | 该部门下的启用用户，支持按姓名或账号分页查询 |
| `/auth/users/{userId}` | `lookupIdentityUser` | 按选人返回的 `userId` 读取姓名和工号或学号 |

目录的 `userId` 与 JWT 的 `sub` 使用同一个用户 ID 字符串，`no` 使用登录账号。部门 `code` 使用部门 ID 字符串。登录接受字符串账号和 JSON 整数学号，带前导零的账号继续传字符串。课程系统原有的大写字母数字权限短码可直接登记，例如 `CV`。

两套后端都使用 `RBAC1_CORS_ALLOWED_ORIGINS` 配置浏览器来源。默认允许 `http://localhost:5173` 和 `http://127.0.0.1:5173`。前端独立部署时填写实际浏览器地址的协议、域名和端口，多个来源用逗号分隔。例如：

```sh
export RBAC1_CORS_ALLOWED_ORIGINS='https://course.example.edu,https://rbac.example.edu'
```

把变量传给后端进程或 Swarm 服务并重启。浏览器可对 `/auth/**`、`/api/v1/**` 和签名公钥发起跨域请求。预检由 CORS 过滤器处理，正式请求照常校验会话及权限。
