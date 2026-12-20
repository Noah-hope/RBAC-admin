# auth 模块 · 登录、鉴权与身份目录

## 需求

[需求说明（通俗版）](../../01-requirements/需求说明（通俗版）.md#用户与身份认证) 原文节选

> - 用户可使用同一套账号密码分别登录多个接入应用；每次登录由接入应用指定一个目标应用。
> - 登录时，系统验证账号密码、账号状态、目标应用状态及登录权限，全部通过后签发访问令牌，登录成功。
> - 登录会话仅适用于对应目标应用；退出登录时仅注销当前会话，不影响用户在其他应用的会话。
> - 接入应用可查询当前用户身份和有效权限，并检查用户能否访问菜单、使用按钮或调用接口。
> - 接入应用可查询当前用户在本应用中有权调用的全部 API 标识，也可按接口标识（`operationId`）检查单个 API 的访问权限。
> - 接入应用可逐级查询下级部门，并查看指定部门的直属用户（不含下级部门的用户）。
> - 接入应用可按统一身份用户 ID 查询用户的姓名和账号。

同一账号可以分别登录多个应用，每次登录只产生一个应用的会话。`auth` 的权限检查以当前会话所属应用为准。[user 的访问预览](../user/sequence/11-previewMyAccess.drawio) 可以指定其他应用，但不会签发令牌。

## 用例

### SessionUseCase（登录与会话）

- 登录指定应用 login *POST /auth/login*　[顺序图](sequence/01-login.drawio)　[测试 · rejectLogin()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java)
- 校验登录会话 authenticate *内部调用，由 SessionAuthentication 触发，无独立 HTTP 路由*　[顺序图](sequence/02-authenticate.drawio)　[测试 · missingAuthentication()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java)
- 退出当前会话 logout *POST /auth/logout*　[顺序图](sequence/03-logout.drawio)　[测试 · logoutRevokesOnlyCurrentSession()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java)

### PermissionCheckUseCase（权限检查）

- 查看本人身份和有效权限 getIdentityCurrentUser *GET /auth/me*　[顺序图](sequence/04-getIdentityCurrentUser.drawio)　[测试 · identity()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java)
- 检查菜单或按钮权限 checkIdentityPermission *GET /auth/permissions/{permission}*　[顺序图](sequence/05-checkIdentityPermission.drawio)　[测试 · permissionDecision()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java)
- 列出可调用的 API listApiAuthorities *GET /auth/api-permissions*　[顺序图](sequence/06-listApiAuthorities.drawio)　[测试 · apiDecision()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java)
- 检查单个 API 权限 getApiAuthority *GET /auth/api-permissions/{operationId}*　[顺序图](sequence/07-getApiAuthority.drawio)　[测试 · apiDecision()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java)

### IdentityDirectoryUseCase（身份目录）

- 逐级查询部门 listIdentityDepartments *GET /auth/departments*　[顺序图](sequence/08-listIdentityDepartments.drawio)　[测试 · directory()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java)
- 查询部门直属用户 listIdentityDepartmentUsers *GET /auth/departments/{departmentId}/users*　[顺序图](sequence/09-listIdentityDepartmentUsers.drawio)　[测试 · directory()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java)
- 按 ID 查询用户身份 lookupIdentityUser *GET /auth/users/{userId}*　[顺序图](sequence/10-lookupIdentityUser.drawio)　[测试 · directory()](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java)

# 一、公共基础能力

[领域模型类图 · Ddd 与 FullPower](auth-domain.drawio)　·　[共享基础能力](../共享基础能力.md)　·　[项目解读指南](../README.md)

- [SessionController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/auth/SessionController.java) → [SessionUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/SessionUseCase.java)
- [PermissionCheckController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/auth/PermissionCheckController.java) → [PermissionCheckUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/PermissionCheckUseCase.java)
- [IdentityDirectoryController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/auth/IdentityDirectoryController.java) → [IdentityDirectoryUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/IdentityDirectoryUseCase.java)

- `SessionUseCase` 由登录、退出接口和会话拦截器共同使用。`SessionAuthentication` 调用 `authenticate()`，再把当前身份放入请求上下文。
- `PermissionCheckUseCase` 提供四个高频查询。这里对照 MVC 的三套实现。独立的 WebFlux 工程也提供这四个 HTTP 接口。
- `IdentityDirectoryUseCase` 给接入应用查询组织和身份。它逐级返回部门，和 [department 的完整部门树](../department/README.md) 用途不同。

**测试入口**　[SessionCases](../../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java)　·　[BoundaryCases](../../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java)

# 二、Structured 实现

三个 Service 分开处理会话、权限检查和身份目录。会话和权限检查共同使用 [StructuredGrants](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java)。

- `hasPermission()` 根据权限编码查一项候选权限。`canAccessApi()` 根据接口标识查一组候选权限。二者都用 `hasAny()` 判断是否至少一项有效。
- `hasAny()` 从每个直接角色分别展开有效继承关系。按钮依赖的菜单必须在同一直接角色及其继承范围内有效，不能跨两个直接角色拼接。
- `current()` 通过 `verifiedRoles()` 校验直接角色，再调用 `describe()` 汇总本人在当前应用的有效权限及关联 API。

## 登录与会话 · StructuredSessionService

**源码**　[StructuredSessionService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredSessionService.java)

### 1. login

需求
> 验证账号密码、账号状态、目标应用状态和登录权限，通过后签发仅适用于目标应用的令牌。

**输入**　`LoginCommand command`（username，password，applicationCode《取自 systems 中唯一的编码》）

**输出**　`LoginResult`

业务规则

- 校验用户身份
    - 通过 `UserJpaRepository.findByUsername()` 查询用户。
    - 通过 `ProtectedData.verify()` 校验用户资料完整性。
    - 通过 `PasswordHasher.matches()` 校验密码。
- 校验目标应用
    - 通过 `ApplicationJpaRepository.findByCode()` 查询目标应用。
- 校验登录资格
    - **通过 `StructuredGrants.hasPermission()` 判断用户是否拥有目标应用的** `application:login` 权限。
    - 用户、应用、登录权限均须处于启用状态。
    - 用户须通过直接角色或继承角色获得该登录权限。
- 签发访问令牌
    - 计算会话过期时间，默认有效期为 3600 秒。
    - 通过 `TokenService.issueToken()` 签发指定应用的 JWT。
- 创建登录会话
    - 创建 `SessionEntity`，设置用户 ID、应用 ID、令牌摘要和过期时间。
    - 通过 `SessionJpaRepository.save()` 保存会话。
- 组装 `LoginResult` 返回。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredSessionService.java#L46)　·　[顺序图](sequence/01-login.drawio)

### 2. authenticate

需求
> 校验令牌、会话、账号和应用，返回可信用户 ID 及应用编码，供 MVC 会话拦截器使用。

**输入**　`String token`（当前请求的 Bearer 令牌）

**输出**　`AuthenticatedSessionResult`

业务规则

- 校验访问令牌
    - 通过 `TokenService.verifyToken()` 校验 JWT 的签名、有效期、用户标识及单应用受众格式。
- 校验登录会话
    - 通过 `TokenService.hashToken()` 计算令牌摘要。
    - 通过 `SessionJpaRepository.findById()` 根据令牌摘要查询会话。
    - 校验会话是否存在且未过期。
- 校验用户资料
    - 通过 `UserJpaRepository.findById()` 根据会话中的用户 ID 查询用户。
    - 通过 `ProtectedData.verify()` 校验用户资料完整性。
- 校验目标应用
    - 通过 `ApplicationJpaRepository.findById()` 根据会话中的应用 ID 查询应用。
    - 校验应用是否存在且处于启用状态。
- 校验用户是否处于启用状态。
- 组装 `AuthenticatedSessionResult` 返回当前用户 ID 和应用编码。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredSessionService.java#L70)　·　[顺序图](sequence/02-authenticate.drawio)

### 3. logout

需求
> 退出时仅注销本次登录的会话，保留用户在其他应用的会话。

**输入**　`String token`（当前请求的 Bearer 令牌）

**输出**　`void`

业务规则

- 通过 `TokenService.hashToken()` 计算当前访问令牌的摘要。
- 通过 `SessionJpaRepository.deleteById()` 根据令牌摘要删除对应的登录会话。
- 保留用户的其他登录会话。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredSessionService.java#L89)　·　[顺序图](sequence/03-logout.drawio)

## 权限检查 · StructuredPermissionCheckService

**源码**　[StructuredPermissionCheckService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredPermissionCheckService.java)

### 4. getIdentityCurrentUser

需求
> 接入应用可查询当前用户身份和有效权限。

**输入**　无

**输出**　`IdentityCurrentUserResult`

业务规则

- 获取当前用户
    - 通过 `currentUser()` 从身份上下文获取用户 ID，查询用户并校验资料完整性。
- 获取当前应用
    - 通过 `currentApplication()` 从身份上下文获取应用编码，查询对应应用。
- 获取用户有效授权
    - 通过 `StructuredGrants.current()` 获取用户的有效角色及当前应用下的有效权限。
- 组装返回结果
    - 提取有效角色名称并去重。
    - 提取有效权限标识。
    - 通过 `ProtectedData.decrypt()` 解密用户姓名。
    - 组装 `IdentityCurrentUserResult` 返回。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredPermissionCheckService.java#L37)　·　[顺序图](sequence/04-getIdentityCurrentUser.drawio)

### 5. checkIdentityPermission

需求
> 接入应用可检查用户能否访问菜单、使用按钮。

**输入**　`String permission`（菜单或按钮的权限标识）

**输出**　`boolean`（权限是否生效）

业务规则

- 通过 `currentUser()` 获取当前登录用户并校验用户资料完整性。
- 通过 `currentApplication()` 获取当前会话所属应用。
- 通过 `StructuredGrants.hasPermission()` 判断用户是否拥有指定权限。
    - 根据应用 ID 和权限标识查询目标权限。
    - 权限不存在则返回 `false`。
    - 通过 `hasAny()` 校验权限是否有效。
        - 用户、应用、目标权限均须启用。
        - 用户须通过直接角色或有效继承角色获得该权限。
        - 如果是有所属菜单的按钮，则须同时拥有启用的所属菜单权限，且不能跨直接角色拼接授权。
- 满足条件返回 `true`，否则返回 `false`。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredPermissionCheckService.java#L48)　·　[顺序图](sequence/05-checkIdentityPermission.drawio)

### 6. listApiAuthorities

需求
> 接入应用可查询当前用户在本应用中有权调用的全部 API 标识。

**输入**　无

**输出**　`List<String>`（有权调用的 operationId 列表）

业务规则

- 通过 `currentUser()` 获取当前登录用户并校验用户资料完整性。
- 通过 `currentApplication()` 获取当前会话所属应用。
- 通过 `StructuredGrants.current()` 获取用户在当前应用下的有效权限及其关联 API。
- 提取所有有效权限关联的 API。
    - 一个 API 可以关联多个权限，用户拥有其中任意一个有效权限即可访问该 API。
    - 提取 API 的 `operationId`。
- 对 API 标识进行去重、排序后返回，无可调用 API 时返回空列表。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredPermissionCheckService.java#L54)　·　[顺序图](sequence/06-listApiAuthorities.drawio)

### 7. getApiAuthority

需求
> 接入应用可按接口标识（`operationId`）检查单个 API 的访问权限。

**输入**　`String operationId`

**输出**　`boolean`（能否调用该 API）

业务规则

- 通过 `currentUser()` 获取当前登录用户并校验用户资料完整性。
- 通过 `currentApplication()` 获取当前会话所属应用。
- 通过 `StructuredGrants.canAccessApi()` 判断用户是否有权调用指定 API。
    - 根据应用 ID 和接口标识查询目标 API，不存在则返回 `false`。
    - 通过 `ApiPermissionJpaRepository` 查询 API 关联的权限 ID 集合，无关联权限则返回 `false`。
    - 通过 `PermissionJpaRepository` 查询对应的权限集合。
    - 调用 `hasAny()` 判断用户是否拥有其中任意一项有效权限。
- 满足条件返回 `true`，否则返回 `false`。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredPermissionCheckService.java#L62)　·　[顺序图](sequence/07-getApiAuthority.drawio)

## 身份目录 · StructuredIdentityDirectoryService

**源码**　[StructuredIdentityDirectoryService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredIdentityDirectoryService.java)

### 8. listIdentityDepartments

需求
> 接入应用可逐级查询下级部门。

**输入**　`ListIdentityDepartmentsQuery query`（parentId，keyword《部门名或 ID》，page，pageSize）

**输出**　`PageResult<IdentityDepartmentResult>`

业务规则

- 通过 `DepartmentJpaRepository.findAll()` 查询全部部门。
- 提取所有部门的上级部门 ID，构建集合，用于判断部门是否存在子部门。
- 根据查询条件筛选部门。
    - `parentId` 为空时查询根部门。
    - `parentId` 不为空时查询指定部门的直接下级部门。
    - 通过 `StructuredPages.matches()` 匹配部门名称或部门 ID。
- 按部门 ID 升序排列。
- 组装返回结果，通过 `hasChildren` 标记是否存在子部门。
- 通过 `StructuredPages.page()` 分页返回。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredIdentityDirectoryService.java#L38)　·　[顺序图](sequence/08-listIdentityDepartments.drawio)

### 9. listIdentityDepartmentUsers

需求
> 接入应用可查看指定部门的直属用户（不含下级部门的用户）。

**输入**　`Long departmentId`、`ListIdentityDepartmentUsersQuery query`（keyword《用户名或姓名》，page，pageSize）

**输出**　`PageResult<IdentityDepartmentUserResult>`

业务规则

- 通过 `DepartmentJpaRepository.findById()` 校验指定部门是否存在。
- 通过 `UserJpaRepository.findByDepartmentIdInOrderByIdAsc()` 查询指定部门的直属用户，按用户 ID 升序排列。
- 通过 `identityOf()` 校验用户资料完整性、解密用户姓名。
- 通过 `StructuredPages.matches()` 根据关键字匹配用户姓名或账号。
- 组装用户身份信息及所属部门信息。
- 通过 `StructuredPages.page()` 分页返回。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredIdentityDirectoryService.java#L51)　·　[顺序图](sequence/09-listIdentityDepartmentUsers.drawio)

### 10. lookupIdentityUser

需求
> 接入应用可按统一身份用户 ID 查询用户的姓名和账号。

**输入**　`Long userId`

**输出**　`IdentityUserResult`

业务规则

- 通过 `UserJpaRepository.findById()` 查询用户，用户不存在则抛出异常。
- 通过私有方法 `identityOf()` 组装用户身份信息。
    - 通过 `ProtectedData.verify()` 校验用户资料完整性。
    - 通过 `ProtectedData.decrypt()` 解密用户姓名。
    - 组装 `IdentityUserResult` 返回。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredIdentityDirectoryService.java#L63)　·　[顺序图](sequence/10-lookupIdentityUser.drawio)

# 三、Ddd 实现

应用服务负责查询和持久化。登录与会话由 `User`、`LoginSession` 判断。权限检查使用 `User`、`RoleHierarchy`、`PermissionCatalog` 和 `Api`。身份目录复用 `Department`、`DepartmentTree` 和 `User` 的筛选能力。

## 登录与会话 · DddSessionApplicationService

**源码**　[DddSessionApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddSessionApplicationService.java)

### 1. login

需求
> 验证账号密码、账号状态、目标应用状态和登录权限，通过后签发仅适用于目标应用的令牌。

**输入**　`LoginCommand command`（username，password，applicationCode《取自 systems 中唯一的编码》）

**输出**　`LoginResult`

业务规则

- 应用服务按用户名查用户，按应用编码查目标应用，计算会话到期时间。加载全部角色构建 `RoleHierarchy`，通过 `PermissionCatalogGateway.loadAll()` 取得权限目录。
- `User.login()` 使用传入的 `PasswordHasher` 校验密码，再由 `canLogin()`、`hasPermission()` 检查账号、应用及 `application:login` 权限。
- 通过传入的 `TokenService.issueToken()` 签发单应用令牌。`LoginSession.create()` 用令牌摘要、用户、应用和到期时间建立会话。
- 应用服务调用 `LoginSessionRepository.save()` 保存会话。返回原始令牌、Bearer 类型和有效秒数。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddSessionApplicationService.java#L48)　·　[顺序图](sequence/01-login.drawio)

### 2. authenticate

需求
> 校验令牌、会话、账号和应用，返回可信用户 ID 及应用编码，供 MVC 会话拦截器使用。

**输入**　`String token`（当前请求的 Bearer 令牌）

**输出**　`AuthenticatedSessionResult`

业务规则

- 应用服务调用 `verifyToken()` 验证令牌，`hashToken()` 计算摘要，通过 `findByTokenHash()` 获取会话。
- 根据会话记录加载用户和应用。任意一项缺失都拒绝认证。
- `LoginSession.authenticate()` 检查注销标记、到期时间、用户和应用状态，并核对两个 ID 与会话一致。
- 应用服务返回用户 ID 和应用编码。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddSessionApplicationService.java#L63)　·　[顺序图](sequence/02-authenticate.drawio)

### 3. logout

需求
> 退出时仅注销本次登录的会话，保留用户在其他应用的会话。

**输入**　`String token`（当前请求的 Bearer 令牌）

**输出**　`void`

业务规则

- `hashToken()` 计算当前令牌摘要，`findByTokenHash()` 定位本次会话。
- 找到时，`LoginSession.logout()` 标记已注销并清除签发结果，应用服务再调用 `LoginSessionRepository.delete()` 删除该会话。
- 找不到时，用例内不执行删除。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddSessionApplicationService.java#L78)　·　[顺序图](sequence/03-logout.drawio)

## 权限检查 · DddPermissionCheckApplicationService

**源码**　[DddPermissionCheckApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java)

### 4. getIdentityCurrentUser

需求
> 接入应用可查询当前用户身份和有效权限。

**输入**　无

**输出**　`IdentityCurrentUserResult`

业务规则

- `currentUser()` 和 `currentApplication()` 从可信身份加载用户和应用。取得全部角色以及当前应用的权限目录。
- `RoleHierarchy.assignments()` 采用本人视角，只取生效角色。按角色名去重。
- `User.effectivePermissions()` 计算应用内有效权限，按权限 ID 排序后通过 `PermissionCatalog.require()` 取得权限编码。
- 组装用户 ID、账号、姓名、角色名称和权限编码。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L42)　·　[顺序图](sequence/04-getIdentityCurrentUser.drawio)

