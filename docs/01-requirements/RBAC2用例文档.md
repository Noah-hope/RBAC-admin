# RBAC2 用例与 UseCase 清单

按[需求文档](需求说明（通俗版）.md)规划，共 **11 个 UseCase（57 个公开接口 + 1 个内部会话校验）**。其中统一操作日志的两个接口待补充至 [RBAC2-双工程.openapi.yaml](../03-api/RBAC2-双工程.openapi.yaml) 和 `rbac2-MVC`。

**共用前提**：操作资格统一按有效权限判断，不依赖角色名称、ID 或类型；除登录外均需有效会话（由认证过滤器解析后写入当前身份上下文）；用户管理操作受所属部门及下级部门范围限制（根部门全局）。

## 一、认证与接入

### 1. 登录与会话 · [SessionUseCase](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/SessionUseCase.java)

| 用例 | 方法 | 简要说明 |
| --- | --- | --- |
| 登录指定应用 | `login` | 校验账密、账号状态、应用状态及该应用登录权限后签发单应用令牌（兼容单元素 `systems`）。 |
| 退出当前会话 | `logout` | 仅注销当前令牌对应的会话，不影响该用户在其他应用的登录状态。 |
| 校验访问令牌（内部） | `authenticate` | 校验令牌、会话与账号状态，返回身份结果供过滤器写入上下文，不开放 HTTP 接口。 |

### 2. 高频查询与鉴权 · [PermissionCheckUseCase](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/PermissionCheckUseCase.java)

> 以下 4 项由 MVC 工程与高频工程（FullPower + WebFlux + R2DBC）共同提供，均走 Spring Cache + Redis，结果须一致。

| 用例 | 方法 | 简要说明 |
| --- | --- | --- |
| 查询当前身份与前端权限 | `getIdentityCurrentUser` | 返回当前用户在会话所属应用下的身份、有效角色名及菜单/按钮权限标识。 |
| 检查菜单或按钮权限 | `checkIdentityPermission` | 校验当前用户是否拥有指定权限标识；权限或所属菜单停用时返回 `false`。 |
| 列出可调用的 API | `listApiAuthorities` | 返回当前应用内有权调用且去重后的全部 `operationId` 列表。 |
| 检查单个 API | `getApiAuthority` | 按 `operationId` 校验当前应用调用资格，任一关联权限有效且持有即放行。 |

### 3. 接入应用身份目录 · [IdentityDirectoryUseCase](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/IdentityDirectoryUseCase.java)

| 用例 | 方法 | 简要说明 |
| --- | --- | --- |
| 逐级查询子部门 | `listIdentityDepartments` | 按上级部门逐层分页查询直接下级部门，并标记是否还有下级。 |
| 查询部门直属用户 | `listIdentityDepartmentUsers` | 分页查询指定部门的直属用户，不包含下级部门成员。 |
| 查询统一身份用户 | `lookupIdentityUser` | 按统一身份用户 ID 查询用户的账号与姓名。 |

### 4. 统一操作日志 · [AuditLogUseCase](需求说明（通俗版）.md#操作日志)

| 用例 | 方法 | 简要说明 |
| --- | --- | --- |
| 写入操作日志 | `writeAuditLog` | 记录接入应用提交的操作内容、操作人和操作时间。同一应用重复提交相同请求编号时返回原记录。 |
| 查询操作日志 | `listAuditLogs` | 接入应用可按操作人、操作对象和时间范围组合筛选，分页查询本应用的操作日志。 |

## 二、部门与用户

### 5. 部门组织 · [DepartmentUseCase](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java)

| 用例 | 方法 | 简要说明 |
| --- | --- | --- |
| 查询部门树与详情 | `listDepartments`、`getDepartment` | 返回完整部门树节点（仅唯一根部门 `parentId` 为空）或单个部门详情。 |
| 新增部门 | `createDepartment` | 指定名称与有效上级部门，不能创建第二个根部门。 |
| 修改与调整上下级 | `updateDepartment` | 修改名称或更换上级，禁止将自身或下级部门设为上级。 |
| 删除部门 | `deleteDepartment` | 仅可删除无下级部门且无所属用户的非根部门。 |

### 6. 用户管理、授权与本人权限 · [UserUseCase](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java)

| 用例 | 方法 | 简要说明 |
| --- | --- | --- |
| 查询用户 | `listUsers`、`getUser` | 在管理范围内按条件分页查询（`includeChildren` 控制是否含下级）或查单用户详情。 |
| 新增用户 | `createUser` | 用户名全局唯一，手机号必填，返回值不含密码。 |
| 修改资料与调动 | `updateUser` | 手机号必填。密码留空或清空时保留原密码，填写后与其他资料一起保存，不注销已有会话。调出和调入部门均须在管理范围内，调动保留原角色。 |
| 启停用户 | `changeUserStatus` | 启用或停用账号，状态变更须满足当前授权约束。 |
| 删除用户 | `deleteUser` | 删除前须先解除全部直接角色，删除时注销该用户全部会话。 |
| 分配或撤销用户角色 | `replaceUserRoles` | 全量替换用户直接角色（空列表撤销全部），立即生效并校验授权约束。 |
| 批量分配或撤销角色 | `batchAssignRoles` | 对多名用户增量分配或撤销角色，逐人校范围并按整批最终结果校约束，任一失败整批回滚。 |
| 查看用户有效权限 | `getUserAuthorization` | 查询管理范围内用户的角色及权限来源明细（含未生效项用于管理端展示）。 |
| 查看本人有效权限 | `getMyAuthorization` | 普通用户与管理者均可查看自己的生效角色、有效权限与来源路径。 |
| 预览本人应用访问资格 | `previewMyAccess` | 在权限管理系统内预览本人对目标应用的登录资格与可调用 `operationId`，不签发令牌。 |

