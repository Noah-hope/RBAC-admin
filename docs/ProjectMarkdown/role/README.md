# role 模块 · 角色与角色继承

## 需求

[需求说明（通俗版）](../../01-requirements/需求说明（通俗版）.md#角色与角色继承) 原文节选

> - 管理者可查询、新增、修改、启停和删除角色（删除前须满足无用户持有、无父角色和子角色、且未被约束规则引用），为角色配置权限，并为用户分配或撤销角色；上述授权操作立即生效，无需审批。
> - 角色不与应用绑定，一个角色可以拥有多个应用中的权限。
> - 角色名称去除首尾空白后全局唯一。停用角色保留名称，删除角色后可重新使用该名称。
> - 一个用户可以拥有多个角色。
> - 管理者可一次为多个用户分配或撤销多个直接角色，其他角色保持不变。系统逐人检查管理范围，按整批变更后的结果校验约束，任一检查失败则整批不生效。
> - 一个角色可以继承多个父角色，支持多层继承，禁止自继承和循环继承。
> - 用户通过直接分配的角色及其继承关系获得权限；相同权限只计一次，已停用的角色不提供权限。
> - 管理者可查看管理范围内用户的有效权限，也可查看指定角色的有效权限。用户可查看本人的有效权限。每项权限只展示一次。
> - 权限生效时，保留全部有效来源路径，排除失效路径。同一角色通过不同路径提供同一权限时，分别保留每条有效路径。直接授权和继承授权同时生效时，两者均保留。
> - 管理者查看用户或角色的未生效权限时，可查看全部原配置路径。本人权限查询只展示生效权限。

角色可以跨应用配置权限。用户是否持有某个角色由 [user](../user/README.md) 维护。这里的直接父角色和直接权限属于角色本身。

## 用例

- 查询角色列表 listRoles *GET /api/v1/roles*　[顺序图](sequence/01-listRoles.drawio)　[测试 · roleLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java)
- 查询角色详情 getRole *GET /api/v1/roles/{roleId}*　[顺序图](sequence/02-getRole.drawio)　[测试 · roleLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java)
- 新增角色 createRole *POST /api/v1/roles*　[顺序图](sequence/03-createRole.drawio)　[测试 · roleLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java)
- 修改角色 updateRole *PUT /api/v1/roles/{roleId}*　[顺序图](sequence/04-updateRole.drawio)　[测试 · roleCycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java)
- 启停角色 changeRoleStatus *PATCH /api/v1/roles/{roleId}/status*　[顺序图](sequence/05-changeRoleStatus.drawio)　[测试 · diamond()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java)
- 查看角色有效权限与来源 getRoleAuthorization *GET /api/v1/roles/{roleId}/authorization*　[顺序图](sequence/06-getRoleAuthorization.drawio)　[测试 · diamond()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java)
- 删除角色 deleteRole *DELETE /api/v1/roles/{roleId}*　[顺序图](sequence/07-deleteRole.drawio)　[测试 · roleCycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java)

# 一、公共基础能力

[领域模型类图 · Ddd 与 FullPower](role-domain.drawio)　·　[共享基础能力](../共享基础能力.md)　·　[项目解读指南](../README.md)

- [RoleController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/role/RoleController.java) → [RoleUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/role/RoleUseCase.java)

- `RoleResult` 包含 id、status、name、description、parentRoleIds 和 permissionIds。列表和详情只返回直接配置。
- `RoleAuthorizationResult` 展开继承，回答“最终有哪些权限、从哪条路径获得”。可按权限所属应用筛选。

**测试入口**　[RoleCases](../../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java)

# 二、StructuredRoleService

六个 JPA 仓储分别维护角色、角色权限、权限、角色继承、用户角色和规则成员。`StructuredGrants` 展开授权路径，`StructuredConstraints` 检查配置和约束，`ProtectedData` 负责权限集合的完整性校验。

新增和修改都调用 `save()`。`saveRole()` 负责写入基本资料并转换角色重名错误。`result()` 有两个重载，分别用于单个角色和已批量加载关联的列表。

**源码**　[StructuredRoleService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java)

## 1. listRoles

需求
> 按角色名称、描述和状态分页查询角色，同时返回直接父角色与直接权限。

**输入**　`ListRolesQuery query`（keyword《角色名或描述》，status，page，pageSize）

**输出**　`PageResult<RoleResult>`

业务规则

- 通过 `RoleJpaRepository.findAll()` 查询全部角色。
- 根据查询条件筛选角色。
    - 角色状态。
    - 通过 `StructuredPages.matches()` 对角色名称和描述进行模糊匹配。
- 按角色 ID 升序排列，通过 `StructuredPages.page()` 完成分页。
- 批量查询当前页角色的关联数据。
    - 通过 `RoleInheritanceJpaRepository` 查询直接父角色。
    - 通过 `RolePermissionJpaRepository` 查询直接权限。
    - 最终得到角色 ID 与直接父角色 ID 列表、直接权限 ID 列表的两个映射。
- 通过私有方法 `result()` 校验角色权限集合的完整性，排序并组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L56)　·　[顺序图](sequence/01-listRoles.drawio)