### 5. checkIdentityPermission

需求
> 接入应用可检查用户能否访问菜单、使用按钮。

**输入**　`String permission`（菜单或按钮的权限标识）

**输出**　`boolean`（权限是否生效）

业务规则

- 获取当前用户和应用，`findByApplicationIdAndCode()` 查询目标权限，不存在时返回 `false`。
- 如果目标按钮有所属菜单，再查询该菜单。用目标权限和可选菜单构建小范围的 `PermissionCatalog`。
- `User.hasPermission()` 通过 `effectivePermissions()` 计算实际生效的权限，再按编码判断。菜单失效时依赖它的按钮也失效。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L57)　·　[顺序图](sequence/05-checkIdentityPermission.drawio)

### 6. listApiAuthorities

需求
> 接入应用可查询当前用户在本应用中有权调用的全部 API 标识。

**输入**　无

**输出**　`List<String>`（有权调用的 operationId 列表）

业务规则

- 获取当前用户、应用和角色层级，`applicationPermissions()` 加载当前应用的权限目录，再查询该应用全部 API。
- `User.allowedOperations()` 先计算有效权限，再逐个调用 `Api.allows()`。
- 接口属于当前应用且至少命中一项有效权限时保留其 `operationId`。按标识排序，未命中返回空列表。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L75)　·　[顺序图](sequence/06-listApiAuthorities.drawio)

