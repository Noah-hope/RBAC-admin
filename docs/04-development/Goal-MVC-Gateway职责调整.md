# Goal｜调整 RBAC2 MVC 的 DDD 与 FullPower Gateway 职责

请直接完成以下重构，同步修改项目编码 skill 和相关测试，运行 MVC 测试并审查最终调用链。请在本次任务中完成实现与验证，不要只给方案。未经我明确要求，不提交、不推送。

## 最高优先级目标

**本次抽取只服务于架构职责的表达。允许重复代码，允许重构后代码行数增加。不要用减少代码行数、消除重复、减少依赖数量或让两套实现看起来一致作为抽取理由。**

我们的课程项目需要用相同业务规则、相同核心领域概念，对比 Structured、DDD、FullPower 三种实现。评审时要能从代码和顺序图清楚看出，谁取得数据、谁编排业务、谁判断规则、谁发起持久化。保留已有设计中合理的部分，也要纠正已确认过但职责不合适的设计。

## 一、先核实项目和老师的实现

1. 阅读项目根目录的 `AGENTS.md`、`.agents/skills/rbac-code-conventions/SKILL.md` 和相关审查清单。核对当前工作区已有改动，保留其他人和其他会话的工作。仅在本任务范围内编辑。
2. 对照 `docs/01-requirements` 的现行需求、用例文档和 `docs/03-api` 的 API 契约，确认引用判断、授权约束、权限目录和登录的业务语义。
3. 只读参考老师的课程管理项目 `D:/NoahProject/course-project-mgt/backend/src/main/java/cn/edu/xmu/projectmgt`。重点阅读以下调用链。
   - `service/port/teachingclass/TeachingClassUsageGateway` 和 `infrastructure/persistence/gateway/shared/JpaTeachingClassUsageGateway`，查看跨聚合引用如何查询。
   - `DddTeachingClassService` 与 `TeachingClassDependencies`、`TeachingClass`，对比同一端口在两种架构中由谁调用。
   - `DddCourseService`，确认 DDD 应用服务如何直接协调多个领域仓储。
   - `TeacherCourseReadGateway`、`JpaTeacherCourseReadGateway` 和 `DddTeacherCourseService`，理解独立的跨聚合读取能力。借鉴职责划分，遵守本项目对领域类型的隔离要求。
4. 以当前 `rbac2-MVC` 源码为准，核对 DDD 的 8 个 Repository、对应 Adapter、10 个 ApplicationService，以及 FullPower 现有的 5 个 Gateway、相关 CatalogService 和 Dependencies。追踪实际调用方和数据归属，再实施下述迁移。若源码已有等价设计，保留正确部分，避免重复创建。

## 二、必须保留的架构边界

| 职责 | DDD | FullPower |
|---|---|---|
| 用例入口和事务 | ApplicationService | ApplicationService |
| 加载入口对象 | ApplicationService 直接使用本套 Repository | CatalogService 加载对象并装配 Dependencies |
| 跨聚合引用查询 | ApplicationService 直接调用 Gateway，向领域对象提供事实 | 领域对象通过 Dependencies 调用 Gateway |
| 业务判断 | 聚合、领域模型或领域服务 | 聚合、领域模型或领域服务 |
| 协调业务步骤和发起保存 | ApplicationService | 已装配的领域对象 |

- DDD 保持直接编排，允许一个 ApplicationService 调用多个 Repository、Gateway 和领域对象。不要引入 FullPower 式的 CatalogService、Dependencies，或把用例流程藏进通用辅助类、Facade、Manager、Checker、Gateway。
- FullPower 保持现有装配方式。ApplicationService 不直接持有、构造或传递 Dependencies，不直接访问 Repository、Gateway。保持已有对象通过实例方法修改、启停和删除的方式。
- 三套 Service 实现相互隔离。跨实现只共用 `service.port` 中的中立接口和数据契约。允许共享无业务决策的基础设施查询实现。禁止跨架构引用具体领域对象、仓储、应用服务或业务实现类，禁止新增 `service.common` 统一编排业务。
- Repository 负责加载、恢复、保存和删除本聚合，也可按外部 ID 筛选本聚合。使用了多张表、方法带有其他聚合 ID、查询出现在多个用例中，这些现象单独都不足以证明应抽取 Gateway。
- Gateway 提供有明确业务含义的数据访问能力。不要让 Gateway 判断能否删除、决定授权结果、执行约束策略、编排写操作、代替领域模型或直接返回整个用例的 Result。

