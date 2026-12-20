# department 模块 · 部门组织

## 需求

[需求说明（通俗版）](../../01-requirements/需求说明（通俗版）.md#部门组织) 原文节选

> - 部门组织主要用于确定管理者的管理范围。
> - 接入应用可逐级查询下级部门，并查看指定部门的直属用户（不含下级部门的用户）。
> - 系统具有唯一根部门，每个用户必须归属于一个部门。
> - 管理者可查看部门树，新增部门、修改部门信息、调整上下级关系和删除部门（仅可删除无下级部门且无所属用户的非根部门）。
> - 部门不能将自身或其下级部门设为上级部门。
> - 管理者的管理范围由其所属部门在部门树中的位置决定：可管理本部门及所有下级部门的用户，根部门天然拥有全局管理范围。
> - 当管理范围限定为某部门及其下级部门时，管理者只能操作该范围内的用户。
> - 用户跨部门调动后保留原有角色及操作权限，其管理范围按新的所属部门重新确定。

本模块维护整棵部门树。接入应用逐级查部门、查直属用户的两个用例在 [auth](../auth/README.md)，管理者按部门限制用户操作的用例在 [user](../user/README.md)。

## 用例

- 查询部门树 listDepartments *GET /api/v1/departments*　[顺序图](sequence/01-listDepartments.drawio)　[测试 · departmentTree()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java)
- 新增部门 createDepartment *POST /api/v1/departments*　[顺序图](sequence/02-createDepartment.drawio)　[测试 · departmentCycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java)
- 查询部门详情 getDepartment *GET /api/v1/departments/{departmentId}*　[顺序图](sequence/03-getDepartment.drawio)　[测试 · departmentTree()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java)
- 修改名称与调整上级 updateDepartment *PUT /api/v1/departments/{departmentId}*　[顺序图](sequence/04-updateDepartment.drawio)　[测试 · moveBranch()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java)
- 删除部门 deleteDepartment *DELETE /api/v1/departments/{departmentId}*　[顺序图](sequence/05-deleteDepartment.drawio)　[测试 · deleteDepartment()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java)

# 一、公共基础能力

[领域模型类图 · Ddd 与 FullPower](department-domain.drawio)　·　[共享基础能力](../共享基础能力.md)　·　[项目解读指南](../README.md)

- [DepartmentController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/department/DepartmentController.java) → [DepartmentUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java)

## api

- `DepartmentController` 只依赖 `DepartmentUseCase`。`DepartmentApiMapper` 把 `ConfigureDepartmentDTO` 转为 Command，将结果转成 `DepartmentVO`。

## service/port/department

- `ConfigureDepartmentCommand` 接收名称和上级 ID。`DepartmentResult` 返回 id、name、parentId。
- `DepartmentUsageGateway.hasUsers()` 查询是否存在直属用户。即使只剩停用账号也不能删除该部门。

**测试入口**　[DepartmentCases](../../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java)

# 二、StructuredDepartmentService

依赖 `DepartmentJpaRepository`、`UserJpaRepository`。5 个用例共用三个辅助方法。

- `requireDepartment()` 查询指定部门并检查是否存在。
- `requireValidMove()` 从新上级向根部门回溯，检查能否移动。
- `toResult()` 返回部门 ID、名称和上级 ID。

**源码**　[StructuredDepartmentService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java)

## 1. listDepartments

需求
> 管理者查看完整部门树。返回平铺的部门节点，只有根部门的 parentId 为空。

**输入**　无

**输出**　`List<DepartmentResult>`

业务规则

- 通过 `DepartmentJpaRepository.findAll()` 查询全部部门，不限制管理范围。
- 通过私有方法 `toResult()` 转换数据，返回平铺的部门节点列表，通过 `parentId` 表达上下级关系。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L28)　·　[顺序图](sequence/01-listDepartments.drawio)

## 2. createDepartment

需求
> 在已存在的上级部门下新增部门，不能创建第二个根部门。

**输入**　`ConfigureDepartmentCommand command`（name，parentId）

**输出**　`DepartmentResult`

业务规则

