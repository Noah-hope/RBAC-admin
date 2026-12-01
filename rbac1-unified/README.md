# RBAC1 共用后端

本模块用于在同一个后端中对比结构化和 DDD 的业务实现。现已接入完整的结构化 Service，默认使用 `structured` Profile；DDD 实现尚未接入。原有两个后端保持不变。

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
- 后续 DDD 实现可从旧版移植 `Role`、`RoleHierarchy` 等纯业务对象，不移植独立的持久化实体和 Repository 实现。待接入后，再用另一 Profile 运行相同的 HTTP 验收用例。

## 构建与验证

从仓库根目录运行（首次构建按[原模块说明](../rbac1-ddd/README.md)安装 CloneFactory）：

```bash
mvn -f rbac1-unified/pom.xml clean verify
```

`RbacApiTest` 使用 MockMvc 和真实 Service，经共享 Controller 验证 OpenAPI 路由和业务行为。结构化业务测试还覆盖角色继承、申请流转和权限计算。测试使用 H2，不替代真实 MySQL 上的 Flyway 迁移验证。
