# user 模块 · 用户管理

## 需求

[需求说明（通俗版）](../../01-requirements/需求说明（通俗版）.md#用户与身份认证) 原文节选

> - 新增和修改用户时必须填写手机号，长度不超过 24 个字符，不能全为空白。
> - 新增用户时必须填写初始密码。编辑用户时，密码框默认显示 `••••••••`，不显示原密码。留空或清空会保留原密码，填写后与其他资料一起保存。改密不影响已经登录的会话。
> - 管理者可在管理范围内查询、新增、修改、调动、启停和删除用户（删除前须先解除该用户的全部角色分配，删除时注销其全部登录会话）。
> - 系统具有唯一根部门，每个用户必须归属于一个部门。
> - 管理者的管理范围由其所属部门在部门树中的位置决定：可管理本部门及所有下级部门的用户，根部门天然拥有全局管理范围。
> - 用户跨部门调动后保留原有角色及操作权限，其管理范围按新的所属部门重新确定。
> - 管理者可一次为多个用户分配或撤销多个直接角色，其他角色保持不变。系统逐人检查管理范围，按整批变更后的结果校验约束，任一检查失败则整批不生效。
> - 管理者可查看管理范围内用户的有效权限，也可查看指定角色的有效权限。用户可查看本人的有效权限。每项权限只展示一次。
> - 管理者查看用户或角色的未生效权限时，可查看全部原配置路径。本人权限查询只展示生效权限。
> - 用户可在权限管理系统中预览本人能否登录指定应用，以及有权调用的 API 标识。预览不签发目标应用的访问令牌。

## 用例

- 查询用户列表 listUsers *GET /api/v1/users*　[顺序图](sequence/01-listUsers.drawio)　[测试 · userFilters()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java)
- 新增用户 createUser *POST /api/v1/users*　[顺序图](sequence/02-createUser.drawio)　[测试 · createUsers()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java)
- 查询用户详情 getUser *GET /api/v1/users/{userId}*　[顺序图](sequence/03-getUser.drawio)　[测试 · departmentScope()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java)
- 修改资料、密码与所属部门 updateUser *PUT /api/v1/users/{userId}*　[顺序图](sequence/04-updateUser.drawio)　[测试 · moveUser()、updateUserPassword()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java)
- 删除用户 deleteUser *DELETE /api/v1/users/{userId}*　[顺序图](sequence/05-deleteUser.drawio)　[测试 · userDeletion()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java)
- 启停用户 changeUserStatus *PATCH /api/v1/users/{userId}/status*　[顺序图](sequence/06-changeUserStatus.drawio)　[测试 · userStatus()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java)
- 替换用户的直接角色 replaceUserRoles *PUT /api/v1/users/{userId}/roles*　[顺序图](sequence/07-replaceUserRoles.drawio)　[测试 · replaceRoles()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java)
- 批量分配或撤销角色 batchAssignRoles *POST /api/v1/user-role-assignments*　[顺序图](sequence/08-batchAssignRoles.drawio)　[测试 · batchDelta()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java)
- 查看用户有效权限与来源 getUserAuthorization *GET /api/v1/users/{userId}/authorization*　[顺序图](sequence/09-getUserAuthorization.drawio)　[测试 · diamond()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java)
- 查看本人有效权限与来源 getMyAuthorization *GET /api/v1/me/permissions*　[顺序图](sequence/10-getMyAuthorization.drawio)　[测试 · permissionSources()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java)
- 预览本人应用访问资格 previewMyAccess *GET /api/v1/me/application-access*　[顺序图](sequence/11-previewMyAccess.drawio)　[测试 · previewAccess()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java)

# 一、公共基础能力

[领域模型类图 · Ddd 与 FullPower](user-domain.drawio)　·　[共享基础能力](../共享基础能力.md)　·　[项目解读指南](../README.md)

- [UserController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/UserController.java) → [UserUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java)

## api

- `UserController` 只依赖 `UserUseCase`。`UserApiMapper` 把 DTO 或查询参数转换成 Command、Query，简单 ID 可以直接传入。
- Controller 调用用例，拿到 Result 再转换为 VO。删除成功时没有响应体。

## service/port/user

- `UserUseCase` 声明 11 个方法，与 Controller 一一对应。
- `command`、`query`、`result` 分别定义写入参数、查询条件和返回数据。`AssignmentAction` 区分批量分配与撤销。

**测试入口**　[UserCases](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java)　·　[SecurityCases](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java)

## 编辑用户时的密码字段

[编辑用户弹窗](../../../frontend/src/views/UsersView.vue#L376)的密码框初始值为空，`••••••••` 只是占位符。[api.updateUser()](../../../frontend/src/api/index.ts#L88) 把空字符串转换为 `undefined`，因此请求的 JSON 里没有这个字段。保存时沿用 `updateUser` 的操作权限和部门管理范围。

| 操作 | PUT 请求 | 处理结果 |
| --- | --- | --- |
| 未输入密码，或输入后清空 | 省略 `password` | 保留原密码摘要。接口收到 `null` 时也保留原摘要。 |
| 填写密码 | 提交非空的 `password`，保留首尾空格，按 UTF-8 编码最多 72 字节 | 计算 BCrypt 摘要，与其他资料在同一事务中保存。 |
| 提交无效密码 | 直接传 `"password": ""` 或超过 72 字节 | 请求校验失败，返回 400，资料和密码都不变。 |

[UpdateUserDTO](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/dto/UpdateUserDTO.java) 校验输入，[UserApiMapper.toCommand()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/UserApiMapper.java#L42) 将可选密码传给 [UpdateUserCommand](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/command/UpdateUserCommand.java)。查询和保存响应均不返回密码或摘要。改密后，各接入应用下次登录都用修改后的密码，已有会话不会因此注销。

测试覆盖 [省略密码后摘要不变](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L461)、[改密后原会话可用且旧密码失效](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L431)、[密码无效或用户名冲突时资料不变](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L484) 和 [操作日志不记录密码或摘要](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L227)。

# 二、StructuredUserService

**注解**

| 注解 | 作用 |
| --- | --- |
| `@Service` | 交给 Spring 管理 |
| `@RequiredArgsConstructor` | 通过构造器注入依赖 |
| `@Transactional(readOnly = true)` | 默认只读，写操作单独声明 `@Transactional` |
| `@ConditionalOnProperty` | 选择 structured 或未配置策略时启用 |

**依赖**

- 四个 JPA 仓储分别查询用户、用户角色关系、部门和会话。
- `CurrentIdentityGateway` 取得当前身份，`PasswordHasher` 在新增用户和修改密码时生成摘要，`ProtectedData` 加解密姓名和手机号、校验资料与角色集合的完整性。
- `DepartmentScope` 计算部门范围，`StructuredGrants` 计算授权，`StructuredConstraints` 检查授权约束。

**11 个私有辅助方法**

| 方法 | 作用 |
| --- | --- |
| `requireAvailable()` | 检查用户名是否被其他人占用。 |
| `managementScope()` | 找到本人部门及其全部下级。 |
| `requireCovered()` | 区分目标部门不存在和超出管理范围。 |
| `requireUser()` | 查出用户并验证资料签名。 |
| `managedUser()` | 调用 `requireUser()`，再检查能否管理这个用户。 |
| `roles()` | 获取单个用户的直接角色。 |
| `verifiedRoles()` | 批量查询直接角色，校验每个人的角色集合签名。 |
| `verifiedAssignments()` | 先校验各人的资料，再调用 `verifiedRoles()`。 |
| `validateChanges()` | 将变更后的有效分配交给约束模块。 |
| `saveRoles()` | 按差集增删关联，更新角色集合签名。 |
| `result()` | 解密资料，按直接角色 ID 排序，组装 `UserResult`。 |

有些用例只调用一两个辅助方法。比较三套实现时，继续看这些方法把判断交给了谁。

**源码**　[StructuredUserService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java)

## 1. listUsers

需求
> 管理者可以查询本部门及全部下级部门的用户，指定部门时只能缩小查询范围。

**输入**　`ListUsersQuery query`（keyword《用户名或姓名》，departmentId，includeChildren《是否含下级部门》，roleId《直接角色》，status，page，pageSize）

**输出**　`PageResult<UserResult>`

业务规则

- 通过 `managementScope()` 获取当前登录人的管理范围。
    - 如果指定部门，用 `requireCovered()` 检查是否越界，再根据 `includeChildren` 决定是否查下级部门。
- 通过 `UserJpaRepository.findByDepartmentIdInOrderByIdAsc()` 查询范围内的用户。
- `verifiedAssignments()` 先校验用户资料，再批量查询直接角色、校验角色集合，得到用户 ID 到直接角色 ID 集合的映射。
- 按状态、直接角色、关键字筛选。关键字匹配用户名或解密后的姓名，忽略大小写。
- 统计匹配总数，再分页，调用 `result()` 组装当前页。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L61)　·　[顺序图](sequence/01-listUsers.drawio)

## 2. createUser

需求
> 在管理范围内新增用户。用户名全局唯一，手机号必填，返回值不含密码。

**输入**　`CreateUserCommand command`（username，name，phone，departmentId，initialPassword《初始密码》）

**输出**　`UserResult`

业务规则

- `managementScope()` 和 `requireCovered()` 检查目标部门，`requireAvailable()` 检查用户名。
- 创建 `UserEntity`，加密姓名、手机号，计算初始密码摘要。新用户默认启用，未分配角色。
- `userRepository.save()` 取得用户 ID，随后在同一事务中补齐资料签名和空角色集合的签名。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L84)　·　[顺序图](sequence/02-createUser.drawio)

## 3. getUser

需求
> 查询管理范围内指定用户的基本资料、所属部门、状态及直接角色。

**输入**　`Long userId`

**输出**　`UserResult`

业务规则

- `managementScope()` 确定当前登录人的管理范围。
- `managedUser()` 查询目标用户、校验资料签名，再检查其所属部门是否在范围内。
- `roles()` 查询直接角色并验签，`result()` 解密资料并返回。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L104)　·　[顺序图](sequence/03-getUser.drawio)