- 判断 `parentId` 是否为空，禁止创建第二个根部门。
- 通过私有方法 `requireDepartment()` 校验上级部门是否存在。
- 创建 `DepartmentEntity`，设置部门名称和上级部门。
- 通过 `DepartmentJpaRepository.save()` 保存部门，调用 `toResult()` 转换返回结果

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L34)　·　[顺序图](sequence/02-createDepartment.drawio)

## 3. getDepartment

需求
> 按部门 ID 查看名称和上级部门。

**输入**　`Long departmentId`

**输出**　`DepartmentResult`

业务规则

- 通过私有方法 `requireDepartment()` 查询部门并校验部门是否存在。
- 通过私有方法 `toResult()` 转换返回结果

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L46)　·　[顺序图](sequence/03-getDepartment.drawio)

## 4. updateDepartment

需求
> 修改部门名称或调整上级，不能把自身或下级部门设为上级。

**输入**　`Long departmentId`、`ConfigureDepartmentCommand command`（name，parentId）

**输出**　`DepartmentResult`

业务规则

- 通过私有方法 `requireDepartment()` 查询部门并校验部门是否存在。
- 如果上级部门发生变化，通过私有方法 `requireValidMove()` 校验部门移动是否合法。
    - 根部门不能设置上级。
    - 非根部门必须指定上级。
    - 从新上级部门向根部门逐级回溯，校验上级部门是否存在，禁止将自身或下级部门设为上级。
- 修改部门名称和上级部门，保存并转换返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L52)　·　[顺序图](sequence/04-updateDepartment.drawio)

## 5. deleteDepartment

需求
> 仅可删除没有下级部门且没有所属用户的非根部门。

**输入**　`Long departmentId`

**输出**　`void`

业务规则

- 通过私有方法 `requireDepartment()` 查询部门并校验部门是否存在。
- 判断 `parentId` 是否为空，禁止删除根部门。
- 通过 `DepartmentJpaRepository.existsByParentId()` 判断是否存在下级部门。
- 通过 `UserJpaRepository.existsByDepartmentId()` 判断是否存在所属用户。
- 所有校验通过后删除部门。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L64)　·　[顺序图](sequence/05-deleteDepartment.drawio)

# 三、DddDepartmentApplicationService

应用服务通过 `DepartmentRepository` 加载和保存部门，通过 `DepartmentUsageGateway` 获取用户引用情况。

- `Department` 负责改名、判断上级是否变化和检查删除条件。
- `DepartmentTree` 根据部门快照判断上下级关系。`loadTree()` 只在需要整棵树时调用。

**源码**　[DddDepartmentApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java)

## 1. listDepartments

需求
> 管理者查看完整部门树。返回平铺的部门节点，只有根部门的 parentId 为空。

**输入**　无

**输出**　`List<DepartmentResult>`

业务规则

- 通过 `DepartmentRepository.findAll()` 查询全部部门，不限制管理范围。
- 通过私有方法 `toResult()` 转换数据，返回平铺的部门节点列表，通过 `parentId` 表达上下级关系。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L29)　·　[顺序图](sequence/01-listDepartments.drawio)

## 2. createDepartment

需求
> 在已存在的上级部门下新增部门，不能创建第二个根部门。

**输入**　`ConfigureDepartmentCommand command`（name，parentId）

**输出**　`DepartmentResult`

业务规则

- 通过私有方法 `loadTree()` 查询全部部门并构建 `DepartmentTree`。
- 通过领域对象 `Department.create()` 创建部门。
    - 判断 `parentId` 是否为空，禁止创建第二个根部门。
    - 通过 `DepartmentTree.requireDepartment()` 校验上级部门是否存在。
- 通过 `DepartmentRepository.save()` 保存部门并转换返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L36)　·　[顺序图](sequence/02-createDepartment.drawio)

## 3. getDepartment

需求
> 按部门 ID 查看名称和上级部门。

**输入**　`Long departmentId`

**输出**　`DepartmentResult`

业务规则

- 通过私有方法 `requireDepartment()` 获取 Department 领域对象并校验部门是否存在。
- 通过私有方法 `toResult()` 转换返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L43)　·　[顺序图](sequence/03-getDepartment.drawio)

## 4. updateDepartment

需求
> 修改部门名称或调整上级，不能把自身或下级部门设为上级。

**输入**　`Long departmentId`、`ConfigureDepartmentCommand command`（name，parentId）