## 三、迁移四个跨聚合引用查询端口

沿用 FullPower 现有四个 UsageGateway 的语义，将接口迁移到对应业务模块的共享端口包。DDD 和 FullPower 使用同一份中立契约，直接迁移原有无业务逻辑的 JPA 实现至 `infrastructure.persistence.gateway.shared`，沿用原有 `JpaXxxUsageGateway` 类名。不要再复制四套等价查询，不保留旧包下的转发接口或兼容壳。

| 目标接口 | 方法均返回 boolean | 对应 DDD 入口 |
|---|---|---|
| `service.port.department.DepartmentUsageGateway` | `hasUsers(Long departmentId)` | `DddDepartmentApplicationService.deleteDepartment` |
| `service.port.app.ApplicationUsageGateway` | `hasPermissions(Long applicationId)`、`hasApis(Long applicationId)` | `DddBusinessApplicationService.deleteApplication` |
| `service.port.role.RoleUsageGateway` | `hasUsers(Long roleId)`、`isReferencedByRule(Long roleId)` | `DddRoleApplicationService.deleteRole` |
| `service.port.permission.PermissionUsageGateway` | `hasRoles(Long permissionId)`、`hasApis(Long permissionId)`、`isReferencedByRule(Long permissionId)` | `DddPermissionApplicationService.deletePermission` |

由 JPA 实现查询真实引用。角色只查 UR，权限只查 RP。角色 ID 和权限 ID 相同也不能串用。停用的约束规则仍然构成引用，保留其他引用查询原有的状态口径。领域对象继续根据这些事实和自身状态决定能否删除。

同步更新 FullPower 的导入、装配和测试，保留原调用者及业务流程。DDD 直接注入上述共享端口，调整对应 Repository 和 Adapter，清理迁移后无用的依赖、查询和导入。

| DDD Repository | 迁移或清理 | 应保留的职责 |
|---|---|---|
| `DepartmentRepository` | 移出 `hasUsers` | 部门加载、保存、删除，部门树仍由领域模型处理 |
| `BusinessApplicationRepository` | 移出 `hasPermissions`、`hasApis` | 应用查询、按编码查找和持久化 |
| `RoleRepository` | 移出 `hasUsers` | `hasChildren`、角色继承、直接权限的恢复与持久化 |
| `PermissionRepository` | 移出 `hasRoles`、`hasApis` | `hasButtons`、应用内权限查询及持久化 |
| `AuthorizationRuleRepository` | 两个删除调用迁移后，确认无其他调用再移除 `references` | 规则及成员的恢复与持久化，保留底层 JPA 的 `existsReference` |
| `ApiRepository` | 保持 | 包括 `findByPermissionId`，修改权限关联时仍需加载 API 对象并调用其行为 |
| `UserRepository` | 保持 | 包括 `findByDepartmentIds` 和用户直接角色关系 |
| `LoginSessionRepository` | 保持 | 包括 `deleteByUserId`、`deleteByApplicationId`，它们操作的是会话 |

**用删除角色验证职责。** DDD 的应用服务加载角色，向 RoleUsageGateway 查询用户和 UR 规则引用，向 RoleRepository 查询子角色，将事实交给 `Role.requireDeletable(...)`，通过后由应用服务调用仓储删除。FullPower 的应用服务通过 Catalog 加载角色，调用角色实例的删除方法，角色通过 Dependencies 取得相应事实并发起删除。两条链都应能从源码直接追踪。禁止引入 `gateway.canDeleteRole()` 或 `gateway.deleteRole()`。

## 四、单独设计 DDD 的完整权限目录读取端口

完整权限目录表达一个独立的数据需求，需要同时获得权限配置和应用状态。抽取依据是该数据需求有明确边界，加载后的业务含义由 PermissionCatalog 负责。即使只出现一个调用点，也按这个标准判断。

- 新增 `service.ddd.domain.gateway.PermissionCatalogGateway`，定义 `PermissionCatalog loadAll()`，返回 DDD 自己的 `PermissionCatalog`。
- 新增 `infrastructure.persistence.gateway.ddd.JpaPermissionCatalogGateway`，使用 DDD 的 `PermissionRepository` 和 `BusinessApplicationRepository`，通过现有 `PermissionCatalog.forApplications(...)` 构建完整目录。保留停用配置，继续让领域模型判断有效性、菜单依赖等规则。
- 保留 FullPower 自己的 `PermissionCatalogGateway`、实现和领域类型。两套目录端口分别引用本套领域对象，不放进 `service.port`。不要为了统一接口引入泛型基类、共享领域模型或中间 DTO。检查同名 Spring Bean 的注册，沿用工程已有的显式命名风格，避免冲突。
- DDD 应用服务直接调用目录 Gateway。保留原有事务边界和查询时机，尤其是保存状态后基于最终状态进行的约束校验。禁止用预先加载的旧目录替代变更后的目录。