## 2. getRole

需求
> 查看角色基本资料、直接父角色及直接权限。

**输入**　`Long roleId`

**输出**　`RoleResult`

业务规则

- 通过私有方法 `require()` 查询角色并校验角色是否存在。
- 通过单参数私有方法 `result()` 查询角色的关联数据。
    - 通过 `RoleInheritanceJpaRepository` 查询直接父角色。
    - 通过 `RolePermissionJpaRepository` 查询直接权限。
- 通过三参数私有方法 `result()` 校验角色权限集合的完整性，排序并组装返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L75)　·　[顺序图](sequence/02-getRole.drawio)

## 3. createRole

需求
> 新增角色时名称去除首尾空白后全局唯一。可同时设置多个父角色和跨应用的直接权限。

**输入**　`ConfigureRoleCommand command`（name，description，parentRoleIds《直接父角色》，permissionIds《直接权限》）

**输出**　`RoleResult`

业务规则

- 创建 `RoleEntity`，设置默认启用状态，初始化权限集合签名占位数据。
- 调用私有方法 `save()` 完成角色创建。
    - 去除角色名称首尾空白，校验角色名称全局唯一。
    - 通过 `StructuredGrants.requireRoles()` 校验父角色是否存在。
    - 通过 `PermissionJpaRepository` 校验直接权限是否存在。
    - 通过私有方法 `saveRole()` 保存角色基本信息并获取角色 ID。
    - 校验角色不能继承自身。
    - 保存角色继承关系和角色权限关系。
    - 通过 `ProtectedData` 计算角色权限集合签名。
    - 通过 `StructuredConstraints.validateRoleChange()` 校验变更后的完整配置。
        - 禁止循环继承。
        - 校验按钮权限的所属菜单权限。
        - 校验 RP 和 UR 的授权约束。
    - 通过三参数私有方法 `result()` 组装返回结果。
- 整个过程由事务管理，校验失败则全部回滚。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L81)　·　[顺序图](sequence/03-createRole.drawio)

## 4. updateRole

需求
> 替换角色的基本资料、父角色和直接权限。允许保留自己的名称，不能与其他角色重名，变更后仍须满足继承、菜单和授权约束。

**输入**　`Long roleId`、`ConfigureRoleCommand command`（name，description，parentRoleIds，permissionIds）

**输出**　`RoleResult`

业务规则

- 通过私有方法 `require()` 查询角色并校验角色是否存在。
- 调用私有方法 `save()` 完成角色修改。
    - 去除角色名称首尾空白，校验角色名称全局唯一，允许保留自身名称。
    - 校验父角色和直接权限是否存在。
    - 通过单参数私有方法 `result()` 查询原有父角色和直接权限，校验角色权限集合的完整性。
    - 通过 `saveRole()` 保存修改后的角色基本信息。
    - 校验角色不能继承自身。
    - 根据原有配置和新配置，差量更新角色继承关系和角色权限关系。
    - 通过 `ProtectedData` 重新计算角色权限集合签名。
    - 通过 `StructuredConstraints.validateRoleChange()` 校验循环继承、按钮所属菜单权限及 RP、UR 授权约束。
    - 通过三参数私有方法 `result()` 组装返回结果。