**输出**　`DepartmentResult`

业务规则

- 通过私有方法 `requireDepartment()` 获取 Department 领域对象。
- 通过 `Department.parentChanged()` 判断上级部门是否发生变化。
- 如果发生变化，通过 `loadTree()` 构建部门树，调用 `Department.moveUnder()` 调整上级部门。
    - 内部调用 `DepartmentTree.ensureCanMove()` 校验移动是否合法。
    - 根部门不能设置上级。
    - 非根部门必须指定存在的上级。
    - 通过 `DepartmentTree.covers()` 判断新上级是否为自身或其下级，防止成环。
- 通过 `Department.rename()` 修改部门名称。
- 保存部门并转换返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L50)　·　[顺序图](sequence/04-updateDepartment.drawio)

## 5. deleteDepartment

需求
> 仅可删除没有下级部门且没有所属用户的非根部门。

**输入**　`Long departmentId`

**输出**　`void`

业务规则

- 通过私有方法 `requireDepartment()` 获取 Department 领域对象。
- 通过 `loadTree()` 构建部门树，通过 `DepartmentUsageGateway.hasUsers()` 获取部门是否存在所属用户。
- 通过 `Department.requireDeletable()` 校验部门是否允许删除。
    - 通过 `isRoot()` 判断是否为根部门。
    - 通过 `DepartmentTree.hasChildren()` 判断是否存在下级部门。
    - 根据 `hasUsers` 判断是否存在所属用户。
- 校验通过后调用 `DepartmentRepository.delete()` 删除部门。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L62)　·　[顺序图](sequence/05-deleteDepartment.drawio)

# 四、FullPowerDepartmentApplicationService

应用服务只注入 `DepartmentCatalogService`。Catalog 用 `attach()` 给部门装配 `DepartmentDependencies`，其中有 `DepartmentRepository` 和 `DepartmentUsageGateway`。

查询由 Catalog 组织。写入时，`Department` 可以自己加载上级或部门树、查询用户引用、保存或删除自身。

**源码**　[FullPowerDepartmentApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java)　·　[DepartmentCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/DepartmentCatalogService.java)

## 1. listDepartments

需求
> 管理者查看完整部门树。返回平铺的部门节点，只有根部门的 parentId 为空。

**输入**　无

**输出**　`List<DepartmentResult>`

业务规则

- 委托 `DepartmentCatalogService.listDepartments()` 查询全部部门，不限制管理范围。
- 通过 `toResult()` 转换数据，返回平铺的部门节点列表，通过 `parentId` 表达上下级关系。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L24)　·　[Catalog.listDepartments()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/DepartmentCatalogService.java#L39)　·　[顺序图](sequence/01-listDepartments.drawio)

## 2. createDepartment

需求
> 在已存在的上级部门下新增部门，不能创建第二个根部门。

**输入**　`ConfigureDepartmentCommand command`（name，parentId）

**输出**　`DepartmentResult`

业务规则

- 委托 `DepartmentCatalogService.createDepartment()` 组织部门的创建。
- 通过 `Department.create()` 创建领域对象，判断 `parentId` 是否为空，禁止创建第二个根部门。
- 通过 `attach()` 装配 `DepartmentDependencies`。
- 通过 `Department.save()` 校验上级部门是否存在并保存自身。
- 通过 `toResult()` 转换返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L31)　·　[Catalog.createDepartment()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/DepartmentCatalogService.java#L34)　·　[顺序图](sequence/02-createDepartment.drawio)

## 3. getDepartment

需求
> 按部门 ID 查看名称和上级部门。

**输入**　`Long departmentId`

**输出**　`DepartmentResult`

业务规则

- 委托 `DepartmentCatalogService.getDepartment()` 查询部门详情。
- 通过 `load()` 获取 Department 领域对象，校验部门是否存在并装配依赖。
- 通过 `toResult()` 转换返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L37)　·　[Catalog.getDepartment()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/DepartmentCatalogService.java#L22)　·　[顺序图](sequence/03-getDepartment.drawio)

## 4. updateDepartment

需求
> 修改部门名称或调整上级，不能把自身或下级部门设为上级。

**输入**　`Long departmentId`、`ConfigureDepartmentCommand command`（name，parentId）

**输出**　`DepartmentResult`

业务规则

- 通过 `DepartmentCatalogService.load()` 获取 Department 领域对象并装配依赖。
- 通过 `Department.update()` 执行部门修改。
    - 判断上级部门是否发生变化。
    - 如果发生变化，自行查询全部部门并构建 `DepartmentTree`，调用私有方法 `moveUnder()` 调整上级部门。
    - 内部调用 `DepartmentTree.ensureCanMove()` 校验移动是否合法，禁止移动根部门、移除非根部门的上级以及将自身或下级部门设为上级。
    - 调用私有方法 `rename()` 修改部门名称。
    - 调用 `save()` 保存自身。
- 通过 `toResult()` 转换返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L44)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/DepartmentCatalogService.java#L27)　·　[顺序图](sequence/04-updateDepartment.drawio)

