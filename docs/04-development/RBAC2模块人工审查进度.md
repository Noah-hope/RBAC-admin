# RBAC2 三套实现人工代码审查进度

用于记录 RBAC2（`Structured` / `DDD` / `FullPower`）逐模块人工深度审查的进展、用例覆盖对照、发现问题与修复闭环状态。

> 基准提交：`7792a951`（全局 3 条红线快筛与 Structured 事务规范已收尾，Maven 全量测试 586 项通过）。

---

## 一、审查总览表（11 个业务模块 · 对应 UC-01 ~ UC-50）

状态说明：`待审查` / `审查中（发现问题待定）` / `整改中` / `已通过`

| 批次 | 模块 | 共享 UseCase 契约（方法数） | 对应需求用例（`RBAC2用例文档.md`） | 审查状态 | 发现问题数 | 备注 |
| --- | --- | --- | --- | --- | ---: | --- |
| 第一批 | `app` | `ApplicationUseCase` (7) | UC-17、UC-18、UC-20、UC-21（UC-19/22 在 `lifecycle`） | **已修复（待人工核验）** | 10（已修 10） | 两轮共修 10 项并通过全量回归（590 项）；`list` 已核验，其余 6 方法待人工眼看确认 |
| 第一批 | `role` | `RoleUseCase` (5) | UC-26、UC-27、UC-28、UC-30（UC-29 在 `lifecycle`） | 待审查 | - | 核心多继承 DAG + 菜单依赖校验 |
| 第一批 | `request` | `PermissionRequestUseCase` (6)<br>`RoleCreationRequestUseCase` (4) | UC-37 ~ UC-44 | 待审查 | - | 跨聚合审批与角色创建 |
| 第二批 | `auth` | `SessionUseCase` (4)<br>`PermissionCheckUseCase` (6)<br>`ReactivePermissionCheckUseCase` (3) | UC-01 ~ UC-05、UC-34、UC-35（UC-06 为 JWKS 端点） | 待审查 | - | 登录、同步/响应式鉴权 |
| 第二批 | `constraint` | `ConstraintUseCase` (5) | UC-45 ~ UC-49 | 待审查 | - | 基数 / 互斥 / 共现全局约束 |
| 第三批 | `user` | `UserUseCase` (4)<br>`UserAuthorizationUseCase` (2)<br>`IdentityDirectoryUseCase` (3) | UC-07 ~ UC-09、UC-12 ~ UC-15、UC-31 ~ UC-33（UC-16 在 `lifecycle`） | 待审查 | - | 组织用户、批量授权、统一身份目录 |
| 第三批 | `department` | `DepartmentUseCase` (3) | UC-10、UC-11 | 待审查 | - | 部门树防环与管理范围 |
| 第四批 | `lifecycle` | `ResourceLifecycleUseCase` (4) | UC-16、UC-19、UC-22、UC-29 | 待审查 | - | 跨聚合删除与角色启停 |
| 第四批 | `permission` | `AuthorizationQueryUseCase` (1)<br>`PermissionCatalogUseCase` (1) | UC-31、UC-36 | 待审查 | - | 授权详情与权限目录 |
| 第四批 | `api` | `ApiUseCase` (4) | UC-23 ~ UC-25 | 待审查 | - | 应用 API 登记与解除关联 |
| 第四批 | `audit` | `OperationLogUseCase` (1)<br>`OperationLogQueryUseCase` (1) | UC-50（及全局失败审计） | 待审查 | - | 操作日志查询与失败审计 |

---

## 二、每模块固定 5 步审查清单

1. **入口与用例对齐**：核对 UseCase 方法与 UC-xx 需求，横向对比 `Structured*Service` / `Ddd*Service` / `FullPower*Service` 流程落点。
2. **DDD 深度查**：应用服务是否零业务计算泄漏；核心实体是否充血；`infrastructure/ddd` 适配器是否只做数据转换与约束翻译。
3. **FullPower 深度查**：`FullPower*Service` 是否极薄（仅事务与转发）；`*CatalogService` 是否零业务判断、零互相嵌套；领域对象是否真正承担业务+落库+审计；`*Dependencies` 是否最小化。
4. **DDD vs FullPower 模型对照**：同名实体字段、业务方法与职责是否一致，核心区别是否仅在于持久化协调者不同。
5. **三方行为一致性**：错误码（400/403/404/409）、中文提示、并发锁顺序、审计文案、边界计算（如停用级联）是否三套完全一致。

---

## 三、逐模块审查记录

### 模块 1：`app`（应用与权限树管理）

- **审查日期**：2026-12-14
- **涉及代码**：
  - 契约：`service/port/app/ApplicationUseCase.java`（7 个方法）
  - Structured：`service/structured/app/StructuredApplicationService.java`（381 行）
  - DDD：`service/ddd/application/app/DddApplicationService.java`（333 行）、`BusinessApplication`、`PermissionDefinition`、`BusinessApplicationData`、`PermissionData`
  - FullPower：`service/fullpower/application/app/FullPowerApplicationService.java`（84 行）、`ApplicationCatalogService`（106 行）、`BusinessApplication`、`PermissionDefinition`、`ApplicationDependencies`、`JpaApplicationRepository`