### 7. getApiAuthority

需求
> 接入应用可按接口标识（`operationId`）检查单个 API 的访问权限。

**输入**　`String operationId`

**输出**　`boolean`（能否调用该 API）

业务规则

- 按当前应用和 `operationId` 调用 `findByApplicationIdAndOperationId()`，接口不存在时返回 `false`。
- 应用服务加载角色层级和当前应用的权限目录，`User.effectivePermissions()` 计算权限集合。
- `Api.allows()` 检查应用归属和关联权限是否与有效权限有交集。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L84)　·　[顺序图](sequence/07-getApiAuthority.drawio)

## 身份目录 · DddIdentityDirectoryApplicationService

**源码**　[DddIdentityDirectoryApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddIdentityDirectoryApplicationService.java)

### 8. listIdentityDepartments

需求
> 接入应用可逐级查询下级部门。

**输入**　`ListIdentityDepartmentsQuery query`（parentId，keyword《部门名或 ID》，page，pageSize）

**输出**　`PageResult<IdentityDepartmentResult>`

业务规则

- 通过 `DepartmentRepository.findAll()` 获取部门。`Department.matchesQuery()` 匹配直属上级、名称或 ID。未传 `parentId` 时只匹配根部门。
- 按部门 ID 升序排列，没有匹配时直接返回空页。
- 使用全部部门构建 `DepartmentTree`。分页后对每个节点调用 `hasChildren()`，避免因子部门未出现在本页而误判。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddIdentityDirectoryApplicationService.java#L35)　·　[顺序图](sequence/08-listIdentityDepartments.drawio)