- 整个过程由事务管理，校验失败则全部回滚。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L90)　·　[顺序图](sequence/04-updateRole.drawio)

## 5. changeRoleStatus

需求
> 停用角色不提供任何权限，状态变更须满足受影响的授权约束。

**输入**　`Long roleId`、`ResourceStatus status`

**输出**　`RoleResult`

业务规则

- `require()` 查询角色，修改状态，保留用户分配、角色继承和权限配置。
- `StructuredConstraints.validateRoleChange()` 重新校验角色配置、RP 和 UR 约束。违规时回滚。
- `result()` 查询直接父角色、直接权限并验签。JPA 在事务提交时写回状态。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L96)　·　[顺序图](sequence/05-changeRoleStatus.drawio)

## 6. getRoleAuthorization

需求
> 查询角色直接和继承获得的权限。每项权限只展示一次，生效时保留全部有效路径，未生效时保留原配置路径。

**输入**　`Long roleId`、`Long applicationId`（可选，按应用筛选权限）

**输出**　`RoleAuthorizationResult`

业务规则

- 通过私有方法 `require()` 校验角色是否存在。
- 将当前角色作为起始角色，调用 `StructuredGrants.describe()` 计算权限及来源。
    - 查询全部应用，如果指定应用则校验应用是否存在。
    - 通过 `collectRolePaths()` 和 `expand()` 递归展开角色继承路径，判断路径是否生效。
    - 通过 `collectPermissionSources()` 收集权限来源。
        - 通过 `verifiedGrants()` 查询直接权限并验签。
        - 根据应用 ID 筛选权限。
        - 根据角色继承路径、应用状态、权限状态及所属菜单权限判断权限是否生效。
        - 分别得到全部配置路径和有效来源路径。
    - 通过 `buildPermissionGrants()` 对权限去重，保留有效来源路径，未生效权限保留全部配置路径，并查询关联 API。
- 提取权限信息，组装 `RoleAuthorizationResult` 返回。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L104)　·　[顺序图](sequence/06-getRoleAuthorization.drawio)

## 7. deleteRole

需求
> 须无用户持有、无父子继承关系且未被约束规则引用。

**输入**　`Long roleId`

**输出**　`void`

业务规则

- 通过私有方法 `require()` 查询角色并校验角色是否存在。
- 通过私有方法 `result()` 查询直接父角色和直接权限，校验权限集合完整性（根据角色ID和直接权限ID集合重新计算HMAC签名）。
- 校验角色是否允许删除。
    - 通过 `UserRoleJpaRepository` 判断是否存在持有该角色的用户。
    - 判断直接父角色集合是否为空。
    - 通过 `RoleInheritanceJpaRepository` 判断是否存在子角色。
    - 通过 `ConstraintMemberJpaRepository` 判断是否被 UR 约束规则引用（包括已停用规则）。
- 通过 `RolePermissionJpaRepository` 删除角色与直接权限的关联关系。
- 通过 `RoleJpaRepository` 删除角色。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L111)　·　[顺序图](sequence/07-deleteRole.drawio)

# 三、DddRoleApplicationService

应用服务通过六个领域仓储获取角色、规则、用户、应用、权限和 API。`RoleUsageGateway` 查询持有人和约束引用，`PermissionCatalogGateway` 提供完整权限目录。

- `Role` 管理基本资料和直接配置。`RoleHierarchy` 判断继承关系并计算授权来源。
- `configureAndSave()` 准备父角色和权限，`saveRole()` 保存变更并调用 `AuthorizationConstraints` 检查最终配置。