## 4. updateUser

需求
> 修改资料时手机号必填，密码选填。调出和调入部门均须在管理范围内，调动保留原有角色。

**输入**　`Long userId`、`UpdateUserCommand command`（username，name，phone，departmentId，password《可选》）

**输出**　`UserResult`

业务规则

- `managedUser()` 校验调出部门，`requireCovered()` 校验调入部门。两端都要在管理范围内。
- `requireAvailable()` 查重时排除当前用户。`roles()` 校验原有的直接角色，调动后保留这些角色。
- 修改用户名和部门，仅在姓名或手机号变化时重新加密。
- 当 `command.password() != null` 时，Service 调用 `passwords.hash()`，用 `user.setPasswordHash()` 将摘要写入托管实体。
- 最后调用 `protection.profile(user)`，把当前密码摘要和其他资料一起纳入 HMAC 校验。

> 为什么没有再调用 `userRepository.save()`？当前方法有读写事务，查询得到的 `UserEntity` 仍由 JPA 管理。事务提交时，JPA 通过脏检查把实体变化同步到数据库。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L111)　·　[顺序图](sequence/04-updateUser.drawio)

## 5. deleteUser

需求
> 删除前须先解除全部直接角色，删除时注销该用户全部会话。

**输入**　`Long userId`

**输出**　`void`

业务规则

- `managedUser()` 查询用户并检查管理范围
- `roles()` 检查用户是否还有直接角色，有则不能删除
- `sessionRepository.deleteByUserId()` 清理全部会话，再通过 `userRepository.delete()` 删除用户

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L134)　·　[顺序图](sequence/05-deleteUser.drawio)

## 6. changeUserStatus

需求
> 启停账号，状态变更须满足当前启用的授权约束。

**输入**　`Long userId`、`ResourceStatus status`

**输出**　`UserResult`

业务规则

- `managedUser()` 检查管理范围，`roles()` 获取直接角色
- 状态变化时通过 `validateChanges()` 校验约束，启用按原角色校验，停用按空角色集校验
    - 授权约束需要根据用户变更后的有效角色进行计算。用户停用后，原有角色分配关系仍然保留，但不再产生有效授权。
    - `validateChanges()` 调用了 `constraint` 模块的业务协作类`StructuredConstraints`
- 修改状态并更新资料签名，停用时保留原角色

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L145)　·　[顺序图](sequence/06-changeUserStatus.drawio)

## 7. replaceUserRoles

需求
> 全量替换用户的直接角色，传空列表撤销全部角色。

**输入**　`Long userId`、`List<Long> roleIds`

**输出**　`UserResult`

业务规则

- `managedUser()` 检查管理范围，`roles()` 获取原角色
- `grants.requireRoles()` 检查新角色是否都存在
    -  `grants` 是 role 模块的 StructuredGrants
- 角色有变化时，先通过 `validateChanges()` 校验约束，再通过 `saveRoles()` 增删角色关联

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L158)　·　[顺序图](sequence/07-replaceUserRoles.drawio)

## 8. batchAssignRoles

需求
> 一次为多个用户分配或撤销多个直接角色，其他角色保持不变，任一检查失败则整批不生效。