### 9. listIdentityDepartmentUsers

需求
> 接入应用可查看指定部门的直属用户（不含下级部门的用户）。

**输入**　`Long departmentId`、`ListIdentityDepartmentUsersQuery query`（keyword《用户名或姓名》，page，pageSize）

**输出**　`PageResult<IdentityDepartmentUserResult>`

业务规则

- `DepartmentRepository.findById()` 检查指定部门是否存在，并取出名称。
- `UserRepository.findByDepartmentIds()` 只传当前部门 ID，不展开下级。
- `User.matchesQuery()` 只按账号或姓名匹配关键字，不加状态和角色条件。分页返回用户及所属部门。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddIdentityDirectoryApplicationService.java#L54)　·　[顺序图](sequence/09-listIdentityDepartmentUsers.drawio)

### 10. lookupIdentityUser

需求
> 接入应用可按统一身份用户 ID 查询用户的姓名和账号。

**输入**　`Long userId`

**输出**　`IdentityUserResult`

业务规则

- 应用服务通过 `UserRepository.findById()` 查询用户，不存在时返回 `NOT_FOUND`。
- 从用户领域对象取得 ID、账号和姓名，组装 `IdentityUserResult`。不返回手机号和授权明细。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddIdentityDirectoryApplicationService.java#L70)　·　[顺序图](sequence/10-lookupIdentityUser.drawio)