**源码**　[DddRoleApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java)

## 1. listRoles

需求
> 按角色名称、描述和状态分页查询角色，同时返回直接父角色与直接权限。

**输入**　`ListRolesQuery query`（keyword《角色名或描述》，status，page，pageSize）

**输出**　`PageResult<RoleResult>`

业务规则

- `RoleRepository.findAll()` 获取角色及直接配置。
- `Role.matchesQuery()` 匹配状态、名称和描述。关键字忽略大小写。
- 应用服务按角色 ID 升序排列并分页，`toResult()` 将直接父角色 ID、直接权限 ID 分别排序。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L59)　·　[顺序图](sequence/01-listRoles.drawio)

## 2. getRole

需求
> 查看角色基本资料、直接父角色及直接权限。

**输入**　`Long roleId`

**输出**　`RoleResult`

业务规则

- `requireRole()` 调用 `RoleRepository.findById()`，不存在时返回 `NOT_FOUND`。
- `toResult()` 从角色中取得两组直接配置，排序后返回，无需展开继承路径。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L72)　·　[顺序图](sequence/02-getRole.drawio)

## 3. createRole

需求
> 新增角色时名称去除首尾空白后全局唯一。可同时设置多个父角色和跨应用的直接权限。

**输入**　`ConfigureRoleCommand command`（name，description，parentRoleIds《直接父角色》，permissionIds《直接权限》）

**输出**　`RoleResult`

业务规则

- `Role.create()` 去除名称首尾空白，创建默认启用的角色。
- 应用服务在 `configureAndSave()` 中通过 `findByName()` 查重，停用角色仍占用名称。
- `Role.configureParents()` 交给 `RoleHierarchy.validateInheritance()` 检查父角色。`configurePermissions()` 通过 `PermissionCatalog.ensureAllExist()` 检查直接权限。
- `saveRole()` 保存角色，加载全部规则。存在适用的 UR 规则时才加载用户，调用 `AuthorizationConstraints.requireValid()` 检查保存后的角色图、菜单依赖和授权约束。失败时整体回滚。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L79)　·　[顺序图](sequence/03-createRole.drawio)

## 4. updateRole

需求
> 替换角色的基本资料、父角色和直接权限。允许保留自己的名称，不能与其他角色重名，变更后仍须满足继承、菜单和授权约束。

**输入**　`Long roleId`、`ConfigureRoleCommand command`（name，description，parentRoleIds，permissionIds）

**输出**　`RoleResult`

业务规则

- `requireRole()` 加载原角色，`Role.updateBasicInfo()` 修改名称和描述，保留 ID、状态。
- `configureAndSave()` 查重时排除自身。`configureParents()` 校验父角色存在，避免自继承和循环继承。
- `configurePermissions()` 替换直接权限。`saveRole()` 保存后按完整继承图重新检查菜单和授权约束，避免影响继承该角色的其他角色及用户。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L86)　·　[顺序图](sequence/04-updateRole.drawio)

## 5. changeRoleStatus

需求
> 停用角色不提供任何权限，状态变更须满足受影响的授权约束。

**输入**　`Long roleId`、`ResourceStatus status`

**输出**　`RoleResult`

业务规则

- `requireRole()` 加载目标角色。`Role.changeStatus()` 返回状态是否改变。
- 没变化时直接调用 `toResult()`。有变化时加载权限目录，调用 `saveRole()`。
- `AuthorizationConstraints.requireValid()` 校验变更后的完整配置。角色停用后保留直接关系，经过它的授权路径失效。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L95)　·　[顺序图](sequence/05-changeRoleStatus.drawio)

## 6. getRoleAuthorization

需求
> 查询角色直接和继承获得的权限。每项权限只展示一次，生效时保留全部有效路径，未生效时保留原配置路径。

**输入**　`Long roleId`、`Long applicationId`（可选，按应用筛选权限）

**输出**　`RoleAuthorizationResult`

业务规则