逐项核对以下完整目录加载位置，仅替换数据准备步骤，保留各用例的领域行为和调用顺序。

| DDD ApplicationService | 完整目录加载位置 |
|---|---|
| `DddBusinessApplicationService` | `changeApplicationStatus` |
| `DddPermissionApplicationService` | `checkRolePermissions` |
| `DddApiApplicationService` | `configureAndSave` |
| `DddRoleApplicationService` | `changeRoleStatus`、`configureAndSave` |
| `DddConstraintApplicationService` | `saveRule`、`checkAssignments` 的 RP 分支 |
| `DddSessionApplicationService` | `login` |

以下路径保持现有直接编排，避免扩大 Gateway 的职责。

- `DddUserApplicationService` 的部门范围、单个及批量角色分配、授权详情和访问预览。保留候选状态合并、约束校验及保存顺序。
- `DddRoleApplicationService.getRoleAuthorization` 与用户授权详情已加载应用信息用于映射，允许直接复用这些数据构造目录，保留权限去重和全部有效来源路径。
- `DddPermissionCheckApplicationService` 的当前应用、指定权限和菜单查询，继续按原范围读取。不要统一替换成 `loadAll()`。
- `DddIdentityDirectoryApplicationService` 的部门和用户查询，保留部门不存在与用户列表为空的语义区别。
- 权限与 API 关联变更、会话认证和注销继续由应用服务协调。保留 DepartmentTree、RoleHierarchy、PermissionCatalog、AuthorizationConstraints 和约束策略原有职责。

## 五、修改范围与验证

1. 限定在 `rbac2-MVC` 的相关 DDD 代码、共享端口、基础设施、FullPower 必要的迁移装配、相关测试，以及项目编码 skill 和对应审查清单。同步纠正旧规范中“五个端口全部专属 FullPower”的表述，写清四个共享引用查询端口与两套独立目录端口的边界。明确禁止单纯为减少行数而抽取。
2. 保持 Structured、WebFlux、前端、Controller、对外 API、UseCase 签名、业务规则、数据库结构和设计图不变。不要改动老师的项目、`AGENTS.md` 或无关文件。不要借机进行性能优化、并发改造或全项目格式化。
3. 更新受影响的单元、应用服务、持久化与架构边界测试。优先验证可观察行为和实际依赖方向，不以类的数量、源码行数、私有方法名或字符串匹配作为架构验收依据。不要通过删测试、弱化断言、放开跨架构依赖来换取通过。
4. 覆盖四类删除的存在引用、解除引用、同 ID 的 UR/RP 隔离、停用规则仍被引用、部门树和同类层级限制。验证两套权限目录的领域类型隔离、停用项的保留与有效性判断、状态变更后的约束校验和失败回滚。检查三套 MVC 策略的 Spring 装配及原有登录、授权行为。
5. 按项目现有构建方式运行相关测试和 MVC 全量测试。处理本次改动引入的失败并复验。遇到环境阻塞，说明具体原因、已完成的验证和仍未验证的部分，不将未运行的项目标成通过。
6. 最后审查实际 diff 和调用链，核对无旧包残留、无重复 Bean、无业务逻辑迁入 Gateway、无跨架构实现依赖、无无关改动。

## 六、完成后向我汇报

- 用表格列出每个 Gateway 的接口位置、实现位置、调用者、迁移依据，以及哪些能力继续留在 Repository。
- 分别列出「删除角色」和「加载完整权限目录」在 DDD、FullPower 中的实际调用链，使用修改后的类名、方法名和文件链接，方便后续绘制顺序图。
- 说明哪些重复代码是有意保留的，它们体现了什么职责。列出实际执行的测试命令、结果、未验证项和偏离上述设计的地方。

**最终验收以架构职责清晰、业务行为一致、两套实现可独立对比为准。任何只带来代码缩短、却让调用者或业务决策归属更难辨认的抽取，都不要做。**
