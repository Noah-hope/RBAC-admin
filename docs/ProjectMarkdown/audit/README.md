# audit 模块 · 操作日志

## 需求

[需求说明（通俗版）](../../01-requirements/需求说明（通俗版）.md#操作日志) 原文节选

> - 记录外部操作日志信息，同时为外部系统提供日志查询能力
> - **日志存储**：采用 MongoDB 实现后端操作日志存储与查询。

这里解读接入应用使用的 `AuditLogUseCase`。权限系统自身的关键操作由 `OperationLogAspect` 记录。两类日志都进 MongoDB，外部查询只返回本应用的 `EXTERNAL` 记录。

## 用例

- 写入本应用的操作日志 writeAuditLog *POST /auth/audit-logs*　[顺序图](sequence/01-writeAuditLog.drawio)　[测试 · auditRequest()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java)
- 查询本应用的操作日志 listAuditLogs *GET /auth/audit-logs*　[顺序图](sequence/02-listAuditLogs.drawio)　[测试 · auditRequest()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java)

# 一、公共基础能力

[领域模型类图 · Ddd 与 FullPower](audit-domain.drawio)　·　[共享基础能力](../共享基础能力.md)　·　[项目解读指南](../README.md)

- [AuditLogController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/audit/AuditLogController.java) → [AuditLogUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/audit/AuditLogUseCase.java)

- 入口分别检查 `writeAuditLog` 和 `listAuditLogs` 两个操作权限。应用和当前用户取自可信会话，操作时间由服务端记录。
- `requestId` 由接入应用提供。同一应用重复提交同一个请求 ID，返回第一次保存的日志，不覆盖原记录。首次写入和重复提交都返回 HTTP 201。
- 操作人的姓名、账号、角色取自操作时的快照。`deleted` 根据查询时账号是否仍存在计算。用户后来改名不会改写历史姓名。
- 查询条件同时生效。`actor` 匹配快照中的账号或姓名，`actorId` 精确匹配用户，`target` 模糊匹配目标。起止时间都包含在范围内。结果按操作时间、日志 ID 依次倒序排列。

**测试入口**　[SecurityCases](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java)

# 二、StructuredAuditLogService

`StructuredAuditLogService` 通过 JPA 查询应用和操作人，调用 `StructuredGrants` 取得角色，通过 `MongoOperationLogStore` 写入和读取文档。

**源码**　[StructuredAuditLogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/audit/StructuredAuditLogService.java)

## 1. writeAuditLog

需求
> 接入应用记录当前用户的一次操作。重复提交同一请求时返回原日志。

**输入**　`WriteAuditLogCommand command`（requestId，type，objectType，objectId，target，before，after，result，context）

**输出**　`AuditLogResult`

业务规则

- `currentIdentity()` 获取会话身份。`currentApplication()` 按应用编码定位应用，找不到应用时拒绝。
- `actorSnapshot()` 查询当前用户，校验资料签名。调用 `StructuredGrants.current()` 获取生效角色，将角色名去重，保留姓名密文。
- 用快照和请求内容创建 `EXTERNAL` 文档，交给 `MongoOperationLogStore.insert()` 保存。
- 以实际返回的文档为准。如果原操作人与当前用户不同，再查原账号是否已删除。`toResult()` 解密快照中的姓名并返回。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/audit/StructuredAuditLogService.java#L47)　·　[顺序图](sequence/01-writeAuditLog.drawio)

## 2. listAuditLogs

需求
> 接入应用按操作人、目标和时间范围分页查询自己的操作日志。

**输入**　`ListAuditLogsQuery query`（actor，actorId，target，from，to，page，pageSize）

**输出**　`PageResult<AuditLogResult>`

业务规则

- 通过 `currentApplication()` 确定当前应用，调用 `findExternal()` 查询本应用的外部日志。
- `existingActorIds()` 将当前页的操作人 ID 去重，再批量查询仍存在的用户。空页直接跳过。
- `toResult()` 逐条还原快照并标注账号是否已删除，保留原分页总数。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/audit/StructuredAuditLogService.java#L65)　·　[顺序图](sequence/02-listAuditLogs.drawio)

# 三、DddAuditLogApplicationService

应用服务获取应用、用户及角色。`AuditLog` 通过 `ActorSnapshot` 保存操作人快照，通过 `Operation` 保存操作对象、前后值、结果和上下文。`MongoAuditLogRepositoryAdapter` 转换领域对象和 MongoDB 文档。

**源码**　[DddAuditLogApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/audit/DddAuditLogApplicationService.java)

## 1. writeAuditLog

需求
> 接入应用记录当前用户的一次操作。重复提交同一请求时返回原日志。

**输入**　`WriteAuditLogCommand command`（requestId，type，objectType，objectId，target，before，after，result，context）

**输出**　`AuditLogResult`

业务规则

- 应用服务从会话确定应用和用户，查询全部角色并构建 `RoleHierarchy`。
- 组装 `AuditLog.Operation`，调用 `AuditLog.create()`。领域对象通过 `RoleHierarchy.assignments()` 取得有效角色，去重角色名并记录操作人快照。
- 应用服务调用 `AuditLogRepository.save()`。如果返回的原日志属于另一位操作人，调用 `UserRepository.findExistingIds()` 核对原账号。
- `toResult()` 调用 `ActorSnapshot.isDeleted()`，将历史快照和当前删除标记一起返回。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/audit/DddAuditLogApplicationService.java#L43)　·　[顺序图](sequence/01-writeAuditLog.drawio)

## 2. listAuditLogs

需求
> 接入应用按操作人、目标和时间范围分页查询自己的操作日志。

**输入**　`ListAuditLogsQuery query`（actor，actorId，target，from，to，page，pageSize）

**输出**　`PageResult<AuditLogResult>`

业务规则

- `currentApplication()` 取得应用。应用服务把查询条件转换为 `AuditLogRepository.Filter`，再调用 `findByApplicationId()`。
- 收集本页操作人 ID，`UserRepository.findExistingIds()` 批量查询仍存在的账号。
- 逐条调用 `toResult()`，由 `ActorSnapshot.isDeleted()` 判断删除标记。使用仓储的总数构造分页结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/audit/DddAuditLogApplicationService.java#L65)　·　[顺序图](sequence/02-listAuditLogs.drawio)

# 四、FullPowerAuditLogApplicationService

`FullPowerAuditLogApplicationService` 将两个用例交给 `AuditLogCatalogService`。Catalog 获取身份、加载应用和用户、构造角色层级，`AuditLogDependencies` 为日志对象提供日志仓储。

**源码**　[FullPowerAuditLogApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/audit/FullPowerAuditLogApplicationService.java)　·　[AuditLogCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/audit/AuditLogCatalogService.java)

## 1. writeAuditLog

需求
> 接入应用记录当前用户的一次操作。重复提交同一请求时返回原日志。

**输入**　`WriteAuditLogCommand command`（requestId，type，objectType，objectId，target，before，after，result，context）

**输出**　`AuditLogResult`

业务规则

- Catalog 从当前会话取得应用和操作人，构建 `RoleHierarchy` 和 `AuditLog.Operation`。
- `AuditLog.create()` 调用 `ActorSnapshot.capture()`，通过 `assignments()` 获取有效角色，生成操作人快照。
- Catalog 调用 `attach()` 装配依赖。`AuditLog.save()` 通过自身仓储保存并重新装配返回的日志。
- Catalog 根据返回日志的原操作人补查账号是否存在，由 `ActorSnapshot.isDeleted()` 判断删除标记，再通过 `toResult()` 转换。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/audit/FullPowerAuditLogApplicationService.java#L24)　·　[Catalog.writeAuditLog()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/audit/AuditLogCatalogService.java#L39)　·　[顺序图](sequence/01-writeAuditLog.drawio)

## 2. listAuditLogs

需求
> 接入应用按操作人、目标和时间范围分页查询自己的操作日志。

**输入**　`ListAuditLogsQuery query`（actor，actorId，target，from，to，page，pageSize）

**输出**　`PageResult<AuditLogResult>`

业务规则

- Catalog 确定当前应用，组装仓储的 `Filter`，通过 `dependencies.logs()` 调用 `findByApplicationId()`。
- 对本页操作人 ID 去重，通过用户仓储的 `findExistingIds()` 取得仍存在的账号集合。
- `toResult()` 读取操作发生时的快照，`ActorSnapshot.isDeleted()` 判断账号当前是否已删除，再组装分页结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/audit/FullPowerAuditLogApplicationService.java#L30)　·　[Catalog.listAuditLogs()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/audit/AuditLogCatalogService.java#L60)　·　[顺序图](sequence/02-listAuditLogs.drawio)

# 五、三套实现对照

| 关注点 | Structured | Ddd | FullPower |
| --- | --- | --- | --- |
| 生成快照 | Service 的 `actorSnapshot()` | `AuditLog.create()` | `ActorSnapshot.capture()` |
| 发起写入 | Service 调用文档存储 | 应用服务调用日志仓储 | `AuditLog.save()` 调用自己的仓储 |
| 判断账号已删除 | Service 检查用户 ID | `ActorSnapshot.isDeleted()` | `ActorSnapshot.isDeleted()` |

**重复请求走哪条路径**

三套实现最终都经过 [MongoOperationLogStore](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/logging/MongoOperationLogStore.java)。[文档索引](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/logging/OperationLogDocument.java) 对外部日志的 `application_id + request_id` 做唯一限制。插入发生重复键冲突时，`insertExternal()` 调用 `findByRequestId()` 取回原日志。换一个应用使用相同请求 ID，两条记录相互独立。