# 四、FullPower 实现

三个应用服务分别依赖自己的 Catalog。登录和退出需要改变会话，`User` 与 `LoginSession` 通过各自的 Dependencies 使用仓储。权限检查和身份目录只读，Catalog 提供数据，领域对象执行判断。

## 登录与会话 · FullPowerSessionApplicationService

**源码**　[FullPowerSessionApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerSessionApplicationService.java)　·　[SessionCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/SessionCatalogService.java)

### 1. login

需求
> 验证账号密码、账号状态、目标应用状态和登录权限，通过后签发仅适用于目标应用的令牌。

**输入**　`LoginCommand command`（username，password，applicationCode《取自 systems 中唯一的编码》）

**输出**　`LoginResult`

业务规则

- `FullPowerSessionApplicationService` 计算到期时间，交给 `SessionCatalogService.login()`。
- Catalog 按账号加载用户并装配 `UserDependencies`，再准备应用、角色层级和权限目录。
- `User.login()` 通过自身依赖校验密码，调用 `canLogin()` 判断目标应用登录资格。通过后签发令牌，`LoginSession.create()` 创建会话，**由 User 调用会话仓储保存**。
- Catalog 给会话装配 `LoginSessionDependencies`，应用服务组装 `LoginResult`。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerSessionApplicationService.java#L30)　·　[Catalog.login()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/SessionCatalogService.java#L33)　·　[顺序图](sequence/01-login.drawio)