**输入**　`BatchAssignRolesCommand command`（userIds，roleIds，action《GRANT 分配，REVOKE 撤销》）

**输出**　`AssignmentResult`（changedUserIds）

业务规则

- `managementScope()` 计算管理范围，`findAllById()` 批量查询用户，`verifiedAssignments()` 校验资料和原角色。
- 逐人检查是否存在、是否越界。以原角色为基础，按 `GRANT` 求并集或按 `REVOKE` 移除指定角色。
- `changes` 只保存实际有变化的用户和新直接角色。`active` 用于约束校验，停用用户按空集合计算。
- `grants.requireRoles()` 检查指定角色，`validateChanges()` 按整批最终结果检查约束。任一检查失败则整批不生效。
- `saveRoles()` 增删关联，返回实际变更的用户 ID。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L172)　·　[顺序图](sequence/08-batchAssignRoles.drawio)

## 9. getUserAuthorization

需求
> 管理者可以查看管理范围内用户的角色、权限及来源。

**输入**　`Long userId`、`Long applicationId`（可选，按应用筛选权限）

**输出**　`UserAuthorizationResult`（roles、permissions）

`UserAuthorizationResult` 表示一个用户的整份授权情况。`roles` 记录直接或继承的角色，`permissions` 中的每个 `PermissionGrantResult` 只描述一项权限，包括所属应用、生效情况、来源路径和关联 API。例如“查看课程”和“修改课程”是两项权限，会得到两条明细。

业务规则

- `managedUser()` 检查管理范围，`roles()` 获取目标用户的直接角色
- `grants.describe()` 展开角色继承关系，汇总权限及来源，未生效的配置也可查看
    - management=true 既可以看已生效也可以看未生效的授权
- 不指定应用时查询全部应用的权限

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L200)　·　[顺序图](sequence/09-getUserAuthorization.drawio)

## 10. getMyAuthorization

需求
> 普通用户也可以查看本人的有效权限及来源。

**输入**　`Long applicationId`（可选，按应用筛选权限）

**输出**　`UserAuthorizationResult`（roles、permissions）

业务规则

- `currentIdentity()` 获取当前登录人身份，`requireUser()` 查询本人资料
- `roles()` 获取本人的直接角色，`grants.describe()` 只返回生效的角色、权限及来源
    - management=false，只能看已生效的授权

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L206)　·　[顺序图](sequence/10-getMyAuthorization.drawio)

## 11. previewMyAccess

需求
> 预览本人能否登录指定应用，以及可以调用哪些 API，不签发令牌。

**输入**　`PreviewMyAccessQuery query`（applicationCode《目标应用》，operationId《可选》）

**输出**　`AccessPreviewResult`（loginAllowed、operationIds）

业务规则

- `requireUser()` 查询当前登录人，`roles()` 获取本人的直接角色
- `grants.preview()` 根据目标应用的有效权限判断能否登录，汇总可调用的 API
- 指定 `operationId` 时只筛选该接口，不影响登录资格判断

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L212)　·　[顺序图](sequence/11-previewMyAccess.drawio)

# 三、DddUserApplicationService

**依赖**

- `CurrentIdentityGateway` 和 `PasswordHasher` 提供当前身份与密码处理能力。
- 通过用户、部门、会话、角色、规则、应用、权限、API 八个领域仓储取得数据。`JpaUserRepositoryAdapter` 在恢复用户时处理资料、角色与完整性校验。
- `DepartmentTree` 判断管理范围，`RoleHierarchy` 计算角色及权限来源，`PermissionCatalog` 提供权限目录，`AuthorizationConstraints` 检查授权约束。

应用服务实现 11 个用例，另有 9 个私有辅助方法。阅读写操作时注意分工，应用服务准备数据、调用领域行为并保存，领域对象根据传入的数据作出判断。

**源码**　[DddUserApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java)

## 1. listUsers

需求
> 管理者可以查询本部门及全部下级部门的用户，指定部门时只能缩小查询范围。

**输入**　`ListUsersQuery query`（keyword《用户名或姓名》，departmentId，includeChildren《是否含下级部门》，roleId《直接角色》，status，page，pageSize）

**输出**　`PageResult<UserResult>`

业务规则

- 确定查询范围（由 DepartmentTree 判断）
    - 通过私有方法 `currentUser()` 获取当前登录人的部门 ID
    - 通过 `DepartmentRepository` 获取所有部门，构建 `DepartmentTree` 领域对象
    - 通过 `DepartmentTree.userQueryScope()` 确定查询范围
        - 未指定部门，返回全部管理范围
        - 指定部门，检查是否越界，再根据 `includeChildren` 缩小查询范围
- 查询用户及其直接角色
    - 通过 `UserRepository.findByDepartmentIds()` 获取范围内的 User 领域对象
    - 用户资料完整性校验、直接角色批量查询、角色集合完整性校验由 `JpaUserRepositoryAdapter` 完成
- 根据查询条件筛选用户（由 User 判断）
    - 通过 `User.matchesQuery()` 判断用户是否满足筛选条件
        - 用户状态
        - 用户直接角色
        - 关键字
- 分页并组装返回结果

**与 Structured 对照**
- 管理范围判断 → `DepartmentTree`
- 用户筛选判断 → `User`
- 持久化数据转换与完整性校验 → `JpaUserRepositoryAdapter`

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L70)　·　[顺序图](sequence/01-listUsers.drawio)

## 2. createUser

需求
> 在管理范围内新增用户。用户名全局唯一，手机号必填，返回值不含密码。

**输入**　`CreateUserCommand command`（username，name，phone，departmentId，initialPassword《初始密码》）

**输出**　`UserResult`

业务规则

- 检查管理范围（由 DepartmentTree 判断）
    - 通过 `currentUser()` 获取当前登录人的部门 ID
    - 通过 `DepartmentRepository` 获取所有部门，构建 `DepartmentTree` 领域对象
    - 通过 `requireCovered()` 调用 `DepartmentTree.covers()` 判断目标部门是否在管理范围内
- 检查用户名全局唯一性（跨聚合规则）
    - 通过 `requireAvailable()` 调用 `UserRepository.findByUsername()` 检查用户名是否已存在
    - 由 ApplicationService 负责校验，数据库唯一约束兜底
- 创建用户（由 User 判断）
    - 通过 `PasswordHasher.hash()` 对初始密码进行哈希处理
    - 通过 `User.create()` 创建用户领域对象
        - 默认启用
        - 默认不分配任何角色
- 通过 `UserRepository.save()` 保存用户，组装返回结果

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L86)　·　[顺序图](sequence/02-createUser.drawio)

## 3. getUser

需求
> 查询管理范围内指定用户的基本资料、所属部门、状态及直接角色。

