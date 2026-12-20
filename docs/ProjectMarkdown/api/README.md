# api 模块 · 应用 API

## 需求

[需求说明（通俗版）](../../01-requirements/需求说明（通俗版）.md#应用权限与-api) 原文节选

> - 管理者可登记、查询、修改和删除应用的 API（删除前须先解除与所有权限的关联），并建立或解除 API 与权限的关联。
> - 登记 API 时须填写所属应用、接口标识（`operationId`）、请求方法和请求路径。接口标识由接入应用提供，最长 128 个字符。同一应用内，接口标识不能重复，请求方法与路径的组合也不能重复。
> - 一个 API 可以关联多个权限，用户拥有其中任意一个有效权限即可访问该 API。

## 用例

- 查询接口列表 listApis *GET /api/v1/applications/{applicationId}/apis*　[顺序图](sequence/01-listApis.drawio)　[测试 · apiLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)
- 查询接口详情 getApi *GET /api/v1/applications/{applicationId}/apis/{apiId}*　[顺序图](sequence/02-getApi.drawio)　[测试 · apiLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)
- 新增接口 createApi *POST /api/v1/applications/{applicationId}/apis*　[顺序图](sequence/03-createApi.drawio)　[测试 · apiLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)
- 修改接口 updateApi *PUT /api/v1/applications/{applicationId}/apis/{apiId}*　[顺序图](sequence/04-updateApi.drawio)　[测试 · apiBinding()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)
- 删除接口 deleteApi *DELETE /api/v1/applications/{applicationId}/apis/{apiId}*　[顺序图](sequence/05-deleteApi.drawio)　[测试 · apiBinding()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)

# 一、公共基础能力

[领域模型类图 · Ddd 与 FullPower](api-domain.drawio)　·　[共享基础能力](../共享基础能力.md)　·　[项目解读指南](../README.md)

- [ApiController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/api/ApiController.java) → [ApiUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/api/ApiUseCase.java)

`applicationId` 来自路径。`apiId` 是权限系统内的记录 ID，`operationId` 是接入应用用于鉴权的接口标识。登记接口与检查当前用户能否调用这个接口分属两个用例，后者见 [auth 的 getApiAuthority](../auth/README.md)。

**测试入口**　[CatalogCases](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)

# 二、StructuredApiService

`StructuredApiService` 直接使用应用、API、权限以及 API 与权限关联表的 JPA 仓储。新增和修改共用 `saveApi()`，在这个方法里可以看到查重、校验权限和维护关联的完整顺序。

**源码**　[StructuredApiService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/api/StructuredApiService.java)

## 1. listApis

需求
> 管理者可查询指定应用下的 API 及其关联权限。

**输入**　`Long applicationId`、`ListApisQuery query`（keyword《接口标识或路径》，permissionId，httpMethod，page，pageSize）

**输出**　`PageResult<ApiResult>`

业务规则

- `requireApplicationExists()` 检查目标应用，`ApiJpaRepository.findByApplicationId()` 查询该应用的全部接口。
- `ApiPermissionJpaRepository.findByApiIdIn()` 批量查询关联，按 API ID 分组。
- 按请求方法和关键字筛选。`StructuredPages.matches()` 匹配接口标识或路径。
- 按 API ID 升序排列，`toResult()` 组装接口和权限 ID。若指定 `permissionId`，再筛选关联了该权限的接口。
- `StructuredPages.page()` 对最终结果分页。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/api/StructuredApiService.java#L41)　·　[顺序图](sequence/01-listApis.drawio)

## 2. getApi

需求
> 管理者可查看指定应用下的 API 详情及其关联权限。

**输入**　`Long applicationId`、`Long apiId`

**输出**　`ApiResult`

业务规则

- 通过 `requireApi()` 校验 API 是否存在且属于指定应用。
- 通过 `findLinkedPermissionIds()` 查询 API 关联的权限 ID 集合。
- 通过 `toResult()` 组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/api/StructuredApiService.java#L60)　·　[顺序图](sequence/02-getApi.drawio)

## 3. createApi

需求
> 登记 API 时须填写所属应用、接口标识（`operationId`）、请求方法和请求路径。接口标识由接入应用提供，最长 128 个字符。同一应用内，接口标识不能重复，请求方法与路径的组合也不能重复。

**输入**　`Long applicationId`、`ConfigureApiCommand command`（operationId，httpMethod，path，permissionIds）

**输出**　`ApiResult`

业务规则

- 通过 `requireApplicationExists()` 校验应用是否存在。
- 创建 `ApiEntity`，设置所属应用。
- 通过私有方法 `saveApi()` 完成校验和保存。
    - `validateUniqueness()` 校验同一应用内接口标识、请求方法与路径组合分别唯一。
    - `validatePermissions()` 校验关联权限均存在且属于同一应用。
    - 设置 API 基本信息并保存。
    - `replacePermissionLinks()` 建立 API 与权限的关联。
- 通过 `toResult()` 组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/api/StructuredApiService.java#L67)　·　[顺序图](sequence/03-createApi.drawio)

## 4. updateApi

需求
> 管理者可修改应用的 API，并建立或解除 API 与权限的关联。

**输入**　`Long applicationId`、`Long apiId`、`ConfigureApiCommand command`（operationId，httpMethod，path，permissionIds）

**输出**　`ApiResult`

业务规则

- 通过 `requireApi()` 校验 API 是否存在且属于指定应用。
- 通过私有方法 `saveApi()` 完成校验和保存。
    - `validateUniqueness()` 校验双重唯一性，排除当前 API。
    - `validatePermissions()` 校验关联权限均存在且属于同一应用。
    - `findLinkedPermissionIds()` 获取原有关联权限。
    - 修改 API 基本信息并保存。
    - `replacePermissionLinks()` 根据新旧权限集合的差异更新关联。
        - 原有但现在没有的，解除关联。
        - 原来没有但现在有的，新增关联。
        - 未发生变化的，保留原有关联。
        - 传入空集合则解除全部关联。
- 通过 `toResult()` 组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/api/StructuredApiService.java#L77)　·　[顺序图](sequence/04-updateApi.drawio)

## 5. deleteApi

需求
> 管理者可删除应用的 API，删除前须先解除与所有权限的关联。

**输入**　`Long applicationId`、`Long apiId`

**输出**　`void`

业务规则

- 通过 `requireApi()` 校验 API 是否存在且属于指定应用。
- 通过 `ApiPermissionJpaRepository.existsByApiId()` 判断是否仍有关联权限，存在则拒绝删除。
- 通过 `ApiJpaRepository` 删除 API。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/api/StructuredApiService.java#L84)　·　[顺序图](sequence/05-deleteApi.drawio)

# 三、DddApiApplicationService

应用服务依赖 `BusinessApplicationRepository`、`ApiRepository` 和 `PermissionCatalogGateway`。`Api` 持有自己关联的权限 ID 集合，应用服务提供同应用的其他 API 和完整权限目录。

**源码**　[DddApiApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/api/DddApiApplicationService.java)

## 1. listApis

需求
> 管理者可查询指定应用下的 API 及其关联权限。

**输入**　`Long applicationId`、`ListApisQuery query`（keyword《接口标识或路径》，permissionId，httpMethod，page，pageSize）

**输出**　`PageResult<ApiResult>`

业务规则

- `requireApplication()` 确认应用存在，`ApiRepository.findByApplicationId()` 获取该应用的 API。
- `Api.matchesQuery()` 判断请求方法、关联权限和关键字。关键字匹配接口标识或请求路径，忽略大小写。
- 应用服务按 API ID 升序排列，统计总数并分页。`toResult()` 对每个接口的权限 ID 排序。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/api/DddApiApplicationService.java#L35)　·　[顺序图](sequence/01-listApis.drawio)

## 2. getApi

需求
> 管理者可查看指定应用下的 API 详情及其关联权限。

**输入**　`Long applicationId`、`Long apiId`

**输出**　`ApiResult`

业务规则

- `requireApi()` 按 ID 查询 API，通过 `Api.belongsTo()` 判断是否属于指定应用。不存在或不属于该应用都返回 `NOT_FOUND`。
- `toResult()` 直接读取 `Api` 的权限 ID 集合，排序并返回。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/api/DddApiApplicationService.java#L49)　·　[顺序图](sequence/02-getApi.drawio)

## 3. createApi

需求
> 登记 API 时须填写所属应用、接口标识（`operationId`）、请求方法和请求路径。接口标识由接入应用提供，最长 128 个字符。同一应用内，接口标识不能重复，请求方法与路径的组合也不能重复。

**输入**　`Long applicationId`、`ConfigureApiCommand command`（operationId，httpMethod，path，permissionIds）

**输出**　`ApiResult`

业务规则

- `requireApplication()` 确认应用存在，`Api.register()` 创建尚未关联权限的 API。
- `configureAndSave()` 获取同一应用的接口，交给 `Api.requireUniqueAmong()` 检查接口标识和“请求方法 + 路径”。任一重复都拒绝。
- `PermissionCatalogGateway.loadAll()` 加载目录。`Api.configurePermissions()` 通过 `ensureAllExist()` 检查权限存在，再逐项用 `requireCanLink()` 检查是否属于同一应用。
- 应用服务调用 `ApiRepository.save()` 保存 API 及关联，转换返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/api/DddApiApplicationService.java#L56)　·　[顺序图](sequence/03-createApi.drawio)

## 4. updateApi

需求
> 管理者可修改应用的 API，并建立或解除 API 与权限的关联。

**输入**　`Long applicationId`、`Long apiId`、`ConfigureApiCommand command`（operationId，httpMethod，path，permissionIds）

**输出**　`ApiResult`

业务规则

- `requireApi()` 确认接口归属。`Api.update()` 修改接口标识、请求方法和路径，保留所属应用。
- `configureAndSave()` 再次调用 `requireUniqueAmong()`，比较时跳过当前 API。
- `configurePermissions()` 校验并替换完整权限集合，传空集合时解除全部关联。应用服务调用 `save()` 保存。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/api/DddApiApplicationService.java#L65)　·　[顺序图](sequence/04-updateApi.drawio)

## 5. deleteApi

需求
> 管理者可删除应用的 API，删除前须先解除与所有权限的关联。

**输入**　`Long applicationId`、`Long apiId`

**输出**　`void`

业务规则

- `requireApi()` 获取指定应用的 API。
- `Api.requireDeletable()` 检查关联权限 ID 集合，非空时拒绝删除。
- 应用服务调用 `ApiRepository.delete()` 删除 API。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/api/DddApiApplicationService.java#L74)　·　[顺序图](sequence/05-deleteApi.drawio)

# 四、FullPowerApiApplicationService

应用服务只注入 `ApiCatalogService`。Catalog 通过应用仓储确认应用存在，并把 `ApiDependencies` 装配给需要执行业务的 API。`Api` 可以自己取得同应用的接口及权限目录。

**源码**　[FullPowerApiApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/FullPowerApiApplicationService.java)　·　[ApiCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java)

## 1. listApis

需求
> 管理者可查询指定应用下的 API 及其关联权限。

**输入**　`Long applicationId`、`ListApisQuery query`（keyword《接口标识或路径》，permissionId，httpMethod，page，pageSize）

**输出**　`PageResult<ApiResult>`

业务规则

- 应用服务转发给 `ApiCatalogService.listApis()`。Catalog 通过 `requireApplication()` 检查应用存在，查询该应用下的全部 API。
- 每个 `Api` 调用 `matchesQuery()`，检查请求方法、关联权限、接口标识或路径关键字。
- Catalog 按 API ID 升序排列，分页并调用 `toResult()`。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/FullPowerApiApplicationService.java#L26)　·　[Catalog.listApis()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java#L53)　·　[顺序图](sequence/01-listApis.drawio)

## 2. getApi

需求
> 管理者可查看指定应用下的 API 详情及其关联权限。

**输入**　`Long applicationId`、`Long apiId`

**输出**　`ApiResult`

业务规则

- `ApiCatalogService.getApi()` 调用 `load()`，按 ID 查 API，用 `belongsTo()` 判断所属应用。查不到或应用不符都拒绝。
- 给 API 装配依赖，`toResult()` 返回接口资料和排序后的权限 ID。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/FullPowerApiApplicationService.java#L32)　·　[Catalog.getApi()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java#L28)　·　[顺序图](sequence/02-getApi.drawio)

## 3. createApi

需求
> 登记 API 时须填写所属应用、接口标识（`operationId`）、请求方法和请求路径。接口标识由接入应用提供，最长 128 个字符。同一应用内，接口标识不能重复，请求方法与路径的组合也不能重复。

**输入**　`Long applicationId`、`ConfigureApiCommand command`（operationId，httpMethod，path，permissionIds）

**输出**　`ApiResult`

业务规则

- `ApiCatalogService.createApi()` 确认应用存在，调用 `Api.register()` 创建 API，`attach()` 装配依赖。
- `Api.saveWithPermissions()` 自行查出同应用的接口，调用 `requireUniqueAmong()` 检查两项唯一性。
- 自行加载权限目录，调用 `configurePermissions()` 检查权限存在且属于本应用，替换权限集合。
- API 调用自己的仓储保存并重新装配依赖，Catalog 转换结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/FullPowerApiApplicationService.java#L39)　·　[Catalog.createApi()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java#L41)　·　[顺序图](sequence/03-createApi.drawio)

## 4. updateApi

需求
> 管理者可修改应用的 API，并建立或解除 API 与权限的关联。

**输入**　`Long applicationId`、`Long apiId`、`ConfigureApiCommand command`（operationId，httpMethod，path，permissionIds）

**输出**　`ApiResult`

业务规则

- `ApiCatalogService.load()` 查询接口、核对应用并装配依赖。
- 应用服务调用四个参数的 `Api.update()`。它先调用三个参数的重载修改基本信息，再调用 `saveWithPermissions()`。
- `Api` 查重时排除自身，校验并替换权限集合，保存自身。空集合表示解除全部关联。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/FullPowerApiApplicationService.java#L46)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java#L33)　·　[顺序图](sequence/04-updateApi.drawio)

## 5. deleteApi

需求
> 管理者可删除应用的 API，删除前须先解除与所有权限的关联。

**输入**　`Long applicationId`、`Long apiId`

**输出**　`void`

业务规则

- `load()` 获取并装配指定应用的 API。
- `Api.delete()` 先调用 `requireDeletable()` 检查关联权限。仍有权限时拒绝，否则通过自身的 `ApiRepository` 删除。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/FullPowerApiApplicationService.java#L55)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java#L33)　·　[顺序图](sequence/05-deleteApi.drawio)

# 五、三套实现对照

| 关注点 | Structured | Ddd | FullPower |
| --- | --- | --- | --- |
| 三个筛选条件 | Service 过滤，`StructuredPages` 辅助匹配 | 应用服务调用 `Api.matchesQuery()` | Catalog 调用 `Api.matchesQuery()` |
| 两项唯一性 | `validateUniqueness()` 查数据并判断 | 应用服务查数据，`Api.requireUniqueAmong()` 判断 | `Api.saveWithPermissions()` 查数据并调用同名判断 |
| 维护关联 | `replacePermissionLinks()` 按差集更新 | 应用服务保存配置好的 API | API 自行保存 |

从 API 侧提交 `permissionIds`，从 [permission](../permission/README.md) 侧提交 `apiIds`。两边修改的是同一组关联。
