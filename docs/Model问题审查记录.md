# RBAC2 Model 问题审查记录

## 角色管理（`role`）

### 001 · `RoleConfiguration` 无需独立建模

**解决方案**　移除 DDD 和 FullPower 中的 `RoleConfiguration`，由 `Role` 和 `RoleCreationRequest` 直接接收角色名称、说明、直接权限 ID 和父角色 ID。

### 002 · `RoleChange.java` 仅描述角色修改前后的差异，无需单独成文件

**解决方案**　将 `RoleChange` 移入 `Role.java`，定义为嵌套 record。DDD 保留属性差异判断，FullPower 保留 `describe()` 生成审计描述。

### 003 · `RoleHierarchy` 职责过重，兼管角色可见性、删除规则和查询结果组装

**解决方案**　`RoleHierarchy` 只负责继承关系、防环校验、有效权限及来源计算。按操作权限和数据范围判断角色可见性，由 `Role` 判断是否允许删除。DDD 由应用服务协调加载，FullPower 由 Catalog Service 装配领域对象、`Role` 协调业务。两套实现均由应用服务转换查询结果。

### 004 · `EffectivePermission` 仅承载有效权限的计算结果，无需单独成文件

**解决方案**　将 DDD 和 FullPower 中的 `EffectivePermission` 移入各自的 `RoleHierarchy`，定义为嵌套 record，保留权限 ID、获取方式和来源角色 ID 集合。

## 用户与授权（`user`）

### 001 · `ManagementRole.java` 和 `RoleType.java` 将操作权限绑定到管理身份和角色类型

**解决方案**　DDD 和 FullPower 统一按用户直接分配及继承角色所得的有效权限判断操作资格，按部门范围限制可操作的数据。将预置角色保护、角色分配和继承限制迁移为独立规则后，删除两个枚举及角色类型字段。

### 002 · `RoleAssignmentChange.java` 仅描述用户角色分配的变化，无需单独成文件

**解决方案**　将其移入 `User.java`，定义为嵌套 record。保留新增和撤销的角色 ID、排序、`isEmpty()` 和 FullPower 的审计描述方法 `description()`。

**保留**　用户模块保留 `User.java` 和 `UserStatus.java`。继续复用角色模块的 `RoleHierarchy.java`、权限模块的 `PermissionCatalog.java` 和部门模块的 `Department.java`。

## 权限管理（`permission`）

### 001 · `Permission` 和 `PermissionDefinition` 对同一权限重复建模

**解决方案**　将 DDD 和 FullPower 中的 `PermissionDefinition` 分别合并到各自的 `Permission`，统一管理权限属性、创建、修改、启停和 API 关联。保留 `PermissionCatalog` 负责权限集合校验。

### 002 · `PermissionCatalog` 混入了单个权限的属性判断和目录访问鉴权

**解决方案**　保留两个模型。将 DDD 中判断权限是否为菜单、是否属于指定应用或菜单的逻辑移入 `Permission`。将 FullPower 的 `requireAccess()` 交给统一鉴权机制，按有效权限校验目录访问资格。`PermissionCatalog` 保留集合查询、筛选、权限存在性和按钮所属菜单的完整性校验。

## 身份认证与会话（`auth`）

### 001 · 应用登录权限可复用现有权限判断机制，无需独立设计 `ApplicationAdmission`

**解决方案**　移除两套实现中的 `ApplicationAdmission`。DDD 应用服务和 FullPower Catalog Service 分别加载目标应用并检查是否已登记。由 `BusinessApplication` 校验启用状态，`User` 根据有效权限校验目标应用的登录权。

### 002 · 将一套账号密码可分别登录多个系统误解为一次登录多个应用

**解决方案**　每次登录只校验一个目标应用，各系统可独立保持会话。将请求体中的 `systems` 数组改为单个字符串 `applicationCode`，JWT 的 `aud` 仅包含该应用编码。移除独立的 `TokenAudience` 模型，由 `LoginSession` 校验令牌与目标应用是否匹配。

**须同步修改**　[RBAC2 需求草稿](01-requirements/历史需求文档/RBAC2需求草稿.md)中的登录规则，以及 [RBAC2 API 文档](03-api/RBAC2-api.yaml)中的登录请求体、示例和令牌适用范围说明。

### 003 · DDD 与 FullPower 的会话职责分散，只有 FullPower 定义了 `SessionAccess`

**解决方案**　移除 FullPower 的 `SessionAccess`，两套实现统一由 `LoginSession` 判断会话是否有效、核对令牌主体与会话用户，并在退出时仅撤销当前会话。移除 `managementRole()` 的硬编码身份判断，按有效权限授权。JWT 签发和验签仍由基础设施负责。
