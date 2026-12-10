# RBAC1 共用后端

本模块在同一个后端中对比结构化和 DDD 的业务实现。默认使用 `structured` Profile，可指定 `ddd` 启动 DDD。每个进程启用一个实现。

| 共用部分 | 位置 | 职责 |
| --- | --- | --- |
| HTTP 适配 | `controller`、`dto`、`vo` | 沿用结构化版的路由、参数校验、响应和错误格式；Controller 只调用共用接口，不选择实现。 |
| 用例契约 | `service` | 定义 Web 层需要的操作、会话上下文和错误类型。接口使用共用 DTO / VO，不暴露持久化实体或 DDD 领域对象。 |
| 数据访问 | `mapper`、`entity` | 一套 Spring Data JPA Repository 接口及其生成的实现，一套持久化实体。只负责查询和写入；不计算有效权限，不校验角色继承或菜单依赖。 |
| 公共配置 | `config` | 共用会话拦截配置、JWT 基础设施、密码编码器和日志切面；会话和权限判定由 Service 接口提供。 |
| 数据库迁移 | `src/main/resources/db/migration` | 两种实现共用 Flyway 迁移和 MySQL 表。 |

主接口契约仍为 [`RBAC1-api.yaml`](../docs/03-api/RBAC1-api.yaml)。

## Service 实现

- `service.structured` 移植原结构化版的业务代码。业务规则和事务仍由 Service 执行，共用 Repository 只负责读写。Controller 不感知实现类型。
- `service.ddd` 实现同一组接口。应用服务负责用例编排和事务，`Role`、`RoleHierarchy`、`PermissionCatalog` 等领域对象负责业务规则。`service.ddd.data` 负责在共用持久化实体和领域对象之间转换，并通过同一组 Mapper 存取数据，没有新增 Repository 或持久化实体。
- 例如修改角色配置，结构化版由 Service 按步骤检查环路和菜单依赖；DDD 版在应用服务中调用 `Role.reconfigure(...)`，让领域对象检查拟保存的配置，再写回同一套表。

## 构建与验证

首次构建在课程提供的 `clonefactory` 源码目录执行 `mvn install -Dmaven.test.skip=true`。安装后，在本项目根目录运行以下命令。

```bash
mvn -f rbac1-unified/pom.xml clean verify
```

同一组 `RbacApiTest` 用例分别在两个 Profile 下运行，使用 MockMvc、共享 Controller 和真实 Service 验证 OpenAPI 路由及业务行为。另有 DDD 领域单测和两版的业务回归。集成测试使用 H2，不替代真实 MySQL 上的 Flyway 迁移验证。

## 本地启动

准备 MySQL 8 数据库 `rbac1`，并授予应用用户在该库内迁移和读写的权限。Flyway 启动时执行 [V1 初始化](src/main/resources/db/migration/V1__init_rbac1.sql)和 [V2 应用角色码](src/main/resources/db/migration/V2__application_role_codes.sql)。已有数据库按 `flyway_schema_history` 校验迁移版本，保留已有账号和业务数据。

以下 PowerShell 命令在仓库根目录执行。JWT 密钥只需生成一次，两种 Profile 使用同一对密钥和同一个签发者。

```powershell
java rbac1-unified/tools/GenerateJwtKeys.java rbac1-unified/.local
$env:RBAC1_JWT_PRIVATE_KEY = 'file:' + (Resolve-Path rbac1-unified/.local/jwt-private.pem).Path
$env:RBAC1_JWT_PUBLIC_KEY = 'file:' + (Resolve-Path rbac1-unified/.local/jwt-public.pem).Path
$env:RBAC1_DB_URL = 'jdbc:mysql://127.0.0.1:3306/rbac1'
$env:RBAC1_DB_USERNAME = '<MySQL 用户名>'
$env:RBAC1_DB_PASSWORD = Read-Host 'MySQL 密码' -MaskInput
$env:RBAC1_ADMIN_PASSWORD = Read-Host '首次启动管理员密码' -MaskInput
java -jar rbac1-unified/target/rbac1-unified-0.1.0-SNAPSHOT.jar --spring.profiles.active=structured
```

将 `--spring.profiles.active=structured` 改为 `--spring.profiles.active=ddd` 并重启即可切换。默认端口为 `8081`。默认 JWT 签发者为 `http://localhost:8081`，可用 `RBAC1_JWT_ISSUER` 修改。首次启动按启动配置创建总管理员，默认用户名为 `admin`。

生产镜像构建、数据库配置和 Swarm 切换命令见 [部署指南](../deploy/README.md)。

## 课程系统统一身份接入

### 配置应用角色码

两个 Profile 共用角色码配置。应用启用映射后，`GET /auth/me` 从直接分配的业务角色及全部父角色中找出该应用的角色码。角色无需配置应用权限即可映射。已有应用默认沿用数字角色 ID。角色码只表示应用身份，具体操作仍按应用权限码校验。

在权限中心登记 `course-project-management`，创建业务角色「课程教师」「课程学生」「课程管理员」。在 Flyway 迁移完成后，由部署方在 RBAC1 数据库执行以下配置。若角色已按其他名称创建，将查询条件替换为现有角色名称。确认应用和三个业务角色都存在后再执行，执行失败时回滚事务。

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
