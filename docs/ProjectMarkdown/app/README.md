# app 模块 · 接入应用

## 需求

[需求说明（通俗版）](../../01-requirements/需求说明（通俗版）.md#应用权限与-api) 原文节选

> - 管理者可登记、查询、修改、启停和删除接入应用（删除前须确保应用下无权限和 API）。
> - 用户可使用同一套账号密码分别登录多个接入应用；每次登录由接入应用指定一个目标应用。
> - 登录时，系统验证账号密码、账号状态、目标应用状态及登录权限，全部通过后签发访问令牌，登录成功。
> - 登录会话仅适用于对应目标应用；退出登录时仅注销当前会话，不影响用户在其他应用的会话。

应用编码供登录和访问预览定位应用。编码全局唯一，创建后只能改名称，启停通过独立接口完成。

## 用例

- 查询接入应用列表 listApplications *GET /api/v1/applications*　[顺序图](sequence/01-listApplications.drawio)　[测试 · allApplications()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java)
- 查询接入应用详情 getApplication *GET /api/v1/applications/{applicationId}*　[顺序图](sequence/02-getApplication.drawio)　[测试 · applicationLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java)
- 新增接入应用 createApplication *POST /api/v1/applications*　[顺序图](sequence/03-createApplication.drawio)　[测试 · applicationLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java)
- 修改应用名称 updateApplication *PUT /api/v1/applications/{applicationId}*　[顺序图](sequence/04-updateApplication.drawio)　[测试 · applicationLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java)
- 启停接入应用 changeApplicationStatus *PATCH /api/v1/applications/{applicationId}/status*　[顺序图](sequence/05-changeApplicationStatus.drawio)　[测试 · appIsolation()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java)
- 删除接入应用 deleteApplication *DELETE /api/v1/applications/{applicationId}*　[顺序图](sequence/06-deleteApplication.drawio)　[测试 · removeApplicationSessions()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java)

# 一、公共基础能力

[领域模型类图 · Ddd 与 FullPower](app-domain.drawio)　·　[共享基础能力](../共享基础能力.md)　·　[项目解读指南](../README.md)

- [ApplicationController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/app/ApplicationController.java) → [ApplicationUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java)

`ApplicationUseCase` 对外使用 `applicationId`。三套实现中对应参数简写为 `id`。`ApplicationResult` 返回应用 ID、状态、名称和编码。

**测试入口**　[ApplicationCases](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java)

# 二、StructuredApplicationService

`StructuredApplicationService` 直接操作应用、权限、API、会话四个 JPA 仓储。`requireApplication()` 检查应用是否存在，`toResult()` 负责转换。启停时还会调用 `StructuredConstraints`。

**源码**　[StructuredApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/app/StructuredApplicationService.java)

## 1. listApplications

需求
> 管理者可查询全部接入应用，包含已停用的应用。

**输入**　无

**输出**　`List<ApplicationResult>`

业务规则

- 通过 `ApplicationJpaRepository.findAll()` 查询全部应用。
- 通过 `toResult()` 组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/app/StructuredApplicationService.java#L33)　·　[顺序图](sequence/01-listApplications.drawio)

## 2. getApplication

需求
> 管理者可查看单个接入应用的详情。

**输入**　`Long applicationId`

**输出**　`ApplicationResult`

业务规则

- 通过 `requireApplication()` 校验应用是否存在。
- 通过 `toResult()` 组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/app/StructuredApplicationService.java#L38)　·　[顺序图](sequence/02-getApplication.drawio)

## 3. createApplication

需求
> 管理者可登记接入应用，登记时应用编码全局唯一，创建后不可修改。

**输入**　`CreateApplicationCommand command`（name，code）

**输出**　`ApplicationResult`

业务规则

- 通过 `findByCode()` 校验应用编码全局唯一。
- 创建 `ApplicationEntity`，设置应用编码、名称，默认状态为 `ACTIVE`。
- 保存应用并通过 `toResult()` 组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/app/StructuredApplicationService.java#L44)　·　[顺序图](sequence/03-createApplication.drawio)

## 4. updateApplication

需求
> 管理者可修改接入应用，仅允许修改应用名称。

**输入**　`Long applicationId`、`String name`

**输出**　`ApplicationResult`

业务规则

- 通过 `requireApplication()` 校验应用是否存在。
- 修改应用名称，保留原有应用编码。
- 通过 `toResult()` 组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/app/StructuredApplicationService.java#L57)　·　[顺序图](sequence/04-updateApplication.drawio)

## 5. changeApplicationStatus

需求
> 管理者可启停接入应用，停用后禁止登录该应用，其下权限随之失效。

**输入**　`Long applicationId`、`ResourceStatus status`

**输出**　`ApplicationResult`

业务规则

- 通过 `requireApplication()` 校验应用是否存在。
- 修改应用状态。
- 通过 `StructuredConstraints.validateRolePermissions()` 校验状态变更后的角色权限配置及 RP 授权约束，违反约束则回滚。
- 通过 `toResult()` 组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/app/StructuredApplicationService.java#L65)　·　[顺序图](sequence/05-changeApplicationStatus.drawio)

## 6. deleteApplication

需求
> 管理者可删除接入应用，删除前须确保应用下无权限和 API。

**输入**　`Long applicationId`

**输出**　`void`

业务规则

- 通过 `requireApplication()` 校验应用是否存在。
- 校验应用是否允许删除。
    - 通过 `PermissionJpaRepository.existsByApplicationId()` 检查应用下是否存在权限。
    - 通过 `ApiJpaRepository.existsByApplicationId()` 检查应用下是否存在 API。
    - 存在任一关联则拒绝删除。
- 通过 `SessionJpaRepository.deleteByApplicationId()` 清除该应用的全部会话。
- 通过 `ApplicationJpaRepository` 删除应用。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/app/StructuredApplicationService.java#L74)　·　[顺序图](sequence/06-deleteApplication.drawio)

# 三、DddBusinessApplicationService

应用服务负责取得应用、保存变更、查询引用情况。`BusinessApplication` 负责登记、修改名称、判断状态变化和校验删除条件。

- `ApplicationUsageGateway` 分别查询应用下是否有权限、API。
- `PermissionCatalogGateway` 重新加载权限和应用，供 `AuthorizationConstraints` 按新状态检查角色权限。

**源码**　[DddBusinessApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/app/DddBusinessApplicationService.java)

## 1. listApplications

需求
> 管理者可查询全部接入应用，包含已停用的应用。

**输入**　无

**输出**　`List<ApplicationResult>`

业务规则

- 通过 `BusinessApplicationRepository.findAll()` 获取全部应用领域对象，包含停用应用。
- 逐个调用 `toResult()`，返回列表。这里没有额外的筛选规则。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/app/DddBusinessApplicationService.java#L40)　·　[顺序图](sequence/01-listApplications.drawio)

## 2. getApplication

需求
> 管理者可查看单个接入应用的详情。

**输入**　`Long applicationId`

**输出**　`ApplicationResult`

业务规则

- `requireApplication()` 调用 `BusinessApplicationRepository.findById()`，找不到应用时抛出 `NOT_FOUND`。
- `toResult()` 返回应用的当前资料。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/app/DddBusinessApplicationService.java#L46)　·　[顺序图](sequence/02-getApplication.drawio)

## 3. createApplication

需求
> 管理者可登记接入应用，登记时应用编码全局唯一，创建后不可修改。

**输入**　`CreateApplicationCommand command`（name，code）

**输出**　`ApplicationResult`

业务规则

- 应用服务通过 `findByCode()` 检查编码是否已被占用，重复时拒绝登记。
- `BusinessApplication.register()` 创建默认启用的应用。
- 应用服务调用 `BusinessApplicationRepository.save()`，将保存后得到的应用转成结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/app/DddBusinessApplicationService.java#L53)　·　[顺序图](sequence/03-createApplication.drawio)

## 4. updateApplication

需求
> 管理者可修改接入应用，仅允许修改应用名称。

**输入**　`Long applicationId`、`String name`

**输出**　`ApplicationResult`

业务规则

- `requireApplication()` 取得目标应用。
- `BusinessApplication.rename()` 只修改名称，保留编码和状态。
- 应用服务调用 `save()` 保存，返回新名称。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/app/DddBusinessApplicationService.java#L64)　·　[顺序图](sequence/04-updateApplication.drawio)

## 5. changeApplicationStatus

需求
> 管理者可启停接入应用，停用后禁止登录该应用，其下权限随之失效。

**输入**　`Long applicationId`、`ResourceStatus status`

**输出**　`ApplicationResult`

业务规则

- `requireApplication()` 取得目标应用，`BusinessApplication.changeStatus()` 返回状态是否发生变化。
- 未变化时直接转换返回。发生变化时，应用服务先保存新状态，再通过 `PermissionCatalogGateway.loadAll()` 读取更新后的权限目录。
- 加载规则和角色，交给 `AuthorizationConstraints.requireValidRolePermissions()` 检查。违反约束则整个事务回滚。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/app/DddBusinessApplicationService.java#L73)　·　[顺序图](sequence/05-changeApplicationStatus.drawio)

## 6. deleteApplication

需求
> 管理者可删除接入应用，删除前须确保应用下无权限和 API。

**输入**　`Long applicationId`

**输出**　`void`

业务规则

- `requireApplication()` 加载应用。通过 `ApplicationUsageGateway.hasPermissions()` 和 `hasApis()` 取得两项引用情况。
- `BusinessApplication.requireDeletable()` 判断是否允许删除。任何一项仍有引用都拒绝。
- 应用服务调用 `LoginSessionRepository.deleteByApplicationId()` 清理会话，再调用应用仓储删除应用。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/app/DddBusinessApplicationService.java#L87)　·　[顺序图](sequence/06-deleteApplication.drawio)

# 四、FullPowerBusinessApplicationService

应用服务只注入 `BusinessApplicationCatalogService`。Catalog 加载应用、装配 `BusinessApplicationDependencies`、转换结果。写操作由应用对象自己查询引用、调用约束服务并发起保存或删除。

**源码**　[FullPowerBusinessApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/FullPowerBusinessApplicationService.java)　·　[BusinessApplicationCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/BusinessApplicationCatalogService.java)

## 1. listApplications

需求
> 管理者可查询全部接入应用，包含已停用的应用。

**输入**　无

**输出**　`List<ApplicationResult>`

业务规则

- 应用服务转发给 `BusinessApplicationCatalogService.listApplications()`。
- Catalog 通过应用仓储的 `findAll()` 取得全部应用，逐个调用 `toResult()`，包含停用应用。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/FullPowerBusinessApplicationService.java#L25)　·　[Catalog.listApplications()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/BusinessApplicationCatalogService.java#L39)　·　[顺序图](sequence/01-listApplications.drawio)

## 2. getApplication

需求
> 管理者可查看单个接入应用的详情。

**输入**　`Long applicationId`

**输出**　`ApplicationResult`

业务规则

- `BusinessApplicationCatalogService.getApplication()` 调用 `load()` 按 ID 查找应用，不存在时拒绝。
- `attach()` 装配依赖，`toResult()` 返回详情。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/FullPowerBusinessApplicationService.java#L31)　·　[Catalog.getApplication()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/BusinessApplicationCatalogService.java#L22)　·　[顺序图](sequence/02-getApplication.drawio)

## 3. createApplication

需求
> 管理者可登记接入应用，登记时应用编码全局唯一，创建后不可修改。

**输入**　`CreateApplicationCommand command`（name，code）

**输出**　`ApplicationResult`

业务规则

- `BusinessApplicationCatalogService.createApplication()` 调用 `BusinessApplication.register()` 创建启用的应用，随后通过 `attach()` 装配依赖。
- `BusinessApplication.save()` 仅在 `id` 为空时通过 `findByCode()` 检查编码唯一性。
- 应用通过自身的仓储保存，给返回的对象重新装配依赖。应用服务调用 Catalog 的 `toResult()`。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/FullPowerBusinessApplicationService.java#L38)　·　[Catalog.createApplication()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/BusinessApplicationCatalogService.java#L34)　·　[顺序图](sequence/03-createApplication.drawio)

## 4. updateApplication

需求
> 管理者可修改接入应用，仅允许修改应用名称。

**输入**　`Long applicationId`、`String name`

**输出**　`ApplicationResult`

业务规则

- Catalog 通过 `load()` 获取并装配目标应用。
- `BusinessApplication.update()` 调用 `rename()` 修改名称，再调用 `save()` 保存自身。已有 ID，跳过新增时的编码查重。
- Catalog 转换返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/FullPowerBusinessApplicationService.java#L45)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/BusinessApplicationCatalogService.java#L27)　·　[顺序图](sequence/04-updateApplication.drawio)

## 5. changeApplicationStatus

需求
> 管理者可启停接入应用，停用后禁止登录该应用，其下权限随之失效。

**输入**　`Long applicationId`、`ResourceStatus status`

**输出**　`ApplicationResult`

业务规则

- `load()` 获取应用，调用 `BusinessApplication.changeStatus()`。
- 新旧状态相同时直接返回 `this`。有变化时修改状态，调用 `save()` 保存自身。
- 应用自行加载完整权限目录、规则和角色，调用 `requireValidRolePermissions()` 检查变更后的授权。失败时由外层事务回滚。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/FullPowerBusinessApplicationService.java#L53)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/BusinessApplicationCatalogService.java#L27)　·　[顺序图](sequence/05-changeApplicationStatus.drawio)

## 6. deleteApplication

需求
> 管理者可删除接入应用，删除前须确保应用下无权限和 API。

**输入**　`Long applicationId`

**输出**　`void`

业务规则

- `load()` 获取应用并装配依赖，应用服务调用 `BusinessApplication.delete()`。
- 应用自行通过 `ApplicationUsageGateway` 查询权限、API 引用，调用 `requireDeletable()` 判断。
- 校验通过后，先删除本应用的全部会话，再调用应用仓储删除自身。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/FullPowerBusinessApplicationService.java#L60)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/BusinessApplicationCatalogService.java#L27)　·　[顺序图](sequence/06-deleteApplication.drawio)

# 五、三套实现对照

| 关注点 | Structured | Ddd | FullPower |
| --- | --- | --- | --- |
| 新增时编码查重 | Service 查 JPA 仓储 | 应用服务查领域仓储 | `BusinessApplication.save()` 仅在新增时查重 |
| 改名 | 修改托管实体 | 应用服务调用 `rename()` 并保存 | `update()` 改名并保存自身 |
| 重复提交相同状态 | 设置状态并校验角色权限 | `changeStatus()` 返回 false，应用服务提前返回 | `changeStatus()` 直接返回自身 |
| 删除 | Service 查引用并清理会话 | 应用服务查引用，应用判断 | 应用自己查引用、判断并删除 |

停用应用会影响整个应用下的有效权限。读 `changeApplicationStatus()` 时，可以接着看 [constraint 模块](../constraint/README.md) 如何检查角色与权限的关系。