### 2. authenticate

需求
> 校验令牌、会话、账号和应用，返回可信用户 ID 及应用编码，供 MVC 会话拦截器使用。

**输入**　`String token`（当前请求的 Bearer 令牌）

**输出**　`AuthenticatedSessionResult`

业务规则

- `SessionCatalogService.authenticate()` 校验令牌，`find()` 按令牌摘要查询会话，再用 `attach()` 装配依赖。
- Catalog 根据会话中的 ID 分别取用户和应用，缺失时拒绝。
- `LoginSession.authenticate()` 检查是否已注销、是否到期、账号和应用是否启用以及 ID 是否一致。通过后由 Catalog 组装结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerSessionApplicationService.java#L38)　·　[Catalog.authenticate()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/SessionCatalogService.java#L43)　·　[顺序图](sequence/02-authenticate.drawio)

### 3. logout

需求
> 退出时仅注销本次登录的会话，保留用户在其他应用的会话。

**输入**　`String token`（当前请求的 Bearer 令牌）

**输出**　`void`

业务规则

- 应用服务调用 `SessionCatalogService.find()` 按令牌摘要取得当前会话并装配依赖。
- 找到会话时调用 `LoginSession.logout()`。会话通过自己的仓储删除自身，然后标记已注销并清除签发结果。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerSessionApplicationService.java#L45)　·　[Catalog.find()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/SessionCatalogService.java#L55)　·　[顺序图](sequence/03-logout.drawio)