## 三、角色与继承

### 7. 角色管理 · [RoleUseCase](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/role/RoleUseCase.java)

| 用例 | 方法 | 简要说明 |
| --- | --- | --- |
| 查询角色 | `listRoles`、`getRole` | 按关键字和状态分页查询；详情返回基本信息、直接父角色及直接权限。 |
| 新增与修改角色 | `createRole`、`updateRole` | 角色名称去除首尾空白后全局唯一，停用角色仍占用名称。修改时可保留自身名称，与其他角色重名返回 409。支持跨应用权限与多父多层继承，校验无环、按钮所属菜单（含继承）及授权约束，立即生效。 |
| 启停角色 | `changeRoleStatus` | 停用角色不提供任何权限，状态变更须满足受影响的授权约束。 |
| 删除角色 | `deleteRole` | 须无用户持有、无父子继承关系且未被约束规则引用。 |
| 查看角色有效权限 | `getRoleAuthorization` | 查询角色直接与继承获得的全部权限及来源路径（去重并保留全部路径）。 |

## 四、应用、权限与 API

### 8. 接入应用 · [ApplicationUseCase](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java)

| 用例 | 方法 | 简要说明 |
| --- | --- | --- |
| 查询应用 | `listApplications`、`getApplication` | 一次查询全部接入应用（含已停用应用）及其状态，或查看单个接入应用详情。 |
| 登记与修改应用 | `createApplication`、`updateApplication` | 登记时应用编码全局唯一且创建后不可改；修改仅允许改名称。 |
| 启停应用 | `changeApplicationStatus` | 停用后禁止登录该应用，其下权限随之失效。 |
| 删除应用 | `deleteApplication` | 应用下须无任何权限和 API 登记。 |

### 9. 菜单与按钮权限 · [PermissionUseCase](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/permission/PermissionUseCase.java)

| 用例 | 方法 | 简要说明 |
| --- | --- | --- |
| 查询权限树与详情 | `listPermissions`、`getPermission` | 查询指定应用的全部权限节点（区分菜单、菜单下按钮、独立按钮）或单项详情。 |
| 新增与修改权限 | `createPermission`、`updatePermission` | 应用内编码唯一；按钮可无所属菜单（独立按钮），更换菜单时反查已获权角色；`apiIds` 全量替换。 |
| 启停权限 | `changePermissionStatus` | 菜单停用使其下按钮失效；重新启用须满足当前授权约束。 |
| 删除权限 | `deletePermission` | 须未分配给角色、未关联 API、未被约束引用；删菜单前还须先删空其下按钮。 |

### 10. 应用 API · [ApiUseCase](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/api/ApiUseCase.java)

| 用例 | 方法 | 简要说明 |
| --- | --- | --- |
| 查询 API | `listApis`、`getApi` | 按关键字、关联权限和请求方法分页查询，或查看单项详情。 |
| 登记与修改 API | `createApi`、`updateApi` | 应用内 `operationId`（≤128 字符）与「方法+路径」双重唯一；`permissionIds` 全量替换同应用关联。 |
| 删除 API | `deleteApi` | 删除前须先解除与所有权限的关联。 |

## 五、权限约束

### 11. 授权约束管理 · [ConstraintUseCase](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/constraint/ConstraintUseCase.java)

| 用例 | 方法 | 简要说明 |
| --- | --- | --- |
| 查询约束规则 | `listConstraints`、`getConstraint` | 按关键字、适用关系（`UR`/`RP`）、类型与状态分页查询；基数规则附带名额占用情况。 |
| 新增与修改规则 | `createConstraint`、`updateConstraint` | 支持基数、互斥、共现（按开闭原则扩展）；新增默认启用并校验存量授权，已启用规则修改违规时保留原配置。 |
| 启停规则 | `changeConstraintStatus` | 启用前校验受影响的用户与角色，违规时拒绝启用。 |
| 删除规则 | `deleteConstraint` | 仅可删除已停用的规则。 |

新增、修改已启用的规则或重新启用规则时，若已有授权与规则冲突，管理者可查看每条规则的名称、原因、冲突对象总数和可见名单。UR 只列出本部门及下级部门的用户姓名，RP 列出相关角色名称。基数超限时显示占用量、上限和可见占用者。互斥和共现只列实际违反规则的对象。

配置用户角色（含批量）或角色权限时，违反任一规则即拒绝整次操作。页面逐条显示规则名称和原因，不列出冲突对象名单。

> **说明**：BCrypt / AES / HMAC 数据安全、AOP 自动记录 RBAC2 自身操作日志及 Redis 读缓存失效属于基础设施与非功能验收项，不单独拆为业务 UseCase。