- 查询全部角色构建 `RoleHierarchy`，调用 `require()` 检查当前角色。查询应用并检查指定应用是否存在。
- `PermissionCatalog.forApplications()` 构建权限目录。`RoleHierarchy.permissionSources()` 从当前角色展开继承路径，按应用筛选权限，按权限 ID 合并来源。
- 查询全部或指定应用的 API，`PermissionGrantResultMapper.toResults()` 组装权限、来源和关联 API，返回 `RoleAuthorizationResult`。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L106)　·　[顺序图](sequence/06-getRoleAuthorization.drawio)

## 7. deleteRole

需求
> 须无用户持有、无父子继承关系且未被约束规则引用。

**输入**　`Long roleId`

**输出**　`void`

业务规则

- `requireRole()` 加载角色。应用服务通过 `RoleUsageGateway` 查询用户持有和规则引用，通过 `RoleRepository.hasChildren()` 查询子角色。
- `Role.requireDeletable()` 还要检查自身的直接父角色集合。任一引用存在都拒绝删除，停用的约束规则也算引用。
- 应用服务调用 `RoleRepository.delete()` 删除角色。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L124)　·　[顺序图](sequence/07-deleteRole.drawio)

# 四、FullPowerRoleApplicationService

应用服务只注入 `RoleCatalogService`。Catalog 负责查询、装配 `RoleDependencies`、转换结果。`Role` 可自行查询名称、父角色和权限，调用 `saveAndValidate()` 保存并校验最终授权。

**源码**　[FullPowerRoleApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/FullPowerRoleApplicationService.java)　·　[RoleCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/RoleCatalogService.java)

## 1. listRoles

需求
> 按角色名称、描述和状态分页查询角色，同时返回直接父角色与直接权限。

**输入**　`ListRolesQuery query`（keyword《角色名或描述》，status，page，pageSize）

**输出**　`PageResult<RoleResult>`

业务规则

- `RoleCatalogService.listRoles()` 通过 `RoleRepository.findAll()` 获取角色。
- 每个 `Role` 调用 `matchesQuery()` 判断状态、名称或描述是否匹配。
- Catalog 按角色 ID 升序分页，`toResult()` 返回基本资料和直接配置。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/FullPowerRoleApplicationService.java#L28)　·　[Catalog.listRoles()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/RoleCatalogService.java#L59)　·　[顺序图](sequence/01-listRoles.drawio)

## 2. getRole

需求
> 查看角色基本资料、直接父角色及直接权限。

**输入**　`Long roleId`

**输出**　`RoleResult`

业务规则

- `RoleCatalogService.getRole()` 调用 `load()`，按 ID 查询角色并检查是否存在。
- `Role.attach()` 装配依赖，`toResult()` 对直接父角色 ID 和直接权限 ID 排序后返回。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/FullPowerRoleApplicationService.java#L34)　·　[Catalog.getRole()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/RoleCatalogService.java#L41)　·　[顺序图](sequence/02-getRole.drawio)

## 3. createRole

需求
> 新增角色时名称去除首尾空白后全局唯一。可同时设置多个父角色和跨应用的直接权限。

**输入**　`ConfigureRoleCommand command`（name，description，parentRoleIds《直接父角色》，permissionIds《直接权限》）

**输出**　`RoleResult`

业务规则

- `RoleCatalogService.createRole()` 调用 `Role.create()` 创建启用的角色，`attach()` 装配依赖。
- `Role.configureAndSave()` 自行调用 `findByName()` 查重，加载角色层级和权限目录，再调用 `configureParents()`、`configurePermissions()` 配置两组关系。
- `saveAndValidate()` 保存自身并加载规则。用 `AuthorizationRule.appliesTo()` 判断是否需要加载用户，调用 `requireValid()` 校验最终配置，失败时回滚。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/FullPowerRoleApplicationService.java#L41)　·　[Catalog.createRole()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/RoleCatalogService.java#L53)　·　[顺序图](sequence/03-createRole.drawio)

## 4. updateRole

