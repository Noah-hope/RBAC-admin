# permission 模块 · 菜单与按钮权限

## 需求

[需求说明（通俗版）](../../01-requirements/需求说明（通俗版）.md#应用权限与-api) 原文节选

> - 权限分为菜单权限和按钮权限两类。
> - 管理者可按应用查看权限树，新增、修改、启停和删除菜单权限与按钮权限（删除前须未分配给角色、未关联 API 且未被约束规则引用；删除菜单权限时还须确保其下无按钮权限）。
> - 按钮权限的所属菜单可设为“无”：
>   - 当按钮有所属菜单时，角色拥有该按钮权限必须同时拥有其所属菜单权限（菜单权限可通过继承获得）；所属菜单停用后，其下按钮权限随之失效。
>   - 当按钮无所属菜单时，该按钮权限可独立授予，不受菜单权限限制。
> - 已停用的权限不参与有效权限计算；重新启用后恢复生效，但须满足当前授权约束。
> - 一个 API 可以关联多个权限，用户拥有其中任意一个有效权限即可访问该 API。

## 用例

- 查询权限树 listPermissions *GET /api/v1/applications/{applicationId}/permissions*　[顺序图](sequence/01-listPermissions.drawio)　[测试 · permissionLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)
- 查询权限详情 getPermission *GET /api/v1/applications/{applicationId}/permissions/{permissionId}*　[顺序图](sequence/02-getPermission.drawio)　[测试 · permissionLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)
- 新增权限 createPermission *POST /api/v1/applications/{applicationId}/permissions*　[顺序图](sequence/03-createPermission.drawio)　[测试 · menu()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)
- 修改权限 updatePermission *PUT /api/v1/applications/{applicationId}/permissions/{permissionId}*　[顺序图](sequence/04-updatePermission.drawio)　[测试 · permissionLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)
- 启停权限 changePermissionStatus *PATCH /api/v1/applications/{applicationId}/permissions/{permissionId}/status*　[顺序图](sequence/05-changePermissionStatus.drawio)　[测试 · menu()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)
- 删除权限 deletePermission *DELETE /api/v1/applications/{applicationId}/permissions/{permissionId}*　[顺序图](sequence/06-deletePermission.drawio)　[测试 · menu()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)

# 一、公共基础能力

[领域模型类图 · Ddd 与 FullPower](permission-domain.drawio)　·　[共享基础能力](../共享基础能力.md)　·　[项目解读指南](../README.md)

- [PermissionController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/permission/PermissionController.java) → [PermissionUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/permission/PermissionUseCase.java)

`PermissionResult` 返回所属应用、名称、编码、类型、状态、上级菜单 ID 和关联 API ID。`parentId` 为空的记录可能是菜单，也可能是独立按钮，读权限树时还要看 `type`。

**测试入口**　[CatalogCases](../../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java)

# 二、StructuredPermissionService

`StructuredPermissionService` 直接查询应用、权限、API、API 权限关联、角色权限关联和约束成员。新增和修改共用 `savePermission()`，菜单归属或状态变化时由 `StructuredConstraints` 复核存量授权。

**源码**　[StructuredPermissionService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/permission/StructuredPermissionService.java)

## 1. listPermissions

需求
> 按应用查询菜单和按钮，用 parentId 表达归属，同时返回每项权限关联的 API。

**输入**　`Long applicationId`

**输出**　`List<PermissionResult>`

业务规则

- 校验应用是否存在
    - 通过私有方法 `requireApplicationExists()` 校验应用存在性。
- 查询应用下的全部权限
    - 通过 `PermissionJpaRepository` 查询所有菜单权限和按钮权限，包括已停用的权限。
- 查询权限关联的 API
    - 通过 `ApiPermissionJpaRepository` 批量查询权限与 API 的关联关系。
    - 得到权限 ID 与 API ID 列表的映射。
- 组装返回结果
    - 通过私有方法 `toResult()` 组装权限信息及关联的 API ID 列表。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/permission/StructuredPermissionService.java#L47)　·　[顺序图](sequence/01-listPermissions.drawio)

## 2. getPermission

需求
> 查询单个权限及关联的 API ID 列表。

**输入**　`Long applicationId`、`Long permissionId`

**输出**　`PermissionResult`

业务规则

- 查询并校验权限
    - 通过私有方法 `requirePermission()` 查询权限，校验权限是否存在且属于指定应用。
- 查询权限关联的 API
    - 通过私有方法 `findLinkedApiIds()` 获取该权限关联的 API ID 列表。
- 组装返回结果
    - 通过私有方法 `toResult()` 组装权限信息及关联的 API ID 列表。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/permission/StructuredPermissionService.java#L58)　·　[顺序图](sequence/02-getPermission.drawio)

## 3. createPermission

需求
> 在指定应用中新增菜单或按钮，可同时关联本应用的多个 API。

**输入**　`Long applicationId`、`ConfigurePermissionCommand command`（name，code，type，parentId，apiIds）

**输出**　`PermissionResult`

业务规则

- 校验应用是否存在
    - 通过私有方法 `requireApplicationExists()` 校验应用存在性。
- 创建权限
    - 创建 `PermissionEntity`，设置所属应用，默认启用。
- 通过私有方法 `savePermission()` 完成以下操作
    - 校验权限标识在应用内是否唯一。
    - 通过 `validateMenu()` 校验菜单归属及权限类型。
        - 菜单不能有所属菜单。
        - 按钮可以独立存在，也可以归属于同一应用下的菜单。
        - 登录权限 `application:login` 必须为独立按钮。
    - 通过 `validateApis()` 校验关联的 API 是否存在且属于同一应用。
    - 保存权限信息。
    - 通过 `replaceApiLinks()` 建立权限与 API 的关联关系。
    - 通过 `toResult()` 组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/permission/StructuredPermissionService.java#L65)　·　[顺序图](sequence/03-createPermission.drawio)

## 4. updatePermission

需求
> 修改权限资料、菜单归属和 API 关联。如果更换了所属菜单，还要检查已有角色配置。

**输入**　`Long applicationId`、`Long permissionId`、`ConfigurePermissionCommand command`（name，code，type，parentId，apiIds）

**输出**　`PermissionResult`

业务规则

- 查询并校验权限
    - 通过私有方法 `requirePermission()` 校验权限是否存在且属于指定应用。
- 通过私有方法 `savePermission()` 完成以下操作
    - 校验权限标识在应用内是否唯一，排除自身。
    - 通过 `validateMenu()` 校验菜单归属及权限类型。
        - 按钮只能归属于同一应用下的菜单，不能归属于自身。
        - 存在下属按钮的菜单不能修改为按钮。
        - 登录权限 `application:login` 必须为独立按钮。
    - 通过 `validateApis()` 校验关联的 API 是否存在且属于同一应用。
    - 判断所属菜单是否发生变化，获取原有关联的 API ID 集合。
    - 更新并保存权限信息，保留原有启停状态。
    - 通过 `replaceApiLinks()` 根据新旧 API 集合的差异更新关联关系。
    - 如果所属菜单发生变化，通过 `StructuredConstraints.validateRolePermissions()` 校验角色的菜单权限完整性及 RP 授权约束。
    - 通过 `toResult()` 组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/permission/StructuredPermissionService.java#L76)　·　[顺序图](sequence/04-updatePermission.drawio)

## 5. changePermissionStatus

需求
> 停用权限后该权限不再生效，停用菜单还会让其下按钮失效。重新启用时须满足当前授权约束。

**输入**　`Long applicationId`、`Long permissionId`、`ResourceStatus status`

**输出**　`PermissionResult`

业务规则

- 查询并校验权限
    - 通过私有方法 `requirePermission()` 校验权限是否存在且属于指定应用。
- 修改权限状态
    - 通过 `setStatus()` 修改权限的启停状态。
- 校验存量授权
    - 通过 `StructuredConstraints.validateRolePermissions()` 校验角色的菜单权限完整性及 RP 授权约束。
    - 如果违反约束，则回滚本次状态变更。
- 组装返回结果
    - 通过 `findLinkedApiIds()` 获取关联的 API ID 列表。
    - 通过 `toResult()` 组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/permission/StructuredPermissionService.java#L83)　·　[顺序图](sequence/05-changePermissionStatus.drawio)

## 6. deletePermission

需求
> 删除前须解除角色、API 和规则引用。删除菜单前还须移走下属按钮。

**输入**　`Long applicationId`、`Long permissionId`

**输出**　`void`

业务规则

- 查询并校验权限
    - 通过私有方法 `requirePermission()` 校验权限是否存在且属于指定应用。
- 校验权限是否允许删除
    - 通过 `RolePermissionJpaRepository` 检查是否已分配给角色。
    - 通过 `ApiPermissionJpaRepository` 检查是否已关联 API。
    - 通过 `PermissionJpaRepository` 检查是否存在下属按钮。
    - 通过 `ConstraintMemberJpaRepository` 检查是否被 RP 约束规则引用，包括已停用的规则。
    - 任一条件成立则拒绝删除。
- 删除权限
    - 通过 `PermissionJpaRepository` 删除权限。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/permission/StructuredPermissionService.java#L93)　·　[顺序图](sequence/06-deletePermission.drawio)

# 三、DddPermissionApplicationService

应用服务负责准备菜单、权限目录和 API，调用 `Permission` 校验权限自身配置。`Api` 判断关联是否变化，`AuthorizationConstraints` 复核角色权限。`PermissionUsageGateway` 查询删除前的外部引用。

**源码**　[DddPermissionApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/permission/DddPermissionApplicationService.java)

## 1. listPermissions

需求
> 按应用查询菜单和按钮，用 parentId 表达归属，同时返回每项权限关联的 API。

**输入**　`Long applicationId`

**输出**　`List<PermissionResult>`

业务规则

- `requireApplication()` 检查应用存在，`ApiRepository.findByApplicationId()` 获取该应用的接口。
- 遍历每个 API 的直接权限，建立“权限 ID → API ID 列表”的映射。
- 通过 `PermissionRepository.findByApplicationId()` 查询权限，调用双参数 `toResult()` 返回节点及排序后的 API ID。没有关联时传空列表。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/permission/DddPermissionApplicationService.java#L48)　·　[顺序图](sequence/01-listPermissions.drawio)

## 2. getPermission

需求
> 查询单个权限及关联的 API ID 列表。

**输入**　`Long applicationId`、`Long permissionId`

**输出**　`PermissionResult`

业务规则

- `requirePermission()` 调用 `findById()`，通过 `Permission.belongsTo()` 校验所属应用。不属于指定应用时按权限不存在处理。
- 单参数 `toResult()` 通过 `ApiRepository.findByPermissionId()` 查询关联 API，再交给双参数重载转换。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/permission/DddPermissionApplicationService.java#L62)　·　[顺序图](sequence/02-getPermission.drawio)

## 3. createPermission

需求
> 在指定应用中新增菜单或按钮，可同时关联本应用的多个 API。

**输入**　`Long applicationId`、`ConfigurePermissionCommand command`（name，code，type，parentId，apiIds）

**输出**　`PermissionResult`

业务规则

- `requireApplication()` 检查应用，`requireAvailable()` 在本应用内检查权限编码唯一性。
- `menu()` 获取可选菜单。`Permission.create()` 建立启用的权限，通过 `changeMenu()` 检查按钮和菜单的关系。`application:login` 必须是独立按钮。
- `savePermission()` 找齐指定 API，通过 `Api.requireCanLink()` 检查是否属于同一应用。
- 应用服务先保存权限取得 ID，再调用 `Api.synchronizePermission()` 建立关联，只保存实际变化的 API。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/permission/DddPermissionApplicationService.java#L69)　·　[顺序图](sequence/03-createPermission.drawio)

## 4. updatePermission

需求
> 修改权限资料、菜单归属和 API 关联。如果更换了所属菜单，还要检查已有角色配置。

**输入**　`Long applicationId`、`Long permissionId`、`ConfigurePermissionCommand command`（name，code，type，parentId，apiIds）

**输出**　`PermissionResult`

业务规则

- `requirePermission()` 检查权限归属。`requireAvailable()` 查重时排除当前权限。
- 取得新菜单及 `hasButtons()` 的结果，交给 `Permission.update()`。已有下级按钮的菜单不能改成按钮，按钮不能把自身设为菜单。方法返回所属菜单是否变化。
- `savePermission()` 合并原有关联与本次指定的 API，先校验目标 API，再保存权限。`Api.synchronizePermission()` 按目标集合增加或解除关联，未变化的 API 跳过保存。
- 只有所属菜单发生变化时才调用 `checkRolePermissions()`，加载最新目录，复核按钮所属菜单和 RP 约束。违规时整体回滚。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/permission/DddPermissionApplicationService.java#L80)　·　[顺序图](sequence/04-updatePermission.drawio)

## 5. changePermissionStatus

需求
> 停用权限后该权限不再生效，停用菜单还会让其下按钮失效。重新启用时须满足当前授权约束。

**输入**　`Long applicationId`、`Long permissionId`、`ResourceStatus status`

**输出**　`PermissionResult`

业务规则

- `requirePermission()` 获取权限。`Permission.changeStatus()` 返回是否发生变化。
- 状态相同时直接转换结果。发生变化时应用服务保存权限，再调用 `checkRolePermissions()`。
- `AuthorizationConstraints.requireValidRolePermissions()` 检查新状态下的菜单完整性和 RP 约束，最后返回关联 API。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/permission/DddPermissionApplicationService.java#L95)　·　[顺序图](sequence/05-changePermissionStatus.drawio)

## 6. deletePermission

需求
> 删除前须解除角色、API 和规则引用。删除菜单前还须移走下属按钮。

**输入**　`Long applicationId`、`Long permissionId`

**输出**　`void`

业务规则

- 加载权限，通过 `PermissionUsageGateway` 查询角色、API 和规则引用，通过 `PermissionRepository.hasButtons()` 查询下级按钮。
- `Permission.requireDeletable()` 判断四项条件，存在任意引用就拒绝。
- 校验通过后，应用服务调用 `PermissionRepository.delete()`。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/permission/DddPermissionApplicationService.java#L108)　·　[顺序图](sequence/06-deletePermission.drawio)

# 四、FullPowerPermissionApplicationService

应用服务只注入 `PermissionCatalogService`。Catalog 负责查应用、加载权限、装配 `PermissionDependencies` 和返回结果。`Permission` 自己查询菜单、权限和 API，负责保存并决定何时复核角色授权。

**源码**　[FullPowerPermissionApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/FullPowerPermissionApplicationService.java)　·　[PermissionCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/PermissionCatalogService.java)

## 1. listPermissions

需求
> 按应用查询菜单和按钮，用 parentId 表达归属，同时返回每项权限关联的 API。

**输入**　`Long applicationId`

**输出**　`List<PermissionResult>`

业务规则

- `PermissionCatalogService.listPermissions()` 先确认应用存在，再查询该应用下的 API。
- Catalog 遍历每个接口的权限 ID，按权限汇总 API ID。
- 查询应用下全部权限，用双参数 `toResult()` 组装节点。列表转换时复用已经查好的关联。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/FullPowerPermissionApplicationService.java#L25)　·　[Catalog.listPermissions()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/PermissionCatalogService.java#L53)　·　[顺序图](sequence/01-listPermissions.drawio)

## 2. getPermission

需求
> 查询单个权限及关联的 API ID 列表。

**输入**　`Long applicationId`、`Long permissionId`

**输出**　`PermissionResult`

业务规则

- `PermissionCatalogService.getPermission()` 调用 `load()`，通过 `belongsTo()` 核对应用，再调用 `attach()`。
- 单参数 `toResult()` 先查 `findByPermissionId()`，双参数重载对 API ID 排序并转换结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/FullPowerPermissionApplicationService.java#L31)　·　[Catalog.getPermission()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/PermissionCatalogService.java#L28)　·　[顺序图](sequence/02-getPermission.drawio)

## 3. createPermission

需求
> 在指定应用中新增菜单或按钮，可同时关联本应用的多个 API。

**输入**　`Long applicationId`、`ConfigurePermissionCommand command`（name，code，type，parentId，apiIds）

**输出**　`PermissionResult`

业务规则

- Catalog 确认应用存在，调用 `Permission.create()` 创建启用的权限。装配依赖后调用 `configureAndSave()`。
- 权限自行调用 `requireAvailable()` 查重，通过 `menu()` 加载上级，`changeMenu()` 校验类型、菜单归属和独立登录按钮规则。
- `saveConfiguration()` 调用 `saveWithApis()`，校验 API 存在且属于同一应用，保存自身并同步关联。新权限没有存量授权，跳过菜单变更复核。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/FullPowerPermissionApplicationService.java#L38)　·　[Catalog.createPermission()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/PermissionCatalogService.java#L41)　·　[顺序图](sequence/03-createPermission.drawio)

## 4. updatePermission

需求
> 修改权限资料、菜单归属和 API 关联。如果更换了所属菜单，还要检查已有角色配置。

**输入**　`Long applicationId`、`Long permissionId`、`ConfigurePermissionCommand command`（name，code，type，parentId，apiIds）

**输出**　`PermissionResult`

业务规则

- Catalog 通过 `load()` 获取并装配权限。`Permission.update()` 自行查重，记住原菜单 ID，加载新菜单并查询是否有下级按钮。
- 调用另一个 `update()` 重载校验最终类型和菜单归属，更新资料，保留状态。
- `saveWithApis()` 找齐新旧 API，保存权限后调用 `Api.synchronizePermission()`，只保存关联发生变化的接口。
- `saveConfiguration()` 比较新旧菜单 ID，已有权限更换菜单时调用 `checkRolePermissions()` 复核存量授权。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/FullPowerPermissionApplicationService.java#L45)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/PermissionCatalogService.java#L33)　·　[顺序图](sequence/04-updatePermission.drawio)

## 5. changePermissionStatus

需求
> 停用权限后该权限不再生效，停用菜单还会让其下按钮失效。重新启用时须满足当前授权约束。

**输入**　`Long applicationId`、`Long permissionId`、`ResourceStatus status`

**输出**　`PermissionResult`

业务规则

- Catalog 加载权限，`Permission.changeStatus()` 比较新旧状态。相同时直接返回 `this`。
- 发生变化时权限保存自身，并调用 `checkRolePermissions()`，加载权限目录和角色、规则，交给 `requireValidRolePermissions()` 检查。
- Catalog 查询关联 API 并转换结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/FullPowerPermissionApplicationService.java#L54)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/PermissionCatalogService.java#L33)　·　[顺序图](sequence/05-changePermissionStatus.drawio)

## 6. deletePermission

需求
> 删除前须解除角色、API 和规则引用。删除菜单前还须移走下属按钮。

**输入**　`Long applicationId`、`Long permissionId`

**输出**　`void`

业务规则

- Catalog 加载权限并装配依赖，应用服务调用 `Permission.delete()`。
- 权限自行查角色、API、规则引用和下级按钮，调用 `requireDeletable()`。任一项存在都拒绝删除。
- 全部解除后，权限通过自己的仓储删除自身。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/FullPowerPermissionApplicationService.java#L61)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/PermissionCatalogService.java#L33)　·　[顺序图](sequence/06-deletePermission.drawio)

# 五、三套实现对照

| 关注点 | Structured | Ddd | FullPower |
| --- | --- | --- | --- |
| 菜单是否变化 | Service 比较 | `Permission.update()` 返回布尔值 | `Permission.saveConfiguration()` 比较 |
| 哪些接口要保存 | Service 按差集更新关联表 | 应用服务根据 `Api.synchronizePermission()` 的返回值保存 | `Permission.saveWithApis()` 根据同一判断保存 |
| 谁发起 RP 校验 | Service | 应用服务 | `Permission` 自身 |

**为什么有两个 `toResult()`**

Ddd 和 FullPower 都有两个重载。已经知道 API ID 时，双参数版本直接转换。只拿到单个权限时，单参数版本先补查关联，再复用双参数版本。Ddd 写入后直接使用传入的 ID，FullPower 写入后经 Catalog 再查一次。
