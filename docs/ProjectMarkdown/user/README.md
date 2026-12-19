# user 模块的三套实现

[领域模型类图 · DDD 与 FullPower](user-domain.drawio)　·　[11 个用例的顺序图](sequence/)　·　[需求原文](../../01-requirements/需求文档.md#用户与身份认证)　·　[用例测试](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java)

三套实现共用 [UserController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/UserController.java) 和 [UserUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java)。在 MVC 工程里，`app.backend-strategy` 选择其中一套。读代码时可以先跟着同一个问题走，**管理者修改另一名用户的资料时，谁查数据、谁做判断、谁保存？**

## 先看一次部门调动

打开 [04 updateUser](sequence/04-updateUser.drawio)，切换图右上角的实现名称或底部页签。三页都从调用者进入 Service，沿着编号往下读。

| 实现 | 谁加载目标用户 | 谁校验调出和调入范围 | 谁保存 |
| --- | --- | --- | --- |
| [Structured](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L111) | Service 用 JPA 获取 `UserEntity` | `managedUser()` 检查原部门，`requireCovered()` 检查新部门 | Service 修改托管实体并重算资料签名，由 JPA 在事务内写回 |
| [Ddd](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L104) | 应用服务通过 `UserRepository` 获取 `User` | 目标用户的 [transferTo()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L73) 调用部门树检查两端 | 应用服务调用 `users.save(user)` |
| [FullPower](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L53) | Catalog 装配管理者，管理者通过 [reviseAccount()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L207) 加载目标用户 | 目标用户同样调用 `transferTo()` | 目标用户调用 [save()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L309)，通过自身的仓储依赖写回 |

三套实现都保留原有直接角色。FullPower 图里的 `manager: User` 和 `target: User` 是同一个类在这个用例里的两个角色。部门调动改变了用户的所属部门，后续查询会按新部门计算管理范围。

## 对照领域模型

打开 [user-domain.drawio](user-domain.drawio)，两页的应用服务都在中央，左侧是仓储与协作者，右侧是用户聚合和部门、角色模型。可以先沿着 `UserRepository` 的连线对比。

- **Structured** 围绕用例操作 JPA 实体。查询列表时由 Service 读取用户角色关联并验签。复杂的授权路径和约束校验分别交给 [StructuredGrants](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java) 和 [StructuredConstraints](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraints.java)。这套实现没有独立的 `User` 聚合，因此只画顺序图。
- **Ddd** 由应用服务加载对象、准备协作数据、组织事务和保存。领域对象根据传入的数据判断。例如 [DepartmentTree.userQueryScope()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/DepartmentTree.java#L64) 确定查询范围，[User.matchesQuery()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L50) 判断单个用户是否匹配。
- **FullPower** 由应用服务控制事务并转发调用。[UserCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L46) 加载入口用户，调用 `attach()` 装配 [UserDependencies](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/UserDependencies.java)。管理者可以自己加载目标用户、调用约束服务和发起保存。列表、创建、授权明细和访问预览仍由 Catalog 准备数据并组装结果。

Ddd 和 FullPower 各自定义领域仓储接口，通过各自的 [Ddd 适配器](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaUserRepositoryAdapter.java) 和 [FullPower 适配器](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/JpaUserRepositoryAdapter.java) 完成持久化、验签与领域对象恢复。两套模型在业务含义上对应，方法签名可以不同。例如 Ddd 的 `replaceRoles()` 返回是否发生变化，FullPower 的 `assignRoles()` 先比较集合，再让目标用户执行 `replaceRoles()`。

## 11 个用例逐项对照

第一列打开三页顺序图，中间三列跳转到对应 Service 的方法，最后一列指向三套实现复用的测试场景。每个文件按 Structured、DDD、FullPower 排列。

| 顺序图 | Structured | Ddd | FullPower | 相关测试 |
| --- | --- | --- | --- | --- |
| [01 listUsers](sequence/01-listUsers.drawio) | [Service 过滤、分页](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L61) | [部门树定范围，User 匹配](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L70) | [管理者确定范围，Catalog 分页](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L33) | [筛选](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L102) |
| [02 createUser](sequence/02-createUser.drawio) | [组装并保存 UserEntity](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L84) | [Service 查重，User 工厂初始化](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L86) | [管理者查重，新用户保存自身](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L40) | [创建](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L102) |
| [03 getUser](sequence/03-getUser.drawio) | [加载实体并验签](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L104) | [managedUser 协调部门树](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L97) | [管理者调用 viewUser](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L46) | [越界](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L121) |
| [04 updateUser](sequence/04-updateUser.drawio) | [检查两端后修改托管实体](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L111) | [目标用户调动，Service 保存](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L104) | [管理者发起，目标用户保存](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L53) | [保留角色](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L102) |
| [05 deleteUser](sequence/05-deleteUser.drawio) | [Service 检查直接角色](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L131) | [User 校验，Service 删除](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L116) | [管理者调用 deleteAccount](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L61) | [会话注销](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L130) |
| [06 changeUserStatus](sequence/06-changeUserStatus.drawio) | [先校验再修改状态](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L142) | [changeStatus 返回是否变化](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L126) | [管理者比较新旧状态](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L68) | [角色名额](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L188) |
| [07 replaceUserRoles](sequence/07-replaceUserRoles.drawio) | [按差集写关联表](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L155) | [replaceRoles 返回是否变化](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L138) | [管理者比较完整角色集](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L75) | [角色约束](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L206) |
| [08 batchAssignRoles](sequence/08-batchAssignRoles.drawio) | [批量读取，计算集合增减](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L169) | [应用服务收集变更并统一校验](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L152) | [管理者统一校验，目标用户保存](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L82) | [变更名单](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L172) |
| [09 getUserAuthorization](sequence/09-getUserAuthorization.drawio) | [grants.describe 保留失效配置](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L197) | [应用服务调用角色层级](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L178) | [目录服务调用角色层级](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L89) | [失效配置](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L280) |
| [10 getMyAuthorization](sequence/10-getMyAuthorization.drawio) | [grants.describe 仅保留生效项](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L203) | [应用服务传入本人视角](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L184) | [目录服务传入本人视角](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L96) | [来源路径](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L255) |
| [11 previewMyAccess](sequence/11-previewMyAccess.drawio) | [从有效权限提取 API](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L209) | [应用服务准备数据，User 判断](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L190) | [目录服务准备数据，User 判断](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L102) | [独立预览](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L215) |

### 读图时留意三处

1. **批量授权**先按整批变更后的用户集合校验约束，再保存实际发生变化的用户。可对照 [越界时整批失败](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L149) 和 [按最终状态检查角色名额](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/user/UserUseCaseContract.java#L188)。
2. **授权明细**中，管理者能看失效配置，本人只看生效项。角色与应用不直接绑定，指定应用时按权限所属应用筛选。Ddd 与 FullPower 分别在 [Ddd RoleHierarchy](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/RoleHierarchy.java#L104) 和 [FullPower RoleHierarchy](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/RoleHierarchy.java#L104) 处理这些规则。
3. **访问预览**独立判断登录资格和接口权限。没有登录权限时仍可能返回已有业务权限对应的接口。预览不会签发令牌。

## 图的范围与维护

顺序图覆盖 MVC 的 Service 层、主要协作者和代表性异常。省略公共 HTTP 处理、仓储内部 SQL、部分构造与字段访问。消息中的局部变量名有简写。红色虚线直接返回调用者，发生异常后不再执行后续成功路径。`«MetaClass»` 表示静态方法所属的类。

类图聚焦 user 用例涉及的成员和协作关系。属性中的对象引用和外键以关联表示，方法省略参数，重载合并展示。完整签名以当前 Java 源码为准。

从仓库根目录执行 `python -B docs/ProjectMarkdown/user/source/build.py` 可以重新生成本目录的 12 个 Draw.io 文件。脚本使用 Python 3 标准库。请先更新 [Structured](source/structured.txt)、[Ddd](source/ddd.txt)、[FullPower](source/fullpower.txt) 的调用记录或 [类图定义](source/domain.py)，再重新生成。直接在 Draw.io 中修改的内容会在重新生成时被覆盖。