**输入**　`Long userId`

**输出**　`UserResult`

业务规则

- 通过私有方法 `managedUser()` 获取管理范围内的用户
    - 通过 `currentUser()` 获取当前登录人的部门 ID
    - 通过 `requireUser()` 调用 `UserRepository.findById()` 获取目标用户领域对象，检查用户是否存在
    - 通过 `DepartmentRepository` 获取所有部门，构建 `DepartmentTree` 领域对象
    - 通过 `requireCovered()` 调用 `DepartmentTree.covers()` 判断目标用户所属部门是否在管理范围内（由 DepartmentTree 判断）
- 通过 `toResult()` 组装返回结果

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L97)　·　[顺序图](sequence/03-getUser.drawio)

## 4. updateUser

需求
> 修改资料时手机号必填，密码选填。调出和调入部门均须在管理范围内，调动保留原有角色。

**输入**　`Long userId`、`UpdateUserCommand command`（username，name，phone，departmentId，password《可选》）

**输出**　`UserResult`

业务规则

- 获取当前登录人及目标用户
    - 通过 `currentUser()` 获取当前登录人的部门 ID
    - 通过 `requireUser()` 获取目标用户领域对象，检查用户是否存在
- 部门调动（由 User 和 DepartmentTree 判断）
    - 通过 `DepartmentRepository` 获取所有部门，构建 `DepartmentTree` 领域对象
    - 通过 `User.transferTo()` 执行部门调动
        - 调用 `DepartmentTree.covers()` 判断调出、调入部门是否均在管理范围内
        - 修改所属部门，保留原有角色
- 检查用户名全局唯一性（跨聚合规则）
    - 通过 `requireAvailable()` 检查用户名是否已存在，排除用户自身
    - 由 ApplicationService 负责校验，数据库唯一约束兜底
- 通过 `User.updateProfile()` 修改用户名、姓名、手机号
- 当 `command.password() != null` 时，应用服务调用 `passwords.hash()`，再把摘要传给 `User.changePassword(passwordHash)`
- 应用服务调用 `UserRepository.save()` 保存用户，仓储适配器用更新后的资料重算 HMAC 校验值

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L104)　·　[顺序图](sequence/04-updateUser.drawio)

## 5. deleteUser

需求
> 管理者可以删除管理范围内的用户，删除前须先解除该用户的全部角色分配，删除时注销其全部登录会话。

**输入**　`Long userId`

**输出**　`void`

业务规则

- 通过私有方法 `managedUser()` 获取管理范围内的用户
    - 检查用户是否存在
    - 通过 `DepartmentTree.covers()` 判断用户所属部门是否在管理范围内
- 检查用户是否允许被删除（由 User 判断）
    - 通过 `User.requireDeletable()` 检查是否已经解除全部直接角色
- 注销登录会话并删除用户（跨聚合操作）
    - 通过 `LoginSessionRepository.deleteByUserId()` 注销该用户在所有应用中的登录会话
    - 通过 `UserRepository.delete()` 删除用户
    - 由 ApplicationService 协调两个仓储，通过 `@Transactional` 保证事务一致性

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L119)　·　[顺序图](sequence/05-deleteUser.drawio)

## 6. changeUserStatus

需求
> 管理者可以启用或停用管理范围内的用户，状态变更须满足当前授权约束。

**输入**　`Long userId`、`ResourceStatus status`

**输出**　`UserResult`

业务规则

- 通过私有方法 `managedUser()` 获取管理范围内的用户
- 修改用户状态（由 User 判断）
    - 通过 `User.changeStatus()` 判断状态是否发生变化
    - 未发生变化则直接返回，发生变化则修改状态，保留原有角色配置
- 通过私有方法 `checkUserChanges()` 准备数据并校验授权约束
    - 获取全部约束规则，通过 `AuthorizationRule.appliesTo()` 判断是否存在启用的 UR 约束规则，不存在则跳过校验
    - 获取全部用户，合并变更后的用户数据
    - 获取全部角色，构建 `RoleHierarchy` 领域对象
    - 通过领域服务 `AuthorizationConstraints.requireValidUserRoles()` 校验变更后的用户角色约束
        - 停用用户释放角色占用名额
        - 重新启用用户须满足当前授权约束
- 通过 `UserRepository.save()` 保存用户，组装返回结果

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L129)　·　[顺序图](sequence/06-changeUserStatus.drawio)

## 7. replaceUserRoles

需求
> 管理者可以全量替换管理范围内用户的直接角色，空列表表示撤销全部直接角色，变更须满足当前授权约束。

**输入**　`Long userId`、`List<Long> roleIds`

**输出**　`UserResult`

业务规则

- 通过私有方法 `managedUser()` 获取管理范围内的用户
- 检查角色是否存在（沉淀到 RoleHierarchy）
    - 通过私有方法 `requireRoles()` 获取全部角色，构建 `RoleHierarchy` 领域对象
    - 通过 `RoleHierarchy.require()` 逐个检查角色是否存在
- 替换用户直接角色（由 User 判断）
    - 通过 `User.replaceRoles()` 判断角色集合是否发生变化
    - 未发生变化则直接返回，发生变化则全量替换直接角色，空集合表示撤销全部
- 通过私有方法 `checkUserChanges()` 准备数据并校验授权约束（同 changeUserStatus）
- 通过 `UserRepository.save()` 保存用户，组装返回结果

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L141)　·　[顺序图](sequence/07-replaceUserRoles.drawio)

## 8. batchAssignRoles

需求
> 管理者可以一次为多个用户分配或撤销多个直接角色，其他角色保持不变。系统逐人检查管理范围，按整批变更后的结果校验约束，任一检查失败则整批不生效。

**输入**　`BatchAssignRolesCommand command`（userIds，roleIds，action《GRANT 分配，REVOKE 撤销》）

**输出**　`AssignmentResult`（changedUserIds）

业务规则

- 获取当前登录人的部门 ID，构建 `DepartmentTree` 领域对象
- 遍历目标用户
    - 通过 `requireUser()` 获取用户领域对象，检查用户是否存在
    - 通过 `requireCovered()` 调用 `DepartmentTree.covers()` 检查管理范围
    - 根据 action 执行角色变更（由 User 判断）
        - GRANT：通过 `User.grantRoles()` 增量分配角色
        - REVOKE：通过 `User.revokeRoles()` 撤销指定角色
        - 两者均通过 `User.replaceRoles()` 判断角色集合是否发生变化，并完成替换
    - 收集实际发生角色变化的用户