## 权限检查 · FullPowerPermissionCheckApplicationService

**源码**　[FullPowerPermissionCheckApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java)　·　[PermissionCheckCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/PermissionCheckCatalogService.java)

### 4. getIdentityCurrentUser

需求
> 接入应用可查询当前用户身份和有效权限。

**输入**　无

**输出**　`IdentityCurrentUserResult`

业务规则

- `PermissionCheckCatalogService` 加载当前用户、当前应用、角色层级和本应用权限目录。
- `RoleHierarchy.assignments()` 按本人视角筛选生效角色，Catalog 提取角色名并去重。
- `User.effectivePermissions()` 计算本应用有效权限。Catalog 按权限 ID 排序并提取编码，与身份资料一起返回。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L22)　·　[Catalog.getIdentityCurrentUser()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/PermissionCheckCatalogService.java#L38)　·　[顺序图](sequence/04-getIdentityCurrentUser.drawio)

### 5. checkIdentityPermission

需求
> 接入应用可检查用户能否访问菜单、使用按钮。

**输入**　`String permission`（菜单或按钮的权限标识）

**输出**　`boolean`（权限是否生效）

业务规则

- Catalog 按当前应用和权限编码查找目标，未找到直接返回 `false`。
- 按需补查所属菜单，构建 `PermissionCatalog` 和 `RoleHierarchy`。
- `User.hasPermission()` 根据有效权限判断是否持有指定编码的菜单或按钮，返回布尔值。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L28)　·　[Catalog.checkIdentityPermission()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/PermissionCheckCatalogService.java#L52)　·　[顺序图](sequence/05-checkIdentityPermission.drawio)

### 6. listApiAuthorities

需求
> 接入应用可查询当前用户在本应用中有权调用的全部 API 标识。

**输入**　无

**输出**　`List<String>`（有权调用的 operationId 列表）

业务规则

- Catalog 查询当前用户、当前应用、角色层级、应用权限和全部应用内 API。
- `User.allowedOperations()` 计算用户有效权限，调用各接口的 `Api.allows()` 判断能否访问。
- 返回排序后的接口标识。没有可调用接口时返回空列表。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L34)　·　[Catalog.listApiAuthorities()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/PermissionCheckCatalogService.java#L69)　·　[顺序图](sequence/06-listApiAuthorities.drawio)

### 7. getApiAuthority

需求
> 接入应用可按接口标识（`operationId`）检查单个 API 的访问权限。

**输入**　`String operationId`

**输出**　`boolean`（能否调用该 API）

业务规则

- Catalog 按应用和接口标识查目标 API。不存在时直接返回 `false`。
- `User.effectivePermissions()` 计算当前应用的有效权限。
- 目标 `Api` 通过 `allows()` 判断是否属于该应用并命中至少一项关联权限。没有关联权限时返回 `false`。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L40)　·　[Catalog.getApiAuthority()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/PermissionCheckCatalogService.java#L77)　·　[顺序图](sequence/07-getApiAuthority.drawio)

## 身份目录 · FullPowerIdentityDirectoryApplicationService

**源码**　[FullPowerIdentityDirectoryApplicationService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerIdentityDirectoryApplicationService.java)　·　[IdentityDirectoryCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/IdentityDirectoryCatalogService.java)

### 8. listIdentityDepartments

需求
> 接入应用可逐级查询下级部门。

**输入**　`ListIdentityDepartmentsQuery query`（parentId，keyword《部门名或 ID》，page，pageSize）

**输出**　`PageResult<IdentityDepartmentResult>`

业务规则

- `IdentityDirectoryCatalogService` 查询全部部门，通过 `Department.matchesQuery()` 选择根节点或指定部门的直属下级，并按名称或 ID 筛选。
- 按部门 ID 排序，无匹配则直接返回空页。
- Catalog 根据完整部门集合构建 `DepartmentTree`，用 `hasChildren()` 标记当前页各节点能否继续展开。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerIdentityDirectoryApplicationService.java#L26)　·　[Catalog.listIdentityDepartments()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/IdentityDirectoryCatalogService.java#L31)　·　[顺序图](sequence/08-listIdentityDepartments.drawio)

### 9. listIdentityDepartmentUsers

需求
> 接入应用可查看指定部门的直属用户（不含下级部门的用户）。

**输入**　`Long departmentId`、`ListIdentityDepartmentUsersQuery query`（keyword《用户名或姓名》，page，pageSize）

**输出**　`PageResult<IdentityDepartmentUserResult>`

业务规则

- Catalog 查询指定部门，部门不存在时返回 `NOT_FOUND`。
- `findByDepartmentIds()` 只查询本部门的直属用户。`User.matchesQuery()` 按账号、姓名过滤。
- Catalog 统计匹配数并分页，把用户资料和部门名称组装到一起。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerIdentityDirectoryApplicationService.java#L32)　·　[Catalog.listIdentityDepartmentUsers()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/IdentityDirectoryCatalogService.java#L49)　·　[顺序图](sequence/09-listIdentityDepartmentUsers.drawio)

### 10. lookupIdentityUser

需求
> 接入应用可按统一身份用户 ID 查询用户的姓名和账号。

**输入**　`Long userId`

**输出**　`IdentityUserResult`

业务规则

- Catalog 通过 `UserRepository.findById()` 获取指定用户，不存在时返回 `NOT_FOUND`。
- 直接将用户 ID、账号和姓名转换为 `IdentityUserResult`。这个只读操作无需装配写入依赖。

[查看实现](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerIdentityDirectoryApplicationService.java#L39)　·　[Catalog.lookupIdentityUser()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/IdentityDirectoryCatalogService.java#L64)　·　[顺序图](sequence/10-lookupIdentityUser.drawio)

# 五、三套实现对照

| 关注点 | Structured | Ddd | FullPower |
| --- | --- | --- | --- |
| 登录资格 | Service 调用 `StructuredGrants` | `User.login()` 使用传入的端口 | `User.login()` 使用自身依赖 |
| 保存会话 | Service 保存 `SessionEntity` | 应用服务保存 `LoginSession` | `User` 保存新建的 `LoginSession` |
| 删除会话 | Service 按摘要删除 | 会话改变状态，应用服务删除 | 会话自行删除 |
| 权限检查 | `StructuredGrants` | 应用服务加载数据，`User` 和 `Api` 判断 | Catalog 加载数据，`User` 和 `Api` 判断 |
| 部门和用户筛选 | Service 过滤并标记子节点 | 应用服务调用领域方法 | Catalog 调用相同含义的领域方法 |

`checkIdentityPermission()` 接受权限编码，回答能否使用菜单或按钮。`getApiAuthority()` 接受接口标识，回答能否调用该接口。一个接口关联多个权限时，只要其中一项有效即可。