## 5. deleteDepartment

需求
> 仅可删除没有下级部门且没有所属用户的非根部门。

**输入**　`Long departmentId`

**输出**　`void`

业务规则

- 通过 `DepartmentCatalogService.load()` 获取 Department 领域对象并装配依赖。
- 通过 `Department.delete()` 执行部门删除。
    - 自行查询全部部门并构建 `DepartmentTree`，通过 `DepartmentUsageGateway.hasUsers()` 获取部门是否存在所属用户。
    - 调用私有方法 `requireDeletable()` 校验部门是否允许删除。
        - 通过 `isRoot()` 判断是否为根部门。
        - 通过 `DepartmentTree.hasChildren()` 判断是否存在下级部门。
        - 根据 `hasUsers` 判断是否存在所属用户。
    - 校验通过后调用 `DepartmentRepository.delete()` 删除自身。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L52)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/DepartmentCatalogService.java#L27)　·　[顺序图](sequence/05-deleteDepartment.drawio)

# 五、三套实现对照

## 先看一次部门移动

打开 [04 updateDepartment](sequence/04-updateDepartment.drawio)，点击右上角的实现名称或底部页签。假设原来的上下级关系是「大学 → 学院 → 系 → 教研室」，现在要把学院移到教研室下面。沿新上级向上查，会经过「教研室 → 系 → 学院」。再次遇到待移动的学院，说明移动会形成环，三套实现都会拒绝这次修改。