- 通过 `requireRoles()` 调用 `RoleHierarchy.require()` 检查角色是否存在
- 如果存在发生变化的用户
    - 通过 `checkUserChanges()` 按整批变更后的最终结果校验授权约束
    - 遍历变更用户，通过 `UserRepository.save()` 保存
    - 通过 `@Transactional` 保证整批事务一致性
- 返回实际发生角色变化的用户 ID 集合

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L155)　·　[顺序图](sequence/08-batchAssignRoles.drawio)

## 9. getUserAuthorization

需求
> 管理者可以查看管理范围内用户的角色及权限来源明细，包括未生效的授权配置，支持按应用筛选权限。

**输入**　`Long userId`、`Long applicationId`（可选，按应用筛选权限）

**输出**　`UserAuthorizationResult`（roles、permissions）

业务规则

- 通过私有方法 `managedUser()` 获取管理范围内的用户
- 调用私有方法 `describeAuthorization()`，management 为 true，表示管理者查询
- 查询角色及其生效情况（沉淀到 RoleHierarchy）
    - 获取全部角色，构建 `RoleHierarchy` 领域对象
    - 通过 `RoleHierarchy.assignments()` 计算角色授予情况
        - 是否直接持有、是否继承获得、是否生效、继承途径是否生效
        - 管理者可查看全部角色配置，包括未生效的角色及继承关系
- 查询权限及其来源（沉淀到 RoleHierarchy 和 PermissionCatalog）
    - 获取全部应用，如果指定 applicationId 则检查应用是否存在
    - 获取全部权限，构建 `PermissionCatalog` 领域对象
    - 通过 `RoleHierarchy.permissionSources()` 计算权限及其来源
        - 判断权限是否生效，按 permissionId 去重
        - 生效权限保留全部有效来源路径
        - 未生效权限保留全部原配置路径
        - 如果指定 applicationId，则筛选目标应用的权限
- 组装返回结果
    - 获取相关 API，通过 `PermissionGrantResultMapper.toResults()` 组装权限来源明细及关联 API
    - 将角色授予情况和权限明细组装成 `UserAuthorizationResult` 返回

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L181)　·　[顺序图](sequence/09-getUserAuthorization.drawio)

## 10. getMyAuthorization

需求
> 普通用户与管理者均可查看自己的生效角色、有效权限与来源路径，支持按应用筛选权限。

**输入**　`Long applicationId`（可选，按应用筛选权限）

**输出**　`UserAuthorizationResult`（roles、permissions）

业务规则

- 通过私有方法 `currentUser()` 获取当前登录用户的领域对象
- 调用私有方法 `describeAuthorization()`，management 为 false，表示本人查询
- 查询角色及其生效情况（沉淀到 RoleHierarchy）
    - 通过 `RoleHierarchy.assignments()` 计算角色授予情况
    - 仅保留生效的角色及继承关系
- 查询权限及其来源（沉淀到 RoleHierarchy 和 PermissionCatalog）
    - 如果指定 applicationId 则检查应用是否存在
    - 通过 `RoleHierarchy.permissionSources()` 计算权限及其来源
        - 仅保留生效权限及全部有效来源路径
        - 按 permissionId 去重
        - 如果指定 applicationId，则筛选目标应用的权限
- 组装返回结果（同 getUserAuthorization）

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L187)　·　[顺序图](sequence/10-getMyAuthorization.drawio)

## 11. previewMyAccess

需求
> 用户可在权限管理系统中预览本人能否登录指定应用，以及有权调用的 API 标识。预览不签发目标应用的访问令牌。

**输入**　`PreviewMyAccessQuery query`（applicationCode《目标应用》，operationId《可选》）

**输出**　`AccessPreviewResult`（loginAllowed、operationIds）

业务规则

- 准备领域对象
    - 通过 `currentUser()` 获取当前登录用户
    - 通过 `BusinessApplicationRepository.findByCode()` 获取目标应用，检查应用是否存在
    - 获取全部角色，构建 `RoleHierarchy` 领域对象
    - 获取目标应用的全部权限，构建 `PermissionCatalog` 领域对象
- 判断登录资格（由 User 判断）
    - 通过 `User.canLogin()` 判断用户及目标应用是否启用，用户是否拥有目标应用的有效 `application:login` 权限
- 判断可调用接口（由 User 和 Api 判断）
    - 获取目标应用的全部 API
    - 通过 `User.allowedOperations()` 计算用户有权调用的接口
        - 通过 `User.effectivePermissions()` 计算用户在目标应用中的有效权限
        - 通过 `Api.allows()` 判断用户是否拥有 API 关联的任意一个有效权限
        - 如果指定 operationId，则筛选指定接口
- 登录资格与接口权限独立计算，即使没有登录资格，仍返回具有有效业务权限的接口列表
- 组装返回结果，不签发令牌

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L193)　·　[顺序图](sequence/11-previewMyAccess.drawio)

# 四、FullPowerUserApplicationService

**依赖**

- 应用服务只注入 `UserCatalogService`，实现 11 个用例，没有私有辅助方法。
- Catalog 通过 `CurrentIdentityGateway` 确定本人，还依赖 `UserDependencies` 及应用、权限、API 仓储。它负责装配用户、组织查询、转换结果。
- `User.attach()` 给用户装配 `UserDependencies`，其中包含用户、会话、部门、角色、规则仓储，以及密码处理、令牌和授权约束服务。

同一个用例可能出现两个 `User`。管理者负责找到目标用户并检查管理范围，目标用户负责修改和保存自己。

**源码**　[FullPowerUserApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java)　·　[UserCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java)

## 1. listUsers

需求
> 管理者可以查询本部门及全部下级部门的用户，指定部门时只能缩小查询范围。

**输入**　`ListUsersQuery query`（keyword《用户名或姓名》，departmentId，includeChildren《是否含下级部门》，roleId《直接角色》，status，page，pageSize）

**输出**　`PageResult<UserResult>`

业务规则

- ApplicationService 直接转发给 `UserCatalogService.listUsers()`
- 确定查询范围
    - 通过 `currentUser()` 获取当前登录人
    - 由 `User.managedDepartments()` 自行获取部门数据，构建 DepartmentTree
    - 如果指定了查询部门，则通过 `requireCovered()` 校验管理范围，再根据 `includeChildren` 缩小查询范围
- 查询用户
    - 通过 `UserRepository.findByDepartmentIds()` 获取范围内的所有用户领域对象
- 由 `User.matchesQuery()` 判断自身是否符合筛选条件
    - 用户状态
    - 用户直接角色
    - 关键字
- UserCatalogService 分页并组装返回结果

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L33)　·　[Catalog.listUsers()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L60)　·　[顺序图](sequence/01-listUsers.drawio)

## 2. createUser

需求
> 在管理范围内新增用户。用户名全局唯一，手机号必填，返回值不含密码。

