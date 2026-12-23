# RBAC2 统一权限管理系统 · 后端测试用例设计

> 版本：1.2（双工程验收）\
> 日期：2026-12-21\
> 范围：权限管理工程（MVC）和高频查询与鉴权工程（WebFlux）的业务单元测试、接口测试及集成测试。第 21～23 节同时记录前端测试和集群联调安排。\
> 依据：[需求规格说明书](../01-requirements/需求规格说明书.md)、[需求说明（通俗版）](../01-requirements/需求说明（通俗版）.md)、[RBAC2 用例与 UseCase 清单](../01-requirements/RBAC2用例文档.md)、[双工程 OpenAPI](../03-api/RBAC2-双工程.openapi.yaml)。

## 目录

- [1. 文档目标](#1-文档目标)
- [2. 测试层级与标识](#2-测试层级与标识)
  - [2.1 业务单元测试](#21-业务单元测试)
  - [2.2 接口测试与策略扩展测试](#22-接口测试与策略扩展测试)
- [3. 通用等价类设计](#3-通用等价类设计)
- [4. 公共 API、安全和架构测试](#4-公共-api安全和架构测试)
- [5. R1 登录与会话](#5-r1-登录与会话)
- [6. R2 高频查询与鉴权](#6-r2-高频查询与鉴权)
- [7. R3 接入应用身份目录](#7-r3-接入应用身份目录)
- [8. R4 部门组织](#8-r4-部门组织)
- [9. R5 用户管理、授权与本人权限](#9-r5-用户管理授权与本人权限)
- [10. R6 角色管理与继承](#10-r6-角色管理与继承)
- [11. R7 接入应用](#11-r7-接入应用)
- [12. R8 菜单与按钮权限](#12-r8-菜单与按钮权限)
- [13. R9 应用 API](#13-r9-应用-api)
- [14. R10 授权约束管理](#14-r10-授权约束管理)
- [15. R11 数据安全与完整性](#15-r11-数据安全与完整性)
- [16. R12 Redis 读缓存](#16-r12-redis-读缓存)
- [17. R13 MongoDB 操作日志](#17-r13-mongodb-操作日志)
- [18. R14 MVC 三种实现的一致性](#18-r14-mvc-三种实现的一致性)
- [19. R15 MVC 与 WebFlux 双工程一致性](#19-r15-mvc-与-webflux-双工程一致性)
- [20. R16 架构约束与开闭原则](#20-r16-架构约束与开闭原则)
- [21. 需求追踪矩阵](#21-需求追踪矩阵)
  - [21.1 按需求编号查找](#211-按需求编号查找)
  - [21.2 按后端测试组统计](#212-按后端测试组统计)
- [22. 集群联调阶段的验收安排](#22-集群联调阶段的验收安排)
- [23. 运行与结果](#23-运行与结果)
  - [23.1 单独运行业务单元测试](#231-单独运行业务单元测试)
  - [23.2 后端全量回归](#232-后端全量回归)
  - [23.3 前端测试](#233-前端测试)
  - [23.5 约束冲突提示的本地回归](#235-约束冲突提示的本地回归)

## 1. 文档目标

按需求逐项设计后端测试用例。各组先说明测试目标，再列出有效等价类、无效等价类、边界值和异常场景。涉及权限或数据变更时，写明操作身份、业务状态及操作后应改变或保留的数据。

本文用 R1～R10 标识业务用例组，R11～R16 标识技术与架构要求。R13 同时覆盖接入应用的日志接口。[第 21 节](#21-需求追踪矩阵)按正式需求编号列出关联用例和可直接运行的单元测试。例如，ORG-04 对应 R4f，删除根部门由 BE-R4f-02 验证，自动化列可直接打开 [`OrganizationBusinessTest.departmentDeletion`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129)。模块内按功能分节，子编号依次追加 a、b、c。公共用例使用 `BE-COM-序号`，业务与技术用例使用 `BE-测试组编号-序号`，序号从 01 开始。

## 2. 测试层级与标识

| 标识 | 测试层级 | 说明 |
|---|---|---|
| D | 领域单元测试 | 直接调用领域对象或策略，检查返回值、对象状态、权限来源及业务异常 |
| U | 服务单元测试 | 单独调用业务服务，模拟仓储等外部依赖，核对结果和写入行为 |
| A | HTTP 契约测试 | 请求参数、响应结构、状态码与业务错误码 |
| R | 仓储与数据库测试 | JPA、R2DBC、数据库约束、事务一致性 |
| S | 安全测试 | 身份认证、操作权限、应用隔离、部门管理范围 |
| I | 基础设施集成测试 | 会话存储、Redis、MongoDB、数据保护 |
| N | 架构与非功能测试 | 工程依赖、分层边界、开闭原则 |

同一用例可由多个层级共同验证。例如，`D/A` 表示既有领域单元测试，也有 HTTP 契约测试。自动化列中的“单元”链接指向独立执行的测试方法，“接口”链接指向通过 MockMvc 或 WebTestClient 发起请求的测试方法。用例标注“部分”时，尚未验证的内容见[第 22 节](#22-集群联调阶段的验收安排)。

### 2.1 业务单元测试

业务单元测试用 JUnit 5 直接调用业务方法，不启动 Spring 容器，也不连接数据库、Redis 或 MongoDB。需要读取其他对象时，测试提供固定数据或用 Mockito 模拟仓储。密码比对和令牌签发也可用模拟对象代替。规则判断由被测业务代码完成。

下表按业务列出测试文件。第 4～20 节按用例列出等价类、输入、预期结果和方法链接。单元测试核对业务结论，例如拒绝原因、受影响的用户和实际保留的角色。HTTP 状态码、响应内容及事务结束后的数据由对应的接口测试核对。

| 测试代码 | 实现 | 测试内容 |
|---|---|---|
| [`LoginBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java) | MVC · DDD | 区分密码错误与无登录资格。核对同名权限的应用归属、撤销登录资格后原会话的操作权限、最后一个授权来源及单会话注销。 |
| [`AccessBusinessTest`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java) | WebFlux · FullPower | 比较会话到期前后、用户及应用启停前后的认证结果。检查菜单与按钮的继承来源、API 清单和单项鉴权是否一致。 |
| [`OrganizationBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java) | MVC · DDD、Structured | 检查部门迁移与删除、用户管理范围、跨部门调动和角色替换。批量授权时核对实际变更的用户，检查越界请求是否写入数据。 |
| [`RoleBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java) | MVC · DDD | 构造自环、多级继承和菱形继承，核对有效角色、权限去重和每条来源路径。区分管理者与本人能看到的失效配置。 |
| [`CatalogBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java) | MVC · FullPower | 检查登录按钮、菜单归属、接口唯一性、关联替换和组合筛选。逐项解除引用，判断应用、权限或接口何时可删除。 |
| [`ConstraintBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java) | MVC · Structured、DDD、FullPower | 用同一组输入比较三套实现。基数检查零名额、满额和超额，互斥检查同组生效项数，共现检查每一项前置条件。 |
| [`AuthorizationBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java) | MVC · DDD、FullPower | 先计算继承后的有效角色，再检查互斥与共现。整批操作按最终分配校验，冲突时核对违规规则和模拟仓储中保留的授权。 |
| [`StatusBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java) | MVC · DDD | 恢复用户或应用前，检查候选状态是否违反基数或互斥规则。比较停用对象和解除直接授权对名额占用的影响。 |

以 RP-01 为例，某权限的直接授权上限为 2。分别让 1、2、3 个角色直接持有，再各增加一个仅通过继承取得权限的角色。前两组允许，第三组拒绝。打开 [`ConstraintBusinessTest.cardinality`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56) 可查看三套实现的断言，参数表在同一文件的 `cardinalityCases` 中。对应的接口用例 BE-R10-11 还会检查创建规则后返回的占用名单，以及拒绝后原授权是否保留。

### 2.2 接口测试与策略扩展测试

| 执行入口 | 测试编排 |
|---|---|
| [Structured](../../rbac2-MVC/src/test/java/com/rbac2/unified/StructuredTest.java)、[DDD](../../rbac2-MVC/src/test/java/com/rbac2/unified/DddTest.java)、[FullPower](../../rbac2-MVC/src/test/java/com/rbac2/unified/FullPowerTest.java) | 每套实现各用一个隔离的 H2 内存库。共享同一批 MockMvc 场景，执行正常请求、边界输入、拒绝操作和写后复查。 |
| [MVC 测试环境](../../rbac2-MVC/src/test/java/com/rbac2/unified/MvcContract.java) | 每条测试方法执行前重建测试数据，复用 V2 初始权限与正式管理员初始化流程。每个请求独立提交事务，随后检查缓存是否失效。 |
| [策略扩展](../../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java) | 以额外的策略标识验证三套实现能调用外部注入的策略。 |
| [WebFlux](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java) | 通过 WebTestClient 请求真实函数式路由，使用 StepVerifier 准备 H2 R2DBC 数据。测试跨应用隔离、会话、缓存和签名异常。 |

下文从测试数据、请求和预期结果描述每条用例。操作返回 204 时要求响应体为空。涉及权限变更时使用原会话重新访问，涉及拒绝写入时复查原有业务状态。

## 3. 通用等价类设计

| 输入类型 | 有效等价类 | 无效等价类 | 边界值 |
|---|---|---|---|
| 资源编号 | 存在的正整数 | 非数字、非正数、资源不存在 | -1、0、1、未分配的正整数 |
| 分页 | 页码为正整数，每页 1～100 条 | 页码或每页条数小于 1，每页条数超过 100 | 每页 0、1、100、101 条。21 条记录按默认每页 20 条查询第 1、2、3 页 |
| 字段长度 | 在允许长度内且符合格式。角色描述可为空串 | 必填字段为空、全空白，或字段超长、格式错误 | 上限为 L 时取 0、1、L−1、L、L+1。名称、标识、路径和日志摘要分别测试 |
| 关键字 | 省略或输入 1～128 个字符 | 接口收到空串或超过 128 个字符 | 页面分别检查 100/101 和 128/129。接口另查 1、100、101、127、128、129 |
| 会话 | 在目标应用已登录，尚未到期 | 未登录、已注销、已到期、应用不匹配 | 到期前 1 毫秒、到期时、到期后 1 毫秒，注销及应用停用前后 |
| 基数上限 N | 0～2147483647 的整数 | 负数、超过整数上界 | −1、0、1、2147483646、2147483647、2147483648 |
| 基数占用 | 授权后的占用量不超过 N | 授权后超限，或启用规则时已有授权超限 | N 为 0 时增加首名持有者。N 为 2 时分别有 1、2、3 名持有者 |
| 互斥与共现 | 互斥组至多命中一项。依赖项生效时具备全部前置项 | 同组两项同时生效，或缺少任一前置项 | 互斥命中 0、1、2 项。设置两项前置条件，分别检查未授予依赖项、缺一项和全部满足 |

## 4. 公共 API、安全和架构测试

从空库初始化管理员，检查已有用户时的处理。对管理接口验证身份、参数、资源存在性和重复启停的结果。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-COM-01 请求认证 | S/A | 对管理资源不带凭据，或提交无效凭据 | 401，响应包含错误码 | [`BoundaryCases.missingAuthentication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L52) |
| BE-COM-02 请求边界 | A | 主键为 0、负数、非数字，分页参数越界或缺失必填值 | 400，拒绝业务操作 | [`BoundaryCases.badInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110) |
| BE-COM-03 资源不存在 | A | 合法正整数指向不存在的资源 | 404 NOT_FOUND | [`BoundaryCases.missingResource`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L148) |
| BE-COM-04 管理员初始化 | S/A/R | 空库初始化后将 `admin` 改名并撤去用户管理权限，再执行初始化 | 初始账号位于根部门，拥有全部初始权限。再次初始化仍只有原账号，改名及撤权均保留，原会话查询用户列表返回 403 | [`BoundaryCases.administratorBootstrap`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L209) |
| BE-COM-05 重复启停 | A/R | 对新建的用户、应用、权限、角色、约束各停用两次，编辑后再启用两次 | 初始启用，两次停用及编辑后均为 `DISABLED`，两次启用后均为 `ACTIVE` | [`BoundaryCases.repeatedStatus`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L234) |
| BE-COM-06 权限名和约束名 | A/R | 以 1 个字符新增，改为 23、24 个字符。以空串、24 个空格、25 个字符分别新增和修改 | 合法名称完整保存。其余请求返回 400，未新增记录，原名称不变 | [`BoundaryCases.nameBounds`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L15) |

## 5. R1 登录与会话

检查账号密码、目标应用数量、会话到期时刻与注销范围。以会话记录和后续请求共同判断结果。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R1-01 会话隔离 | D/S/A | 同一账号登录两次，注销第一条会话 | 首个令牌失效，另一个仍可读取身份 | 单元 [`LoginBusinessTest.logoutIsSessionSpecific`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L147)<br>接口 [`SessionCases.logoutRevokesOnlyCurrentSession`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L18) |
| BE-R1-02 登录失败 | D/S/A | 分别使用错误密码、错误密码且目标应用已停用、目标应用数量为 0 或 2 的请求 | 密码错误优先返回未认证错误，不签发令牌。接口对密码错误返回 401，对目标数量错误返回 400，均不新增会话 | 单元 [`LoginBusinessTest.credentialsFirst`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L50)<br>接口 [`SessionCases.rejectLogin`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L29) |
| BE-R1-03 会话到期 | D/S/A | 同一会话分别在到期前 1 毫秒、到期时、到期后 1 毫秒校验。MVC 通过 `/auth/me` 复查 | 仅到期前可通过认证。WebFlux 其余两次返回 `UNAUTHENTICATED`，MVC 分别返回 200、401、401，拒绝时不含权限清单 | 单元 [`AccessBusinessTest.sessionExpiry`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L50)<br>接口 [`SessionCases.sessionExpiry`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L103) |

## 6. R2 高频查询与鉴权

在两个工程分别验证四个高频接口。命中任一有效关联权限即可调用接口，跨应用权限不计入。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R2-01 当前身份 | S/A | 使用有效会话读取本人资料 | 返回账号、姓名及有效权限，不返回手机号、密码 | [`SessionCases.identity`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L44)、[`HighFrequencyTest.identity`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L124) |
| BE-R2-02 单项权限 | D/S/A | 比较同一起始角色通过两个父角色取得菜单和按钮、两个直接角色各有一项。另查已授予及未授予的权限 | 前者菜单和按钮均生效，后者只有菜单生效。单项检查按有效权限分别返回 `true`、`false` | 单元 [`AccessBusinessTest.menuDependency`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L98)<br>接口 [`SessionCases.permissionDecision`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L55)、[`HighFrequencyTest.permissionDecision`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L137) |
| BE-R2-03 接口鉴权 | U/S/A | 接口分别关联两项有效权限、一项有效和一项无效权限、仅无效权限或无关联。另查未登记接口 | 前两项在清单中各出现一次，按标识排序，单项均允许。其余均不列出，单项拒绝 | 单元 [`AccessBusinessTest.apiDecision`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L113)<br>接口 [`SessionCases.apiDecision`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L63)、[`HighFrequencyTest.apiDecision`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L149) |
| BE-R2-04 标识边界 | A | 权限长度 96、97，接口长度 128、129，含非法字符 | 临界合法值可查询，超长或非法值返回 400 | [`SessionCases.identifierBounds`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L73)、[`HighFrequencyTest.identifierBounds`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L162) |

## 7. R3 接入应用身份目录

区分直属成员和下级成员，核对按统一用户编号查询的身份资料。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R3-01 直属目录 | S/A | 部门带子部门，两级各有一名用户 | 直属名单排除下级，用户 ID 可查到正确姓名和账号 | [`SessionCases.directory`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L85) |

## 8. R4 部门组织

验证部门树完整性、根部门唯一性、上下级关系、管理范围变化和删除条件。

范围为 MVC 的 `DepartmentUseCase`，接口前缀为 `/api/v1/departments`。除鉴权用例外，调用者持有权限中心有效会话和对应操作权限。按 `id` 核对节点，按 `parentId` 还原层级，不限定返回顺序。

### R4 公共校验

同一行列出的接口和输入分别验证，每次只改变一个条件。失败响应符合 `Problem`，写入失败后原数据不变。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R4-01 未认证 | S/A | 五个接口分别使用无令牌、已注销令牌 | 401 `UNAUTHENTICATED` | [`BoundaryCases.missingAuthentication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L52) |
| BE-R4-02 会话所属应用错误 | S/A | 持其他接入应用的有效令牌调用五个接口 | 拒绝访问，不返回部门数据 | [`BoundaryCases.otherApplication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L96) |
| BE-R4-03 无操作权限 | S/A | 五个接口分别使用未持有该接口任一有效关联权限的账号 | 403 `FORBIDDEN` | [`BoundaryCases.leastPrivilege`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L167) |
| BE-R4-04 部门编号非法 | A | 详情、修改、删除的 `departmentId` 为 0、-1、`abc` 或超出 int64 上限 | 400 `INVALID_INPUT` | [`BoundaryCases.badInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110) |
| BE-R4-05 请求体不完整 | A | 新增、修改时缺请求体、缺 `name` 或缺 `parentId` | 400 `INVALID_INPUT` | [`BoundaryCases.badInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110)、[`DepartmentCases.departmentInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L32) |
| BE-R4-06 名称无效 | A | 新增、修改时 `name` 为 null、空串、全空白或 25 个字符 | 400 `INVALID_INPUT` | [`DepartmentCases.departmentInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L32) |
| BE-R4-07 上级编号非法 | A | 新增、修改时 `parentId` 为 0、-1 或非数字字符串 | 400 `INVALID_INPUT` | [`DepartmentCases.departmentInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L32) |
| BE-R4-08 额外字段 | A | 新增、修改时在请求体中额外传入 `id` | 400 `INVALID_INPUT` | [`DepartmentCases.departmentInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L32) |
| BE-R4-09 命中任一关联权限 | S/A | 查询部门树接口关联两项权限，调用者分别只持有第一项或第二项有效权限 | 两次均返回 200 和完整部门树 | [`DepartmentCases.departmentAnyGrant`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L193) |

### R4a 查询部门树

`listDepartments` · `GET /api/v1/departments`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R4a-01 仅有根部门 | A | 系统中只有一个根部门 | 200，平铺数组仅含根节点，`parentId=null` | [`DepartmentCases.departmentTree`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L14) |
| BE-R4a-02 多层多分支 | A | 根下有甲、乙，甲下有丙，丙下有丁 | 200，五个节点各出现一次，只有根的 `parentId` 为空，其余均指向直接上级 | [`DepartmentCases.departmentTree`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L14) |
| BE-R4a-03 非根部门管理者查树 | S/A | 甲、乙同级，调用者属于甲且有查询部门树权限 | 200，返回完整部门树，包含乙及其下级 | [`DepartmentCases.movingScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L156) |

### R4b 查询部门详情

`getDepartment` · `GET /api/v1/departments/{departmentId}`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R4b-01 查询根部门 | A | 根部门 `id=1`，按编号下限查询 | 200，返回根部门的 `id`、`name` 和显式为 null 的 `parentId` | [`DepartmentCases.departmentTree`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L14) |
| BE-R4b-02 查询非根部门 | A | 分别查询中间节点和叶节点 | 200，单个节点的 `id`、`name`、`parentId` 与树中一致 | [`DepartmentCases.departmentTree`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L14) |
| BE-R4b-03 部门不存在 | A | 格式合法但不存在的部门编号 | 404 `NOT_FOUND` | [`BoundaryCases.missingResource`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L148) |

### R4c 新增部门

`createDepartment` · `POST /api/v1/departments`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R4c-01 在根下新增 | A/R | 上级为根部门，名称 1 个字符 | 201，返回新节点及其编号，重新查树时该节点直属根部门 | [`DepartmentCases.departmentTree`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L14) |
| BE-R4c-02 在非根部门下新增 | A/R | 上级为非根部门，名称分别长 23、24 个字符 | 201，名称完整保存，新节点的 `parentId` 为所选部门的编号 | [`DepartmentCases.departmentInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L32) |
| BE-R4c-03 新建第二个根 | D/A | 已有根部门，显式传 `parentId=null` | 拒绝新增，原根仍是唯一根节点 | 单元 [`OrganizationBusinessTest.uniqueRoot`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L65)<br>接口 [`DepartmentCases.uniqueRoot`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L63) |
| BE-R4c-04 上级不存在 | A/R | `parentId` 为不存在的正整数编号 | 404 `NOT_FOUND`，未新增节点 | [`DepartmentCases.departmentCycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L77) |

### R4d 修改部门名称

`updateDepartment` · `PUT /api/v1/departments/{departmentId}`，保留原 `parentId`。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R4d-01 根部门改名 | A/R | 新名称 1 个字符，显式传 `parentId=null` | 200，名称更新，根部门编号和根节点数量不变 | [`DepartmentCases.uniqueRoot`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L63) |
| BE-R4d-02 非根部门改名 | A/R | 部门有下级和直属用户，新名称 24 个字符 | 200，重新查询显示新名称，编号、上下级关系和用户归属不变 | [`DepartmentCases.moveBranch`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L97) |
| BE-R4d-03 修改不存在的部门 | A | 目标编号不存在，上级有效 | 404 `NOT_FOUND`，不新增部门 | [`DepartmentCases.departmentCycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L77) |

### R4e 调整部门上下级关系

`updateDepartment` · `PUT /api/v1/departments/{departmentId}`。甲、乙直属根部门，丙直属甲，丁直属丙。每条用例独立使用这棵树。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R4e-01 调至根部门下 | D/A | 将丁的上级由丙改为根部门 | 200，丁直属根部门，丙不再包含丁 | 单元 [`OrganizationBusinessTest.moveToRoot`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L115)<br>接口 [`DepartmentCases.moveBranch`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L97) |
| BE-R4e-02 整支迁移 | D/A/R | 将丙改名并移至乙下，丙、丁均有直属用户 | 200，丙的新名称和上级同时生效，丁仍直属丙，用户所属部门不变 | 单元 [`OrganizationBusinessTest.moveSubtree`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L99)<br>接口 [`DepartmentCases.moveBranch`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L97) |
| BE-R4e-03 迁移后管理范围变化 | D/S/A | 根、甲、乙的管理者均有用户详情查询权限。将丙移至乙下，前后分别查询丙、丁的直属用户详情 | 迁移前甲返回 200、乙返回 403，迁移后甲返回 403、乙返回 200，根部门管理者始终返回 200 | 单元 [`OrganizationBusinessTest.moveSubtree`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L99)<br>接口 [`DepartmentCases.movingScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L156) |
| BE-R4e-04 上级为自身 | U/A | 甲的 `parentId` 指向甲 | 拒绝修改，甲仍直属根部门 | 单元 [`OrganizationBusinessTest.rejectedMoveKeepsNameAndParent`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L75)<br>接口 [`DepartmentCases.departmentCycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L77) |
| BE-R4e-05 上级为直接下级 | U/A | 将甲移至丙下 | 拒绝修改，丙仍直属甲 | 单元 [`OrganizationBusinessTest.rejectedMoveKeepsNameAndParent`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L75)<br>接口 [`DepartmentCases.departmentCycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L77) |
| BE-R4e-06 上级为间接下级 | U/A/R | 同时修改甲的名称并将甲移至丁下 | 拒绝修改，原名称和整条父子关系均保留 | 单元 [`OrganizationBusinessTest.rejectedMoveKeepsNameAndParent`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L75)<br>接口 [`DepartmentCases.departmentCycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L77) |
| BE-R4e-07 非根部门置顶 | D/A | 将丙的 `parentId` 设为 null | 拒绝修改，丙仍直属甲，根节点仍唯一 | 单元 [`OrganizationBusinessTest.uniqueRoot`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L65)<br>接口 [`DepartmentCases.uniqueRoot`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L63) |
| BE-R4e-08 给根部门设置上级 | D/A | 将根部门移至乙下 | 拒绝修改，根部门的 `parentId` 仍为 null | 单元 [`OrganizationBusinessTest.uniqueRoot`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L65)<br>接口 [`DepartmentCases.uniqueRoot`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L63) |
| BE-R4e-09 新上级不存在 | U/A/R | 将丙移至不存在的部门下 | 404 `NOT_FOUND`，丙仍直属甲 | 单元 [`OrganizationBusinessTest.rejectedMoveKeepsNameAndParent`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L75)<br>接口 [`DepartmentCases.departmentCycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L77) |

### R4f 删除部门

`deleteDepartment` · `DELETE /api/v1/departments/{departmentId}`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R4f-01 删除空部门 | D/A/R | 非根部门，下级数和直属用户数均为 0 | 204，无响应体，树中不再包含该节点，查询详情返回 404 | 单元 [`OrganizationBusinessTest.departmentDeletion`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129)<br>接口 [`DepartmentCases.deleteDepartment`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125) |
| BE-R4f-02 删除根部门 | D/A | 目标为根部门 | 拒绝删除，原根部门保留 | 单元 [`OrganizationBusinessTest.departmentDeletion`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129)<br>接口 [`DepartmentCases.deleteDepartment`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125) |
| BE-R4f-03 仅有一个下级 | D/A/R | 非根部门，1 个直接下级、0 名直属用户 | 409，提示存在下级，父子关系保留 | 单元 [`OrganizationBusinessTest.departmentDeletion`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129)<br>接口 [`DepartmentCases.deleteDepartment`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125) |
| BE-R4f-04 仅有一名用户 | D/A/R | 非根部门，0 个下级、1 名直属用户，分别验证启用和停用用户 | 409，提示存在所属用户，用户归属不变 | 单元 [`OrganizationBusinessTest.departmentDeletion`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129)<br>接口 [`DepartmentCases.deleteDepartment`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125) |
| BE-R4f-05 同时存在两种引用 | A/R | 非根部门，1 个直接下级、1 名直属用户 | 409，返回阻塞原因，部门、下级和用户归属均保留 | [`DepartmentCases.deleteDepartment`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125) |
| BE-R4f-06 解除最后一项引用 | A/R | 非根叶节点仅有一名直属用户，首次删除被拒后调走该用户，再删除 | 首次 409，再次 204，用户仍归属调入部门 | [`DepartmentCases.deleteDepartment`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125) |
| BE-R4f-07 删除不存在的部门 | A | 格式合法但不存在的部门编号 | 404 `NOT_FOUND`，其他节点不变 | [`BoundaryCases.missingResource`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L148) |

## 9. R5 用户管理、授权与本人权限

验证用户管理范围、账号状态、角色分配与撤销、授权约束、权限来源和本人应用访问预览。

范围为 MVC 的 `UserUseCase`。除鉴权用例外，调用者持有权限中心有效会话，并具备相应的操作权限。按初始配置，查看本人权限和预览本人访问资格均需“我的权限”（`permission:viewOwn`），无需用户管理权限。

根部门下设甲、乙，甲下设丙，丙下设丁。默认管理者属于甲，可管理甲、丙、丁的用户。各用例独立准备数据，同一行列出的输入分别验证。

### R5 公共校验

失败响应符合 `Problem`，写入失败后原数据不变。违反授权约束时返回 409 `CONSTRAINT_VIOLATION`，`violations` 指明规则编号、名称和原因。资料完整性检查涉及 `id`、`username`、`name`、`phone`、`departmentId`、`status`、`roleIds`，不得返回密码或密码摘要。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5-01 未认证 | S/A | 11 个接口分别使用无令牌、过期或已注销的令牌 | 401 `UNAUTHENTICATED` | [`BoundaryCases.missingAuthentication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L52) |
| BE-R5-02 会话所属应用错误 | S/A | 使用其他接入应用的有效令牌调用 11 个接口 | 拒绝访问，不返回用户或授权数据 | [`BoundaryCases.otherApplication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L96) |
| BE-R5-03 无操作权限 | S/A | 仅有登录权限时调用两个本人接口。授予“我的权限”后再撤销，始终使用原会话。另用无管理权限的账号对范围内的用户执行管理操作 | 本人查询和预览在授权前、撤销后均返回 403 `FORBIDDEN`，授权期间均返回 200。管理操作始终返回 403 | [`BoundaryCases.leastPrivilege`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L167) |
| BE-R5-04 用户编号非法 | A | 路径 `userId` 为 0、-1、`abc` 或超出 int64 上限 | 400 `INVALID_INPUT` | [`BoundaryCases.badInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110) |
| BE-R5-05 用户不存在 | A | 所有含 `{userId}` 的接口使用不存在的正整数编号，其他参数合法 | 404 `NOT_FOUND` | [`BoundaryCases.missingResource`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L148) |
| BE-R5-06 用户超出管理范围 | S/A | 所有含 `{userId}` 的接口分别操作根部门、乙的用户，其他条件均满足 | 403 `FORBIDDEN`，不返回目标资料或授权明细 | [`SecurityCases.departmentScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L174) |
| BE-R5-07 缺少请求体 | A | 新增、修改、启停、单人授权、批量授权分别不传请求体 | 400 `INVALID_INPUT` | [`BoundaryCases.badInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110) |
| BE-R5-08 用户名非法 | A | 新增、修改时 `username` 缺失、null、空串、含空白或长 33 个字符 | 400 `INVALID_INPUT` | [`UserCases.userInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L17)、[`UserCases.updateInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L353) |
| BE-R5-09 姓名非法 | A | 新增、修改时 `name` 缺失、null、空串、全空白或长 25 个字符 | 400 `INVALID_INPUT` | [`UserCases.userInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L17)、[`UserCases.updateInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L353) |
| BE-R5-10 手机号非法 | A | 新增、修改时 `phone` 缺失、null、空串、全空白或长 25 个字符 | 400 `INVALID_INPUT` | [`UserCases.userInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L17)、[`UserCases.updateInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L353) |
| BE-R5-11 所属部门非法 | A | 新增、修改时 `departmentId` 缺失、null、0、负数或非数字字符串 | 400 `INVALID_INPUT` | [`UserCases.userInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L17)、[`UserCases.updateInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L353) |
| BE-R5-12 越过专用接口写入 | A | 新增、修改时额外传 `status`、`roleIds`，修改时额外传 `initialPassword` | 400 `INVALID_INPUT`，不改变状态、角色或密码 | [`UserCases.userInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L17)、[`UserCases.updateInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L353) |

### R5a 查询用户列表

`listUsers` · `GET /api/v1/users`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5a-01 默认分页、末页与越界页 | S/A | 范围内 21 人、范围外 2 人，先不传分页参数，再查第 2、3 页 | 每页上限为 20，三页分别返回 20、1、0 人，`total` 均为 21。合并后恰为范围内的全部用户，按编号升序，无重复、遗漏 | [`UserCases.scopedPage`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L384) |
| BE-R5a-02 根部门管理者查询 | D/S/A | 根部门管理者不指定部门，结果不足一页 | 200，包含根及所有下级部门用户 | 单元 [`OrganizationBusinessTest.userQueryScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L139)<br>接口 [`UserCases.userFilters`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L71) |
| BE-R5a-03 仅查直属用户 | D/A | 指定甲，`includeChildren` 省略或为 false | 200，仅返回甲的直属用户，计数不含丙、丁 | 单元 [`OrganizationBusinessTest.userQueryScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L139)<br>接口 [`UserCases.userFilters`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L71) |
| BE-R5a-04 包含多层下级 | D/A | 指定丙，`includeChildren=true` | 200，包含丙、丁，排除甲、乙和根部门 | 单元 [`OrganizationBusinessTest.userQueryScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L139)<br>接口 [`UserCases.userFilters`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L71) |
| BE-R5a-05 越界筛选 | D/S/A | 指定乙或根部门，`includeChildren=true` | 不返回范围外用户，计数不泄露范围外人数 | 单元 [`OrganizationBusinessTest.userQueryScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L139)<br>接口 [`SecurityCases.departmentScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L174) |
| BE-R5a-06 按直接角色筛选 | A | 指定 `roleId`，甲的用户直接持有，丙的用户仅通过继承获得 | 200，仅命中直接持有者 | [`UserCases.directFilter`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L414) |
| BE-R5a-07 组合筛选 | A | 同时指定姓名关键字、部门、直接角色和 `status`，分别查 ACTIVE、DISABLED | 200，记录与 `total` 仅统计同时满足条件的用户 | [`UserCases.userFilters`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L71) |
| BE-R5a-08 关键字边界 | A | 提交由 1、100、101、127、128 个 `b` 组成的 `keyword`，另试空串与 129 个字符 | 前五次返回 200，单字符命中 100 人，其余均无匹配。空串和 129 个字符均返回 400 | [`UserCases.pageBounds`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L257) |
| BE-R5a-09 分页边界 | A | 有 101 条匹配记录，分别查每页 1、100 条及每页 100 条的第 2 页 | 200，分别返回 1、100、1 条，`total` 均为 101 | [`UserCases.pageBounds`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L257) |
| BE-R5a-10 分页非法 | A | `page` 为 0、-1，或 `pageSize` 为 0、-1、101 | 400 `INVALID_INPUT` | [`BoundaryCases.badInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110) |
| BE-R5a-11 筛选参数非法 | A | `keyword` 为空串或长 129，部门或角色编号为 0，`status=UNKNOWN`，`includeChildren=abc` | 400 `INVALID_INPUT` | [`UserCases.pageBounds`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L257) |
| BE-R5a-12 无匹配记录 | A | 指定范围内的部门和直接角色，两者没有共同匹配的用户 | 200，`items=[]`、`total=0` | [`UserCases.userFilters`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L71) |

### R5b 查询用户详情

`getUser` · `GET /api/v1/users/{userId}`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5b-01 查询范围内用户 | S/A | 分别查询甲、丙、丁的用户，包含编号为 1 的合法目标 | 200，用户编号、资料、所属部门和状态与目标一致 | [`DepartmentCases.movingScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L156) |
| BE-R5b-02 查询停用用户 | A | 范围内用户已停用，仍有直接角色 | 200，`status=DISABLED`，保留原角色配置 | [`UserCases.userStatus`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L147) |
| BE-R5b-03 无角色用户 | A | 目标未分配任何角色 | 200，`roleIds=[]` | [`UserCases.createUsers`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L44) |

### R5c 新增用户

`createUser` · `POST /api/v1/users`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5c-01 新增至本部门 | A/R | 用户名、姓名、手机号、初始密码均为 1 个非空白字符，部门为甲 | 201，返回新编号，默认 ACTIVE，按编号可查到该用户 | [`UserCases.createUsers`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L44) |
| BE-R5c-02 新增至下级部门 | A/R | 用户名 32、姓名 24、手机号 24 个字符，部门为丁 | 201，字段完整保存，用户直属丁 | [`UserCases.createUsers`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L44) |
| BE-R5c-03 用户名全局重复 | A/R | 在甲新增，用户名与乙已有用户相同，分别验证启用和停用账号 | 409，未新增用户，同名账号不变 | [`UserCases.createUsers`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L44) |
| BE-R5c-04 初始密码非法 | A | `initialPassword` 缺失、null 或空串 | 400 `INVALID_INPUT` | [`UserCases.userInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L17) |
| BE-R5c-05 所属部门不存在 | A | `departmentId` 为不存在的正整数编号 | 404 `NOT_FOUND`，未新增用户 | [`UserCases.createUsers`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L44) |
| BE-R5c-06 越界新增 | S/A | 指定乙为所属部门 | 403 `FORBIDDEN`，乙未新增用户 | [`SecurityCases.departmentScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L174) |

### R5d 修改用户资料

`updateUser` · `PUT /api/v1/users/{userId}`，保留原 `departmentId`。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5d-01 保留原用户名 | A/R | 保留目标用户名，修改姓名和手机号，分别取 1、23、24 个字符 | 200，重新查询显示新资料，编号、角色和状态不变 | [`UserCases.editProfile`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L291) |
| BE-R5d-02 更换用户名 | A/R | 新用户名未占用，分别长 1、31、32 个字符 | 200，同一编号下保存新用户名 | [`UserCases.editProfile`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L291) |
| BE-R5d-03 用户名冲突 | A/R | 使用其他用户的用户名，同时更改姓名、手机号 | 409，原用户名、姓名和手机号均保留 | [`UserCases.moveUser`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L121) |
| BE-R5d-04 同时改密与修改姓名 | A/R | 目标用户已登录，管理者同时提交姓名和带首尾空格的密码 | 200，新姓名可查，直接角色保留。旧密码登录返回 401，修改后的密码可登录，已有会话仍可用。响应和操作日志均不含密码及摘要 | [`UserCases.updateUserPassword`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L431)、[`SecurityCases.passwordChangeLog`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L227) |
| BE-R5d-05 保留密码与单独改密 | A/R | 修改手机号时省略 `password`，再传 `null`，最后仅将密码改为 1 个字符 | 前两次保存后原摘要不变，原密码仍可登录。最后一次保存不改变其他资料，修改后的密码可登录 | [`UserCases.keepUserPassword`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L461) |
| BE-R5d-06 密码边界与写入失败 | A/R | 随资料提交空串、UTF-8 编码为 73 字节的密码，或提交有效密码但用户名重名。另测恰好 72 字节 | 空串和超限返回 400，重名返回 409。失败时原资料和密码摘要均不变。72 字节可保存 | [`UserCases.rejectPasswordChange`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L484) |

### R5e 跨部门调动

`updateUser` · `PUT /api/v1/users/{userId}`，同时检查调出、调入部门。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5e-01 范围内调动 | D/S/A/R | 将持有多个角色的用户从丙调至丁 | 200，丙的直属名单移除该用户，丁的直属名单新增该用户，角色与操作权限不变 | 单元 [`OrganizationBusinessTest.transferUser`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151)<br>接口 [`UserCases.moveUser`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L121) |
| BE-R5e-02 调出部门越界 | D/S/A | 将乙的用户调至甲并提交密码 | 403 `FORBIDDEN`，仍属乙，密码摘要不变 | 单元 [`OrganizationBusinessTest.transferUser`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151)<br>接口 [`SecurityCases.departmentScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L174) |
| BE-R5e-03 调入部门越界 | D/S/A/R | 将丙的用户调至乙，同时修改手机号 | 403 `FORBIDDEN`，原部门和手机号不变 | 单元 [`OrganizationBusinessTest.transferUser`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151)<br>接口 [`SecurityCases.departmentScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L174) |
| BE-R5e-04 调入部门不存在 | D/A/R | 将丙的用户调往不存在的部门 | 404 `NOT_FOUND`，仍属丙 | 单元 [`OrganizationBusinessTest.transferUser`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151)<br>接口 [`UserCases.moveUser`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L121) |
| BE-R5e-05 调动管理者 | S/A | 根部门管理者将另一名有查询权限的管理者从甲调至乙，调动前后由后者查询丁和乙的用户 | 调动返回 200，丁的详情查询由 200 变为 403，乙由 403 变为 200 | [`DepartmentCases.movingScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L156) |

### R5f 启停用户

`changeUserStatus` · `PATCH /api/v1/users/{userId}/status`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5f-01 停用用户 | S/A | 已登录的启用用户，提交 `DISABLED` | 200，状态变为 DISABLED，重新登录及原会话后续受保护操作均被拒绝 | [`UserCases.userStatus`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L147) |
| BE-R5f-02 恢复启用 | S/A | 停用用户满足现有约束，保留目标应用登录权限，提交 `ACTIVE` | 200，状态变为 ACTIVE，使用正确凭据可重新登录 | [`UserCases.userStatus`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L147) |
| BE-R5f-03 启用触发基数约束 | D/A/R | 角色上限 1，停用用户原有该角色，另一名启用用户已占用名额 | 409，指出基数规则，原用户仍停用，角色配置不变 | 单元 [`StatusBusinessTest.restoreUserOverCapacity`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L46)<br>接口 [`ConstraintCases.enableConflict`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L153) |
| BE-R5f-04 状态非法 | A | `status` 缺失、null、`active` 或 `UNKNOWN` | 400 `INVALID_INPUT` | [`UserCases.userStatus`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L147) |

### R5g 删除用户

`deleteUser` · `DELETE /api/v1/users/{userId}`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5g-01 删除无角色用户 | A/R | 范围内用户无直接角色 | 204，无响应体，列表中移除，查询详情返回 404 | [`UserCases.userDeletion`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L171) |
| BE-R5g-02 仍有直接角色 | A/R | 只剩 1 个直接角色，分别验证启用和停用的角色 | 409，提示角色引用，用户和分配关系均保留 | [`UserCases.userDeletion`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L171) |
| BE-R5g-03 解除最后一个角色 | D/A/R | 用户持有两个直接角色，撤销一个后尝试删除，再撤销最后一个后删除 | 首次 409，再次 204 | 单元 [`OrganizationBusinessTest.userDeletion`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L167)<br>接口 [`UserCases.userDeletion`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L171) |
| BE-R5g-04 注销全部会话 | S/I | 用户在两个应用有会话，解除全部角色后删除，另有其他用户的有效会话 | 204，目标用户全部会话已注销，其他用户会话仍有效 | [`UserCases.userDeletion`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L171) |

### R5h 设置用户直接角色

`replaceUserRoles` · `PUT /api/v1/users/{userId}/roles`。以下用 A、B、C、D 表示不同角色，A→B 表示 A 继承 B。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5h-01 首次授权 | D/A/R | 无角色用户提交 `roleIds=[A]`，A 持有权限 P | 200，直接角色为 A，下一次鉴权即可使用 P | 单元 [`OrganizationBusinessTest.replaceDirectRoles`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L179)<br>接口 [`RoleCases.cacheRefresh`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L76) |
| BE-R5h-02 全量替换 | D/A/R | 原直接角色 A、B，提交 B、C | 200，直接角色仅为 B、C，A 独有的权限立即失效 | 单元 [`OrganizationBusinessTest.replaceDirectRoles`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L179)<br>接口 [`UserCases.replaceRoles`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L200) |
| BE-R5h-03 撤销全部 | D/A/R | 有多个直接角色，提交 `roleIds=[]` | 200，直接角色为空，经这些角色获得的权限全部失效 | 单元 [`OrganizationBusinessTest.replaceDirectRoles`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L179)<br>接口 [`UserCases.replaceRoles`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L200) |
| BE-R5h-04 撤销后仍可继承 | D/A | A→B，用户直接持有 A、B，仅保留 A | 200，B 不再是直接角色，经 A 继承的 B 及其权限仍生效 | 单元 [`OrganizationBusinessTest.retainInheritedRole`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L206)<br>接口 [`RoleCases.multipleSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L95) |
| BE-R5h-05 角色集合非法 | A | `roleIds` 缺失、null、含空项、重复编号、0 或负数 | 400 `INVALID_INPUT`，不清空原角色 | [`UserCases.replaceRoles`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L200) |
| BE-R5h-06 部分角色不存在 | A/R | 同时提交有效角色和不存在的角色编号 | 404 `NOT_FOUND`，原集合完整保留 | [`UserCases.replaceRoles`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L200) |
| BE-R5h-07 继承后互斥 | D/A/R | A→B，B 与 C 互斥，提交 A、C | 409，指出互斥规则，原授权不变 | 单元 [`AuthorizationBusinessTest.inheritedMutex`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L52)<br>接口 [`ConstraintCases.userRules`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L53) |
| BE-R5h-08 缺少前置角色 | D/A/R | C 依赖 A、B，原有三者，替换后仅保留 A、C，且无法继承 B | 409，指出共现规则，B 未被撤销 | 单元 [`AuthorizationBusinessTest.inheritedPrerequisite`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L63)<br>接口 [`ConstraintCases.requiredRoles`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L309) |
| BE-R5h-09 继承满足共现 | D/A | C 依赖 B，A→B，提交 A、C | 200，继承的 B 满足前置条件，无须直接分配 B | 单元 [`AuthorizationBusinessTest.inheritedPrerequisite`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L63)<br>接口 [`ConstraintCases.userRules`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L53) |
| BE-R5h-10 停用时分配角色 | A/R | 为停用用户分配停用的登录角色，逐一检查用户与角色启停状态的四种组合 | 分配后两者仍停用。直接角色始终保留，仅双方均启用时角色和权限生效，用户可以登录 | [`BoundaryCases.assignDisabledRole`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L269) |

### R5i 批量分配与撤销角色

`batchAssignRoles` · `POST /api/v1/user-role-assignments`。按集合核对 `changedUserIds`，再逐人查询直接角色。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5i-01 批量增授 | A/R | 两人均有 A，向两人 `GRANT` B、C | 200，返回两人编号，两人均持有 A、B、C | [`UserCases.batchDelta`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L226) |
| BE-R5i-02 批量撤销 | A/R | 两人均有 A、B、C，向两人 `REVOKE` A、B | 200，返回两人编号，两人均只保留 C | [`UserCases.batchDelta`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L226) |
| BE-R5i-03 部分用户发生变化 | U/A/R | 一人已有 A，另一人没有，同时向两人授予 A | 200，`changedUserIds` 仅含后一人的编号 | 单元 [`OrganizationBusinessTest.grantOnlyMissingRole`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L223)<br>接口 [`UserCases.batchDelta`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L226) |
| BE-R5i-04 重复提交 | U/A/R | 重复执行已成功的增授或撤销请求 | 200，第二次 `changedUserIds=[]`，授权结果不变 | 单元 [`OrganizationBusinessTest.grantOnlyMissingRole`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L223)<br>接口 [`UserCases.batchDelta`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L226) |
| BE-R5i-05 名单或角色集合非法 | A | `userIds` 或 `roleIds` 缺失、null、空数组、含空项、重复编号、0 或负数 | 400 `INVALID_INPUT` | [`UserCases.batchInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L320) |
| BE-R5i-06 操作非法 | A | `action` 缺失、null、`grant` 或 `UNKNOWN` | 400 `INVALID_INPUT` | [`UserCases.batchInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L320) |
| BE-R5i-07 批次内资源不存在 | A/R | 有效批次中加入不存在的用户或角色编号 | 404 `NOT_FOUND`，整批不生效 | [`UserCases.batchInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L320) |
| BE-R5i-08 批次内有人越界 | U/S/A/R | 同批包含丙和乙的用户，分别执行增授、撤销 | 403 `FORBIDDEN`，两人原授权均保留 | 单元 [`OrganizationBusinessTest.rejectMixedScopeBatch`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L248)<br>接口 [`SecurityCases.departmentScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L174) |
| BE-R5i-09 恰好达到上限 | D/A | B 的有效持有人上限为 2，已有一人通过 A 继承 B，向该人和一名新用户直接授予 B | 200，按用户去重后恰好 2 人，两人的直接角色均更新 | 单元 [`AuthorizationBusinessTest.batchCardinality`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L80)<br>接口 [`ConstraintCases.inheritedLimit`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L178) |
| BE-R5i-10 整批超过上限 | D/A/R | B 的上限为 2，已有 1 人通过继承获得 B。向另两名用户同时授予 B | 409，指出基数规则。两名新用户均未获权，占用量仍为 1 | 单元 [`AuthorizationBusinessTest.batchCardinality`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L80)<br>接口 [`ConstraintCases.inheritedLimit`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L178) |
| BE-R5i-11 整批满足共现 | D/A | C 依赖 B，两名用户均未持有两者，按 C、B 的顺序一次增授 | 200，按最终集合校验，两人均获得 B、C | 单元 [`AuthorizationBusinessTest.batchCooccurrence`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L94)<br>接口 [`ConstraintCases.batchCooccurrence`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L132) |
| BE-R5i-12 单人冲突导致整批撤销失败 | D/A/R | 两人均有 B，仅一人持有依赖 B 的 C，批量撤销 B，均无其他 B 来源 | 409，指出共现规则，两人均保留 B | 单元 [`AuthorizationBusinessTest.batchCooccurrence`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L94)<br>接口 [`ConstraintCases.batchCooccurrence`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L132) |

### R5j 查看用户有效权限与来源

`getUserAuthorization` · `GET /api/v1/users/{userId}/authorization`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5j-01 无授权 | A | 范围内用户无直接角色 | 200，`roles=[]`、`permissions=[]` | [`UserCases.createUsers`](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L44) |
| BE-R5j-02 直接与继承同时生效 | D/A | 用户直接持有 A、B，A→B，B 授予 P | 200，B 的 `direct`、`inherited`、`effective`、`inheritedEffective` 均为 true，P 仅一项，来源为 [B] 和 [A,B] | 单元 [`RoleBusinessTest.directRoleSurvives`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L94)<br>接口 [`RoleCases.multipleSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L95) |
| BE-R5j-03 菱形继承 | D/A | 用户直接持有 A，A→B→D、A→C→D，D 授予 P | 200，P 按 `permissionId` 去重，`rolePath` 分别为 [A,B,D]、[A,C,D] | 单元 [`RoleBusinessTest.diamondSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L59)<br>接口 [`RoleCases.diamond`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L46) |
| BE-R5j-04 部分路径失效 | D/A | 上述两条路径中仅 B 停用 | 200，P 仍生效，`sources` 仅保留 [A,C,D] | 单元 [`RoleBusinessTest.diamondSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L59)<br>接口 [`RoleCases.diamond`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L46) |
| BE-R5j-05 全部路径失效 | D/A | 上述两条路径均已配置，权限 P 停用 | 200，P 的 `effective=false`，管理端保留两条原配置路径 | 单元 [`RoleBusinessTest.inactiveSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L79)<br>接口 [`RoleCases.diamond`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L46) |
| BE-R5j-06 继承途径失效 | D/A | 用户直接持有 A、B，A→B，仅 A 停用 | 200，B 仍直接生效，`inherited=true`、`inheritedEffective=false` | 单元 [`RoleBusinessTest.directRoleSurvives`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L94)<br>接口 [`RoleCases.multipleSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L95) |
| BE-R5j-07 按应用筛选 | D/A | 用户在两个应用均有权限，指定其中一个 `applicationId` | 200，权限列表只含目标应用的权限 | 单元 [`RoleBusinessTest.filterSourcesByApplication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L110)<br>接口 [`ApplicationCases.previewAccess`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146) |
| BE-R5j-08 权限关联多个 API | A | P 关联两个 API | 200，P 的 `apis` 列出两个接口的 `operationId`、`httpMethod` 和 `path` | [`RoleCases.permissionSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L128) |
| BE-R5j-09 应用编号非法 | A | 管理端和本人权限查询分别传 `applicationId=0`、-1 或非数字字符串 | 400 `INVALID_INPUT` | [`ApplicationCases.previewInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L127) |

### R5k 查看本人有效权限与来源

`getMyAuthorization` · `GET /api/v1/me/permissions`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5k-01 普通用户自查 | S/A | 普通用户仅获登录权限和“我的权限”，另有其他用户独有的权限 | 200，仅返回当前用户的有效角色、权限及来源，不含他人授权 | [`BoundaryCases.leastPrivilege`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L167) |
| BE-R5k-02 管理者自查 | S/A | 管理者可查看下级用户的授权，调用本人接口 | 200，结果仅属于管理者本人 | [`RoleCases.permissionSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L128) |
| BE-R5k-03 多条有效来源 | D/A | P 由直接角色和继承角色同时提供，另有一条失效路径 | 200，P 仅出现一次，保留全部有效路径和关联 API，排除失效路径 | 单元 [`RoleBusinessTest.filterSourcesByApplication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L110)<br>接口 [`RoleCases.permissionSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L128) |
| BE-R5k-04 排除失效项 | D/A | 分别停用唯一来源角色、权限本身、按钮所属菜单 | 200，失效权限不展示，停用角色不列入有效角色 | 单元 [`RoleBusinessTest.inactiveSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L79)<br>接口 [`RoleCases.permissionSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L128) |
| BE-R5k-05 指定应用 | D/A | 用户在两个应用均有权限，分别指定各自的 `applicationId` | 200，每次仅返回指定应用的有效权限和对应来源 | 单元 [`RoleBusinessTest.filterSourcesByApplication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L110)<br>接口 [`ApplicationCases.previewAccess`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146) |
| BE-R5k-06 撤销最后一个来源 | A/I | 保留权限中心登录资格，撤销业务权限 P 的最后一个来源，使用原会话重查 | 200，下一次查询中 P 及其来源均消失 | [`RoleCases.permissionSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L128) |

### R5l 预览本人应用访问资格

`previewMyAccess` · `GET /api/v1/me/application-access`。使用权限中心会话，按 `applicationCode` 指定目标应用。预览结果仅含 `loginAllowed` 和 `operationIds`。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R5l-01 有登录资格 | S/A | 普通用户和管理者分别预览启用应用，持有其有效 `application:login`，不指定接口 | 200，`loginAllowed=true`，列出本人在该应用可调用的全部接口标识 | [`BoundaryCases.leastPrivilege`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L167) |
| BE-R5l-02 预览不登录 | S/A/I | 目标应用原无本人会话，连续预览两次 | 两次均不返回令牌，不新增目标应用会话，权限中心会话仍可用 | [`ApplicationCases.previewAccess`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146) |
| BE-R5l-03 缺少登录权限 | D/S/A | 账号和目标应用均启用，仅有其他应用的登录权限 | 200，`loginAllowed=false` | 单元 [`LoginBusinessTest.loginIsApplicationSpecific`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L61)<br>接口 [`ApplicationCases.previewAccess`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146) |
| BE-R5l-04 目标应用停用 | S/A | 用户原有登录资格，目标应用已停用 | 200，`loginAllowed=false` | [`ApplicationCases.appIsolation`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85) |
| BE-R5l-05 指定可访问接口 | S/A | 有登录资格，指定的接口关联两项权限，用户只持有其中一项有效权限 | 200，`operationIds` 仅含指定标识 | [`ApplicationCases.previewAccess`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146) |
| BE-R5l-06 指定不可访问接口 | S/A | 有登录资格，指定已登记但本人无权调用的接口 | 200，`loginAllowed=true`，`operationIds=[]` | [`ApplicationCases.previewAccess`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146) |
| BE-R5l-07 不同应用同名接口 | S/A | 两个应用均可登录，均登记同一标识，仅在第一个应用有调用权 | 200，预览第一个应用时返回该标识，第二个应用不返回 | [`ApplicationCases.previewAccess`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146) |
| BE-R5l-08 合法编码边界 | A | 使用已登记且有权访问的应用和接口，应用编码长 1、64，接口标识长 1、128 | 200，均能按完整编码和标识匹配 | [`ApplicationCases.previewAccess`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146) |
| BE-R5l-09 应用编码非法 | A | `applicationCode` 缺失、空串、长 65、数字开头、含大写字母或下划线 | 400 `INVALID_INPUT` | [`ApplicationCases.previewInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L127) |
| BE-R5l-10 接口标识非法 | A | `operationId` 为空串、长 129、含斜杠、为 `.` 或 `..` | 400 `INVALID_INPUT` | [`ApplicationCases.previewInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L127) |
| BE-R5l-11 目标应用不存在 | A | `applicationCode` 格式合法但未登记 | 404 `NOT_FOUND`，不签发令牌 | [`ApplicationCases.previewInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L127) |
| BE-R5l-12 撤销登录资格 | D/S/A | 预览成功后撤销目标应用的最后一条登录权限来源，再用原权限中心会话预览 | 200，`loginAllowed` 从 true 变为 false | 单元 [`LoginBusinessTest.loginAndOperationAreIndependent`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L100)<br>接口 [`ApplicationCases.previewAccess`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146) |
| BE-R5l-13 无登录资格但有接口权限 | D/A/R | 用户没有目标应用的登录权限，但持有其 `edit` 接口关联的有效权限，分别预览全部接口和指定 `edit` | 200，`loginAllowed=false`，两次均返回 `operationIds=["edit"]`，其他应用同名接口无权时不返回 | 单元 [`LoginBusinessTest.loginAndOperationAreIndependent`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L100)<br>接口 [`ApplicationCases.previewAccess`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146) |

## 10. R6 角色管理与继承

验证角色名称和描述的长度、名称唯一性、继承关系、授权去重及多条来源路径。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R6-01 角色唯一性 | A/R | 角色停用后用首尾带空白的同名角色登记，再删除并重建 | 停用时仍冲突，删除后可复用名称 | [`RoleCases.roleLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L15) |
| BE-R6-02 防止继承环 | D/A/R | 父角色继承自身或后代 | 拒绝且父角色配置不变 | 单元 [`RoleBusinessTest.rejectCycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L44)<br>接口 [`RoleCases.roleCycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L31) |
| BE-R6-03 菱形继承 | D/A/R | 两条继承路径指向同一个权限，再停用其中一条 | 同一权限只出现一次，来源由两条变一条 | 单元 [`RoleBusinessTest.diamondSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L59)<br>接口 [`RoleCases.diamond`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L46) |
| BE-R6-04 删除保护 | D/A/R | 分别有直接用户、子角色、父角色或约束引用，再检查无引用的角色 | 存在任一引用均拒绝删除，无引用时通过。接口删除仍有子角色的角色返回 409，父子关系保留 | 单元 [`RoleBusinessTest.roleReferences`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L162)<br>接口 [`RoleCases.roleCycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L31) |
| BE-R6-05 角色名称与描述 | A/R | 名称长 1、23、24，描述长 0、1、47、48。分别以空名、全空格名、25 字符名称或 49 字符描述新增和编辑 | 合法内容原样保存。无效请求均返回 400，角色总数和原角色资料不变 | [`RoleCases.roleFieldBounds`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L183) |

## 11. R7 接入应用

验证应用列表与详情、编码全局唯一且不可修改、启停对登录和授权的影响，以及删除条件与会话清理。

范围为 MVC 的 `ApplicationUseCase`。除鉴权用例外，调用者持有权限中心有效会话和对应操作权限。甲、乙为两个独立的接入应用。各用例独立准备数据，同一行列出的输入分别验证。

### R7 公共校验

应用资料检查涉及 `id`、`code`、`name` 和 `status`。失败响应符合 `Problem`，写入失败后原数据不变。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R7-01 未认证 | S/A | 6 个接口分别不传令牌、使用过期或已注销的令牌 | 401 `UNAUTHENTICATED` | [`BoundaryCases.missingAuthentication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L52) |
| BE-R7-02 会话所属应用错误 | S/A | 使用甲的有效令牌调用 6 个管理接口 | 拒绝访问，不返回应用资料 | [`BoundaryCases.otherApplication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L96) |
| BE-R7-03 无操作权限 | S/A | 逐个接口使用未持有该接口任一有效关联权限的账号 | 403 `FORBIDDEN` | [`BoundaryCases.leastPrivilege`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L167) |
| BE-R7-04 应用编号非法 | A | 详情、修改、启停、删除的 `applicationId` 为 0、-1、`abc` 或超出 int64 上限 | 400 `INVALID_INPUT` | [`BoundaryCases.badInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110) |
| BE-R7-05 应用不存在 | A | 详情、修改、启停、删除使用不存在的正整数编号，其他参数合法 | 404 `NOT_FOUND` | [`BoundaryCases.missingResource`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L148) |
| BE-R7-06 缺少请求体 | A | 登记、修改、启停时不传请求体 | 400 `INVALID_INPUT` | [`BoundaryCases.badInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110) |
| BE-R7-07 名称非法 | A | 登记、修改时 `name` 缺失、null、空串、全空白或长 65 个字符 | 400 `INVALID_INPUT` | [`ApplicationCases.applicationInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50) |

### R7a 查询应用列表

`listApplications` · `GET /api/v1/applications`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R7a-01 启用与停用应用并存 | A | 甲已启用，乙已停用 | 200，数组同时包含甲、乙，状态分别为 ACTIVE、DISABLED | [`ApplicationCases.applicationLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14) |
| BE-R7a-02 一次返回全部应用 | A | 已登记 101 个应用，不传分页参数 | 200，直接返回 101 个应用组成的数组，每个编号仅出现一次 | [`ApplicationCases.allApplications`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L117) |

### R7b 查询应用详情

`getApplication` · `GET /api/v1/applications/{applicationId}`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R7b-01 按编号下限查询 | A | 存在编号为 1 的启用应用 | 200，返回该应用，编号、编码、名称与列表一致，状态为 ACTIVE | [`ApplicationCases.applicationLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14) |
| BE-R7b-02 查询已停用应用 | A | 乙已停用，按其编号查询 | 200，编码和名称保留，状态为 DISABLED | [`ApplicationCases.applicationLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14) |

### R7c 登记应用

`createApplication` · `POST /api/v1/applications`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R7c-01 编码与名称下限 | A/R | 未占用的单字母编码 `a`，名称 1 个字符 | 201，返回新编号，默认 ACTIVE，按编号可查到该应用 | [`ApplicationCases.applicationLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14) |
| BE-R7c-02 编码与名称上限 | A/R | 编码以小写字母开头，含数字和连字符，编码和名称均取 63、64 个字符 | 201，重新查询时两个字段均完整保存 | [`ApplicationCases.applicationLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14) |
| BE-R7c-03 初始权限目录 | A/R | 登记新应用后立即查询其权限树 | 登记返回 201，查询返回 200，权限树为空，未自动创建 `application:login` | [`ApplicationCases.applicationLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14) |
| BE-R7c-04 未登记登录权限 | D/S/A | 目标应用已启用，登录权限分别未登记、已登记但未授予、已授予但已停用。用户持有其他应用的同名权限 | 正确密码仍不能登录该应用，返回 `FORBIDDEN`，不签发令牌 | 单元 [`LoginBusinessTest.loginIsApplicationSpecific`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L61)<br>接口 [`ApplicationCases.applicationLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14) |
| BE-R7c-05 编码重复 | A/R | 用不同名称登记已占用的编码，分别验证原应用启用、停用两种状态 | 409，未新增应用，原应用的名称和状态不变 | [`ApplicationCases.applicationLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14) |
| BE-R7c-06 编码缺失或超长 | A | `code` 缺失、null、空串或长 65 个字符 | 400 `INVALID_INPUT` | [`ApplicationCases.applicationInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50) |
| BE-R7c-07 编码首字符非法 | A | `code` 为 `1app`、`-app` 或 `App` | 400 `INVALID_INPUT` | [`ApplicationCases.applicationInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50) |
| BE-R7c-08 编码含非法字符 | A | `code` 为 `myApp`、`my_app`、`my.app` 或 `my app` | 400 `INVALID_INPUT` | [`ApplicationCases.applicationInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50) |
| BE-R7c-09 提交额外字段 | A | 登记时额外提交 `id` 或 `status=DISABLED` | 400 `INVALID_INPUT`，未新增应用 | [`ApplicationCases.applicationInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50) |

### R7d 修改应用名称

`updateApplication` · `PUT /api/v1/applications/{applicationId}`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R7d-01 修改名称 | A/R | 只提交新名称，分别长 1、63、64 个字符 | 200，列表和详情均显示新名称，编号、编码和状态不变 | [`ApplicationCases.applicationLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14) |
| BE-R7d-02 改名后保留关联 | A/R | 甲已有权限及关联 API，修改甲的名称 | 200，原权限和 API 仍归属甲，关联关系不变 | [`ApplicationCases.previewAccess`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146) |
| BE-R7d-03 尝试更换编码 | A/R | 提交新名称并附带未占用的合法新 `code` | 400 `INVALID_INPUT`，原名称和编码均保留 | [`ApplicationCases.applicationInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50) |
| BE-R7d-04 尝试同时停用 | A/R | 修改启用应用的名称时附带 `status=DISABLED` | 400 `INVALID_INPUT`，名称不变，应用仍启用 | [`ApplicationCases.applicationInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50) |

### R7e 启停应用

`changeApplicationStatus` · `PATCH /api/v1/applications/{applicationId}/status`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R7e-01 停用应用 | A/R | 甲已启用，提交 `DISABLED` | 200，列表和详情均为 DISABLED，编号、编码和名称不变 | [`ApplicationCases.applicationLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14) |
| BE-R7e-02 停用后禁止登录 | D/S/A | 分别停用目标应用或账号，使用正确凭据登录，另预览已停用应用的登录资格 | 均不签发令牌。应用停用时预览返回 `loginAllowed=false` | 单元 [`LoginBusinessTest.statusGatesLogin`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L75)<br>接口 [`ApplicationCases.appIsolation`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85) |
| BE-R7e-03 已登录会话再次访问 | S/A/I | 用户已用甲的令牌成功调用受保护接口，停用甲后立即用原令牌重试 | 下一次访问被拒绝，缓存中的旧结果不能放行 | [`ApplicationCases.appIsolation`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85) |
| BE-R7e-04 跨应用权限隔离 | D/S/A | 同一角色持有甲、乙的权限，用户已分别登录两应用，仅停用甲 | 本人有效权限中甲的权限消失，乙的权限仍生效，乙的会话仍可访问原有接口 | 单元 [`LoginBusinessTest.isolateApplications`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L117)<br>接口 [`ApplicationCases.appIsolation`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85) |
| BE-R7e-05 恢复启用 | D/S/A/R | 甲停用前用户拥有登录权限和业务权限，停用期间配置未变且满足约束，提交 `ACTIVE` | 200，状态为 ACTIVE，用户可重新登录并使用原有有效权限 | 单元 [`LoginBusinessTest.statusGatesLogin`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L75)<br>接口 [`ApplicationCases.appIsolation`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85) |
| BE-R7e-06 启用后违反互斥约束 | D/A/R | 已停用的甲下有两项权限配置给同一角色，启用甲将使两项互斥权限同时生效 | 409 `CONSTRAINT_VIOLATION`，`violations` 指出互斥规则，甲仍停用，原配置保留 | 单元 [`StatusBusinessTest.restoreApplicationWithMutex`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L66)<br>接口 [`ConstraintCases.enableConflict`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L153) |
| BE-R7e-07 状态非法 | A | `status` 缺失、null、`active` 或 `UNKNOWN` | 400 `INVALID_INPUT` | [`ApplicationCases.applicationInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50) |
| BE-R7e-08 启停时夹带资料 | A | 提交合法状态并额外传入 `name` 或 `code` | 400 `INVALID_INPUT`，状态和资料均不变 | [`ApplicationCases.applicationInput`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50) |

### R7f 删除应用

`deleteApplication` · `DELETE /api/v1/applications/{applicationId}`

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R7f-01 删除空应用 | D/A/R | 甲无权限、无 API，分别验证启用和停用状态 | 204，无响应体，列表中不再包含甲，查询详情返回 404 | 单元 [`CatalogBusinessTest.applicationReferences`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L38)<br>接口 [`ApplicationCases.applicationLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14)、[`CatalogCases.permissionLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L37) |
| BE-R7f-02 仅剩一项权限 | D/A/R | 甲无 API，仅剩 1 项权限，分别验证启用权限、停用权限和登录权限 | 409，提示仍有权限，应用和权限均保留 | 单元 [`CatalogBusinessTest.applicationReferences`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L38)<br>接口 [`CatalogCases.permissionLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L37)、[`ApplicationCases.appIsolation`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85) |
| BE-R7f-03 仅剩一个 API | D/A/R | 甲无权限，仍登记 1 个未关联权限的 API | 409，提示仍有 API，应用和 API 均保留 | 单元 [`CatalogBusinessTest.applicationReferences`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L38)<br>接口 [`CatalogCases.apiLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L70) |
| BE-R7f-04 同时存在权限和 API | D/A/R | 甲下有 1 项权限和 1 个与之关联的 API | 409，返回阻塞原因，应用、权限、API 及其关联均保留 | 单元 [`CatalogBusinessTest.applicationReferences`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L38)<br>接口 [`CatalogCases.permissionLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L37)、[`CatalogCases.apiBinding`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L101) |
| BE-R7f-05 解除最后一项引用 | A/R | 仅剩 1 个 API，首次删除甲被拒后删除该 API，再删除甲 | 首次 409，再次 204 | [`CatalogCases.apiLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L70) |
| BE-R7f-06 删除后清理会话 | S/A/I/R | 甲已无权限和 API，仍有多名用户的会话记录，其中一人同时登录乙 | 204，甲的会话记录全部清除，乙的会话保留且仍可用 | [`ApplicationCases.removeApplicationSessions`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L214) |
| BE-R7f-07 删除失败保留会话 | S/A/I | 甲仍有登录权限和有效会话，尝试删除甲 | 409，原会话未被清除，用户仍可访问原有受保护接口 | [`ApplicationCases.appIsolation`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85) |

## 12. R8 菜单与按钮权限

区分独立按钮和菜单下的按钮，检查权限标识、上级字段、授权生效条件和删除限制。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R8-01 菜单依赖 | D/A/R | 只授予有上级菜单的按钮，再直接授予或从父角色继承菜单。停用并恢复菜单，另授一项独立按钮 | 缺少菜单时拒绝配置。停用菜单后所属按钮失效但自身状态不变，独立按钮仍可用。恢复菜单后原授权再次生效 | 单元 [`RoleBusinessTest.inheritedMenu`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L129)<br>接口 [`CatalogCases.menu`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L19) |
| BE-R8-02 权限生命周期 | A/R | 新建无上级按钮，查列表和详情，修改名称并删除 | 关联字段保留，删除后返回 404 | [`CatalogCases.permissionLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L37) |
| BE-R8-03 菜单改挂 | D/A/R | 把有按钮的菜单改为按钮，或将按钮挂到角色未持有的菜单，最后解除菜单归属 | 两次非法修改均返回 409，原配置保留，解除归属成功 | 单元 [`CatalogBusinessTest.menuOwnership`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L58)<br>接口 [`CatalogCases.menuChange`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L131) |
| BE-R8-04 权限标识 | A/R | 创建 96 字符标识，改为 1、95、96 个字符。另用空串、全空格、`.`、`..`、`a/b`、97 字符标识新增和修改 | 合法值完整保存。非法输入均返回 400 `INVALID_INPUT`，仍只有原权限且内容不变 | [`CatalogCases.permissionCodeBounds`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L148) |
| BE-R8-05 上级字段 | A/R | 菜单和独立按钮分别省略 `parentId` 新增，再显式提交 `null` 新增，最后省略该字段修改 | 省略时均返回 400，未新增或修改权限。显式提交 `null` 时返回 201，查询上级为空 | [`CatalogCases.permissionParent`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L227) |
| BE-R8-06 菜单授权来源 | D | 甲从父角色继承菜单并直接持有按钮，乙也有菜单。停用甲的父角色，再停用甲并移除父角色的菜单 | 用户仍有乙的菜单，但甲的按钮不再生效。检查候选配置时，即使甲已停用，缺少所属菜单仍报 `CONFLICT` | 单元 [`RoleBusinessTest.separateMenuSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L145) |
| BE-R8-07 登录权限类型 | D | 将 `application:login` 分别建为菜单、从属按钮、独立按钮 | 前两种配置均报 `CONFLICT`。独立按钮可创建，上级为空 | 单元 [`CatalogBusinessTest.standaloneLogin`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L48) |
| BE-R8-08 变更上级 | D | 尝试嵌套菜单、将按钮挂在自身、另一按钮或其他应用的菜单下，最后解除归属 | 嵌套和按钮作为上级均报 `CONFLICT`，外部菜单报 `NOT_FOUND`。失败时原上级不变，解除归属后上级为空 | 单元 [`CatalogBusinessTest.menuOwnership`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L58) |
| BE-R8-09 删除权限的引用限制 | D | 分别只保留角色直接授权、API 关联、规则引用或下级按钮，最后清除所有引用 | 任一引用均导致 `CONFLICT`，全部清除后允许删除 | 单元 [`CatalogBusinessTest.permissionReferences`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L76) |

## 13. R9 应用 API

检查接口标识、路径和应用内唯一性。通过同一会话的 API 清单和单项鉴权结果，观察撤销授权的影响。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R9-01 接口唯一键 | D/A/R | 同应用重复接口标识或重复方法与路径，另试同路径不同方法、跨应用同名同路由及原接口保存 | 前两种冲突，接口返回 409。其他三种情况通过唯一性检查 | 单元 [`CatalogBusinessTest.uniqueOperationAndRoute`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L86)<br>接口 [`CatalogCases.apiLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L70) |
| BE-R9-02 权限关联 | D/A/R | 接口关联两项权限，将其中一项重复关联后再解除，最后清空全部关联 | 重复关联不产生变化。解除一项保留另一项，命中剩余权限可访问。全部解绑后不再放行，接口可删除 | 单元 [`CatalogBusinessTest.unlinkOnePermission`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L99)<br>接口 [`CatalogCases.apiBinding`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L101) |
| BE-R9-03 接口标识 | A/R | 标识取 1、127、128 个字符及 `a.b`、`a:b`。另用空串、全空格、`.`、`..`、`bad!`、129 字符标识新增和修改 | 合法标识原样保存。非法输入均返回 400，不新增记录，原配置保留 | [`CatalogCases.apiLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L70) |
| BE-R9-04 请求路径 | A/R | 登记 512 字符路径，修改为 `/`、`/courses/{courseId}`、511 和 512 字符路径。以空串、全空格、513 字符、缺首斜杠、含空格、`?` 或 `#` 的路径新增和编辑 | 首斜杠计入长度，合法值原样保存。非法输入均返回 400 `INVALID_INPUT`，总数和原接口详情不变 | [`CatalogCases.apiPathBounds`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L171) |
| BE-R9-05 最后一个授权来源 | D/S/A | 一个 API 关联两项独立按钮权限，用户同时持有两项。依次撤销，再单独恢复第一项，均用原会话查清单和单项结果 | 持有两项和仅剩一项时，该 API 在清单各出现一次，单项均允许。全部撤销后不再列出，单项返回 `allowed=false`。恢复第一项后重新允许 | 单元 [`LoginBusinessTest.lastGrant`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L128)<br>接口 [`CatalogCases.lastApiGrant`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L194) |
| BE-R9-06 替换接口关联权限 | D | 用包含不存在编号或其他应用权限的集合替换原关联，再提交同应用的有效权限 | 不存在时报 `NOT_FOUND`，跨应用时报 `CONFLICT`，原关联均保留。合法集合完整替换原关联 | 单元 [`CatalogBusinessTest.rejectForeignPermission`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L115) |
| BE-R9-07 接口组合筛选 | D | 关键字分别匹配接口标识、路径，另让方法、权限或关键字有一项不符。比较有无权限筛选时的未关联接口 | 标识或路径匹配时忽略大小写。所有条件均满足才命中，未关联接口仅在未限定权限时可见 | 单元 [`CatalogBusinessTest.filterApiList`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L127) |

## 14. R10 授权约束管理

UR 表示用户与角色关系，RP 表示角色与权限关系。分别测试基数、互斥、共现及批量失败后的数据一致性。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R10-01 UR 基数 | D/A/R | 上限为 1，先提交两人，再仅提交一人 | 超限时整批拒绝，无人获权，等于上限时成功 | 单元 [`ConstraintBusinessTest.cardinality`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56)<br>接口 [`ConstraintCases.batchLimit`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L34) |
| BE-R10-02 UR 互斥 | D/A/R | 同组角色先不分配，再分配一项，最后直接或经继承同时获得两项 | 0、1 项均允许。2 项时返回 409，指出违规规则，保留原授权 | 单元 [`ConstraintBusinessTest.mutex`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L91)<br>接口 [`ConstraintCases.userRules`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L53) |
| BE-R10-03 UR 共现 | D/A/R | 单独授予依赖项，再同时授予前置项 | 缺失前置项拒绝，补齐后成功 | 单元 [`ConstraintBusinessTest.cooccurrence`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L115)<br>接口 [`ConstraintCases.userRules`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L53) |
| BE-R10-04 RP 基数 | D/A/R | 上限为 1，第二个角色尝试直接获得同一权限 | 409，第二个角色不获得权限 | 单元 [`ConstraintBusinessTest.cardinality`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56)<br>接口 [`ConstraintCases.permissionRules`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L78) |
| BE-R10-05 RP 互斥 | D/A/R | 分别配置空权限、继承一项、继承一项并直接授予同组另一项 | 0、1 项均允许。2 项时返回 409，指出违规规则，父角色和直接权限不变 | 单元 [`ConstraintBusinessTest.mutex`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L91)<br>接口 [`ConstraintCases.permissionRules`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L78) |
| BE-R10-06 RP 共现 | D/A/R | 只授予依赖权限，再同时授予前置权限 | 第一次拒绝，第二次成功 | 单元 [`ConstraintBusinessTest.cooccurrence`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L115)<br>接口 [`ConstraintCases.permissionRules`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L78) |
| BE-R10-07 约束生命周期 | A/R | 查询、修改、启停、删除约束，检查启用状态的删除保护 | 启用时拒绝删除，停用后允许删除 | [`ConstraintCases.ruleLifecycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L103) |
| BE-R10-08 规则输入 | A | 负基数、互斥组少于两项、重复成员、空前置集合 | 400，未生成规则 | [`ConstraintCases.badRule`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L121) |
| BE-R10-09 间接循环 | A/R | 甲依赖乙、乙依赖丙，新增丙依赖甲，停用中间规则后重试 | 两次均返回 409，仍只有两条规则 | [`ConstraintCases.ruleCycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L204) |
| BE-R10-10 基数上限取值 | A/R | UR、RP 均以 2147483647 新增，再依次修改为 0、1、2147483646、2147483647。另用 −1 和 2147483648 新增或编辑 | 合法数值回读一致。越界返回 400 `INVALID_INPUT`，规则列表或原配置不变 | [`ConstraintCases.maxCountBounds`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L219) |
| BE-R10-11 按已有授权检查 RP 基数 | D/A/R | 权限分别由 1、2、3 个角色直接持有，另各有一个角色仅继承该权限。新增上限为 2 的规则 | 前两组创建并启用，名单只含直接持有者。第三组返回 409，指出直接占用 3 个、上限 2 个，名单只列直接持有者。规则列表及原授权不变 | 单元 [`ConstraintBusinessTest.cardinality`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56)<br>接口 [`ConstraintCases.existingPermissionCount`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L251) |
| BE-R10-12 零名额 | D/A/R | UR、RP 上限均为 0，分别尝试分配首名用户和首个直接获权的角色 | 均返回 409，命中相应规则。用户的角色、角色的直接权限均为空，两条规则占用量均为 0 | 单元 [`ConstraintBusinessTest.cardinality`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56)<br>接口 [`ConstraintCases.zeroCapacity`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L288) |
| BE-R10-13 两个前置角色 | D/A/R | 先只授予一个前置角色，再授予全部前置角色和依赖角色，最后分别撤去任一前置角色 | 前两次成功。撤去任一前置角色均返回 409，只提示实际缺少的前置角色，三项原授权保留 | 单元 [`ConstraintBusinessTest.cooccurrence`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L115)<br>接口 [`ConstraintCases.requiredRoles`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L309) |
| BE-R10-14 两个前置权限 | D/A/R | 先只授予一项前置权限，授予依赖权限时分别缺少其中一项，再以直接和继承两种来源补齐 | 仅有前置权限时允许。依赖生效但缺任一项时返回 409 并保留原配置，补齐后三项权限均生效 | 单元 [`ConstraintBusinessTest.cooccurrence`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L115)<br>接口 [`ConstraintCases.requiredPermissions`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L333) |
| BE-R10-15 下调权限上限 | D/A/R | 唯一名额已占用，分别停用角色、权限和应用后恢复。将上限改为 0，停用规则后再改为 0 并尝试启用，最后解除直接授权 | 停用对象不释放名额。启用中修改返回 409，上限仍为 1。停用期间可改为 0，启用失败时仍停用且原授权保留。解除授权后可启用 | 单元 [`StatusBusinessTest.directPermissionKeepsSeat`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L83)<br>接口 [`ConstraintCases.lowerCapacity`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L357) |
| BE-R10-16 同时违反两条规则 | D/A/R | 用户持有甲，乙的上限为 0 且与甲互斥。提交甲、乙 | 409，返回两条违规信息，逐条提示违反的规则及超限数量、互斥角色，均无名单。重新查询仍只有甲 | 单元 [`AuthorizationBusinessTest.multipleViolations`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L112)<br>接口 [`ConstraintCases.twoViolations`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L386) |
| BE-R10-17 逐级共现 | D/A/R | 甲依赖乙，乙依赖丙。先提交甲、乙，再提交三项，最后单独撤去丙 | 首次返回 409，不自动补授。三项齐全时成功，撤去丙返回 409，三项均保留 | 单元 [`AuthorizationBusinessTest.chainedPrerequisites`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L125)<br>接口 [`ConstraintCases.chainedRequirements`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L415) |
| BE-R10-18 设置规则时的冲突用户 | A/R | 管理范围内外各有一人通过继承或直接分配持有教师角色。设置人数上限，再设置需要教研组长的共现规则 | 超额返回 409，全局计数，只列管理范围内用户。全部超出范围时名单为空。共现仅列缺少前置角色的用户。规则均未创建 | 接口 [`ConstraintCases.ruleUserConflicts`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L434) |
| BE-R10-19 设置规则时的冲突角色 | A/R | 直接或继承后同时持有两项同名权限，修改和重新启用互斥规则 | 返回 409，仅列同时持有两项的角色，按编号区分同名权限。修改失败保留原规则，启用失败保留停用状态 | 接口 [`ConstraintCases.ruleRoleConflicts`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L479) |
| BE-R10-20 授权失败的具体原因 | A/R | 单人和批量分配互斥角色，给角色分配缺少前置项的权限 | 返回 409，逐条给出规则名以及互斥角色或缺少的前置权限，不返回用户名单或角色名单。整批变更均不生效 | 接口 [`ConstraintCases.assignmentConflictReasons`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L511) |

## 15. R11 数据安全与完整性

验证凭据摘要、姓名和电话密文、资料与集合签名。修改一类数据后，原签名不得继续生效。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R11-01 凭据与个人资料 | R/S | 注册已知密码、姓名和电话，分别查数据库和用户详情 | 密码通过 BCrypt 校验，姓名和电话以密文存储，读取可还原 | [`SecurityCases.protectedFields`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L26) |
| BE-R11-02 三类完整性校验 | S/R | 分别修改个人资料、直接角色集合、直接权限集合，保留旧签名 | 三类不一致均被拒绝 | [`SecurityCases.integrity`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L47)、[`HighFrequencyTest.integrity`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L206) |

## 16. R12 Redis 读缓存

验证缓存版本切换、命中和失效。缓存地址与版本值由测试替身提供。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R12-01 缓存版本 | I/S | 重复读取后撤销角色权限，使用原会话再次查询 | 缓存不含明文资料，撤权后立即拒绝 | 部分，使用内存缓存。[`RoleCases.cacheRefresh`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L76) |
| BE-R12-02 异步缓存 | I/S | 冷读、热读、切换版本再查询 | 同一版本命中，切换后读取新授权 | 部分，使用异步缓存替身。[`HighFrequencyTest.reactiveCache`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L171) |

## 17. R13 MongoDB 操作日志

验证内部操作结果和外部应用的日志读写请求。用模拟存储检查参数、调用次数和返回内容。真实 MongoDB 的写入、去重、排序和时间过滤留到集群联调阶段。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R13-01 内部日志 | I | 部门新增成功，删除根部门失败 | 记录操作名、成功或失败结果，不带原始请求 | 部分，验证送往日志存储的内容。[`SecurityCases.auditOutcome`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L68) |
| BE-R13-02 接入日志 | A/S | 合法写入、分页查询及携带敏感字段的写入 | 合法请求按当前应用处理，敏感请求被拒绝 | 部分，未连接真实 MongoDB。[`SecurityCases.auditRequest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L88) |
| BE-R13-03 课程上下文与日期校验 | A | 课程上下文编号无效，操作对象为课程，提交有效学期信息。查询时另试起止时刻相同、倒序和缺少时区 | 从操作对象取得课程编号，保留学期编号，不返回班级编号。允许同一时刻，倒序或缺少时区时拒绝 | [`SecurityCases.auditRequest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L88)、[`SecurityCases.auditTimeBounds`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L146) |
| BE-R13-04 日志摘要 | A | 用不同请求编号分别写入 1、499、500 个字符的摘要，另试空串、全空白和 501 个字符 | 合法请求各返回 201，送入存储和返回的摘要均完整。其余返回 400 `INVALID_INPUT`，不调用写入方法 | [`SecurityCases.auditRequest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L88) |
| BE-R13-05 查询时间 | A | 只给起点或终点。两端均给出时，终点比起点早 1 毫秒、相等但时区不同、晚 1 毫秒。另试缺少时区 | 时间倒置或缺少时区返回 400，不访问存储。其余返回 200，传给存储的时间范围与输入一致 | [`SecurityCases.auditTimeBounds`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L146) |

## 18. R14 MVC 三种实现的一致性

三套实现分别执行同一组用例，比较各实现是否满足相同的验收条件。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R14-01 三套实现 | A/R | 对同一批请求分别启用 Structured、DDD、FullPower | 三套实现满足相同的状态码、业务结果及回滚断言 | [Structured](../../rbac2-MVC/src/test/java/com/rbac2/unified/StructuredTest.java)、[DDD](../../rbac2-MVC/src/test/java/com/rbac2/unified/DddTest.java)、[FullPower](../../rbac2-MVC/src/test/java/com/rbac2/unified/FullPowerTest.java) |

## 19. R15 MVC 与 WebFlux 双工程一致性

验证四条高频路由的响应和会话失效行为，共用数据库与缓存的真实部署联调另行记录。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R15-01 双工程高频契约 | A/S | 分别请求四个高频接口，检查未登录及注销后读取 | 未认证返回 401，已认证身份和授权语义一致 | 部分，两端独立执行，未共享真实缓存。[`HighFrequencyTest.revokedSession`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L115)、[`SessionCases.identity`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L44)、[`HighFrequencyTest.identity`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L124)、[`SessionCases.permissionDecision`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L55)、[`HighFrequencyTest.permissionDecision`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L137)、[`SessionCases.apiDecision`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L63)、[`HighFrequencyTest.apiDecision`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L149)、[`SessionCases.logoutRevokesOnlyCurrentSession`](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L18) |
| BE-R15-02 会话有效性 | D/S/A | 令牌中的用户或应用与会话不符、会话过期，或依次停用再恢复账号和应用 | 失效期间拒绝认证，接口返回 401。恢复后，归属正确且尚未到期的原会话重新可用 | 单元 [`AccessBusinessTest.tokenMismatch`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L60)、[`AccessBusinessTest.accountStatus`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L71)、[`AccessBusinessTest.applicationStatus`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L84)<br>接口 [`HighFrequencyTest.invalidSession`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L186)、[`HighFrequencyTest.disabledAccount`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L194) |

## 20. R16 架构约束与开闭原则

在不修改核心流程的条件下，向三套校验器分别提供一个新策略，验证策略选择与拒绝原因传递。

| 用例 | 类型 | 等价类/输入 | 预期 | 自动化 |
|---|---|---|---|---|
| BE-R16-01 约束策略扩展 | N/D | 向校验流程注入测试策略，输入符合该策略拒绝条件的授权数据 | 在不修改核心校验流程时识别新策略并返回对应违规原因 | 单元 [`StrategyExtensionTest.structuredExtension`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java#L34)、[`StrategyExtensionTest.dddExtension`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java#L57)、[`StrategyExtensionTest.fullpowerExtension`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java#L73) |

## 21. 需求追踪矩阵

[需求规格说明书](../01-requirements/需求规格说明书.md)中的 126 项需求均在下表中列出。按编号可查到后端用例、前端测试或集群联调时的验收安排。后端用例的输入、预期和测试方法见第 4～20 节。编号区间沿用首项前缀，例如 `BE-R5a-03～08` 表示 `BE-R5a-03` 至 `BE-R5a-08`。

“单元测试示例”列提供对应方法的源码链接。破折号表示此处未列独立单元测试，可按关联用例查看其他验证方式。各方法实际断言的范围见用例表，真实环境验收安排见第 22 节。

### 21.1 按需求编号查找

| 需求编号 | 验证重点 | 关联用例、前端测试或验收安排 | 单元测试示例 |
|---|---|---|---|
| ACC-01 | 初始管理员和已有用户 | BE-COM-04 | — |
| ACC-02 | 菜单、按钮和本人查询 | BE-R5-03。[菜单授权](../../frontend/e2e/app.spec.ts#L38)、[无权操作](../../frontend/e2e/app.spec.ts#L99) | — |
| ACC-03 | 管理端凭据、应用归属和操作权限 | BE-COM-01、BE-R4-01～03、BE-R4-09、BE-R5-01～03、BE-R7-01～03 | — |
| ACC-04 | 个人管理范围与整批越界 | BE-R4e-03、BE-R5-06、BE-R5a-05、BE-R5c-06、BE-R5e-01～05、BE-R5i-08 | [`transferUser`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151) |
| ACC-05 | 完整部门树与用户管理范围 | BE-R4a-03、BE-R5-06、BE-R3-01 | — |
| ACC-06 | 按应用隔离身份与资格 | BE-R2-01～03、BE-R5l-07、BE-R7e-04 | [`isolateApplications`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L117) |
| COM-01 | 正整数编号、空列表、空项及重复项 | BE-COM-02、BE-R4-04、BE-R4-07、BE-R5-04、BE-R5-11、BE-R5h-03、BE-R5h-05、BE-R5i-05、BE-R7-04、BE-R10-08 | [`replaceDirectRoles`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L179) |
| COM-02 | 各类名称长度 | BE-COM-06、BE-R4-06、BE-R4c-01～02、BE-R5-09、BE-R5d-01、BE-R6-05、BE-R7-07、BE-R7c-01～02 | — |
| COM-03 | 应用编码格式和长度 | BE-R5l-08～09、BE-R7c-01～02、BE-R7c-06～08 | — |
| COM-04 | 权限和接口标识 | BE-R2-04、BE-R5l-10、BE-R8-04、BE-R9-03 | — |
| COM-05 | 分页大小、末页和越界页 | BE-R5a-01、BE-R5a-09～10、BE-R5a-12 | — |
| COM-06 | 组合筛选、排序和关键字长度 | BE-R5a-01、BE-R5a-03～08、BE-R5a-11～12、BE-R9-07 | [`filterApiList`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L127) |
| COM-07 | 初始状态、重复启停与编辑 | BE-COM-05、BE-R5f-04、BE-R7e-07～08 | — |
| COM-08 | 资料替换和专用操作 | BE-R5-12、BE-R5h-02～03、BE-R7d-01～04 | [`replaceDirectRoles`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L179) |
| COM-09 | 成功状态码、拒绝与正常否定结果 | BE-R1-01、BE-R2-02～03、BE-R4c-01、BE-R4f-01、BE-R13-04 | — |
| ERR-01 | 参数不合法返回 400 | BE-COM-02、BE-R4-04～08、BE-R5-07～12、BE-R5d-06、BE-R7-06～07 | — |
| ERR-02 | 身份验证失败返回 401 | BE-COM-01、BE-R1-01～03、BE-R15-02 | [`credentialsFirst`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L50) |
| ERR-03 | 登录或操作受限返回 403 | BE-R4-03、BE-R5-03、BE-R5-06、BE-R5e-02～03、BE-R7c-04 | [`transferUser`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151) |
| ERR-04 | 资源不存在返回 404 | BE-COM-03、BE-R4b-03、BE-R5-05、BE-R5h-06、BE-R5i-07、BE-R7-05、BE-R9-06 | [`rejectForeignPermission`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L115) |
| ERR-05 | 业务冲突和约束违规返回 409 | BE-R4e-04～08、BE-R6-01～02、BE-R9-01、BE-R10-16 | [`rejectCycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L44) |
| ERR-06 | 完整性错误与日志服务异常 | BE-R11-02。真实日志服务不可用时的 503 响应见第 22 节 | — |
| AUT-01 | 登录参数和唯一目标应用 | BE-R1-02。[登录请求](../../frontend/e2e/app.spec.ts#L4) | — |
| AUT-02 | 凭据和目标登录资格 | BE-R1-02、BE-R5d-04～05、BE-R7c-04、BE-R7e-02 | [`loginIsApplicationSpecific`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L61)、[`statusGatesLogin`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L75) |
| AUT-03 | 单应用令牌与会话隔离 | BE-R1-01、BE-R4-02、BE-R5-02、BE-R15-02 | [`tokenMismatch`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L60) |
| AUT-04 | 会话到期与失效 | BE-R1-03、BE-R7e-03、BE-R15-02 | [`sessionExpiry`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L50)、[`accountStatus`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L71)、[`applicationStatus`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L84) |
| AUT-05 | 停用、恢复及单独撤销登录权限 | BE-R5f-01～02、BE-R5l-12～13、BE-R7e-01～05、BE-R15-02 | [`loginAndOperationAreIndependent`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L100) |
| AUT-06 | 只注销当前会话 | BE-R1-01、BE-R15-01 | [`logoutIsSessionSpecific`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L147) |
| AUT-07 | 登录跳转、刷新和恢复失败 | [浏览器登录及退出](../../frontend/e2e/app.spec.ts#L4)、[会话恢复及断网](../../frontend/src/stores/session.test.ts#L37) | — |
| ORG-01 | 部门树和详情 | BE-R4a-01～03、BE-R4b-01～03 | — |
| ORG-02 | 新增部门和根节点限制 | BE-R4-05～08、BE-R4c-01～04 | [`uniqueRoot`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L65) |
| ORG-03 | 改名、迁移及防止成环 | BE-R4d-01～03、BE-R4e-01～09 | [`moveSubtree`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L99)、[`moveToRoot`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L115)、[`rejectedMoveKeepsNameAndParent`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L75) |
| ORG-04 | 删除部门和解除引用 | BE-R4f-01～07 | [`departmentDeletion`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129) |
| USR-01 | 查询和组合筛选 | BE-R5a-01～12、BE-R5b-01～03 | [`userQueryScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L139) |
| USR-02 | 直属、下级和管理范围 | BE-R5a-02～05、BE-R5b-01 | [`userQueryScope`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L139) |
| USR-03 | 账号、姓名、手机号与唯一性 | BE-R5-08～10、BE-R5c-01～03、BE-R5d-01～03 | — |
| USR-04 | 初始密码、所属部门与初始授权 | BE-R5-11、BE-R5b-03、BE-R5c-01～06 | — |
| USR-05 | 修改资料、密码和跨部门调动 | BE-R5d-01～06、BE-R5e-01～05 | [`transferUser`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151) |
| USR-06 | 账号启停和授权保留 | BE-R5b-02、BE-R5f-01～04、BE-R5h-10 | [`restoreUserOverCapacity`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L46) |
| USR-07 | 删除账号和会话清理 | BE-R5g-01～04 | [`userDeletion`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L167) |
| USR-08 | 本人账号的额外警告与取消 | [停用和删除本人账号](../../frontend/e2e/organization.spec.ts#L132) | — |
| APP-01 | 应用列表与详情 | BE-R7a-01～02、BE-R7b-01～02 | — |
| APP-02 | 登记、编码唯一与改名 | BE-R7c-01～02、BE-R7c-05～09、BE-R7d-01～04 | — |
| APP-03 | 新应用登录资格 | BE-R7c-03～04、BE-R8-07、BE-R9-02 | [`standaloneLogin`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L48) |
| APP-04 | 应用启停及影响 | BE-R7e-01～08 | [`restoreApplicationWithMutex`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L66) |
| APP-05 | 删除前解除引用和会话清理 | BE-R7f-01～07 | [`applicationReferences`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L38) |
| PER-01 | 权限目录和详情 | BE-R8-02、BE-R8-04 | — |
| PER-02 | 名称、标识和关联配置 | BE-COM-06、BE-R8-02、BE-R8-04、BE-R9-02 | — |
| PER-03 | 菜单、按钮与登录权限的归属 | BE-R8-01、BE-R8-03、BE-R8-05、BE-R8-07～08 | [`menuOwnership`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L58) |
| PER-04 | 菜单转换与改挂回滚 | BE-R8-03、BE-R8-06 | [`separateMenuSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L145) |
| PER-05 | 停用菜单或权限 | BE-R8-01、BE-R5j-05、BE-R5k-04、BE-R10-15 | [`inheritedMenu`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L129) |
| PER-06 | 权限删除和关联保护 | BE-R8-01～02、BE-R8-09、BE-R9-02 | [`permissionReferences`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L76) |
| API-01 | 应用内清单与详情 | BE-R9-01、BE-R9-04、BE-R9-07。[接口清单](../../frontend/e2e/app.spec.ts#L153) | [`filterApiList`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L127) |
| API-02 | 标识、路径和关联列表 | BE-R9-03～04。[两个入口均拦截第 513 个字符](../../frontend/e2e/app.spec.ts#L258) | — |
| API-03 | 同应用两组唯一键 | BE-R9-01 | [`uniqueOperationAndRoute`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L86) |
| API-04 | 多对多关联及最后一个有效来源 | BE-R5j-08、BE-R9-02、BE-R9-05～06 | [`rejectForeignPermission`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L115) |
| API-05 | 权限保存失败后复用已登记接口 | [选择已有接口](../../frontend/e2e/app.spec.ts#L137)、[登记成功后权限保存失败](../../frontend/e2e/app.spec.ts#L381) | — |
| API-06 | 删除前解除权限关联 | BE-R9-02。[关联时禁止删除](../../frontend/e2e/app.spec.ts#L153) | [`unlinkOnePermission`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L99) |
| ROL-01 | 角色查询与停用筛选 | BE-R6-01。[关键字长度](../../frontend/e2e/app.spec.ts#L346) | — |
| ROL-02 | 角色名、描述和重名 | BE-R6-01、BE-R6-05 | — |
| ROL-03 | 角色授权与多应用来源 | BE-R5j-07、BE-R5k-03、BE-R6-03 | [`filterSourcesByApplication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L110) |
| ROL-04 | 多级继承及成环 | BE-R6-02～03、BE-R5j-03 | [`rejectCycle`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L44) |
| ROL-05 | 按钮依赖的菜单 | BE-R8-01、BE-R8-03、BE-R8-06 | [`inheritedMenu`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L129) |
| ROL-06 | 菜单勾选和直接、继承来源 | [菜单联动](../../frontend/src/domain/role-config.test.ts#L41)、[来源并存与保存失败](../../frontend/e2e/app.spec.ts#L171) | — |
| ROL-07 | 停用角色及生效路径 | BE-R5h-10、BE-R5j-04～06、BE-R6-03 | [`directRoleSurvives`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L94) |
| ROL-08 | 角色删除保护 | BE-R6-01、BE-R6-04 | [`roleReferences`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L162) |
| ASN-01 | 目录权限和授权操作 | [无分配权](../../frontend/e2e/organization.spec.ts#L63)、[无角色查看权](../../frontend/e2e/organization.spec.ts#L75)、[仅按编号查询](../../frontend/e2e/organization.spec.ts#L122) | — |
| ASN-02 | 完整替换和清空直接角色 | BE-R5h-01～06。[清空确认](../../frontend/e2e/organization.spec.ts#L89) | [`replaceDirectRoles`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L179)、[`retainInheritedRole`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L206) |
| ASN-03 | 停用用户与停用角色 | BE-R5h-10 | — |
| ASN-04 | 批量操作的选择和提交 | BE-R5i-01～03、BE-R5i-05～06。[未选与已选用户](../../frontend/e2e/organization.spec.ts#L107) | [`grantOnlyMissingRole`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L223) |
| ASN-05 | 增授、撤销与重复提交 | BE-R5i-01～05 | [`grantOnlyMissingRole`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L223) |
| ASN-06 | 整批范围检查、合并和回滚 | BE-R5i-07～12 | [`rejectMixedScopeBatch`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L248)、[`batchCooccurrence`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L94) |
| EFF-01 | 直接与继承角色 | BE-R5h-04、BE-R5j-02～06 | [`directRoleSurvives`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L94) |
| EFF-02 | 权限生效条件 | BE-R5j-04～06、BE-R5k-04、BE-R7e-01、BE-R8-01、BE-R8-06、BE-R2-02 | [`menuDependency`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L98) |
| EFF-03 | 去重和来源路径 | BE-R5j-02～05、BE-R5k-03、BE-R6-03 | [`diamondSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L59) |
| EFF-04 | 管理端查看授权与失效项 | BE-R5-06、BE-R5j-01～08。[角色详情](../../frontend/e2e/app.spec.ts#L196) | [`inactiveSources`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L79) |
| EFF-05 | 按应用筛选授权 | BE-R5j-07、BE-R5j-09、BE-R5k-05 | [`filterSourcesByApplication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L110) |
| OWN-01 | 本人有效权限和来源 | BE-R5-03、BE-R5k-01～06 | [`filterSourcesByApplication`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L110) |
| OWN-02 | 登录资格与访问预览 | BE-R5-03、BE-R5l-01～04、BE-R5l-08～09、BE-R5l-11～13 | [`loginAndOperationAreIndependent`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L100) |
| OWN-03 | 指定接口及应用隔离 | BE-R5l-05～07、BE-R5l-10、BE-R5l-13 | [`loginAndOperationAreIndependent`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L100) |
| CST-01 | 约束筛选和占用情况 | BE-R10-07、BE-R10-11。[总数与可见名单](../../frontend/e2e/app.spec.ts#L204) | — |
| CST-02 | 约束名称、类型和成员 | BE-COM-06、BE-R10-08。[两个前置项](../../frontend/e2e/app.spec.ts#L212) | — |
| CST-03 | 以现有授权检验新规则 | BE-R10-11、BE-R10-15、BE-R10-18～19。[显示冲突名单](../../frontend/e2e/constraint-conflicts.spec.ts) | [`directPermissionKeepsSeat`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L83) |
| CST-04 | 编辑、重新启用与删除 | BE-R10-07、BE-R10-09、BE-R10-15 | [`directPermissionKeepsSeat`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L83) |
| CST-05 | 上限取值和占用边界 | BE-R10-01、BE-R10-04、BE-R10-10～12、BE-R10-15。[−1 改为 0、2147483648 改为 2147483647](../../frontend/e2e/app.spec.ts#L294) | [`cardinality`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56) |
| CST-06 | 互斥与共现成员数 | BE-R10-08、BE-R10-13～14 | — |
| CST-07 | 间接成环及停用规则 | BE-R10-09 | — |
| CST-08 | 多规则与逐级前置 | BE-R10-16～17 | [`chainedPrerequisites`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L125) |
| CST-09 | 启用对象和授权变更 | BE-R5f-03、BE-R7e-06、BE-R10-02、BE-R10-05、BE-R10-15 | [`restoreApplicationWithMutex`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L66) |
| CST-10 | 整批结果及多条违规信息 | BE-R5i-09～12、BE-R10-16、BE-R10-20。[逐条显示原因](../../frontend/src/api/http.test.ts#L68) | [`multipleViolations`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L112) |
| UR-01 | 人数上限与多路径去重 | BE-R5i-09～10、BE-R10-01、BE-R10-12、BE-R10-18 | [`batchCardinality`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L80) |
| UR-02 | 有效角色互斥 | BE-R5h-07、BE-R10-02、BE-R10-16、BE-R10-20 | [`inheritedMutex`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L52) |
| UR-03 | 角色共现及继承满足 | BE-R5h-08～09、BE-R10-03、BE-R10-13、BE-R10-17～18 | [`inheritedPrerequisite`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L63) |
| RP-01 | 直接占用与释放 | BE-R10-04、BE-R10-11～12、BE-R10-15 | [`cardinality`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56) |
| RP-02 | 直接及继承权限互斥 | BE-R7e-06、BE-R10-05、BE-R10-19 | [`mutex`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L91) |
| RP-03 | 权限共现与继承补齐 | BE-R10-06、BE-R10-14、BE-R10-20 | [`cooccurrence`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L115) |
| CHK-01 | 身份与权限清单 | BE-R2-01、BE-R15-01 | — |
| CHK-02 | 单项权限判断 | BE-R2-02、BE-R2-04、BE-R15-01 | [`menuDependency`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L98) |
| CHK-03 | 接口清单去重和撤权 | BE-R2-03、BE-R9-05、BE-R15-01 | [`apiDecision`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L113) |
| CHK-04 | 单项接口判断 | BE-R2-03～04、BE-R9-02、BE-R9-05、BE-R15-01 | [`lastGrant`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L128) |
| DIR-01 | 逐层查询部门 | BE-R3-01 | — |
| DIR-02 | 直属用户范围 | BE-R3-01 | — |
| DIR-03 | 按统一编号查询用户 | BE-R3-01 | — |
| LOG-01 | 外部日志请求与摘要长度 | BE-R13-02、BE-R13-04 | — |
| LOG-02 | 拒绝敏感字段 | BE-R13-02 | — |
| LOG-03 | 日志归属和操作人 | BE-R13-02。跨应用写入留待集群联调 | — |
| LOG-04 | 同应用重试、不同应用同编号 | 集群联调时用真实 MongoDB 核对唯一性与首次记录 | — |
| LOG-05 | 外部日志查询范围 | BE-R13-02。集群联调时核对隔离、筛选及排序 | — |
| LOG-06 | 时间参数与闭区间 | BE-R13-03、BE-R13-05。集群联调时核对起止时刻及区间外 1 毫秒的记录 | — |
| LOG-07 | 课程上下文及回退 | BE-R13-03 | — |
| LOG-08 | 内部日志及处理结果 | BE-R5d-04、BE-R13-01 | — |
| SEC-01 | 密码摘要 | BE-R5d-04～06、BE-R11-01 | — |
| SEC-02 | 姓名与手机号的存储和读取 | BE-R11-01 | — |
| SEC-03 | 三类数据的完整性 | BE-R5d-04、BE-R11-02 | — |
| SEC-04 | 令牌有效性及会话归属 | BE-COM-01、BE-R1-03、BE-R15-02 | [`tokenMismatch`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L60) |
| QUA-01 | 三种业务实现 | BE-R14-01 | — |
| QUA-02 | 双工程构建与高频业务结果 | BE-R15-01～02。集群联调时用同一会话比对 | — |
| QUA-03 | 读缓存与授权变更 | BE-R9-05、BE-R12-01～02。集群联调时核对跨工程命中、失效和过期 | — |
| QUA-04 | 日志存储和历史检索 | BE-R13-01～02、BE-R13-05。集群联调时核对真实读写与异常 | — |
| QUA-05 | 新增约束策略 | BE-R16-01 | [`dddExtension`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java#L57) |
| QUA-06 | 双工程独立运行 | BE-R14-01、BE-R15-01。集群联调时分别验证单工程运行 | — |
| QUA-07 | 集群部署和课程系统对接 | 集群联调时核对统一身份、撤销最后一项授权和退出后的令牌失效 | — |
| UI-01 | 导航宽度与菜单授权 | [900 和 901 像素切换、遮罩与选页收起](../../frontend/e2e/app.spec.ts#L316) | — |
| UI-02 | 确认、取消及失败后的表单 | [删除确认](../../frontend/e2e/organization.spec.ts#L53)、[清空确认](../../frontend/e2e/organization.spec.ts#L89)、[取消不提交](../../frontend/e2e/organization.spec.ts#L132)、[保存失败保留选择](../../frontend/e2e/app.spec.ts#L171) | — |
| UI-03 | 页面搜索上限和接口边界 | BE-R5a-08、BE-R5a-11。[四个搜索框分别输入 100、101 和 128、129 个字符](../../frontend/e2e/app.spec.ts#L346) | — |
| UI-04 | 加锁菜单、直接访问和返回 | BE-R5-03。[全部加锁、点击或直接访问不请求业务数据](../../frontend/e2e/app.spec.ts#L38)、[转到有权页面](../../frontend/e2e/app.spec.ts#L54)、[返回我的权限](../../frontend/e2e/app.spec.ts#L67)、[撤权后刷新](../../frontend/e2e/app.spec.ts#L87) | — |
| UI-05 | 无权提示与未选择时禁用 | [点击和回车仅提示无权，不打开表单或发请求](../../frontend/e2e/app.spec.ts#L99)、[3499 毫秒仍可见，3500 毫秒开始消失](../../frontend/e2e/app.spec.ts#L362)、[无权时提示](../../frontend/e2e/organization.spec.ts#L63)、[有权未选时禁用](../../frontend/e2e/organization.spec.ts#L107) | — |

### 21.2 按后端测试组统计

每条后端设计用例只计一次，部分覆盖计入设计数。前端测试与待联调事项单列，不计入后端设计数。

| 测试组 | 需求规格说明书编号 | 对应用例或技术要求 | 设计数 | 部分覆盖 | 测试类或接口 |
|---|---|---|---:|---:|---|
| COM | ACC-01、ACC-03、COM-01、COM-02、COM-07、ERR-01、ERR-02、ERR-04、PER-02、CST-02、SEC-04 | 初始化、认证、参数及资源状态 | 6 | 0 | `BoundaryCases` |
| R1 | COM-09、ERR-02、AUT-01、AUT-02、AUT-03、AUT-04、AUT-06、SEC-04 | `SessionUseCase` | 3 | 0 | `AccessBusinessTest`、`LoginBusinessTest`、`SessionCases` |
| R2 | ACC-06、COM-04、COM-09、EFF-02、CHK-01、CHK-02、CHK-03、CHK-04 | `PermissionCheckUseCase` | 4 | 0 | `AccessBusinessTest`、`HighFrequencyTest`、`SessionCases` |
| R3 | ACC-05、DIR-01、DIR-02、DIR-03 | `IdentityDirectoryUseCase` | 1 | 0 | `SessionCases` |
| R4 | ACC-03、COM-01、COM-02、ERR-01、ERR-03、AUT-03、ORG-02 | `DepartmentUseCase` | 9 | 0 | `BoundaryCases`、`DepartmentCases` |
| R4a / R4b | ACC-05、ERR-04、ORG-01 | `listDepartments` / `getDepartment` | 6 | 0 | `BoundaryCases`、`DepartmentCases` |
| R4c | COM-02、COM-09、ORG-02 | `createDepartment` | 4 | 0 | `OrganizationBusinessTest`、`DepartmentCases` |
| R4d / R4e | ACC-04、ERR-05、ORG-03 | `updateDepartment` | 12 | 0 | `OrganizationBusinessTest`、`DepartmentCases` |
| R4f | COM-09、ORG-04 | `deleteDepartment` | 7 | 0 | `OrganizationBusinessTest`、`BoundaryCases`、`DepartmentCases` |
| R5 | ACC-02、ACC-03、ACC-04、ACC-05、COM-01、COM-02、COM-08、ERR-01、ERR-03、ERR-04、AUT-03、USR-03、USR-04、EFF-04、OWN-01、OWN-02、UI-04 | `UserUseCase` | 12 | 0 | `BoundaryCases`、`SecurityCases`、`UserCases` |
| R5a / R5b | ACC-04、COM-05、COM-06、USR-01、USR-02、USR-04、USR-06、UI-03 | `listUsers` / `getUser` | 15 | 0 | `OrganizationBusinessTest`、`BoundaryCases`、`DepartmentCases`、`SecurityCases`、`UserCases` |
| R5c | ACC-04、USR-03、USR-04 | `createUser` | 6 | 0 | `SecurityCases`、`UserCases` |
| R5d / R5e | ACC-04、AUT-02、COM-02、ERR-01、ERR-03、LOG-08、SEC-01、SEC-03、USR-03、USR-05 | `updateUser` | 11 | 0 | `OrganizationBusinessTest`、`DepartmentCases`、`SecurityCases`、`UserCases` |
| R5f / R5g | COM-07、AUT-05、USR-06、USR-07、CST-09 | `changeUserStatus` / `deleteUser` | 8 | 0 | `OrganizationBusinessTest`、`StatusBusinessTest`、`ConstraintCases`、`UserCases` |
| R5h / R5i | ACC-04、COM-01、COM-08、ERR-04、USR-06、ROL-07、ASN-02、ASN-03、ASN-04、ASN-05、ASN-06、EFF-01、CST-10、UR-01、UR-02、UR-03 | `replaceUserRoles` / `batchAssignRoles` | 22 | 0 | `AuthorizationBusinessTest`、`OrganizationBusinessTest`、`BoundaryCases`、`ConstraintCases`、`RoleCases`、`SecurityCases`、`UserCases` |
| R5j / R5k | PER-05、API-04、ROL-03、ROL-04、ROL-07、EFF-01、EFF-02、EFF-03、EFF-04、EFF-05、OWN-01 | `getUserAuthorization` / `getMyAuthorization` | 15 | 0 | `RoleBusinessTest`、`ApplicationCases`、`BoundaryCases`、`RoleCases`、`UserCases` |
| R5l | ACC-06、COM-03、COM-04、AUT-05、OWN-02、OWN-03 | `previewMyAccess` | 13 | 0 | `LoginBusinessTest`、`ApplicationCases`、`BoundaryCases` |
| R6 | COM-02、ERR-05、ROL-01、ROL-02、ROL-03、ROL-04、ROL-07、ROL-08、EFF-03 | `RoleUseCase` | 5 | 0 | `RoleBusinessTest`、`RoleCases` |
| R7 | ACC-03、COM-01、COM-02、ERR-01、ERR-04 | `ApplicationUseCase` | 7 | 0 | `ApplicationCases`、`BoundaryCases` |
| R7a / R7b | APP-01 | `listApplications` / `getApplication` | 4 | 0 | `ApplicationCases` |
| R7c | COM-02、COM-03、ERR-03、AUT-02、APP-02、APP-03 | `createApplication` | 9 | 0 | `LoginBusinessTest`、`ApplicationCases` |
| R7d | COM-08、APP-02 | `updateApplication` | 4 | 0 | `ApplicationCases` |
| R7e | ACC-06、COM-07、AUT-02、AUT-04、AUT-05、APP-04、EFF-02、CST-09、RP-02 | `changeApplicationStatus` | 8 | 0 | `LoginBusinessTest`、`StatusBusinessTest`、`ApplicationCases`、`ConstraintCases` |
| R7f | APP-05 | `deleteApplication` | 7 | 0 | `CatalogBusinessTest`、`ApplicationCases`、`CatalogCases` |
| R8 | COM-04、APP-03、PER-01、PER-02、PER-03、PER-04、PER-05、PER-06、ROL-05、EFF-02 | `PermissionUseCase` | 9 | 0 | `CatalogBusinessTest`、`RoleBusinessTest`、`CatalogCases` |
| R9 | COM-04、COM-06、ERR-04、ERR-05、APP-03、PER-02、PER-06、API-01、API-02、API-03、API-04、API-06、CHK-03、CHK-04、QUA-03 | `ApiUseCase` | 7 | 0 | `CatalogBusinessTest`、`LoginBusinessTest`、`CatalogCases` |
| R10 | COM-01、ERR-05、PER-05、CST-01、CST-02、CST-03、CST-04、CST-05、CST-06、CST-07、CST-08、CST-09、CST-10、UR-01、UR-02、UR-03、RP-01、RP-02、RP-03 | `ConstraintUseCase` | 20 | 0 | `AuthorizationBusinessTest`、`ConstraintBusinessTest`、`StatusBusinessTest`、`ConstraintCases` |
| R11 | ERR-06、SEC-01、SEC-02、SEC-03 | 密码存储、个人信息加密、数据签名 | 2 | 0 | `HighFrequencyTest`、`SecurityCases` |
| R12 | QUA-03 | 高频查询缓存与失效 | 2 | 2 | `HighFrequencyTest`、`RoleCases` |
| R13 | COM-09、LOG-01、LOG-02、LOG-03、LOG-05、LOG-06、LOG-07、LOG-08、QUA-04 | 内部操作与 `AuditLogUseCase` | 5 | 2 | `SecurityCases` |
| R14 | QUA-01、QUA-06 | Structured、DDD、FullPower | 1 | 0 | StructuredTest、DddTest、FullPowerTest |
| R15 | ERR-02、AUT-03、AUT-04、AUT-05、AUT-06、CHK-01、CHK-02、CHK-03、CHK-04、SEC-04、QUA-02、QUA-06 | 四个高频接口的请求、响应和鉴权结果 | 2 | 1 | `AccessBusinessTest`、`HighFrequencyTest`、`SessionCases` |
| R16 | QUA-05 | 可扩展的约束策略 | 1 | 0 | `StrategyExtensionTest` |
| 合计 | — | 全部 | 247 | 5 | 两个工程 |

## 22. 集群联调阶段的验收安排

本轮只执行本地自动化测试。涉及真实服务的集成测试统一留到集群联调阶段。本轮部分覆盖的 5 条用例为 BE-R12-01、BE-R12-02、BE-R13-01、BE-R13-02 和 BE-R15-01。

| 范围 | 本地已验证 | 集群联调时执行，尚未验收 |
|---|---|---|
| MySQL | 在 H2 中验证 JPA 和 R2DBC 读写。MVC 复用 V2 初始权限 | 在独立的 MySQL 测试库执行全部 Flyway 迁移，核对函数索引、唯一键、外键和事务回滚 |
| Redis · QUA-03 | 使用内存缓存和可控版本值检查命中、撤权及重新读取 | 两工程共用 Redis，交替请求四个高频接口。核对用户和应用隔离、撤权后立即失效、令牌注销及 5 分钟过期 |
| MongoDB · LOG-03、LOG-04、LOG-05、LOG-06、QUA-04 | 检查身份归属、摘要、时间参数、调用次数和结果映射 | 两应用使用同一请求编号，甲再以原编号换摘要重试。各自只查到本应用的一条原记录，甲的编号、摘要、操作人和时间均不变。另查索引、同毫秒排序、区间两端及区间外 1 毫秒的记录。存储不可用时核对 503 |
| 共享会话 · QUA-02、QUA-06 | 三套 MVC 实现执行相同场景，WebFlux 独立验证四个高频接口 | 共用数据库和 Redis，分别验证单工程运行。用同一令牌和请求逐项比较两端的响应状态、身份、权限、API 清单和单项判断 |
| Swarm 与课程系统 · QUA-07 | 本地验证最后一个 API 授权来源消失时的鉴权结果 | 在 Swarm 集群中用统一账号登录课程系统并比对身份。撤去最后一个有效来源后，原会话再次检查该 API 应被拒绝。退出后两端均应拒绝原令牌 |
| 浏览器与后端 | 浏览器使用模拟接口检查菜单、提示、确认框和请求内容 | 以真实账号完成授权、撤权和账号停用，刷新后核对页面和会话。另核对权限保存失败后，已登记的 API 仍可重新查询和选用 |

审计接口的测试环境先为权限中心登记 `writeAuditLog`、`listAuditLogs`，并关联测试账号持有的权限。当前 V2 种子数据没有这两个标识。外部系统联调时，应按实际应用核对接口登记和权限配置。测试环境中的登记不会写入部署数据库。

## 23. 运行与结果

以下命令在仓库根目录执行，使用 JDK 21 和 Maven。本轮使用离线模式（`-o`），各工程的 `target/surefire-reports/` 保存逐方法结果。

### 23.1 单独运行业务单元测试

下面两条命令只运行各工程中的 `*BusinessTest`，无需配置数据服务。

```shell
mvn -f rbac2-MVC/pom.xml test "-Dtest=*BusinessTest"
mvn -f rbac2-WebFlux/pom.xml test "-Dtest=*BusinessTest"
```

抽查一条需求时，可从[追踪矩阵](#211-按需求编号查找)打开方法，在 IDE 中直接运行，或按 `测试类#方法名` 选择。以下命令只验证基数约束。

```shell
mvn -f rbac2-MVC/pom.xml test "-Dtest=ConstraintBusinessTest#cardinality"
```

本轮该方法的 12 组输入全部通过。每组输入都执行 Structured、DDD 和 FullPower 三套实现，JUnit 按输入组数计为 12 项。互斥和共现另有 10 组和 14 组。实际运行次数与设计用例数分开统计。

| 工程 | 业务单元测试 | 执行 | 通过 | 失败 | 错误 | 跳过 |
|---|---|---:|---:|---:|---:|---:|
| MVC | [`LoginBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java) | 7 | 7 | 0 | 0 | 0 |
| MVC | [`OrganizationBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java) | 12 | 12 | 0 | 0 | 0 |
| MVC | [`RoleBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java) | 8 | 8 | 0 | 0 | 0 |
| MVC | [`CatalogBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java) | 8 | 8 | 0 | 0 | 0 |
| MVC | [`ConstraintBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java) | 36 | 36 | 0 | 0 | 0 |
| MVC | [`AuthorizationBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java) | 6 | 6 | 0 | 0 | 0 |
| MVC | [`StatusBusinessTest`](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java) | 3 | 3 | 0 | 0 | 0 |
| WebFlux | [`AccessBusinessTest`](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java) | 6 | 6 | 0 | 0 | 0 |
| 合计 | 8 个业务测试类 | 86 | 86 | 0 | 0 | 0 |

### 23.2 后端全量回归

两个工程分别构建。下表包含第 23.1 节的业务单元测试。原有 3 项策略扩展测试也独立运行，单列统计。其余测试通过 MockMvc 或 WebTestClient 请求接口，使用 H2 内存数据库。

```shell
mvn -f rbac2-MVC/pom.xml clean verify
mvn -f rbac2-WebFlux/pom.xml clean verify
```

复查同一规则的接口行为时，选择对应的契约测试类。以下命令验证 Structured 实现如何处理整批授权超限。

```shell
mvn -f rbac2-MVC/pom.xml test "-Dtest=StructuredTest#batchLimit"
```

WebFlux 完整性测试主动构造三类签名不一致的数据，预期返回 500，并断言响应不包含权限数据。此类测试会触发异常日志。

| 工程 | 测试类 | 执行 | 失败 | 错误 | 跳过 |
|---|---|---:|---:|---:|---:|
| rbac2-MVC | 业务单元测试（7 个测试类） | 80 | 0 | 0 | 0 |
| rbac2-MVC | `DddTest` | 85 | 0 | 0 | 0 |
| rbac2-MVC | `FullPowerTest` | 85 | 0 | 0 | 0 |
| rbac2-MVC | `StrategyExtensionTest` | 3 | 0 | 0 | 0 |
| rbac2-MVC | `StructuredTest` | 85 | 0 | 0 | 0 |
| rbac2-WebFlux | `AccessBusinessTest` | 6 | 0 | 0 | 0 |
| rbac2-WebFlux | `HighFrequencyTest` | 18 | 0 | 0 | 0 |
| 合计 | 全部 | 362 | 0 | 0 | 0 |

### 23.3 前端测试

前端使用项目已安装的依赖和 Chrome，在仓库根目录执行以下命令。Playwright 通过本地开发服务器加载页面，使用模拟接口检查浏览器行为及请求内容。

```shell
npm --prefix frontend run test
npm --prefix frontend run test:e2e
```

| 测试工具 | 测试范围 | 执行 | 通过 | 失败 | 跳过 |
|---|---|---:|---:|---:|---:|
| Vitest | 4 个单元测试文件 | 22 | 22 | 0 | 0 |
| Playwright | [应用与权限](../../frontend/e2e/app.spec.ts)、[组织与授权](../../frontend/e2e/organization.spec.ts) | 39 | 39 | 0 | 0 |

当次回归的后端设计用例为 241 条，其中 5 条仅覆盖本地可验证的部分。后端全量回归执行 362 项。前端沿用上次回归结果，Vitest 通过 22 项，Playwright 通过 39 项。真实环境集成测试留待集群联调。

### 23.4 编辑用户密码的本地回归

2026 年 12 月 23 日，新增 BE-R5d-04～06，并在 BE-R5e-02 中检查越界提交密码后原摘要保持不变。此次回归使用 H2 内存库和测试替身，未重跑第 22 节的集群场景。

| 范围 | 通过数 | 验证内容 |
|---|---:|---|
| MVC | 350 / 350 | Structured、DDD、FullPower 各运行 89 项验收测试，均包含改密、保留摘要、失败回滚、日志脱敏和部门越界场景。 |
| WebFlux | 24 / 24 | 回归共享用户数据的读取与鉴权。 |
| 前端单元测试 | 22 / 22 | 回归现有页面与请求处理逻辑。 |
| 浏览器测试 | 42 / 42 | 使用模拟接口检查编辑时的占位符、密码提交和清空、取消后切换用户，以及新增时初始密码必填。见[用户与部门页面测试](../../frontend/e2e/organization.spec.ts)。 |

### 23.5 约束冲突提示的本地回归

2026 年 12 月 23 日，新增 BE-R10-18～20，补充 BE-R10-11、13、16 的断言。后端使用本地测试库，浏览器使用模拟接口，未重跑第 22 节的集群场景。

| 范围 | 通过数 | 验证内容 |
|---|---:|---|
| MVC | 359 / 359 | Structured、DDD、FullPower 各运行 92 项接口验收测试。设置规则时校验名单可见范围、直接和继承授权、同名权限和失败回滚。配置授权时逐条校验原因，确认响应不含名单。 |
| WebFlux | 24 / 24 | 回归鉴权与权限查询。 |
| 前端单元测试 | 23 / 23 | 保留冲突明细，按规则分行显示授权失败原因。 |
| 浏览器测试 | 47 / 47 | [约束与授权页面](../../frontend/e2e/constraint-conflicts.spec.ts)覆盖新增、编辑、重新启用、范围外用户、同名用户、长名单及单人和批量授权失败。 |