需求
> 替换角色的基本资料、父角色和直接权限。允许保留自己的名称，不能与其他角色重名，变更后仍须满足继承、菜单和授权约束。

**输入**　`Long roleId`、`ConfigureRoleCommand command`（name，description，parentRoleIds，permissionIds）

**输出**　`RoleResult`

业务规则

- Catalog 通过 `load()` 加载并装配角色。`Role.update()` 先调用 `updateBasicInfo()`，再调用 `configureAndSave()`。
- 角色自行查重并排除自身，检查父角色存在、继承无环和直接权限存在，替换两组直接配置。
- `saveAndValidate()` 在保存后重新加载角色图，校验按钮所属菜单、RP 和 UR 约束。Catalog 转换结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/FullPowerRoleApplicationService.java#L48)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/RoleCatalogService.java#L46)　·　[顺序图](sequence/04-updateRole.drawio)

## 5. changeRoleStatus

需求
> 停用角色不提供任何权限，状态变更须满足受影响的授权约束。

**输入**　`Long roleId`、`ResourceStatus status`

**输出**　`RoleResult`

业务规则

- `load()` 取得角色，`Role.changeStatus()` 比较状态。相同时直接返回 `this`。
- 有变化时更新状态，角色自行加载权限目录，调用 `saveAndValidate()` 保存并检查变更后的授权。
- `toResult()` 仍返回直接配置，停用不会移除原有关系。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/FullPowerRoleApplicationService.java#L57)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/RoleCatalogService.java#L46)　·　[顺序图](sequence/05-changeRoleStatus.drawio)

## 6. getRoleAuthorization

需求
> 查询角色直接和继承获得的权限。每项权限只展示一次，生效时保留全部有效路径，未生效时保留原配置路径。

**输入**　`Long roleId`、`Long applicationId`（可选，按应用筛选权限）

**输出**　`RoleAuthorizationResult`

业务规则

- `RoleCatalogService.getRoleAuthorization()` 构建角色层级，检查角色和可选的应用 ID，再构建权限目录。
- 通过 `RoleHierarchy.permissionSources()` 的角色 ID 重载计算直接与继承的权限来源，由角色层级按应用过滤并保留相应路径。
- Catalog 查询关联 API，调用 `PermissionGrantResultMapper.toResults()` 组装权限明细。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/FullPowerRoleApplicationService.java#L63)　·　[Catalog.getRoleAuthorization()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/RoleCatalogService.java#L71)　·　[顺序图](sequence/06-getRoleAuthorization.drawio)

## 7. deleteRole

需求
> 须无用户持有、无父子继承关系且未被约束规则引用。

**输入**　`Long roleId`

**输出**　`void`

业务规则

- Catalog 通过 `load()` 找到并装配角色，应用服务调用 `Role.delete()`。
- 角色自行查询用户持有、子角色、约束引用，`requireDeletable()` 同时检查自身的直接父角色。
- 校验通过后，角色调用自己的仓储删除自身。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/FullPowerRoleApplicationService.java#L70)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/RoleCatalogService.java#L46)　·　[顺序图](sequence/07-deleteRole.drawio)

# 五、三套实现对照

| 关注点 | Structured | Ddd | FullPower |
| --- | --- | --- | --- |
| 角色重名 | `save()` 查询 JPA | 应用服务的 `configureAndSave()` | 角色自己的 `configureAndSave()` |
| 保存后检查 | `validateRoleChange()` | 应用服务 `saveRole()` 调用 `requireValid()` | `Role.saveAndValidate()` 调用 `requireValid()` |
| 权限来源 | `StructuredGrants.describe()` | 应用服务准备数据，`RoleHierarchy` 计算 | Catalog 准备数据，`RoleHierarchy` 计算 |

对比 `getRole()` 和 `getRoleAuthorization()` 时，假设“教务管理员”直接持有按钮，通过父角色获得所属菜单。前一个用例返回按钮 ID 和父角色 ID，后一个用例还会展示菜单权限及其继承路径。