**输入**　`CreateUserCommand command`（username，name，phone，departmentId，initialPassword《初始密码》）

**输出**　`UserResult`

业务规则

- ApplicationService 转发给 `UserCatalogService.createUser()`
- 通过 `currentUser()` 获取当前登录人
- 由 `User.requireCanCreateUser()` 判断是否可以创建用户
    - 通过 `requireCovered()` 校验目标部门是否在管理范围内
    - 通过 `requireAvailable()` 校验用户名唯一性
- UserCatalogService 生成初始密码摘要
- 通过 `User.create()` 创建用户领域对象
    - 默认启用
    - 默认不分配任何角色
- 通过 `attach()` 装配依赖，由 `User.save()` 保存自身
- UserCatalogService 组装返回结果

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L40)　·　[Catalog.createUser()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L52)　·　[顺序图](sequence/02-createUser.drawio)

## 3. getUser

需求
> 查询管理范围内指定用户的基本资料、所属部门、状态及直接角色。

**输入**　`Long userId`

**输出**　`UserResult`

业务规则

- 通过 `UserCatalogService.currentUser()` 获取当前登录人并装配依赖
- 由 `User.viewUser()` 负责查看目标用户
    - 通过 `requireUser()` 获取目标用户并校验是否存在
    - 自行获取部门数据，构建 DepartmentTree
    - 通过 `requireCovered()` 校验目标用户是否在管理范围内
- 通过 `UserCatalogService.toResult()` 组装返回结果

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L46)　·　[Catalog.currentUser()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L46)　·　[顺序图](sequence/03-getUser.drawio)

## 4. updateUser

需求
> 修改资料时手机号必填，密码选填。调出和调入部门均须在管理范围内，调动保留原有角色。

**输入**　`Long userId`、`UpdateUserCommand command`（username，name，phone，departmentId，password《可选》）

**输出**　`UserResult`

业务规则

- 应用服务控制事务，通过 `UserCatalogService.currentUser()` 获取已装配依赖的管理者，将资料和可选的 `password` 一并转发给管理者的 `reviseAccount()`
- 由管理者的 `User.reviseAccount()` 负责修改目标用户
    - 通过 `requireUser()` 获取目标用户并校验是否存在
    - 自行获取部门数据，构建 DepartmentTree
    - 由目标用户调用 `transferTo()` 完成部门调动
        - 通过 `DepartmentTree.covers()` 校验调出、调入部门是否均在管理范围内
        - 修改所属部门，保留原有角色
    - 通过 `requireAvailable()` 校验用户名唯一性，排除目标用户自身
    - 由目标用户调用 `updateProfile()` 修改自身资料
    - 当 `password != null` 时，管理者调用 `target.changePassword(password)`，目标用户通过 `dependencies.hasher().hash(password)` 生成并更新自己的密码摘要
    - 目标用户调用 `save()` 保存自身，仓储适配器重算资料的 HMAC 校验值
- 通过 `UserCatalogService.toResult()` 组装返回结果

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L53)　·　[Catalog.currentUser()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L46)　·　[顺序图](sequence/04-updateUser.drawio)

## 5. deleteUser

需求
> 管理员可以删除管理范围内的用户，删除前须先解除该用户的全部角色分配，删除时注销其全部登录会话。

**输入**　`Long userId`

**输出**　`void`

业务规则

- 通过 `UserCatalogService.currentUser()` 获取当前登录人并装配依赖
- 由管理者的 `User.deleteAccount()` 负责删除目标用户
    - 通过 `viewUser()` 获取目标用户并校验管理范围
    - 由目标用户调用 `requireDeletable()` 校验是否已解除全部直接角色
    - 通过 `LoginSessionRepository.deleteByUserId()` 注销目标用户的全部登录会话
    - 通过 `UserRepository.delete()` 删除目标用户

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L61)　·　[Catalog.currentUser()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L46)　·　[顺序图](sequence/05-deleteUser.drawio)

## 6. changeUserStatus

需求
> 管理员可以启停管理范围内的用户，启停时须重新校验受影响的授权约束。

**输入**　`Long userId`、`ResourceStatus status`

**输出**　`UserResult`

业务规则

- 通过 `UserCatalogService.currentUser()` 获取当前登录人并装配依赖
- 由管理者的 `User.changeAccountStatus()` 负责启停目标用户
    - 通过 `viewUser()` 获取目标用户并校验管理范围
    - 如果状态没有发生变化，则直接返回
    - 由目标用户调用 `changeStatus()` 修改自身状态
    - 通过 `validateChanges()` 校验变更后的授权约束
        - 获取所有启用的 UR 约束规则
        - 使用变更后的用户替换原有用户，形成候选用户集合
        - 通过 `AuthorizationConstraints.requireValidUserRoles()` 校验基数、互斥、共现约束
    - 由目标用户调用 `save()` 保存自身
- 通过 `UserCatalogService.toResult()` 组装返回结果

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L68)　·　[Catalog.currentUser()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L46)　·　[顺序图](sequence/06-changeUserStatus.drawio)

## 7. replaceUserRoles

需求
> 管理员可以完整替换管理范围内用户的直接角色集合，传入空集合表示撤销全部直接角色。

**输入**　`Long userId`、`List<Long> roleIds`

**输出**　`UserResult`

业务规则

- 通过 `UserCatalogService.currentUser()` 获取当前登录人并装配依赖
- 由管理者的 `User.assignRoles()` 负责替换目标用户的直接角色
    - 通过 `viewUser()` 获取目标用户并校验管理范围
    - 通过 `requireRoles()` 校验指定角色是否存在
    - 如果角色集合没有发生变化，则直接返回
    - 由目标用户调用 `replaceRoles()` 替换自身的直接角色集合
    - 通过 `validateChanges()` 校验变更后的授权约束
    - 由目标用户调用 `save()` 保存自身
- 通过 `UserCatalogService.toResult()` 组装返回结果

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L75)　·　[Catalog.currentUser()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L46)　·　[顺序图](sequence/07-replaceUserRoles.drawio)

## 8. batchAssignRoles

需求
> 管理者可一次为多个用户分配或撤销多个直接角色，其他角色保持不变。系统逐人检查管理范围，按整批变更后的结果校验约束，任一检查失败则整批不生效。

**输入**　`BatchAssignRolesCommand command`（userIds，roleIds，action《GRANT 分配，REVOKE 撤销》）

**输出**　`AssignmentResult`（changedUserIds）

业务规则