- **用例对照（7 个方法 ↔ UC-17/18/20/21）**：
  - `list` → UC-17 查询应用
  - `create` + `update` → UC-18 新增、修改或启停应用（已将原 `rename` 与 `ApplicationRenameDTO` 统一更名为 `update` 与 `ApplicationUpdateDTO`）
  - `permissionTree` + `getPermission` → UC-20 查看应用权限树及权限详情
  - `createPermission` + `updatePermission` → UC-21 新增、修改或启停权限
  - （UC-19 删除应用、UC-22 删除权限归属 `lifecycle` 模块 `ResourceLifecycleUseCase`）
- **审查发现的问题（已全部修复）**：
  - [x] **P1（DDD 功能缺陷）**：`DddApplicationService.permissionTree` 已改为传入真实 `status` 和 `available`（`PermissionRefResult` 5 参、`MenuNodeResult` 6 参）。
  - [x] **P1（DDD 功能缺陷 + 领域规则缺失）**：DDD `PermissionDefinition` 已补齐 `available(boolean applicationActive, Collection<PermissionDefinition> entries)`，正确判断应用、自身及上级菜单停用状态；`DddApplicationService.result(...)` 已统一调用。
  - [x] **P1（DDD 行为不一致）**：`DddApplicationService.rename` 已改为独立判断 `if (statusChanged)` 与 `if (renamed)`，同时改名和改状态时记录 2 条审计日志，与 Structured / FullPower 一致。
  - [x] **P2（DDD 规则位置 & 审计文案对齐）**：空 PATCH 校验已收进 DDD `PermissionDefinition.requireEditable(...)`，权限状态日志文案已统一为 `"状态改为 " + status.name()`。
  - [x] **P2（FullPower Service 风格统一）**：`FullPowerApplicationService` 全部 7 个方法入口统一调用 `BusinessApplication.requireManagement(actor)`；`BusinessApplication.updatePermission` 改为内部加载并刷新 `entries`，删除无用的 `ApplicationCatalogService.permissions(long)`。
  - [x] **P2（命名名副其实）**：将 `ApplicationRenameDTO` 重命名为 `ApplicationUpdateDTO`，将 Controller、`ApplicationUseCase` 及三套实现中的 `rename(...)` 统一更名为 `update(...)`（保留 DDD 领域方法 `BusinessApplication.rename(String)` 专司改名），HTTP 路由与 JSON 契约保持不变。
  - [x] **P1（`createPermission` 并发加锁对齐）**：Structured 与 DDD 的 `createPermission` 均补齐变更锁（`lockForChange` / `lockChanges`），消除权限中心并发授权总管理员时的角色签名竞态。
  - [x] **P1（多字段 `update` / `updatePermission` 校验与审计顺序对齐）**：Structured 调整为先保存/校验 API 与编码唯一再校验状态约束，`"修改应用状态"` 日志目标名统一为更新后名称；DDD 的 `updatePermission` 明细顺序与 Structured / FullPower 统一为「状态 → API → 名称 → 标识」。
  - [x] **P2（FullPower 重复鉴权与依赖重绑）**：删除 `BusinessApplication.register` 重复的 `requireTotalAdmin()`，并为 `BusinessApplication` / `PermissionDefinition` 的 `register`、`update` 返回值重新 `.attach(dependencies)`。
  - [x] **P2（DDD 消除多余持久化）**：`DddApplicationService.createPermission` 在 `apiIds` 为空时不再二次 `save`；`updatePermission` 在 `changes.isEmpty()` 时直接返回不再无条件 `save`。
- **逐方法人工眼看核验**：
  - [x] **`list`（UC-17 查询应用 · 只读分页用例）—— 已通过**：
    - 三套行为完全一致：只读事务、总管理员权限守卫、按 `id` 升序分页（对外 1 基页码）、统一输出 `PageResult<ApplicationResult>`；
    - 三套架构分层差异清晰到位：
      - `Structured`：`StructuredApplicationService.list` 直调 JPA `ApplicationMapper` + `PageRequest` / `Sort` / Spring `Page`，Service 自行映射为 `PageResult<ApplicationResult>`；
      - `DDD`：`DddApplicationService.list` 通过领域仓储接口 `BusinessApplicationRepository.findPage` 屏蔽 JPA 分页细节（由 `BusinessApplicationData` 适配），拿到 `DomainPage<BusinessApplication>` 后在应用层翻译为 `PageResult<ApplicationResult>`；
      - `FullPower`：`FullPowerApplicationService.list` 仅保留只读事务与 2 行转发——权限守卫归领域类 `BusinessApplication.requireManagement(actor)`，集合分页查询与 `toResult` 翻译交 `ApplicationCatalogService.list(query)`（底层走 `ApplicationRepository` / `JpaApplicationRepository`），Service 本身不碰仓储也不做字段映射。
  - [ ] `create` / `update`（UC-18）
  - [ ] `permissionTree` / `getPermission`（UC-20）
  - [ ] `createPermission` / `updatePermission`（UC-21）
- **审查结论**：两轮审查发现的 10 项问题已全部修复且内部全量回归通过（590 项）；`list`（UC-17）已完成人工核验通过，其余 6 个方法待你继续逐一核验后将本模块整体标为 `已通过`。
