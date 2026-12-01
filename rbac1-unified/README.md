# RBAC1 共用后端

本模块在同一个后端中对比结构化和 DDD 的业务实现。默认使用 `structured` Profile，指定 `ddd` 可切换到 DDD；两种 Profile 不同时启用。原有两个后端保持不变。

| 共用部分 | 位置 | 职责 |
| --- | --- | --- |
| HTTP 适配 | `controller`、`dto`、`vo` | 沿用结构化版的路由、参数校验、响应和错误格式；Controller 只调用共用接口，不选择实现。 |
| 用例契约 | `service` | 定义 Web 层需要的操作、会话上下文和错误类型。接口使用共用 DTO / VO，不暴露持久化实体或 DDD 领域对象。 |
| 数据访问 | `mapper`、`entity` | 一套 Spring Data JPA Repository 接口及其生成的实现，一套持久化实体。只负责查询和写入；不计算有效权限，不校验角色继承或菜单依赖。 |
| 公共配置 | `config` | 共用会话拦截配置、JWT 基础设施、密码编码器和日志切面；会话和权限判定由 Service 接口提供。 |
| 数据库迁移 | `pom.xml` | 打包时从 `../rbac1-structured/src/main/resources/db/migration` 取脚本，不复制维护另一份。 |

主接口契约仍为 [`RBAC1-api.yaml`](../docs/03-api/RBAC1-api.yaml)。

## Service 实现

- `service.structured` 移植原结构化版的业务代码。业务规则和事务仍由 Service 执行，共用 Repository 只负责读写。Controller 不感知实现类型。
- `service.ddd` 实现同一组接口。应用服务负责用例编排和事务，`Role`、`RoleHierarchy`、`PermissionCatalog` 等领域对象负责业务规则。`service.ddd.data` 负责在共用持久化实体和领域对象之间转换，并通过同一组 Mapper 存取数据，没有新增 Repository 或持久化实体。
- 例如修改角色配置，结构化版由 Service 按步骤检查环路和菜单依赖；DDD 版在应用服务中调用 `Role.reconfigure(...)`，让领域对象检查拟保存的配置，再写回同一套表。

启动前按原后端的方式配置数据库和 JWT 密钥。默认结构化版；在相同配置下使用 DDD 时只需增加启动参数：

```bash
java -jar rbac1-unified/target/rbac1-unified-0.1.0-SNAPSHOT.jar --spring.profiles.active=ddd
```

## 构建与验证

从仓库根目录运行（首次构建按[原模块说明](../rbac1-ddd/README.md)安装 CloneFactory）：

```bash
mvn -f rbac1-unified/pom.xml clean verify
```

同一组 `RbacApiTest` 用例分别在两个 Profile 下运行，使用 MockMvc、共享 Controller 和真实 Service 验证 OpenAPI 路由及业务行为。另有 DDD 领域单测和两版的业务回归。集成测试使用 H2，不替代真实 MySQL 上的 Flyway 迁移验证。