- 通过 `UserCatalogService.currentUser()` 获取当前登录人并装配依赖
- 由管理者的 `User.batchAssignRoles()` 负责批量分配或撤销角色
    - 自行获取部门数据，构建 DepartmentTree
    - 遍历目标用户
        - 通过 `requireUser()` 获取目标用户并校验是否存在
        - 通过 `requireCovered()` 校验目标用户是否在管理范围内
        - 根据 action 调用目标用户的 `grantRoles()` 或 `revokeRoles()`
        - 对比变更前后的角色集合，收集实际发生变化的用户
    - 通过 `requireRoles()` 校验指定角色是否存在
    - 通过 `validateChanges()` 按整批变更后的结果校验授权约束
    - 由发生变化的用户分别调用 `save()` 保存自身
- ApplicationService 将实际发生变化的用户ID集合组装成 AssignmentResult 返回

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L82)　·　[Catalog.currentUser()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L46)　·　[顺序图](sequence/08-batchAssignRoles.drawio)

## 9. getUserAuthorization

需求
> 管理者可查看管理范围内用户的角色、权限及来源，包含未生效的授权配置。

**输入**　`Long userId`、`Long applicationId`（可选，按应用筛选权限）

**输出**　`UserAuthorizationResult`（roles、permissions）

业务规则

- 通过 `UserCatalogService.currentUser()` 获取当前登录人并装配依赖
- 通过 `User.viewUser()` 获取目标用户并校验管理范围
- 调用 `UserCatalogService.describeAuthorization()`，management 为 true
    - 获取角色数据，构建 RoleHierarchy
    - 通过 `RoleHierarchy.assignments()` 获取直接角色、继承角色及其生效情况，保留失效配置
    - 获取应用数据，如果指定了应用则校验应用是否存在
    - 获取权限数据，构建 PermissionCatalog
    - 通过 `RoleHierarchy.permissionSources()` 计算权限及其来源
        - 按照 applicationId 筛选权限
        - 相同权限只展示一次
        - 权限生效时保留全部有效来源路径
        - 权限未生效时保留全部原配置路径
    - 查询关联的 API，通过 `PermissionGrantResultMapper.toResults()` 组装权限明细
- 组装 UserAuthorizationResult 返回

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L89)　·　[Catalog.describeAuthorization()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L86)　·　[顺序图](sequence/09-getUserAuthorization.drawio)

## 10. getMyAuthorization

需求
> 用户可查看本人的有效权限及来源，每项权限只展示一次。

**输入**　`Long applicationId`（可选，按应用筛选权限）

**输出**　`UserAuthorizationResult`（roles、permissions）

业务规则

- 通过 `UserCatalogService.currentUser()` 获取当前登录人并装配依赖
- 调用 `UserCatalogService.describeAuthorization()`，management 为 false
    - 获取角色数据，构建 RoleHierarchy
    - 通过 `RoleHierarchy.assignments()` 获取本人有效角色及有效继承关系
    - 获取应用数据，如果指定了应用则校验应用是否存在
    - 获取权限数据，构建 PermissionCatalog
    - 通过 `RoleHierarchy.permissionSources()` 计算权限及其来源
        - 按照 applicationId 筛选权限
        - 相同权限只展示一次
        - 仅保留生效权限及其全部有效来源路径
    - 查询关联的 API，通过 `PermissionGrantResultMapper.toResults()` 组装权限明细
- 组装 UserAuthorizationResult 返回

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L96)　·　[Catalog.describeAuthorization()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L86)　·　[顺序图](sequence/10-getMyAuthorization.drawio)

## 11. previewMyAccess

需求
> 用户可在权限管理系统中预览本人能否登录指定应用，以及有权调用的 API 标识。预览不签发目标应用的访问令牌。

**输入**　`PreviewMyAccessQuery query`（applicationCode《目标应用》，operationId《可选》）

**输出**　`AccessPreviewResult`（loginAllowed、operationIds）

业务规则

- ApplicationService 转发给 `UserCatalogService.previewMyAccess()`
- 通过 `currentUser()` 获取当前登录人并装配依赖
- 根据 applicationCode 查询目标应用并校验是否存在
- 获取角色数据，构建 RoleHierarchy
- 获取目标应用的权限数据，构建 PermissionCatalog
- 通过 `User.canLogin()` 判断登录资格
    - 用户处于启用状态
    - 目标应用处于启用状态
    - 拥有目标应用的有效 application:login 权限
- 查询目标应用的所有 API
- 通过 `User.allowedOperations()` 获取可调用的 API 标识集合
    - 通过 `effectivePermissions()` 计算本人在目标应用的有效权限
    - 如果指定了 operationId，则只筛选对应接口
    - 通过 `Api.allows()` 判断是否拥有接口关联的任意一项有效权限
- 登录资格与接口访问资格独立计算
- 组装 AccessPreviewResult 返回

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L102)　·　[Catalog.previewMyAccess()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L72)　·　[顺序图](sequence/11-previewMyAccess.drawio)

# 五、三套实现对照

## 对照一次部门调动和密码修改

打开 [04 updateUser](sequence/04-updateUser.drawio)，切换图右上角的实现名称或底部页签。先按只调动部门的场景读一遍，跳过密码分支。

| 实现 | 谁加载目标用户 | 谁校验调出和调入范围 | 谁保存 |
| --- | --- | --- | --- |
| [Structured](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L111) | Service 用 JPA 获取 `UserEntity` | `managedUser()` 检查原部门，`requireCovered()` 检查新部门 | Service 修改托管实体并重算资料签名，由 JPA 在事务内写回 |
| [Ddd](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L104) | 应用服务通过 `UserRepository` 获取 `User` | 目标用户的 [transferTo()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L78) 调用部门树检查两端 | 应用服务调用 `users.save(user)` |
| [FullPower](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L53) | Catalog 装配管理者，管理者通过 [reviseAccount()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L207) 加载目标用户 | 目标用户同样调用 `transferTo()` | 目标用户调用 [save()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L318)，通过自身的仓储依赖写回 |

三套实现都保留原有直接角色。FullPower 图里的 `manager: User` 和 `target: User` 是同一个类在这个用例里的两个角色。部门调动改变了用户的所属部门，后续查询会按新部门计算管理范围。

再看同时修改密码的场景。找到标有 `password != null` 或 `command.password() != null` 的 `opt` 框。没有提交密码时，跳过框内的两条消息，继续保存其他资料。

| 实现 | 密码分支的消息编号 | 谁生成摘要 | 分支结束后 |
| --- | --- | --- | --- |
| Structured | 18～19 | [Service](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L125) 生成摘要，直接写入托管实体 | 第 20～21 步重算并设置资料校验值 |
| Ddd | 11～12 | [应用服务](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L110) 生成摘要，交给 [User.changePassword(passwordHash)](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L73) 更新 | 第 13 步调用仓储保存 |
| FullPower | 14～15 | 管理者判断是否提交密码，目标用户的 [changePassword(password)](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L220) 接收密码并生成摘要 | 第 16～17 步由目标用户调用仓储保存自己 |

