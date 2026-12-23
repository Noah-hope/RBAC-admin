# RBAC2 API 设计草案

本草案记录早期 API 设计。当前需求见 [RBAC2 需求文档](../01-requirements/需求说明（通俗版）.md)和 [RBAC2 界面原型](../02-ui-design/RBAC2界面原型.html)。接口以[双工程 OpenAPI 契约](RBAC2-双工程.openapi.yaml)为准，可将该文件导入 Apifox。

## 1. 资源和关系

| 资源 | 对外表示与关系 |
| --- | --- |
| 应用 | 使用数字 ID 管理，使用固定的 `code` 接入。每个应用有一个编码为 `application:login` 的登录权限。 |
| 权限与 API | 权限和已登记的业务 API 各自属于一个应用。同一应用内可多对多关联。统一登录入口随登录权限返回，使用 `UNIFIED_LOGIN` 标识。 |
| 角色 | 角色保存直接权限和直接父角色。有效权限由直接配置与可达父角色合并，按权限 ID 去重。 |
| 用户授权 | 用户保存直接分配的角色。授权详情计算直接角色、继承角色、对应权限、来源和接口。 |
| 约束规则 | 一条规则对应一种关系和一种类型。基数选一个成员并设上限，互斥与共现至少选两个成员。 |
| 操作记录 | 记录授权、规则维护、状态变更及失败。沿用部门范围和分页。 |

## 2. 原型页面与接口

管理接口统一使用 `/api/v1`。表中的管理路径省略此前缀，`/auth` 为统一身份接口。

| 页面或操作 | 接口 | RBAC2 调整 |
| --- | --- | --- |
| 权限中心登录 | `POST /auth/login` | 页面固定提交 `systems: ["permission-center"]`。统一身份服务检查所请求应用的登录权。 |
| 应用列表和编辑 | `GET /applications`、`POST /applications`、`PATCH /applications/{applicationId}` | 返回状态，创建时自动生成登录权限，更新支持启停。 |
| 删除应用 | `DELETE /applications/{applicationId}` | 新增。检查应用下权限的引用，通过后删除应用及其目录和接口登记。 |
| 应用权限目录及编辑 | `GET /applications/{applicationId}/permissions`、`POST /applications/{applicationId}/permissions`、`GET`、`PATCH /applications/{applicationId}/permissions/{permissionId}` | 返回登录权限和状态。新增或编辑权限时可关联本应用已登记的 API。 |
| 删除权限 | `DELETE /applications/{applicationId}/permissions/{permissionId}` | 新增。检查子权限、角色配置、规则和申请引用。删除权限只解除它自己的 API 关联。 |
| API 接口清单 | `GET`、`POST /applications/{applicationId}/apis`、`PATCH`、`DELETE /applications/{applicationId}/apis/{apiId}` | 沿用独立登记。页面上的固定登录行取自权限详情的 `loginEndpoint`。 |
| 角色列表、详情、编辑 | `GET`、`POST /roles`、`GET`、`PUT`、`DELETE /roles/{roleId}` | 列表显示名称、说明和状态。详情通过 `inheritedRoles` 显示父角色，通过 `authorizedApplications` 显示权限与 API。编辑仍提交直接权限 ID 和直接父角色 ID。 |
| 角色启停 | `PATCH /roles/{roleId}` | 新增。只修改状态。恢复后会重新生效的授权先通过约束校验。 |
| 用户与部门 | `GET`、`POST /departments`、`PUT /departments/{departmentId}`、`GET`、`POST /users`、`GET`、`PUT /users/{userId}`、`PATCH /users/{userId}/status` | 新增和修改用户时 `phone` 必填。新增时 `initialPassword` 必填。编辑时 `password` 仅用于写入，省略或传 `null` 保留原密码，空串或 UTF-8 编码超过 72 字节返回 400。改密与资料更新同时生效，已有会话保留。 |
| 删除用户 | `DELETE /users/{userId}` | 新增。仍有角色或待审核申请时拒绝删除，保留历史操作和已处理的申请。 |
| 用户授权详情 | `GET /users/{userId}/authorization` | 新增。按管理范围读取指定用户的直接、继承角色及按应用分组的权限和 API。 |
| 单人和批量授权 | `PUT /users/{userId}/roles`、`PATCH /user-role-assignments` | 沿用原提交方式。按拟保存结果检查约束，失败时整次保留原授权。 |
| 约束管理 | `GET`、`POST /constraints`；`GET`、`PUT`、`PATCH`、`DELETE /constraints/{constraintId}` | 新增。列表返回摘要，详情返回规则成员和基数使用情况。 |
| 我的权限 | `GET /me/permissions` | 新增 `authorization`，供页面按应用纵向展示当前生效权限、来源及 API。保留原响应字段。 |
| 本人应用访问检查 | `GET /me/application-access?applicationCode=…&operationId=…` | 新增。只在权限中心查看本人的登录权及可选 API 结果。省略 `operationId` 时，同时返回分页 API 选择项。 |
| 权限申请与角色创建申请 | 沿用 `/permission-requests`、`/role-creation-requests` 和各自的 `/reviews` | 审批保存时使用同一约束校验。失败返回 `409`，申请保持待审核。 |
| 操作记录 | `GET /operation-logs` | 沿用分页和部门范围，新增约束及启停操作的记录。 |

