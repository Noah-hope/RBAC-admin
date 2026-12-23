# constraint 模块 · 授权约束

## 需求

[需求说明（通俗版）](../../01-requirements/需求说明（通俗版）.md#权限约束) 原文节选

> 管理者可为“用户与角色”“角色与权限”两种关系配置约束规则，支持查询、新增、修改、启停和删除规则（仅可删除已停用的规则）。
>
> | 约束类型 | 用户与角色 | 角色与权限 |
> | --- | --- | --- |
> | 基数 | 指定角色最多由 N 名用户有效拥有（含继承，按用户去重） | 指定权限最多直接授予 N 个角色 |
> | 互斥 | 同一用户最多有效拥有组内一个角色 | 同一角色最多有效拥有组内一项权限 |
> | 共现 | 用户拥有依赖角色时，必须拥有全部前置角色 | 角色拥有依赖权限时，必须拥有全部前置权限 |
>
> - 每条共现规则包含一个依赖项和一个或多个前置项；前置项可直接拥有，也可通过继承获得。共现关系具有传递性，禁止自依赖和循环依赖。
> - 启用规则或变更授权时，系统检查受影响的用户和角色。违反约束时，整次操作不生效。
> - 新增规则、修改已启用的规则或重新启用规则时，如果已有授权与规则冲突，页面逐条说明规则名称、原因和涉及的总人数或角色数，列出管理范围内的用户姓名或相关角色名称。
> - 为用户分配或撤销角色（含批量）、为角色配置权限时，页面只显示违反的规则名称和具体原因，不列出冲突对象名单。
>
> - **开闭原则**：约束规则的设计与实现须满足开闭原则，支持在不修改核心校验流程的前提下扩展新的约束类型。

`UR` 限制用户与角色，`RP` 限制角色与权限。看基数时要分清“有效拥有”和“直接授予”。同一用户沿两条路径继承同一个角色只算一人。一个角色仅继承了某项权限，则不占该权限的 RP 直接授权名额。

## 用例

- 查询授权约束列表 listConstraints *GET /api/v1/constraints*　[顺序图](sequence/01-listConstraints.drawio)　[测试 · ruleLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java)
- 新增授权约束 createConstraint *POST /api/v1/constraints*　[顺序图](sequence/02-createConstraint.drawio)　[测试 · badRule()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java)
- 查询授权约束详情 getConstraint *GET /api/v1/constraints/{constraintId}*　[顺序图](sequence/03-getConstraint.drawio)　[测试 · ruleLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java)
- 修改授权约束 updateConstraint *PUT /api/v1/constraints/{constraintId}*　[顺序图](sequence/04-updateConstraint.drawio)　[测试 · ruleLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java)
- 删除授权约束 deleteConstraint *DELETE /api/v1/constraints/{constraintId}*　[顺序图](sequence/05-deleteConstraint.drawio)　[测试 · ruleLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java)
- 启停授权约束 changeConstraintStatus *PATCH /api/v1/constraints/{constraintId}/status*　[顺序图](sequence/06-changeConstraintStatus.drawio)　[测试 · ruleLifecycle()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java)

# 一、公共基础能力

[领域模型类图 · Ddd 与 FullPower](constraint-domain.drawio)　·　[共享基础能力](../共享基础能力.md)　·　[项目解读指南](../README.md)

- [ConstraintController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/constraint/ConstraintController.java) → [ConstraintUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/constraint/ConstraintUseCase.java)

- `ConfigureConstraintCommand` 的 `rule` 使用 `RuleSpec`。`Cardinality` 配成员和上限，`Mutex` 配互斥组，`Cooccurrence` 配一个依赖项及全部前置项。
- `ConstraintResult` 返回规则内容和状态。只有基数规则带 `usage`，其中 `count` 是全局持有人数量，`holders` 是可见明细。UR 的明细只列管理范围内的用户，RP 的明细列直接持有权限的角色。

## 约束冲突提示

三套实现分别校验授权，按规则收集 [RuleConflict](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/constraint/RuleConflict.java)。`holderIds` 标识涉及的用户或角色，`memberIds` 标识超限项、互斥项或缺少的前置项。业务层把成员编号、名称与校验结果填入 [BusinessException.ConstraintViolation](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/error/BusinessException.java)，由 [ProblemApiMapper](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/shared/ProblemApiMapper.java) 统一生成 `409 CONSTRAINT_VIOLATION` 的提示。

| 操作 | 错误响应 | 对应测试 |
| --- | --- | --- |
| 新增、修改已启用的规则或重新启用规则 | `detail` 为“约束设置失败”。除规则编号、名称和原因外，`conflicts` 还带作用关系、全局总数和按编号升序排列的可见名单。 | `ruleUserConflicts()`、`ruleRoleConflicts()` |
| 为用户分配或撤销角色（含批量）、为角色配置权限 | `detail` 为“授权违反约束”。每条只有 `ruleId`、`ruleName`、`reason`，省略 `conflicts`。 | `assignmentConflictReasons()` |

设置规则时，基数超限列出全部可见占用者。互斥和共现按有效角色或有效权限检查，只列实际违反规则的对象。UR 只返回本部门及下级部门的用户，若全部冲突用户都在范围外，`holders` 为空数组，`count` 仍保留全局人数。RP 列出相关角色。同一条提示中，重名的成员附带编号。互斥项或缺少的前置项超过五项时，原因中显示前五项和总数，可见名单不截断。

**测试入口**　[ConstraintCases](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java)　·　[StrategyExtensionTest](../../../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java)

# 二、StructuredConstraintService

- `StructuredConstraintService` 负责维护规则和成员。
- `StructuredConstraints` 校验已有授权和待提交的变更。`StructuredGrants` 提供直接权限、有效角色和有效权限。
- `ConstraintPolicy` 由 `CardinalityPolicy`、`MutexPolicy` 和 `CooccurrencePolicy` 实现，负责规则编解码及各自的校验。

**源码**　[StructuredConstraintService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraintService.java)

## 1. listConstraints

需求
> 按名称、作用关系、类型和状态查询规则。未指定状态时也返回停用规则。

**输入**　`ListConstraintsQuery query`（keyword，targetType《UR 或 RP》，kind《策略类型》，status，page，pageSize）

**输出**　`PageResult<ConstraintResult>`

业务规则

- `findAll()` 查询规则。`StructuredPages.matches()` 匹配名称，Service 再检查 `targetType`、`status` 和 `kind`。
- 按规则 ID 升序排列，`StructuredPages.page()` 分页。`findByRuleIdIn()` 批量加载当前页的成员并按规则分组。
- 当前页共用一个 `UsageLookup`。逐条调用 `toResult()`，同一作用关系的持有数据只在需要时加载。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraintService.java#L62)　·　[顺序图](sequence/01-listConstraints.drawio)

## 2. createConstraint

需求
> 新增规则时检查成员和规则配置。新规则默认启用，已有分配违反规则时整次新增不生效。

**输入**　`ConfigureConstraintCommand command`（name，targetType，rule）

**输出**　`ConstraintResult`

业务规则

- 新建 `ConstraintRuleEntity`，设为 `ACTIVE`，调用 `saveConstraint()`。
- `resolvePolicy()` 选择策略，`encode()` 得到上限和成员。`validateMembers()` 对 UR 查角色、对 RP 查权限，成员不存在时拒绝。
- 策略的 `validateConfiguration()` 检查配置，例如共现关系不能成环。
- 保存规则，`replaceMembers()` 写入成员。`StructuredConstraints.validateExistingAssignments()` 检查已有分配，违规时回滚并返回冲突总数和可见名单。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraintService.java#L81)　·　[顺序图](sequence/02-createConstraint.drawio)

## 3. getConstraint

需求
> 查看单条规则的完整配置，基数规则还要展示当前占用情况。

**输入**　`Long constraintId`

**输出**　`ConstraintResult`

业务规则

- `requireConstraint()` 按 ID 加载规则，不存在时返回 `NOT_FOUND`。
- `toResult()` 查询规则成员。`UsageLookup.toResult()` 通过 `resolvePolicy()` 选择策略，`decode()` 还原 `RuleSpec`。
- 基数策略调用 `usage()`。UR 根据启用用户的有效角色统计全部持有人，再按部门范围过滤明细。RP 根据角色直接分配的权限统计。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraintService.java#L89)　·　[顺序图](sequence/03-getConstraint.drawio)

## 4. updateConstraint

需求
> 替换规则的名称、作用关系和具体配置，保留原 ID 与启停状态。

**输入**　`Long constraintId`、`ConfigureConstraintCommand command`（name，targetType，rule）

**输出**　`ConstraintResult`

业务规则

- `requireConstraint()` 加载原规则，`saveConstraint()` 按新配置选择策略、检查成员和配置。
- 保存规则主体。`replaceMembers()` 删除不再需要的成员，更新保留成员的用途，新增缺少的成员。
- 如果规则处于启用状态，按新的作用关系检查已有授权。停用规则仍检查成员和配置。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraintService.java#L96)　·　[顺序图](sequence/04-updateConstraint.drawio)

## 5. deleteConstraint

需求
> 只允许删除已经停用的约束规则。

**输入**　`Long constraintId`

**输出**　`void`

业务规则

- `requireConstraint()` 查询规则，状态为 `ACTIVE` 时拒绝。
- 先查询并删除该规则的成员记录，再调用规则仓储的 `delete()`。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraintService.java#L103)　·　[顺序图](sequence/05-deleteConstraint.drawio)

## 6. changeConstraintStatus

需求
> 启用时检查当前分配是否符合规则，停用后保留配置并停止参与授权校验。

**输入**　`Long constraintId`、`ResourceStatus status`

**输出**　`ConstraintResult`

业务规则

- `requireConstraint()` 取得受 JPA 管理的规则实体，写入目标状态。
- 目标为启用时，`StructuredConstraints.validateExistingAssignments()` 根据 UR 或 RP 规则检查已有授权。违规时按用户或角色编号统计冲突总数，再通过 `UsageLookup.visibleHolders()` 筛选可见名单，规则维持停用。
- 目标为停用时跳过存量分配检查，`toResult()` 返回当前配置。

### 其他模块怎样使用这套规则

以 [user 的批量分配](../user/sequence/08-batchAssignRoles.drawio) 为例，`StructuredConstraints.validateUserRoleChanges()` 先读取启用的 UR 规则。存在需要全局统计的策略时，先取全体启用用户的分配，再用本批变更覆盖原记录。`effectiveRoles()` 展开继承后，`evaluate()` 让基数策略检查整体，互斥和共现策略逐个检查本次受影响的用户。

`validateRoleChange()` 会同时收集 RP 与 UR 违规。只修改权限配置或应用状态时使用 `validateRolePermissions()`，还会检查菜单依赖。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraintService.java#L115)　·　[顺序图](sequence/06-changeConstraintStatus.drawio)

# 三、DddConstraintApplicationService

- `AuthorizationRule` 表示单条规则，负责匹配查询、替换配置、判断是否参与校验以及能否删除。
- `AuthorizationConstraints` 是领域服务，负责成员存在性、跨规则配置检查、实际授权和持有人可见性。
- 应用服务通过 `RuleMapping` 在 `RuleSpec` 和领域模型之间转换。`saveRule()` 组织数据和保存，`checkAssignments()` 组织存量授权检查。

**源码**　[DddConstraintApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/constraint/DddConstraintApplicationService.java)

## 1. listConstraints

需求
> 按名称、作用关系、类型和状态查询规则。未指定状态时也返回停用规则。

**输入**　`ListConstraintsQuery query`（keyword，targetType《UR 或 RP》，kind《策略类型》，status，page，pageSize）

**输出**　`PageResult<ConstraintResult>`

业务规则

- `AuthorizationRuleRepository.findAll()` 取得全部规则。
- `AuthorizationRule.matchesQuery()` 判断名称关键字、作用关系、规则类型和状态。
- 应用服务按 ID 升序排列，分页后逐个调用 `toResult()`。基数规则再计算占用。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/constraint/DddConstraintApplicationService.java#L54)　·　[顺序图](sequence/01-listConstraints.drawio)

## 2. createConstraint

需求
> 新增规则时检查成员和规则配置。新规则默认启用，已有分配违反规则时整次新增不生效。

**输入**　`ConfigureConstraintCommand command`（name，targetType，rule）

**输出**　`ConstraintResult`

业务规则

- `configuration()` 根据 `RuleSpec` 的类型选择 `RuleMapping`，通过 `createRule()` 构造启用的 `AuthorizationRule`。
- `saveRule()` 把新规则加入候选规则集。UR 加载 `RoleHierarchy`，RP 加载 `PermissionCatalog`，分别调用 `AuthorizationConstraints.requireValidMembers()` 的两个重载。
- `validateConfiguration()` 检查候选配置。应用服务先保存取得真实规则 ID，再调用 `checkAssignments()` 检查存量分配。违规时事务回滚。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/constraint/DddConstraintApplicationService.java#L74)　·　[顺序图](sequence/02-createConstraint.drawio)

## 3. getConstraint

需求
> 查看单条规则的完整配置，基数规则还要展示当前占用情况。

**输入**　`Long constraintId`

**输出**　`ConstraintResult`

业务规则

- `requireRule()` 查询规则，`toResult()` 按 `kind` 找到 `RuleMapping` 并调用 `read()` 还原配置。
- 只有基数规则才调用 `usage()`。`AuthorizationConstraints.cardinalityHolders()` 计算持有人 ID。
    - UR 通过 `visibleUserHolders()` 和 `DepartmentTree` 过滤明细，计数仍用所有持有人。
    - RP 从全部角色中选出直接持有权限的角色，返回 ID 和名称。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/constraint/DddConstraintApplicationService.java#L67)　·　[顺序图](sequence/03-getConstraint.drawio)

## 4. updateConstraint

需求
> 替换规则的名称、作用关系和具体配置，保留原 ID 与启停状态。

**输入**　`Long constraintId`、`ConfigureConstraintCommand command`（name，targetType，rule）

**输出**　`ConstraintResult`

业务规则

- `requireRule()` 查询原规则，`configuration()` 生成候选配置，`AuthorizationRule.update()` 替换配置并保留 ID 和状态。
- `saveRule()` 从规则集中移除同 ID 旧配置，加入修改后的规则，校验成员和完整配置。
- 应用服务保存规则。`checkAssignments()` 通过 `appliesTo()` 判断是否需要校验当前的 UR 或 RP 授权。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/constraint/DddConstraintApplicationService.java#L81)　·　[顺序图](sequence/04-updateConstraint.drawio)

## 5. deleteConstraint

需求
> 只允许删除已经停用的约束规则。

**输入**　`Long constraintId`

**输出**　`void`

业务规则

- `requireRule()` 加载规则，`AuthorizationRule.requireDeletable()` 拒绝删除启用中的规则。
- 校验通过后应用服务调用 `AuthorizationRuleRepository.delete()` 删除规则。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/constraint/DddConstraintApplicationService.java#L102)　·　[顺序图](sequence/05-deleteConstraint.drawio)

## 6. changeConstraintStatus

需求
> 启用时检查当前分配是否符合规则，停用后保留配置并停止参与授权校验。

**输入**　`Long constraintId`、`ResourceStatus status`

**输出**　`ConstraintResult`

业务规则

- 加载规则，`AuthorizationRule.changeStatus()` 修改状态。
- 应用服务的 `checkAssignments()` 为启用的规则加载已有授权，调用领域服务 `AuthorizationConstraints` 的 `checkUserRule()` 或 `checkRoleRule()`。冲突时列出可见用户或相关角色。停用规则跳过这一步。
- 检查通过后，应用服务保存规则并调用 `toResult()`。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/constraint/DddConstraintApplicationService.java#L92)　·　[顺序图](sequence/06-changeConstraintStatus.drawio)

# 四、FullPowerConstraintApplicationService

应用服务只注入 `ConstraintCatalogService`。Catalog 负责查询、`RuleMapping` 转换、装配规则和组织返回结果。`AuthorizationRule` 通过 `AuthorizationRuleDependencies` 自行加载规则与授权数据，并调用 `AuthorizationConstraints`。

**源码**　[FullPowerConstraintApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/FullPowerConstraintApplicationService.java)　·　[ConstraintCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/ConstraintCatalogService.java)

## 1. listConstraints

需求
> 按名称、作用关系、类型和状态查询规则。未指定状态时也返回停用规则。

**输入**　`ListConstraintsQuery query`（keyword，targetType《UR 或 RP》，kind《策略类型》，status，page，pageSize）

**输出**　`PageResult<ConstraintResult>`

业务规则

- `ConstraintCatalogService.listConstraints()` 通过规则仓储获取全部规则。
- `AuthorizationRule.matchesQuery()` 判断名称、作用关系、类型和状态。
- Catalog 按 ID 升序排列、分页，调用 `toResult()` 转换当页规则。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/FullPowerConstraintApplicationService.java#L26)　·　[Catalog.listConstraints()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/ConstraintCatalogService.java#L49)　·　[顺序图](sequence/01-listConstraints.drawio)

## 2. createConstraint

需求
> 新增规则时检查成员和规则配置。新规则默认启用，已有分配违反规则时整次新增不生效。

**输入**　`ConfigureConstraintCommand command`（name，targetType，rule）

**输出**　`ConstraintResult`

业务规则

- Catalog 调用 `configuration()` 生成新规则，`attach()` 装配依赖。
- `AuthorizationRule.saveConfiguration()` 自行加载全部规则并加入新规则。按 UR 或 RP 取得角色层级或权限目录，交给 `requireValidMembers()` 检查。
- `validateConfiguration()` 检查完整配置。规则保存自身，重新装配依赖，再由保存后的对象调用 `checkAssignments()`。违规时事务回滚。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/FullPowerConstraintApplicationService.java#L39)　·　[Catalog.createConstraint()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/ConstraintCatalogService.java#L44)　·　[顺序图](sequence/02-createConstraint.drawio)

## 3. getConstraint

需求
> 查看单条规则的完整配置，基数规则还要展示当前占用情况。

**输入**　`Long constraintId`

**输出**　`ConstraintResult`

业务规则

- `ConstraintCatalogService.getConstraint()` 调用 `load()` 获取规则并装配依赖。
- `toResult()` 通过对应的 `RuleMapping.read()` 恢复配置，只有基数规则调用 `usage()`。
- `cardinalityHolders()` 统计全部持有人。UR 通过 `visibleUserHolders()` 过滤范围外用户，RP 返回直接持有指定权限的角色。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/FullPowerConstraintApplicationService.java#L32)　·　[Catalog.getConstraint()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/ConstraintCatalogService.java#L32)　·　[顺序图](sequence/03-getConstraint.drawio)

## 4. updateConstraint

需求
> 替换规则的名称、作用关系和具体配置，保留原 ID 与启停状态。

**输入**　`Long constraintId`、`ConfigureConstraintCommand command`（name，targetType，rule）

**输出**　`ConstraintResult`

业务规则

- Catalog 通过 `load()` 取得原规则，通过 `configuration()` 生成候选规则。
- `AuthorizationRule.update()` 用新配置替换原有内容，保留原 ID 和状态，调用 `saveConfiguration()`。
- 规则自行替换候选集中的旧版本，检查成员和配置，保存后对启用规则检查存量分配。Catalog 组装结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/FullPowerConstraintApplicationService.java#L46)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/ConstraintCatalogService.java#L37)　·　[顺序图](sequence/04-updateConstraint.drawio)

## 5. deleteConstraint

需求
> 只允许删除已经停用的约束规则。

**输入**　`Long constraintId`

**输出**　`void`

业务规则

- Catalog 调用 `load()` 取得并装配规则。
- `AuthorizationRule.delete()` 调用 `requireDeletable()`，只有停用规则能通过。随后通过自身的仓储删除。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/FullPowerConstraintApplicationService.java#L61)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/ConstraintCatalogService.java#L37)　·　[顺序图](sequence/05-deleteConstraint.drawio)

## 6. changeConstraintStatus

需求
> 启用时检查当前分配是否符合规则，停用后保留配置并停止参与授权校验。

**输入**　`Long constraintId`、`ResourceStatus status`

**输出**　`ConstraintResult`

业务规则

- `load()` 获取规则，`AuthorizationRule.changeStatus()` 设置目标状态。
- 规则自身的 `checkAssignments()` 在停用时直接返回。启用时根据作用关系加载用户、角色或权限目录，调用领域服务 `AuthorizationConstraints` 的 `checkUserRule()` 或 `checkRoleRule()`。若有冲突，校验结果包含全局总数和可见名单。
- 规则通过自身仓储保存并重新装配，Catalog 通过 `toResult()` 返回结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/FullPowerConstraintApplicationService.java#L54)　·　[Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/ConstraintCatalogService.java#L37)　·　[顺序图](sequence/06-changeConstraintStatus.drawio)

# 五、三套实现对照

| 关注点 | Structured | Ddd | FullPower |
| --- | --- | --- | --- |
| 规则配置 | `saveConstraint()` 编码并维护成员表 | 应用服务 `saveRule()` 组织保存 | `AuthorizationRule.saveConfiguration()` 自行保存 |
| 规则是否适用 | 查询启用且匹配的规则 | 领域对象 `appliesTo()` | 规则自身检查状态，领域服务按 `appliesTo()` 筛选 |
| 基数详情中的 UR 持有人 | `UsageLookup` 按部门过滤 | 应用服务调用 `visibleUserHolders()` | Catalog 调用 `visibleUserHolders()` |
| 设置规则时生成可见名单 | `UsageLookup.visibleHolders()` | 领域服务的 `visibleUserHolders()` 或 `roleHolders()` | 领域服务的 `visibleUserHolders()` 或 `roleHolders()` |

例如“教师”角色限 3 人持有，已有 2 人占用，管理者只看得到其中 1 人。查询返回 `usage.count = 2`，明细里只有 1 人。

- 若将上限调到 1，设置失败。响应中的 `conflicts.count = 2`，`conflicts.holders` 列出可见的 1 人，上限仍为 3。
- 若一次给另外 2 人分配“教师”，整批授权失败。提示该角色上限为 3 人，本次配置下有 4 人持有，不返回持有人名单。
