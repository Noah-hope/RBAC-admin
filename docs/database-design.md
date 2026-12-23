# RBAC2 权限管理系统 · 数据库设计

> 设计依据为[需求文档](01-requirements/需求说明（通俗版）.md)、[用例文档](01-requirements/RBAC2用例文档.md)和[双工程 OpenAPI](03-api/RBAC2-双工程.openapi.yaml)。
>
> MySQL 结构对应 Flyway V1。第 7 节说明 MVC 内部操作日志和接入应用的日志如何写入、查询与隔离。

[实体联系](#3-实体联系清单) · [MySQL 数据字典](#4-mysql-实体数据字典) · [完整性约束](#6-关键完整性约束) · [MongoDB 操作日志](#7-mongodb-统一操作日志) · [Redis 缓存](#8-redis-鉴权读缓存)

---

## 1. 设计边界

| 存储 | 保存的数据 | 读写职责 |
| --- | --- | --- |
| MySQL 8.4 · `rbac` | 部门、用户、应用、角色、权限、API、授权关系、约束和会话 | MVC 通过 Flyway 建表、JPA 读写。WebFlux 通过 R2DBC 读取同一份数据 |
| MongoDB 8.0 · `rbac` | RBAC2 自身操作和接入应用提交的操作日志 | MVC 统一写入和查询。接入应用通过 `/auth/audit-logs` 访问本应用的日志 |
| Redis 7.4 | 高频鉴权查询结果和缓存版本 | MVC 与 WebFlux 共享读缓存。MVC 在授权变更后更新版本 |

课程管理系统自行维护课程、教学班、分组、提交和成绩。以教师改分为例，课程系统保存新成绩，并把本次操作的对象、修改前后的分数和请求编号交给 RBAC2。RBAC2 补齐应用、操作人和时间后保存日志。课程系统从 RBAC2 查询日志，再按用户的业务可见范围展示，无需另建日志表。

## 2. ER 图与数据库表结构图

[数据库设计图（Draw.io）](04-design/数据库相关设计图-GPT.drawio)包含两页。

| 页面 | 内容 |
| --- | --- |
| `RBAC2-概念ER图-权限管理` | 用户、角色、权限、应用、API 和约束规则之间的联系 |
| `RBAC2-数据库表结构` | 关系表字段、主外键和关联方向。图中 MongoDB 部分为现有 AOP 结构，统一日志集合见第 7 节 |

## 3. 实体联系清单

| 联系 | 基数 | 说明 |
| --- | --- | --- |
| 部门 — 下级部门 | 1:N | 根部门无上级，每个非根部门只有一个直接上级 |
| 部门 — 用户 | 1:N | 每个用户归属一个部门，管理范围覆盖本部门及其下级部门 |
| 用户 — 角色 | M:N | `sys_user_role` 保存直接分配的角色 |
| 子角色 — 父角色 | M:N | `sys_role_inheritance` 保存直接继承关系，允许多父、多层继承 |
| 角色 — 权限 | M:N | `sys_role_permission` 保存直接授权。同一角色可获得多个应用的权限 |
| 应用 — 权限、应用 — API | 1:N | 每个权限、每个 API 各自只属于一个应用 |
| 菜单 — 按钮 | 1:N | 菜单可有多个按钮，按钮至多归属一个菜单，也可独立存在 |
| API — 权限 | M:N | `sys_api_permission` 只关联同一应用的 API 和权限 |
| 约束规则 — 约束成员 | 1:N | 每条规则通过成员引用一组角色或一组权限 |
| 用户 — 会话、应用 — 会话 | 1:N | 每次登录生成独立会话，每个会话对应一个用户和一个目标应用 |
| 应用 — 操作日志 | 1:N | 每条日志记录一个应用的 ID 和编码快照，内部与外部日志按来源区分 |
| 用户 — 操作日志 | 1:N | 记录操作人快照。内部操作无法确认身份时允许无操作人，删除用户保留历史日志 |

## 4. MySQL 实体数据字典

13 张业务表均使用 InnoDB 和 `utf8mb4`。下表中 `PK` 为主键，`FK` 为外键，`UQ` 为唯一键。单列 `id` 主键均为自增 `BIGINT`。标有 `utf8mb4_bin` 的字符列按区分大小写的规则比较。

### 4.1 部门 `sys_department`

| 字段 | 类型 | 可空 | 含义与约束 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | 否 | PK，部门编号 |
| `parent_id` | `BIGINT` | 是 | FK → `sys_department.id`，根部门为空 |
| `name` | `VARCHAR(64)` | 否 | 部门名称 |

唯一索引 `uq_department_root` 的表达式为 `IF(parent_id IS NULL, 1, NULL)`。根部门的索引值为 1，其他部门为 NULL，因此最多有一个根部门。V1 创建根部门，业务层禁止删除根部门。

### 4.2 用户 `sys_user`

| 字段 | 类型 | 可空 | 含义与约束 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | 否 | PK，统一身份用户编号 |
| `department_id` | `BIGINT` | 否 | FK → `sys_department.id`，所属部门 |
| `username` | `VARCHAR(32)` | 否 | UQ，登录账号 |
| `password_hash` | `CHAR(60)` | 否 | BCrypt 密码哈希 |
| `name_ciphertext` | `VARBINARY(255)` | 否 | AES-GCM 加密后的姓名 |
| `phone_ciphertext` | `VARBINARY(255)` | 否 | AES-GCM 加密后的手机号 |
| `status` | `VARCHAR(8)` | 否 | 账号状态 |
| `profile_mac` | `BINARY(32)` | 否 | 用户资料完整性校验值 |
| `role_set_mac` | `BINARY(32)` | 否 | 用户直接角色集合的完整性校验值 |

### 4.3 应用 `sys_application`

| 字段 | 类型 | 可空 | 含义与约束 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | 否 | PK，应用编号 |
| `code` | `VARCHAR(64)` | 否 | UQ，应用编码，`utf8mb4_bin`，登记后不可修改 |
| `name` | `VARCHAR(64)` | 否 | 应用名称 |
| `status` | `VARCHAR(8)` | 否 | 应用状态 |

### 4.4 角色 `sys_role`

| 字段 | 类型 | 可空 | 含义与约束 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | 否 | PK，角色编号 |
| `name` | `VARCHAR(64)` | 否 | UQ，唯一索引 `uq_role_name`。名称去除首尾空白后全局唯一，停用仍占用名称 |
| `description` | `VARCHAR(255)` | 是 | 角色说明 |
| `status` | `VARCHAR(8)` | 否 | 角色状态 |
| `permission_set_mac` | `BINARY(32)` | 否 | 角色直接权限集合的完整性校验值 |

### 4.5 权限 `sys_permission`

| 字段 | 类型 | 可空 | 含义与约束 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | 否 | PK，权限编号 |
| `application_id` | `BIGINT` | 否 | FK → `sys_application.id`，所属应用 |
| `parent_id` | `BIGINT` | 是 | FK → `sys_permission.id`，按钮所属菜单。菜单和独立按钮为空 |
| `code` | `VARCHAR(96)` | 否 | 权限编码，`utf8mb4_bin` |
| `name` | `VARCHAR(64)` | 否 | 权限名称 |
| `type` | `VARCHAR(8)` | 否 | 菜单或按钮 |
| `status` | `VARCHAR(8)` | 否 | 权限状态 |

UQ `(application_id, code)` 保证同一应用内权限编码唯一。数据库限制仅按钮可填写 `parent_id`，业务层校验上级为同一应用的菜单。登录权限 `application:login` 是独立按钮。

### 4.6 接口 `sys_api`

| 字段 | 类型 | 可空 | 含义与约束 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | 否 | PK，接口编号 |
| `application_id` | `BIGINT` | 否 | FK → `sys_application.id`，所属应用 |
| `operation_id` | `VARCHAR(128)` | 否 | 接入应用提供的 `operationId`，`utf8mb4_bin` |
| `http_method` | `VARCHAR(10)` | 否 | HTTP 请求方法 |
| `path` | `VARCHAR(512)` | 否 | 接口路径模板，`utf8mb4_bin` |

UQ `(application_id, operation_id)` 和 UQ `(application_id, http_method, path)` 分别防止同一应用内重复登记接口标识和请求路由。

### 4.7 会话 `sys_session`

| 字段 | 类型 | 可空 | 含义与约束 |
| --- | --- | --- | --- |
| `token_hash` | `BINARY(32)` | 否 | PK，访问令牌的 SHA-256 摘要，不保存令牌原文 |
| `user_id` | `BIGINT` | 否 | FK → `sys_user.id`，删除用户时级联删除会话 |
| `application_id` | `BIGINT` | 否 | FK → `sys_application.id`，删除应用时级联删除会话 |
| `expires_at` | `DATETIME(6)` | 否 | UTC 过期时间，索引 `ix_session_expiry (expires_at)` 支持按时间查找过期会话 |

### 4.8 授权关系表

以下四张表的两列均为 `BIGINT NOT NULL`，按表中顺序组成联合主键。主键防止同一关系重复写入，并支持按第一列查找。第二列单独建索引，支持反向查询。

| 表 | 第一列及外键 | 第二列及外键 | 反向索引及用途 |
| --- | --- | --- | --- |
| `sys_user_role` | `user_id` → `sys_user.id` | `role_id` → `sys_role.id` | `ix_user_role_reverse (role_id)` 查直接持有角色的用户 |
| `sys_role_permission` | `role_id` → `sys_role.id` | `permission_id` → `sys_permission.id` | `ix_role_permission_reverse (permission_id)` 查直接获权的角色 |
| `sys_role_inheritance` | `role_id` → `sys_role.id` | `parent_role_id` → `sys_role.id` | `ix_role_inheritance_reverse (parent_role_id)` 查直接子角色 |
| `sys_api_permission` | `api_id` → `sys_api.id` | `permission_id` → `sys_permission.id` | `ix_api_permission_reverse (permission_id)` 查权限关联的 API |

### 4.9 约束规则 `sys_constraint_rule`

| 字段 | 类型 | 可空 | 含义与约束 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | 否 | PK，规则编号 |
| `name` | `VARCHAR(24)` | 否 | 规则名称 |
| `kind` | `VARCHAR(24)` | 否 | 约束类型，由业务层选择对应的校验策略 |
| `max_count` | `INT UNSIGNED` | 是 | 基数上限。数据库要求基数规则必填，其他规则为空，允许上限为 0 |
| `status` | `VARCHAR(8)` | 否 | 规则状态 |
| `target_type` | `CHAR(2)` | 否 | 规则作用于用户与角色，或角色与权限 |

### 4.10 约束成员 `sys_constraint_member`

| 字段 | 类型 | 可空 | 含义与约束 |
| --- | --- | --- | --- |
| `rule_id` | `BIGINT` | 否 | FK → `sys_constraint_rule.id`，所属规则 |
| `member_id` | `BIGINT` | 否 | 规则目标为 `UR` 时引用 `sys_role.id`，为 `RP` 时引用 `sys_permission.id` |
| `member_kind` | `VARCHAR(12)` | 否 | 普通成员、依赖项或前置项 |

联合主键 `(rule_id, member_id)` 保证同一对象在一条规则中只出现一次。`member_id` 的目标表取决于规则，未设置物理外键。业务层在保存规则时检查成员是否存在，在删除角色或权限时检查规则引用。

## 5. 状态与枚举

| 字段 | 取值 | 说明 |
| --- | --- | --- |
| 用户、应用、角色、权限、约束规则的 `status` | `ACTIVE`、`DISABLED` | 启用、停用 |
| `sys_permission.type` | `MENU`、`BUTTON` | 菜单、按钮 |
| `sys_constraint_rule.target_type` | `UR`、`RP` | 用户与角色、角色与权限 |
| `sys_constraint_rule.kind` | `CARDINALITY`、`MUTEX`、`COOCCURRENCE` | 当前支持基数、互斥、共现。数据库未将类型限定为固定列表 |
| `sys_constraint_member.member_kind` | `MEMBER`、`DEPENDENT`、`REQUIRED` | 普通成员、依赖项、前置项 |
| `operation_logs.source` | `INTERNAL`、`EXTERNAL` | RBAC2 内部操作、接入应用提交的操作 |
| `operation_logs.result` | `SUCCESS`、`FAILURE` | 被记录的业务操作成功或失败 |

## 6. 关键完整性约束

### 6.1 组织与授权

| 对象 | 业务层校验与处理 |
| --- | --- |
| 部门树 | 部门不能选择自己或下级作为上级。用户调动后保留角色，管理范围按新部门重新计算 |
| 角色继承 | 禁止自继承和循环继承。只保存直接关系。计算权限时沿启用的角色向上查找，停用角色阻断经过它的路径。相同权限仅展示一次，保留全部有效来源路径 |
| 菜单与按钮 | 按钮有所属菜单时，从用户的同一个直接角色出发，须能直接或经继承获得按钮和菜单两项有效权限 |
| API | 用户拥有 API 关联的任意一项有效权限即可访问 |
| 会话 | 登录验证账号、密码、应用状态和目标应用的登录权限。每次认证核验令牌、会话有效期、用户及应用状态。退出仅删除当前令牌对应的会话 |

系统使用 HMAC-SHA256 校验用户资料和直接授权关系。修改对应数据时同步更新校验值。

| 校验值 | 参与计算的数据 |
| --- | --- |
| `sys_user.profile_mac` | 用户 ID、部门 ID、账号、密码哈希、状态、姓名密文和手机号密文 |
| `sys_user.role_set_mac` | 用户 ID 和去重排序后的直接角色 ID 集合 |
| `sys_role.permission_set_mac` | 角色 ID 和去重排序后的直接权限 ID 集合 |

### 6.2 约束计算

| 规则 | 成员组成 | 用户与角色（UR） | 角色与权限（RP） |
| --- | --- | --- | --- |
| 基数 | 1 个 `MEMBER` 和上限 N | 有效拥有该角色的启用用户最多 N 人，含继承，同一用户只计一次 | 直接获授该权限的角色最多 N 个，继承获得的不计入 |
| 互斥 | 至少 2 个不同的 `MEMBER` | 同一用户最多有效拥有组内一个角色 | 同一角色最多有效拥有组内一项权限 |
| 共现 | 1 个 `DEPENDENT` 和至少 1 个 `REQUIRED` | 拥有依赖角色时，须拥有全部前置角色 | 拥有依赖权限时，须拥有全部前置权限 |

互斥和共现均考虑继承。共现关系允许传递，禁止自依赖和循环依赖。启用规则或变更授权时，按变更后的结果检查所有受影响的用户和角色。批量操作中任一项违反管理范围或约束，整批回滚。

### 6.3 删除条件

| 对象 | 删除前的检查与关联处理 |
| --- | --- |
| 部门 | 只能删除无下级、无直属用户的非根部门 |
| 用户 | 先解除所有直接角色分配。MVC 清理该用户的全部会话后删除用户 |
| 应用 | 应用下无权限和 API。MVC 清理该应用的全部会话后删除应用 |
| 角色 | 无用户持有、无父子角色关系、无约束引用。删除时清理直接权限分配 |
| 权限 | 未授予角色、未关联 API、未被约束引用。删除菜单还要求其下无按钮 |
| API | 先解除全部权限关联 |
| 约束规则 | 仅可删除已停用规则，先清理对应成员 |

数据库也为 `sys_session.user_id` 和 `sys_session.application_id` 两个外键配置了 `ON DELETE CASCADE`。其他外键未设置级联删除。MongoDB 历史日志独立保留。

## 7. MongoDB 统一操作日志

### 7.1 日志来源与集合

RBAC2 自身的 AOP 日志和接入应用提交的日志共用 `rbac.operation_logs`，一次操作保存为一条文档。`rbac.counters` 只负责分配数字编号。

| 来源 | 写入入口 | 应用与操作人 | 记录内容 |
| --- | --- | --- | --- |
| `INTERNAL` | MVC 的 `OperationLogAspect` | 应用为权限管理系统 `permission-center`，操作人从当前身份获取 | 记录登录、退出和管理写操作的用例方法名、时间与最终结果。无法确定操作人时可省略 `actor` |
| `EXTERNAL` | `POST /auth/audit-logs` | 从已验证的会话确定接入应用和操作人 | 接入应用提交请求编号、操作类型、对象和业务变化。RBAC2 记录操作人快照及时间 |

AOP 将操作人 ID 记入 `actor.id`，方法名记入 `type`，与外部日志共用 `occurred_at` 和 `result`。AOP 排除 `AuditLogUseCase`，避免写入日志时重复生成内部日志。查询日志也不产生操作日志。

### 7.2 操作日志集合 `operation_logs`

| MongoDB 字段 | BSON 类型 | 内部 | 外部 | 接口字段与含义 |
| --- | --- | --- | --- | --- |
| `_id` | Long | 必填 | 必填 | `id`，由 RBAC2 分配的正整数日志编号 |
| `source` | String | 必填 | 必填 | 服务端按写入入口确定，不对外返回 |
| `application_id` | Long | 必填 | 必填 | 对应 `sys_application.id`，用于应用隔离，不对外返回 |
| `application_code` | String | 必填 | 必填 | `applicationCode`，操作时的应用编码快照 |
| `request_id` | String | 省略 | 必填 | `requestId`，接入应用生成的 UUID，同一次操作重试时保持不变 |
| `actor` | Object | 可选 | 必填 | `actor`，操作发生时的用户快照，结构见下表 |
| `occurred_at` | Date | 必填 | 必填 | `at`，服务端记录的 UTC 时间，精度为毫秒 |
| `type` | String | 必填 | 必填 | `type`，内部取用例方法名，外部取业务操作类型 |
| `object_type` | String | 可选 | 必填 | `objectType`，业务对象类型，如 `submission` |
| `object_id` | String | 可选 | 必填 | `objectId`，应用内对象标识，如 `cpm-submission-101` |
| `target` | String | 可选 | 必填 | `target`，操作对象摘要，长度为 1–500 个字符 |
| `before` | Object | 可选 | 可选 | `before`，操作前的业务数据 |
| `after` | Object | 可选 | 可选 | `after`，操作后的业务数据 |
| `result` | String | 必填 | 必填 | `result`，外部请求省略时写入 `SUCCESS` |
| `context` | Object | 可选 | 可选 | `context`，业务扩展信息，如学期、课程和教学班标识 |

| 操作人字段 | BSON 类型 | 含义与读取规则 |
| --- | --- | --- |
| `actor.id` | Long | 统一身份用户 ID，用于精确查询 |
| `actor.username` | String | 操作时的账号 |
| `actor.name` | BinData | 操作时的姓名，用 AES-GCM 加密保存，授权读取时解密 |
| `actor.roles` | Array of String | 操作时的角色名称列表，无角色时为空数组 |

有操作人时保留完整快照。用户改名、调岗或删除后，历史快照不变。响应中的 `actor.deleted` 根据 `actor.id` 对应的用户当前是否存在生成，不存入快照。账号停用仍视为存在。

**课程系统示例**

教师把第一次项目提交的分数从 80 改为 95，接入应用向 `POST /auth/audit-logs` 提交以下内容。

```json
{
  "requestId": "550e8400-e29b-41d4-a716-446655440000",
  "type": "score_changed",
  "objectType": "submission",
  "objectId": "cpm-submission-101",
  "target": "第一次项目提交",
  "before": { "score": 80 },
  "after": { "score": 95 },
  "context": {
    "termId": "cpm-term-1",
    "courseId": "cpm-course-2",
    "classId": "cpm-class-3"
  }
}
```

RBAC2 写入 `source = EXTERNAL`、课程应用的 ID、编码 `course-project-management`、操作人快照和时间，并补上 `result = SUCCESS`。学期、课程和教学班标识只在 `context` 中保存一次。查询时，已知标识同时映射到响应顶层的 `termId`、`courseId`、`classId`，未知标识省略。

课程系统还可提交 `group_changed`、`milestone_changed`、`roster_changed`。各应用自行定义业务操作类型，集合不限制为课程系统的取值。

### 7.3 编号集合 `counters`

接口要求 `id` 为正的 64 位整数。`counters` 中用一条文档保存日志序号，`_id` 固定为字符串 `operation_logs`，`seq` 为 Long。分配编号时在一条操作中递增并读取新值。

```javascript
const rbac = db.getSiblingDB("rbac")
const counter = rbac.counters.findOneAndUpdate(
  { _id: "operation_logs" },
  { $inc: { seq: NumberLong("1") } },
  { upsert: true, returnDocument: "after" }
)
```

首次分配得到 1。将 `counter.seq` 作为日志的 `_id`。编号允许有间隔，重试去重使用请求编号。`counters` 仅使用默认的 `_id_` 索引。

### 7.4 日志索引

`operation_logs` 使用 4 个索引，其中 `_id_` 由 MongoDB 自动创建。

| 索引 | 索引键（按顺序） | 用途 |
| --- | --- | --- |
| `_id_` | `{ _id: 1 }` | 唯一，按日志编号定位文档 |
| `uk_app_request` | `{ application_id: 1, request_id: 1 }` | 部分唯一索引，仅包含 `source = EXTERNAL` 的文档。同一应用同一请求只能写入一次 |
| `idx_app_time` | `{ application_id: 1, source: 1, occurred_at: -1, _id: -1 }` | 查询本应用指定来源的日志，支持时间范围和倒序分页 |
| `idx_app_actor_time` | `{ application_id: 1, source: 1, "actor.id": 1, occurred_at: -1, _id: -1 }` | 按操作人 ID 精确筛选后，按时间倒序分页 |

以下为 `mongosh` 建索引定义。`1` 表示升序，`-1` 表示降序。

```javascript
const logs = db.getSiblingDB("rbac").operation_logs
logs.createIndex(
  { application_id: 1, request_id: 1 },
  { name: "uk_app_request", unique: true, partialFilterExpression: { source: "EXTERNAL" } }
)
logs.createIndex(
  { application_id: 1, source: 1, occurred_at: -1, _id: -1 },
  { name: "idx_app_time" }
)
logs.createIndex(
  { application_id: 1, source: 1, "actor.id": 1, occurred_at: -1, _id: -1 },
  { name: "idx_app_actor_time" }
)
```

内部日志不填写 `request_id`，也不参与外部请求的唯一性判断。当前需求未规定自动清理期限，不设置 TTL 索引。

### 7.5 写入、查询与数据保护

仅授权的接入应用后端可调用两个日志接口。RBAC2 从会话确定应用，按 `application_id` 隔离数据。删除应用后，即使新应用复用相同编码，也不能读取原应用的日志。

| 接口 | 处理规则 |
| --- | --- |
| `POST /auth/audit-logs` | 校验请求后写入。若命中 `uk_app_request` 唯一约束，按同一应用、`EXTERNAL` 和请求编号取回原记录。首次写入与重复提交均返回 `201` 和同一条日志 |
| `GET /auth/audit-logs` | 固定限定当前 `application_id` 和 `source = EXTERNAL`。所有查询条件取交集，按 `occurred_at` 降序、同一毫秒内按 `_id` 降序返回 |

查询按以下顺序执行。

1. 在 MongoDB 中先限定应用和来源。`actorId` 精确匹配 `actor.id`，包括已删除用户的历史记录。`from`、`to` 匹配 `occurred_at`，包含两个端点，起始时间不能晚于结束时间。
2. `target` 按摘要做子串匹配。`actor` 按操作时的账号或姓名做子串匹配。姓名以密文保存，传入 `actor` 时由 MVC 在已限定范围的候选记录中解密匹配，不能直接对密文做模糊查询。
3. 完成全部筛选后计算 `total` 并分页，不能先分页再筛姓名。默认 `page=1`、`pageSize=20`，每页最多 100 条。无匹配时返回 `total=0` 和空数组 `items`。
4. 接入应用后端按业务类型和当前用户的可见范围过滤，再将结果交给页面。RBAC2 不提供日志管理页面。

日志只保留必要的操作信息。`target`、`before`、`after`、`context` 等字段须剔除密码、令牌、密钥和无关个人信息。AOP 不写入完整请求、响应或异常详情。日志接口响应使用 `Cache-Control: no-store`。

MongoDB 不可用时，对外日志接口返回 `503`。内部 AOP 在业务事务结束后记录结果，日志写入失败时记录错误，不改变原业务结果。

## 8. Redis 鉴权读缓存

MVC 和 WebFlux 共用 `rbac:auth` 缓存。两端先验证 MySQL 会话，再读取当前用户、权限检查、可访问 API 清单和单个 API 鉴权这四类查询的结果。

| 键 | 内容 | 有效期 |
| --- | --- | --- |
| `rbac:auth::{用户ID}:{应用编码}:{全局版本}:{用户版本}:{用例方法名}:{参数JSON数组}` | 加密后的查询结果 | 5 分钟 |
| `rbac:auth:version:all` | 全局缓存版本，MVC 管理写入成功后切换 | 无固定过期时间 |
| `rbac:auth:version:user:{userId}` | 用户缓存版本，供按用户失效使用 | 无固定过期时间 |

授权变更后，两端使用新版本读取，旧缓存自然过期。退出时删除对应的 MySQL 会话，即使旧缓存尚未过期，原令牌也无法通过认证。日志查询不使用鉴权读缓存。

## 9. 数据库初始化与核对

| 脚本或步骤 | 作用 |
| --- | --- |
| [V1 初始化](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql) | 创建 13 张业务表及约束和索引，写入根部门、权限中心和课程应用、82 项权限、145 条 API 及授权关联 |
| [手动导入](../deploy/init-rbac.sql) | 可在 MVC 首次启动前执行，写入与 V1 一致的表结构、数据和迁移记录 |
| [首次管理员初始化](../rbac2-MVC/README.md) | 用户表为空时，设置 `RBAC_BOOTSTRAP_ENABLED=true` 并提供 `RBAC_ADMIN_PHONE` 和 `RBAC_ADMIN_PASSWORD`。MVC 创建初始管理员及授权关系后，移除初始化配置 |
| [MongoDB 初始化](../deploy/init-mongo.js) | 首次使用空数据目录时创建日志账号、`operation_logs` 和 `counters` 集合及第 7.4 节的三个自定义索引。计数器初值为 0，首次取号得到 1 |

V1 在两个应用内分别登记 `writeAuditLog` 和 `listAuditLogs`，绑定 `audit:write` 和 `audit:read`。权限中心有 35 项权限和 57 条 API，课程应用有 47 项权限和 88 条 API。首次管理员创建后，按[部署说明](../deploy/README.md)从课程库导入师生、分配角色并更新身份绑定。MongoDB 集合和索引独立于 MySQL 的 Flyway 迁移。

统一日志的验收要点如下。

| 场景 | 预期结果 |
| --- | --- |
| 同一应用两次提交相同 `requestId` | 两次返回相同的 `id`，集合只增加一条日志 |
| 两个应用使用相同 `requestId` | 各自写入成功，互相查不到对方的日志 |
| 连续执行两次内部管理操作 | 两条内部日志均可写入，外部查询均不可见 |
| 教师改名后又删除账号 | 仍能按原账号、原姓名或用户 ID 查到改分记录，`actor.deleted` 为 `true` |
| 多条记录时间相同，按姓名筛选并分页 | 先筛选再统计，时间相同时按 `_id` 降序，数据不变时翻页无重复、无遗漏 |
| 起止时间相同 | 包含恰好发生在该时刻的记录。起始时间晚于结束时间时返回 `400` |

[返回项目首页](../README.md)