## 3. 约束设计

- `GET /constraints?type=CARDINALITY&page=1&pageSize=20` 对应标签页。也可按 `relation`、`status` 筛选。
- `GET /constraints/{id}` 返回规则名称、类型、关系、状态和成员。基数额外返回 `usage.limit`、`usage.used` 及占用对象分页 `usage.holders`。`used` 是总人数或总角色数，与当前页无关。
- `POST` 创建、`PUT` 保存完整规则、`PATCH` 仅改状态。详情中显示的成员名称、已用量由服务端计算。
- `USER_ROLE` 使用业务角色 ID。基数按变更后的有效持有人数计数，包含直接与多层继承，同一用户只计一次。停用账号和角色带来的无效授权不占名额，重新启用时再校验。
- `ROLE_PERMISSION` 使用权限 ID，权限可来自多个应用。基数计算直接配置该权限的角色数，互斥与共现检查合并后的有效权限。
- 用户角色互斥与共现按有效业务角色检查。调整继承时，还要校验相关角色及其全部祖先的互斥关系、受影响子角色的权限，以及受影响用户的授权和名额。
- 启用规则或编辑已启用规则按存量检查。角色配置、单个授权、批量授权、审批和状态变更按拟保存结果校验。业务写入失败时原配置保持原状。批量授权整批提交，审批失败保持待审核。

角色人数上限的请求示例

~~~json
{
  "name": "课程管理员人数上限",
  "type": "CARDINALITY",
  "relation": "USER_ROLE",
  "memberIds": [41],
  "limit": 1,
  "status": "ACTIVE"
}
~~~

## 4. 登录与权限详情

**应用登录权**　权限管理系统和课程管理系统使用同一个 `POST /auth/login`，分别传自己的固定 `code`。服务端在验证账号密码后检查目标应用是否启用、用户是否有该应用的有效登录权限。多应用请求中所有目标都通过才签发令牌。权限撤销或应用停用后，现有令牌下一次访问该应用时按最新授权检查。兼容课程系统已有角色码映射和 `GET /auth/me` 响应。

**授权详情**　用户授权详情和我的权限共用读取结构 `authorization`。角色详情使用相同的应用和权限结构 `authorizedApplications`。权限含名称、编码、`directSourceRoles`、`inheritedSourceRoles`、`effective` 和 `apis`。每个 API 返回请求方法和路径。账号基础权限通过 `accountDefault` 标示。自己的页面只展示有效权限，管理详情也能查看保留但未生效的授权。

**管理范围**　权限中心管理接口要求 Bearer 令牌的 `aud` 包含 `permission-center`。总管理员维护约束与接入应用。部门管理员只能读写管理范围内的用户授权。普通用户只能读取自己的权限及发起允许的申请。业务系统从实际请求确定 `operationId`，调用 `/auth/api-permissions/{operationId}`。管理页面的访问检查只用于预览，不能替代业务系统对请求的鉴权。

## 5. 校验、分页与兼容

| HTTP 状态 | 典型场景 |
| --- | --- |
| `400` | 请求字段、成员数量、继承关系或状态参数无效。 |
| `401` | 登录凭据无效、账号停用、令牌无效或退出。 |
| `403` | 操作超出管理范围，目标应用不在令牌受众范围内，或当前用户无应用登录权。 |
| `404` | 目标资源或已登记的接口不存在。 |
| `409` | `CONSTRAINT_VIOLATION` 表示违反规则，返回规则、对象和人数或冲突成员。 `REFERENCE_CONFLICT` 表示资源仍有关联。 |
| `429` | 登录尝试频率超出限制。 |
| `500` / `503` | 受保护数据校验失败、系统异常或鉴权服务暂不可用。 |

错误继续使用 `application/problem+json`。部门管理员的冲突响应只展示其范围内的用户，范围外命中人数可通过汇总字段表达。列表使用 `page/pageSize` 和 `total`，部门树、编辑所需的完整权限集合与规则成员保持完整。

新增和修改用户时手机号必填，长度不超过 24 个字符，不能全为空白。密码摘要、加密和完整性签名属于服务端存储规则，接口和日志不返回这些字段。高频读取与缓存实现可替换，外部契约保持一致。退出、停用、撤销或修改授权后，下一次查询和检查应反映变化。

RBAC2 沿用 `/api/v1` 和既有字段，契约单独发布。登录权新增了访问条件，切换前应先为各应用现有合法使用者补齐登录权，再用权限中心和课程系统的原有调用链验收。高频接口候选为 `GET /auth/me`、`GET /auth/permissions/{permission}`、`GET /auth/api-permissions/{operationId}`，具体范围由调用数据确认。