[ProtectedData.profile()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/ProtectedData.java#L68) 的 HMAC 计算包含密码摘要，因此三套实现都先更新摘要，再重算资料校验值。

## 对照领域模型

打开 [user-domain.drawio](user-domain.drawio)，两页的应用服务都在中央，左侧是仓储与协作者，右侧是用户聚合和部门、角色模型。可以先沿着 `UserRepository` 的连线对比。

- **Structured** 围绕用例操作 JPA 实体。查询列表时由 Service 读取用户角色关联并验签。复杂的授权路径和约束校验分别交给 [StructuredGrants](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java) 和 [StructuredConstraints](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraints.java)。这套实现没有独立的 `User` 聚合，因此只画顺序图。
- **Ddd** 由应用服务加载对象、准备协作数据、组织事务和保存。领域对象根据传入的数据判断。例如 [DepartmentTree.userQueryScope()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/DepartmentTree.java#L70) 确定查询范围，[User.matchesQuery()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L50) 判断单个用户是否匹配。
- **FullPower** 由应用服务控制事务并转发调用。[UserCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L46) 加载入口用户，调用 `attach()` 装配 [UserDependencies](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/UserDependencies.java)。管理者可以自己加载目标用户、调用约束服务和发起保存。列表、创建、授权明细和访问预览仍由 Catalog 准备数据并组装结果。

Ddd 和 FullPower 各自定义领域仓储接口，通过各自的 [Ddd 适配器](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaUserRepositoryAdapter.java) 和 [FullPower 适配器](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/JpaUserRepositoryAdapter.java) 完成持久化、验签与领域对象恢复。两套模型在业务含义上对应，方法签名可以不同。例如 Ddd 的 `replaceRoles()` 返回是否发生变化，FullPower 的 `assignRoles()` 先比较集合，再让目标用户执行 `replaceRoles()`。

## 11 个用例逐项对照

第一列打开三页顺序图，中间三列跳转到对应 Service 的方法，最后一列指向三套实现复用的测试场景。每个文件按 Structured、DDD、FullPower 排列。

| 顺序图 | Structured | Ddd | FullPower | 相关测试 |
| --- | --- | --- | --- | --- |
| [01 listUsers](sequence/01-listUsers.drawio) | [Service 过滤、分页](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L61) | [部门树定范围，User 匹配](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L70) | [管理者确定范围，Catalog 分页](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L33) | [筛选](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java) |
| [02 createUser](sequence/02-createUser.drawio) | [组装并保存 UserEntity](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L84) | [Service 查重，User 工厂初始化](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L86) | [管理者查重，新用户保存自身](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L40) | [创建](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java) |
| [03 getUser](sequence/03-getUser.drawio) | [加载实体并验签](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L104) | [managedUser 协调部门树](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L97) | [管理者调用 viewUser](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L46) | [越界](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java) |
| [04 updateUser](sequence/04-updateUser.drawio) | [检查两端后修改托管实体](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L111) | [应用服务生成摘要并保存用户](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L104) | [管理者发起，目标用户改密并保存](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L53) | [保留角色](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L121)、[修改密码](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L431) |
| [05 deleteUser](sequence/05-deleteUser.drawio) | [Service 检查直接角色](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L134) | [User 校验，Service 删除](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L119) | [管理者调用 deleteAccount](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L61) | [会话注销](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java) |
| [06 changeUserStatus](sequence/06-changeUserStatus.drawio) | [先校验再修改状态](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L145) | [changeStatus 返回是否变化](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L129) | [管理者比较新旧状态](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L68) | [恢复账号时检查约束](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java) |
| [07 replaceUserRoles](sequence/07-replaceUserRoles.drawio) | [按差集写关联表](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L158) | [replaceRoles 返回是否变化](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L141) | [管理者比较完整角色集](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L75) | [角色约束](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java) |
| [08 batchAssignRoles](sequence/08-batchAssignRoles.drawio) | [批量读取，计算集合增减](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L172) | [应用服务收集变更并统一校验](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L155) | [管理者统一校验，目标用户保存](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L82) | [变更名单](../../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java) |
| [09 getUserAuthorization](sequence/09-getUserAuthorization.drawio) | [grants.describe 保留失效配置](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L200) | [应用服务调用角色层级](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L181) | [目录服务调用角色层级](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L89) | [失效配置](../../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java) |
| [10 getMyAuthorization](sequence/10-getMyAuthorization.drawio) | [grants.describe 仅保留生效项](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L206) | [应用服务传入本人视角](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L187) | [目录服务传入本人视角](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L96) | [有效来源](../../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java) |
| [11 previewMyAccess](sequence/11-previewMyAccess.drawio) | [从有效权限提取 API](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L212) | [应用服务准备数据，User 判断](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L193) | [目录服务准备数据，User 判断](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L102) | [独立预览](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java) |

### 读图时留意三处

1. **批量授权**先按整批变更后的用户集合校验约束，再保存实际发生变化的用户。可对照 [越界时整批失败](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java) 和 [批量分配的名额上限](../../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java)。
2. **授权明细**中，管理者能看失效配置，本人只看生效项。角色与应用不直接绑定，指定应用时按权限所属应用筛选。Ddd 与 FullPower 分别在 [Ddd RoleHierarchy](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/RoleHierarchy.java#L104) 和 [FullPower RoleHierarchy](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/RoleHierarchy.java#L104) 处理这些规则。
3. **访问预览**独立判断登录资格和接口权限。没有登录权限时仍可能返回已有业务权限对应的接口。预览不会签发令牌。

## 图的范围与维护

顺序图覆盖 MVC 的 Service 层、主要协作者和代表性异常。省略公共 HTTP 处理、仓储内部 SQL、部分构造与字段访问。消息中的局部变量名有简写。红色虚线直接返回调用者，发生异常后不再执行后续成功路径。`«MetaClass»` 表示静态方法所属的类。

类图聚焦 user 用例涉及的成员和协作关系。属性中的对象引用和外键以关联表示，方法省略参数，重载合并展示。完整签名以当前 Java 源码为准。

维护 [updateUser 顺序图](sequence/04-updateUser.drawio) 时，逐页对照三套实现，检查未填写密码时跳过摘要计算、填写时先更新摘要再保存资料。若用户聚合的方法有变动，同步核对 [领域模型类图](user-domain.drawio) 中的 Ddd 和 FullPower 两页。仓库保留可编辑的 Draw.io 文件，未收录本模块的生成脚本。