| 实现 | 谁获取上下级关系 | 谁判断能否移动 | 校验通过后谁保存 |
| --- | --- | --- | --- |
| Structured | Service 从新上级开始，逐级调用 `requireDepartment()` | [requireValidMove()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L79) 在回溯中比较部门 ID | Service 修改 `DepartmentEntity`，调用 JPA 仓储保存 |
| Ddd | [parentChanged()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java#L56) 判断上级有变，应用服务才调用 [loadTree()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L69) | `Department.moveUnder()` 调用 [DepartmentTree.ensureCanMove()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/DepartmentTree.java#L81)，由 `covers()` 在内存中回溯 | 应用服务调用 `departmentRepository.save(department)` |
| FullPower | [Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/DepartmentCatalogService.java#L27) 装配目标部门，[Department.update()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L84) 判断上级变化后自行加载部门树 | 部门内部调用 `moveUnder()`，再交给 [DepartmentTree.ensureCanMove()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/DepartmentTree.java#L70) | 部门调用自身的 `save()`，把改名和上级变更一起写回 |

如果只改名称，三套实现都跳过移动校验。Ddd 和 FullPower 也会跳过整棵部门树的加载。可对照 [上级变化判断](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java#L56) 和 [FullPower 的改名分支](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L84)。

## 对照领域模型

打开 [department-domain.drawio](department-domain.drawio)，从中间的应用服务沿着实线找仓储和 Gateway。右侧 `Department` 的 `parent` 自关联对应 `parentId`，只有根部门没有上级。

- **Structured** 的 [StructuredDepartmentService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L22) 直接使用 `DepartmentJpaRepository` 和 `UserJpaRepository`，负责判断业务规则和操作实体。这套实现没有独立的部门聚合，5 份顺序图都保留了它的调用过程。
- **Ddd** 的 [应用服务](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L22) 持有领域仓储和 `DepartmentUsageGateway`。它把部门树、是否有直属用户等信息交给 [Department](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java)，再按领域判断的结果保存或删除。
- **FullPower** 的 [应用服务](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L18) 只注入 [DepartmentCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/DepartmentCatalogService.java#L17)。Catalog 通过 `attach()` 把 [DepartmentDependencies](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/DepartmentDependencies.java) 装配到部门上。此后 [Department](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java) 可以自己读取关联数据、执行校验并发起写入。

两套领域仓储分别由 [Ddd 适配器](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaDepartmentRepositoryAdapter.java) 和 [FullPower 适配器](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/JpaDepartmentRepositoryAdapter.java) 实现。两者共用 [JpaDepartmentUsageGateway](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/gateway/shared/JpaDepartmentUsageGateway.java)，只查询是否有直属用户。

## 5 个用例逐项对照

第一列打开同一用例的三页顺序图，中间三列跳到各自的 Service 方法，最后一列跳到三套实现共用的测试。

| 顺序图 | Structured | Ddd | FullPower | 相关测试 |
| --- | --- | --- | --- | --- |
| [01 listDepartments](sequence/01-listDepartments.drawio)<br>查询全部部门 | [读取实体并平铺返回](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L28) | [读取领域对象并平铺返回](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L29) | [Catalog 查询并逐项转换](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L24) | [完整部门树](../../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java) |
| [02 createDepartment](sequence/02-createDepartment.drawio)<br>新增部门 | [查上级，设置实体属性并保存](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L34) | [工厂通过部门树校验上级](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L36) | [新部门在保存前查上级](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L31) | [上级不存在](../../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java) |
| [03 getDepartment](sequence/03-getDepartment.drawio)<br>查询详情 | [按 ID 加载实体](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L46) | [按 ID 加载聚合](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L43) | [Catalog 加载、装配并转换](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L37) | [部门不存在](../../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java) |
| [04 updateDepartment](sequence/04-updateDepartment.drawio)<br>改名与调整上级 | [Service 逐级回溯](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L52) | [应用服务按需构建部门树](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L50) | [部门自行加载树并保存](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L44) | [禁止成环](../../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java) |
| [05 deleteDepartment](sequence/05-deleteDepartment.drawio)<br>删除部门 | [Service 分步检查并删除](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L64) | [部门判断，应用服务删除](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L62) | [部门获取数据并删除自身](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L52) | [禁止删除的三种情况](../../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java) |

### 再看两处容易混淆的区别

1. **新增时怎样确认上级存在？** Structured 直接按 ID 查询上级。Ddd 先加载完整部门树，再由 [Department.create()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java#L25) 在树中核对。FullPower 的 [create()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L35) 先拒绝空上级，装配依赖后由 [save()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L93) 仅在新增时按 ID 查上级。[部门验收测试](../../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java) 验证上级不存在时返回 404。
2. **删除时先查什么？** Structured 依次判断根部门、下级部门和所属用户，前一项不通过就停止。Ddd 和 FullPower 先准备部门树并查询 `hasUsers()`，再由 `requireDeletable()` 判断能否删除。前者由应用服务准备数据，后者由 [Department.delete()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L102) 自己准备。即使只剩停用账号，部门也[不能删除](../../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java)。

## 图的范围与维护

顺序图从 Service 入口开始，省略 HTTP 处理、仓储内部 SQL 和部分字段访问。编号实线是同步调用，红色虚线从抛出异常的对象直接返回调用者，该路径到此结束。图中的“部门树结构异常”概括了构造部门树时的标识、根节点及连通性检查。`«MetaClass»` 表示静态方法所属的类，`saved: Department` 表示仓储返回的部门对象。

类图只列出本模块用到的成员。操作省略参数，重载合并展示，静态方法带下划线。完整签名以 Java 源码为准。

在仓库根目录运行 `python -B docs/ProjectMarkdown/department/source/build.py`，可校验源码引用、图形布局与文档链接，重新生成 6 个 Draw.io 文件。脚本仅依赖 Python 3 标准库。修改图时请同步更新 [类图定义](source/domain.py) 或 [Structured](source/structured.txt)、[Ddd](source/ddd.txt)、[FullPower](source/fullpower.txt) 的调用记录。重新生成会覆盖 Draw.io 中的手工修改。
