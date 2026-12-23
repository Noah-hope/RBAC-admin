# RBAC2 测试设计、需求追踪与执行记录

[查需求](#211-按需求编号查找) · [查业务单元测试](#21-业务单元测试) · [查集成记录](#22-集成测试用例与实测结果) · [运行测试](#23-运行与结果) · [复测集群](#24-集成测试复测指南)

**追踪范围**　126 项需求、247 条后端设计用例、157 个 JUnit 方法、66 处前端测试声明和 35 个集成场景。<br>
**2026 年 12 月 23 日回归**　后端 383 项、前端单元 25 项、模拟接口浏览器 50 项均通过。12 月 21 日集群联调的 35 项历史结果单列，新脚本尚未在集群重跑。

## 目录

| 测试方法与业务入口 | 业务规则与技术要求 | 需求与集成记录 | 运行与复测 |
|---|---|---|---|
| [1.1 覆盖范围](#11-覆盖范围) | [1.2 追踪示例](#12-追踪示例) | [需求规格说明书](../01-requirements/需求规格说明书.md) | [编号自检](../../tests/check_traceability.py) |
| [1. 文档目标](#1-文档目标) | [10. 角色继承](#10-r6-角色管理与继承) | [21. 需求追踪矩阵](#21-需求追踪矩阵) | [23. 运行与结果](#23-运行与结果) |
| [2. 测试层级](#2-测试层级与标识) | [11. 接入应用](#11-r7-接入应用) | [21.1 按需求查找](#211-按需求编号查找) | [23.1 单元测试](#231-单独运行业务单元测试) |
| [2.1 业务单元测试](#21-业务单元测试) | [12. 菜单与按钮](#12-r8-菜单与按钮权限) | [21.2 按测试组统计](#212-按后端测试组统计) | [23.2 后端回归](#232-后端全量回归) |
| [2.2 黑盒与扩展测试](#22-接口黑盒测试与策略扩展) | [13. 应用 API](#13-r9-应用-api) | [22. 集成测试记录](#22-集成测试用例与实测结果) | [23.3 前端回归](#233-前端测试) |
| [3. 等价类](#3-通用等价类设计) | [14. 授权约束](#14-r10-授权约束管理) | [22.1 环境与执行方式](#221-环境账号与执行方式) | [23.4 集群汇总](#234-执行汇总与环境复核) |
| [4. 公共校验](#4-公共-api安全和架构测试) | [15. 数据安全](#15-r11-数据安全与完整性) | [22.2 应用入口与会话](#222-应用入口与会话) | [23.5 编辑密码](#235-编辑用户密码的本地回归) |
| [5. 登录与会话](#5-r1-登录与会话) | [16. Redis 缓存](#16-r12-redis-读缓存) | [22.3 目录与授权约束](#223-身份目录数据保护与授权约束) | [23.6 约束冲突提示](#236-约束冲突提示的本地回归) |
| [6. 查询与鉴权](#6-r2-高频查询与鉴权) | [17. MongoDB 日志](#17-r13-mongodb-操作日志) | [22.4 缓存、鉴权与删除](#224-缓存接口鉴权与删除保护) | [24. 集成复测指南](#24-集成测试复测指南) |
| [7. 身份目录](#7-r3-接入应用身份目录) | [18. MVC 一致性](#18-r14-mvc-三种实现的一致性) | [22.5 MongoDB 日志](#225-mongodb-操作日志) | [24.1 入口和账号](#241-入口和账号) |
| [8. 部门组织](#8-r4-部门组织) | [19. 双工程一致性](#19-r15-mvc-与-webflux-双工程一致性) | [22.6 课程与浏览器](#226-课程系统和真实浏览器) | [24.2 执行与清理](#242-执行与清理) |
| [9. 用户与授权](#9-r5-用户管理授权与本人权限) | [20. 约束策略扩展](#20-r16-架构约束与开闭原则) | [22.7 隔离环境](#227-隔离环境专项验证) | [24.3 专项复核](#243-专项复核) |

## 1. 文档目标

从 [需求规格说明书](../01-requirements/需求规格说明书.md) 选定验收条件，在[追踪矩阵](#211-按需求编号查找)点击后端用例编号，按该行的输入、预期和源码链接核对断言。前端链接直达对应的测试声明。点击集成编号可查当次结果和复测入口。用例边界以 [用例文档](../01-requirements/RBAC2用例文档.md) 和 [OpenAPI](../03-api/RBAC2-双工程.openapi.yaml) 为依据。

### 1.1 覆盖范围

| 测试范围 | 设计与代码 | 最近一次执行 |
|---|---|---|
| 后端业务单元 | 8 个测试类，53 个方法。直接验证领域对象、策略与服务 | 86 项 |
| 策略扩展 | 三套实现各注入一项新策略 | 3 项 |
| 后端接口 | MVC 共用 92 个方法，WebFlux 有 9 个方法 | MVC 276 项，WebFlux 18 项 |
| 前端单元 | 会话、请求、角色配置与约束表单 | 25 项 |
| 浏览器黑盒 | 使用模拟接口，检查页面显示、输入边界和实际发出的请求 | 50 项 |
| 集成 | 真实集群 29 个场景，隔离环境 6 个场景 | 35 项，见[环境与版本](#221-环境账号与执行方式) |

126 项需求对应 247 条后端设计用例、前端测试和 35 条集成用例。用例按业务条件划分，执行数按测试框架的实际报告统计。例如，一条基数用例可用多组参数验证，同一个接口方法也会分别在三套 MVC 实现上执行。

### 1.2 追踪示例

**部门仍有直属用户时能否删除？**　[ORG-04](../01-requirements/需求规格说明书.md#L125) 规定，即使直属用户全部停用，也要先将其调走。以下各层分别验证这条规则。

| 从哪里查 | 打开测试 | 核对什么 |
|---|---|---|
| 需求矩阵 | [ORG-04](#req-org-04) → [BE-R4f-04](#be-r4f-04) | 非根叶节点，恰好一名直属用户。分别取启用和停用状态 |
| 业务单元 | [OrganizationBusinessTest.departmentDeletion](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129 "OrganizationBusinessTest.departmentDeletion") | 直接调用 [Department.requireDeletable](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java#L67)，有用户时抛出冲突异常，无用户时允许删除 |
| 接口黑盒 | [DepartmentCases.deleteDepartment](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125 "DepartmentCases.deleteDepartment") | 两次删除均返回 409，用户归属不变。调走最后一人后返回 204，复查部门返回 404 |
| 集群联调 | [IT-16](#it-16) | 在共享数据库中，删除有直属用户的临时部门同样返回 409。逐项解除引用后再删除 |

从代码反查时，复制 JUnit 的 `@DisplayName` 中的完整用例编号，在本文查找该编号。前端测试标题直接标注需求编号。集成测试的方法名包含两位场景序号，方法说明列出关联需求。

资料来源包括 [需求规格说明书](../01-requirements/需求规格说明书.md)、[需求说明（通俗版）](../01-requirements/需求说明（通俗版）.md)、[用例文档](../01-requirements/RBAC2用例文档.md) 和 [双工程 OpenAPI](../03-api/RBAC2-双工程.openapi.yaml)。

## 2. 测试层级与标识

| 标识 | 测试层级 | 说明 |
|---|---|---|
| D | 领域单元测试 | 直接调用领域对象或策略，检查返回值、对象状态、权限来源及业务异常 |
| U | 服务单元测试 | 单独调用业务服务，模拟仓储等外部依赖，核对结果和写入行为 |
| A | 接口黑盒测试 | 通过请求参数、响应和后续查询验证行为，比较 HTTP 状态与业务错误码 |
| R | 仓储与数据库测试 | JPA、R2DBC、数据库约束、事务一致性 |
| S | 安全测试 | 身份认证、操作权限、应用隔离、部门管理范围 |
| I | 基础设施协作测试 | 核对缓存、会话或日志的协作行为，实际存储另由集成场景验证 |
| N | 架构与非功能测试 | 工程依赖、分层边界、开闭原则 |

**如何读编号**　`BE-` 标识后端设计用例，R1～R10 按业务分组，R11～R16 涵盖安全、缓存、日志和架构。`D/A` 表示同一用例既检查领域规则，又通过 HTTP 复核。`IT-` 标识集成场景。一个方法可以覆盖多个用例，参数化或切换实现也会让同一个方法执行多次。 测试代码列按层级或框架命名，悬停可见类和方法，点击直达源码。

### 2.1 业务单元测试

业务单元测试用 JUnit 5 直接调用业务方法，不启动 Spring 容器，也不连接数据库、Redis 或 MongoDB。需要读取其他对象时，测试提供固定数据或用 Mockito 模拟仓储。密码比对和令牌签发也可用模拟对象代替。规则判断由被测业务代码完成。

8 个业务测试类共有 53 个测试方法，参数展开后执行 86 项。下表可打开测试类。第 4～20 节的“单元”链接直达对应方法，在 IDE 中搜索完整用例编号也能从 JUnit 标题反查。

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

### 2.2 接口黑盒测试与策略扩展

| 执行入口 | 测试编排 |
|---|---|
| [Structured](../../rbac2-MVC/src/test/java/com/rbac2/unified/StructuredTest.java)、[DDD](../../rbac2-MVC/src/test/java/com/rbac2/unified/DddTest.java)、[FullPower](../../rbac2-MVC/src/test/java/com/rbac2/unified/FullPowerTest.java) | 每套实现各用一个隔离的 H2 内存库。共享同一批 MockMvc 场景，执行正常请求、边界输入、拒绝操作和写后复查。 |
| [MVC 测试环境](../../rbac2-MVC/src/test/java/com/rbac2/unified/MvcContract.java) | 每条测试方法执行前重建测试数据，使用独立的单应用 H2 测试数据和正式管理员初始化流程。每个请求独立提交事务，随后检查缓存是否失效。 |
| [策略扩展](../../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java) | 以额外的策略标识验证三套实现能调用外部注入的策略。 |
| [WebFlux](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java) | 通过 WebTestClient 请求真实函数式路由，使用 StepVerifier 准备 H2 R2DBC 数据。测试跨应用隔离、会话、缓存和签名异常。 |

在同一批输入下，三个 MVC 执行类各运行 92 个方法。WebFlux 通过 9 个方法执行 18 项检查。带有 R、S 或 I 标记的场景还会核对数据库、权限或测试替身。[登录失败](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L29 "SessionCases.rejectLogin")除了检查 400 和 401，还比较请求前后的会话数量。返回 204 时，[公共断言](../../rbac2-MVC/src/test/java/com/rbac2/unified/MvcContract.java#L184)要求响应体为空。

## 3. 通用等价类设计

| 输入类型 | 有效等价类 | 无效等价类 | 边界值 |
|---|---|---|---|
| 资源编号 | 存在的正整数 | 格式错误、非正数。合法但未分配的编号另测 404 | -1、0、1、未分配的正整数 |
| 分页 | 页码为正整数，每页 1～100 条 | 页码或每页条数小于 1，每页条数超过 100 | 每页 0、1、100、101 条。21 条记录按默认每页 20 条查询第 1、2、3 页 |
| 字段长度 | 在允许长度内且符合格式。角色描述可为空串 | 必填字段为空、全空白，或字段超长、格式错误 | 上限为 L 时取 0、1、L−1、L、L+1。名称、标识、路径和日志摘要分别测试 |
| 关键字 | 省略或输入 1～128 个字符 | 接口收到空串或超过 128 个字符 | 页面分别检查 100/101 和 128/129。接口另查 1、100、101、127、128、129 |
| 会话 | 在目标应用已登录，尚未到期 | 未登录、已注销、已到期、应用不匹配 | 到期前 1 毫秒、到期时、到期后 1 毫秒，注销及应用停用前后 |
| 基数上限 N | 0～2147483647 的整数 | 负数、超过整数上界 | −1、0、1、2147483646、2147483647、2147483648 |
| 基数占用 | 授权后的占用量不超过 N | 授权后超限，或启用规则时已有授权超限 | N 为 0 时增加首名持有者。N 为 2 时分别有 1、2、3 名持有者 |
| 互斥与共现 | 互斥组至多命中一项。依赖项生效时具备全部前置项 | 同组两项同时生效，或缺少任一前置项 | 互斥命中 0、1、2 项。设置两项前置条件，分别检查未授予依赖项、缺一项和全部满足 |

## 4. 公共 API、安全和架构测试

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-COM-01<a id="be-com-01"></a><br>请求认证 | S/A | 对管理资源不带凭据，或提交无效凭据 | 401，响应包含错误码 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L52 "BoundaryCases.missingAuthentication") |
| BE-COM-02<a id="be-com-02"></a><br>请求边界 | A | 主键为 0、负数、非数字，分页参数越界或缺失必填值 | 400，拒绝业务操作 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110 "BoundaryCases.badInput") |
| BE-COM-03<a id="be-com-03"></a><br>资源不存在 | A | 合法正整数指向不存在的资源 | 404 NOT_FOUND | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L148 "BoundaryCases.missingResource") |
| BE-COM-04<a id="be-com-04"></a><br>管理员初始化 | S/A/R | 空库初始化后将 `admin` 改名并撤去用户管理权限，再执行初始化 | 初始账号位于根部门，拥有全部初始权限。再次初始化仍只有原账号，改名及撤权均保留，原会话查询用户列表返回 403 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L211 "BoundaryCases.administratorBootstrap") |
| BE-COM-05<a id="be-com-05"></a><br>重复启停 | A/R | 对新建的用户、应用、权限、角色、约束各停用两次，编辑后再启用两次 | 初始启用，两次停用及编辑后均为 `DISABLED`，两次启用后均为 `ACTIVE` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L236 "BoundaryCases.repeatedStatus") |
| BE-COM-06<a id="be-com-06"></a><br>权限名和约束名 | A/R | 以 1 个字符新增，改为 23、24 个字符。以空串、24 个空格、25 个字符分别新增和修改 | 合法名称完整保存。其余请求返回 400，未新增记录，原名称不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L15 "BoundaryCases.nameBounds") |

## 5. R1 登录与会话

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R1-01<a id="be-r1-01"></a><br>会话隔离 | D/S/A | 同一账号登录两次，注销第一条会话 | 首个令牌失效，另一个仍可读取身份 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L147 "LoginBusinessTest.logoutIsSessionSpecific")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L18 "SessionCases.logoutRevokesOnlyCurrentSession") |
| BE-R1-02<a id="be-r1-02"></a><br>登录失败 | D/S/A | 分别使用错误密码、错误密码且目标应用已停用、目标应用数量为 0 或 2 的请求 | 密码错误优先返回未认证错误，不签发令牌。接口对密码错误返回 401，对目标数量错误返回 400，均不新增会话 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L50 "LoginBusinessTest.credentialsFirst")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L29 "SessionCases.rejectLogin") |
| BE-R1-03<a id="be-r1-03"></a><br>会话到期 | D/S/A | 同一会话分别在到期前 1 毫秒、到期时、到期后 1 毫秒校验。MVC 通过 `/auth/me` 复查 | 仅到期前可通过认证。WebFlux 其余两次返回 `UNAUTHENTICATED`，MVC 分别返回 200、401、401，拒绝时不含权限清单 | [单元](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L50 "AccessBusinessTest.sessionExpiry")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L103 "SessionCases.sessionExpiry") |

## 6. R2 高频查询与鉴权

在两个工程分别验证四个高频接口。命中任一有效关联权限即可调用接口，跨应用权限不计入。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R2-01<a id="be-r2-01"></a><br>当前身份 | S/A | 使用有效会话读取本人资料 | 返回账号、姓名及有效权限，不返回手机号、密码 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L44 "SessionCases.identity")<br>[WebFlux](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L124 "HighFrequencyTest.identity") |
| BE-R2-02<a id="be-r2-02"></a><br>单项权限 | D/S/A | 比较同一起始角色通过两个父角色取得菜单和按钮、两个直接角色各有一项。另查已授予及未授予的权限 | 前者菜单和按钮均生效，后者只有菜单生效。单项检查按有效权限分别返回 `true`、`false` | [单元](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L98 "AccessBusinessTest.menuDependency")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L55 "SessionCases.permissionDecision")<br>[WebFlux](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L137 "HighFrequencyTest.permissionDecision") |
| BE-R2-03<a id="be-r2-03"></a><br>接口鉴权 | U/S/A | 接口分别关联两项有效权限、一项有效和一项无效权限、仅无效权限或无关联。另查未登记接口 | 前两项在清单中各出现一次，按标识排序，单项均允许。其余均不列出，单项拒绝 | [单元](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L113 "AccessBusinessTest.apiDecision")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L63 "SessionCases.apiDecision")<br>[WebFlux](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L149 "HighFrequencyTest.apiDecision") |
| BE-R2-04<a id="be-r2-04"></a><br>标识边界 | A | 权限长度 96、97，接口长度 128、129，含非法字符 | 临界合法值可查询，超长或非法值返回 400 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L73 "SessionCases.identifierBounds")<br>[WebFlux](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L162 "HighFrequencyTest.identifierBounds") |

## 7. R3 接入应用身份目录

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R3-01<a id="be-r3-01"></a><br>直属目录 | S/A | 部门带子部门，两级各有一名用户 | 直属名单排除下级，用户 ID 可查到正确姓名和账号 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L85 "SessionCases.directory") |

## 8. R4 部门组织

范围为 MVC 的 `DepartmentUseCase`，接口前缀为 `/api/v1/departments`。除鉴权用例外，调用者持有权限中心有效会话和对应操作权限。按 `id` 核对节点，按 `parentId` 还原层级，不限定返回顺序。

### R4 公共校验

同一行列出的接口和输入分别验证，每次只改变一个条件。失败响应符合 `Problem`，写入失败后原数据不变。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R4-01<a id="be-r4-01"></a><br>未认证 | S/A | 五个接口分别使用无令牌、已注销令牌 | 401 `UNAUTHENTICATED` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L52 "BoundaryCases.missingAuthentication") |
| BE-R4-02<a id="be-r4-02"></a><br>会话所属应用错误 | S/A | 持其他接入应用的有效令牌调用五个接口 | 拒绝访问，不返回部门数据 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L96 "BoundaryCases.otherApplication") |
| BE-R4-03<a id="be-r4-03"></a><br>无操作权限 | S/A | 五个接口分别使用未持有该接口任一有效关联权限的账号 | 403 `FORBIDDEN` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L169 "BoundaryCases.leastPrivilege") |
| BE-R4-04<a id="be-r4-04"></a><br>部门编号非法 | A | 详情、修改、删除的 `departmentId` 为 0、-1、`abc` 或超出 int64 上限 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110 "BoundaryCases.badInput") |
| BE-R4-05<a id="be-r4-05"></a><br>请求体不完整 | A | 新增、修改时缺请求体、缺 `name` 或缺 `parentId` | 400 `INVALID_INPUT` | MVC [缺请求体](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110 "BoundaryCases.badInput") · [部门字段](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L32 "DepartmentCases.departmentInput") |
| BE-R4-06<a id="be-r4-06"></a><br>名称无效 | A | 新增、修改时 `name` 为 null、空串、全空白或 25 个字符 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L32 "DepartmentCases.departmentInput") |
| BE-R4-07<a id="be-r4-07"></a><br>上级编号非法 | A | 新增、修改时 `parentId` 为 0、-1 或非数字字符串 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L32 "DepartmentCases.departmentInput") |
| BE-R4-08<a id="be-r4-08"></a><br>额外字段 | A | 新增、修改时在请求体中额外传入 `id` | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L32 "DepartmentCases.departmentInput") |
| BE-R4-09<a id="be-r4-09"></a><br>命中任一关联权限 | S/A | 查询部门树接口关联两项权限，调用者分别只持有第一项或第二项有效权限 | 两次均返回 200 和完整部门树 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L194 "DepartmentCases.departmentAnyGrant") |

### R4a 查询部门树

`listDepartments` · `GET /api/v1/departments`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R4a-01<a id="be-r4a-01"></a><br>仅有根部门 | A | 系统中只有一个根部门 | 200，平铺数组仅含根节点，`parentId=null` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L14 "DepartmentCases.departmentTree") |
| BE-R4a-02<a id="be-r4a-02"></a><br>多层多分支 | A | 根下有甲、乙，甲下有丙，丙下有丁 | 200，五个节点各出现一次，只有根的 `parentId` 为空，其余均指向直接上级 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L14 "DepartmentCases.departmentTree") |
| BE-R4a-03<a id="be-r4a-03"></a><br>非根部门管理者查树 | S/A | 甲、乙同级，调用者属于甲且有查询部门树权限 | 200，返回完整部门树，包含乙及其下级 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L157 "DepartmentCases.movingScope") |

### R4b 查询部门详情

`getDepartment` · `GET /api/v1/departments/{departmentId}`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R4b-01<a id="be-r4b-01"></a><br>查询根部门 | A | 根部门 `id=1`，按编号下限查询 | 200，返回根部门的 `id`、`name` 和显式为 null 的 `parentId` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L14 "DepartmentCases.departmentTree") |
| BE-R4b-02<a id="be-r4b-02"></a><br>查询非根部门 | A | 分别查询中间节点和叶节点 | 200，单个节点的 `id`、`name`、`parentId` 与树中一致 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L14 "DepartmentCases.departmentTree") |
| BE-R4b-03<a id="be-r4b-03"></a><br>部门不存在 | A | 格式合法但不存在的部门编号 | 404 `NOT_FOUND` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L148 "BoundaryCases.missingResource") |

### R4c 新增部门

`createDepartment` · `POST /api/v1/departments`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R4c-01<a id="be-r4c-01"></a><br>在根下新增 | A/R | 上级为根部门，名称 1 个字符 | 201，返回新节点及其编号，重新查树时该节点直属根部门 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L14 "DepartmentCases.departmentTree") |
| BE-R4c-02<a id="be-r4c-02"></a><br>在非根部门下新增 | A/R | 上级为非根部门，名称分别长 23、24 个字符 | 201，名称完整保存，新节点的 `parentId` 为所选部门的编号 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L32 "DepartmentCases.departmentInput") |
| BE-R4c-03<a id="be-r4c-03"></a><br>新建第二个根 | D/A | 已有根部门，显式传 `parentId=null` | 拒绝新增，原根仍是唯一根节点 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L65 "OrganizationBusinessTest.uniqueRoot")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L63 "DepartmentCases.uniqueRoot") |
| BE-R4c-04<a id="be-r4c-04"></a><br>上级不存在 | A/R | `parentId` 为不存在的正整数编号 | 404 `NOT_FOUND`，未新增节点 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L77 "DepartmentCases.departmentCycle") |

### R4d 修改部门名称

`updateDepartment` · `PUT /api/v1/departments/{departmentId}`，保留原 `parentId`。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R4d-01<a id="be-r4d-01"></a><br>根部门改名 | A/R | 新名称 1 个字符，显式传 `parentId=null` | 200，名称更新，根部门编号和根节点数量不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L63 "DepartmentCases.uniqueRoot") |
| BE-R4d-02<a id="be-r4d-02"></a><br>非根部门改名 | A/R | 部门有下级和直属用户，新名称 24 个字符 | 200，重新查询显示新名称，编号、上下级关系和用户归属不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L97 "DepartmentCases.moveBranch") |
| BE-R4d-03<a id="be-r4d-03"></a><br>修改不存在的部门 | A | 目标编号不存在，上级有效 | 404 `NOT_FOUND`，不新增部门 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L77 "DepartmentCases.departmentCycle") |

### R4e 调整部门上下级关系

`updateDepartment` · `PUT /api/v1/departments/{departmentId}`。甲、乙直属根部门，丙直属甲，丁直属丙。每条用例独立使用这棵树。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R4e-01<a id="be-r4e-01"></a><br>调至根部门下 | D/A | 将丁的上级由丙改为根部门 | 200，丁直属根部门，丙不再包含丁 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L115 "OrganizationBusinessTest.moveToRoot")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L97 "DepartmentCases.moveBranch") |
| BE-R4e-02<a id="be-r4e-02"></a><br>整支迁移 | D/A/R | 将丙改名并移至乙下，丙、丁均有直属用户 | 200，丙的新名称和上级同时生效，丁仍直属丙，用户所属部门不变 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L99 "OrganizationBusinessTest.moveSubtree")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L97 "DepartmentCases.moveBranch") |
| BE-R4e-03<a id="be-r4e-03"></a><br>迁移后管理范围变化 | D/S/A | 根、甲、乙的管理者均有用户详情查询权限。将丙移至乙下，前后分别查询丙、丁的直属用户详情 | 迁移前甲返回 200、乙返回 403，迁移后甲返回 403、乙返回 200，根部门管理者始终返回 200 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L99 "OrganizationBusinessTest.moveSubtree")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L157 "DepartmentCases.movingScope") |
| BE-R4e-04<a id="be-r4e-04"></a><br>上级为自身 | U/A | 甲的 `parentId` 指向甲 | 拒绝修改，甲仍直属根部门 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L75 "OrganizationBusinessTest.rejectedMoveKeepsNameAndParent")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L77 "DepartmentCases.departmentCycle") |
| BE-R4e-05<a id="be-r4e-05"></a><br>上级为直接下级 | U/A | 将甲移至丙下 | 拒绝修改，丙仍直属甲 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L75 "OrganizationBusinessTest.rejectedMoveKeepsNameAndParent")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L77 "DepartmentCases.departmentCycle") |
| BE-R4e-06<a id="be-r4e-06"></a><br>上级为间接下级 | U/A/R | 同时修改甲的名称并将甲移至丁下 | 拒绝修改，原名称和整条父子关系均保留 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L75 "OrganizationBusinessTest.rejectedMoveKeepsNameAndParent")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L77 "DepartmentCases.departmentCycle") |
| BE-R4e-07<a id="be-r4e-07"></a><br>非根部门置顶 | D/A | 将丙的 `parentId` 设为 null | 拒绝修改，丙仍直属甲，根节点仍唯一 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L65 "OrganizationBusinessTest.uniqueRoot")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L63 "DepartmentCases.uniqueRoot") |
| BE-R4e-08<a id="be-r4e-08"></a><br>给根部门设置上级 | D/A | 将根部门移至乙下 | 拒绝修改，根部门的 `parentId` 仍为 null | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L65 "OrganizationBusinessTest.uniqueRoot")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L63 "DepartmentCases.uniqueRoot") |
| BE-R4e-09<a id="be-r4e-09"></a><br>新上级不存在 | U/A/R | 将丙移至不存在的部门下 | 404 `NOT_FOUND`，丙仍直属甲 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L75 "OrganizationBusinessTest.rejectedMoveKeepsNameAndParent")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L77 "DepartmentCases.departmentCycle") |

### R4f 删除部门

`deleteDepartment` · `DELETE /api/v1/departments/{departmentId}`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R4f-01<a id="be-r4f-01"></a><br>删除空部门 | D/A/R | 非根部门，下级数和直属用户数均为 0 | 204，无响应体，树中不再包含该节点，查询详情返回 404 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129 "OrganizationBusinessTest.departmentDeletion")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125 "DepartmentCases.deleteDepartment") |
| BE-R4f-02<a id="be-r4f-02"></a><br>删除根部门 | D/A | 目标为根部门 | 拒绝删除，原根部门保留 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129 "OrganizationBusinessTest.departmentDeletion")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125 "DepartmentCases.deleteDepartment") |
| BE-R4f-03<a id="be-r4f-03"></a><br>仅有一个下级 | D/A/R | 非根部门，1 个直接下级、0 名直属用户 | 409，提示存在下级，父子关系保留 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129 "OrganizationBusinessTest.departmentDeletion")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125 "DepartmentCases.deleteDepartment") |
| BE-R4f-04<a id="be-r4f-04"></a><br>仅有一名用户 | D/A/R | 非根部门，0 个下级、1 名直属用户，分别验证启用和停用用户 | 409，提示存在所属用户，用户归属不变 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129 "OrganizationBusinessTest.departmentDeletion")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125 "DepartmentCases.deleteDepartment") |
| BE-R4f-05<a id="be-r4f-05"></a><br>同时存在两种引用 | A/R | 非根部门，1 个直接下级、1 名直属用户 | 409，返回阻塞原因，部门、下级和用户归属均保留 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125 "DepartmentCases.deleteDepartment") |
| BE-R4f-06<a id="be-r4f-06"></a><br>解除最后一项引用 | A/R | 非根叶节点仅有一名直属用户，首次删除被拒后调走该用户，再删除 | 首次 409，再次 204，用户仍归属调入部门 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L125 "DepartmentCases.deleteDepartment") |
| BE-R4f-07<a id="be-r4f-07"></a><br>删除不存在的部门 | A | 格式合法但不存在的部门编号 | 404 `NOT_FOUND`，其他节点不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L148 "BoundaryCases.missingResource") |

## 9. R5 用户管理、授权与本人权限

范围为 MVC 的 `UserUseCase`。除鉴权用例外，调用者持有权限中心有效会话，并具备相应的操作权限。按初始配置，查看本人权限和预览本人访问资格均需“我的权限”（`permission:viewOwn`），无需用户管理权限。

根部门下设甲、乙，甲下设丙，丙下设丁。默认管理者属于甲，可管理甲、丙、丁的用户。各用例独立准备数据，同一行列出的输入分别验证。

### R5 公共校验

失败响应符合 `Problem`，写入失败后原数据不变。违反授权约束时返回 409 `CONSTRAINT_VIOLATION`，`violations` 指明规则编号、名称和原因。资料完整性检查涉及 `id`、`username`、`name`、`phone`、`departmentId`、`status`、`roleIds`，不得返回密码或密码摘要。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5-01<a id="be-r5-01"></a><br>未认证 | S/A | 11 个接口分别使用无令牌、过期或已注销的令牌 | 401 `UNAUTHENTICATED` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L52 "BoundaryCases.missingAuthentication") |
| BE-R5-02<a id="be-r5-02"></a><br>会话所属应用错误 | S/A | 使用其他接入应用的有效令牌调用 11 个接口 | 拒绝访问，不返回用户或授权数据 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L96 "BoundaryCases.otherApplication") |
| BE-R5-03<a id="be-r5-03"></a><br>无操作权限 | S/A | 仅有登录权限时调用两个本人接口。授予“我的权限”后再撤销，始终使用原会话。另用无管理权限的账号对范围内的用户执行管理操作 | 本人查询和预览在授权前、撤销后均返回 403 `FORBIDDEN`，授权期间均返回 200。管理操作始终返回 403 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L169 "BoundaryCases.leastPrivilege") |
| BE-R5-04<a id="be-r5-04"></a><br>用户编号非法 | A | 路径 `userId` 为 0、-1、`abc` 或超出 int64 上限 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110 "BoundaryCases.badInput") |
| BE-R5-05<a id="be-r5-05"></a><br>用户不存在 | A | 所有含 `{userId}` 的接口使用不存在的正整数编号，其他参数合法 | 404 `NOT_FOUND` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L148 "BoundaryCases.missingResource") |
| BE-R5-06<a id="be-r5-06"></a><br>用户超出管理范围 | S/A | 所有含 `{userId}` 的接口分别操作根部门、乙的用户，其他条件均满足 | 403 `FORBIDDEN`，不返回目标资料或授权明细 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L174 "SecurityCases.departmentScope") |
| BE-R5-07<a id="be-r5-07"></a><br>缺少请求体 | A | 新增、修改、启停、单人授权、批量授权分别不传请求体 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110 "BoundaryCases.badInput") |
| BE-R5-08<a id="be-r5-08"></a><br>用户名非法 | A | 新增、修改时 `username` 缺失、null、空串、含空白或长 33 个字符 | 400 `INVALID_INPUT` | MVC [新增](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L17 "UserCases.userInput") · [修改](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L353 "UserCases.updateInput") |
| BE-R5-09<a id="be-r5-09"></a><br>姓名非法 | A | 新增、修改时 `name` 缺失、null、空串、全空白或长 25 个字符 | 400 `INVALID_INPUT` | MVC [新增](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L17 "UserCases.userInput") · [修改](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L353 "UserCases.updateInput") |
| BE-R5-10<a id="be-r5-10"></a><br>手机号非法 | A | 新增、修改时 `phone` 缺失、null、空串、全空白或长 25 个字符 | 400 `INVALID_INPUT` | MVC [新增](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L17 "UserCases.userInput") · [修改](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L353 "UserCases.updateInput") |
| BE-R5-11<a id="be-r5-11"></a><br>所属部门非法 | A | 新增、修改时 `departmentId` 缺失、null、0、负数或非数字字符串 | 400 `INVALID_INPUT` | MVC [新增](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L17 "UserCases.userInput") · [修改](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L353 "UserCases.updateInput") |
| BE-R5-12<a id="be-r5-12"></a><br>越过专用接口写入 | A | 新增、修改时额外传 `status`、`roleIds`，修改时额外传 `initialPassword` | 400 `INVALID_INPUT`，不改变状态、角色或密码 | MVC [新增](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L17 "UserCases.userInput") · [修改](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L353 "UserCases.updateInput") |

### R5a 查询用户列表

`listUsers` · `GET /api/v1/users`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5a-01<a id="be-r5a-01"></a><br>默认分页、末页与越界页 | S/A | 范围内 21 人、范围外 2 人，先不传分页参数，再查第 2、3 页 | 每页上限为 20，三页分别返回 20、1、0 人，`total` 均为 21。合并后恰为范围内的全部用户，按编号升序，无重复、遗漏 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L384 "UserCases.scopedPage") |
| BE-R5a-02<a id="be-r5a-02"></a><br>根部门管理者查询 | D/S/A | 根部门管理者不指定部门，结果不足一页 | 200，包含根及所有下级部门用户 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L139 "OrganizationBusinessTest.userQueryScope")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L71 "UserCases.userFilters") |
| BE-R5a-03<a id="be-r5a-03"></a><br>仅查直属用户 | D/A | 指定甲，`includeChildren` 省略或为 false | 200，仅返回甲的直属用户，计数不含丙、丁 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L139 "OrganizationBusinessTest.userQueryScope")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L71 "UserCases.userFilters") |
| BE-R5a-04<a id="be-r5a-04"></a><br>包含多层下级 | D/A | 指定丙，`includeChildren=true` | 200，包含丙、丁，排除甲、乙和根部门 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L139 "OrganizationBusinessTest.userQueryScope")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L71 "UserCases.userFilters") |
| BE-R5a-05<a id="be-r5a-05"></a><br>越界筛选 | D/S/A | 指定乙或根部门，`includeChildren=true` | 不返回范围外用户，计数不泄露范围外人数 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L139 "OrganizationBusinessTest.userQueryScope")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L174 "SecurityCases.departmentScope") |
| BE-R5a-06<a id="be-r5a-06"></a><br>按直接角色筛选 | A | 指定 `roleId`，甲的用户直接持有，丙的用户仅通过继承获得 | 200，仅命中直接持有者 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L414 "UserCases.directFilter") |
| BE-R5a-07<a id="be-r5a-07"></a><br>组合筛选 | A | 同时指定姓名关键字、部门、直接角色和 `status`，分别查 ACTIVE、DISABLED | 200，记录与 `total` 仅统计同时满足条件的用户 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L71 "UserCases.userFilters") |
| BE-R5a-08<a id="be-r5a-08"></a><br>关键字边界 | A | 提交由 1、100、101、127、128 个 `b` 组成的 `keyword`，另试空串与 129 个字符 | 前五次返回 200，单字符命中 100 人，其余均无匹配。空串和 129 个字符均返回 400 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L257 "UserCases.pageBounds") |
| BE-R5a-09<a id="be-r5a-09"></a><br>分页边界 | A | 有 101 条匹配记录，分别查每页 1、100 条及每页 100 条的第 2 页 | 200，分别返回 1、100、1 条，`total` 均为 101 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L257 "UserCases.pageBounds") |
| BE-R5a-10<a id="be-r5a-10"></a><br>分页非法 | A | `page` 为 0、-1，或 `pageSize` 为 0、-1、101 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110 "BoundaryCases.badInput") |
| BE-R5a-11<a id="be-r5a-11"></a><br>筛选参数非法 | A | `keyword` 为空串或长 129，部门或角色编号为 0，`status=UNKNOWN`，`includeChildren=abc` | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L257 "UserCases.pageBounds") |
| BE-R5a-12<a id="be-r5a-12"></a><br>无匹配记录 | A | 指定范围内的部门和直接角色，两者没有共同匹配的用户 | 200，`items=[]`、`total=0` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L71 "UserCases.userFilters") |

### R5b 查询用户详情

`getUser` · `GET /api/v1/users/{userId}`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5b-01<a id="be-r5b-01"></a><br>查询范围内用户 | S/A | 分别查询甲、丙、丁的用户，包含编号为 1 的合法目标 | 200，用户编号、资料、所属部门和状态与目标一致 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L157 "DepartmentCases.movingScope") |
| BE-R5b-02<a id="be-r5b-02"></a><br>查询停用用户 | A | 范围内用户已停用，仍有直接角色 | 200，`status=DISABLED`，保留原角色配置 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L147 "UserCases.userStatus") |
| BE-R5b-03<a id="be-r5b-03"></a><br>无角色用户 | A | 目标未分配任何角色 | 200，`roleIds=[]` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L44 "UserCases.createUsers") |

### R5c 新增用户

`createUser` · `POST /api/v1/users`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5c-01<a id="be-r5c-01"></a><br>新增至本部门 | A/R | 用户名、姓名、手机号、初始密码均为 1 个非空白字符，部门为甲 | 201，返回新编号，默认 ACTIVE，按编号可查到该用户 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L44 "UserCases.createUsers") |
| BE-R5c-02<a id="be-r5c-02"></a><br>新增至下级部门 | A/R | 用户名 32、姓名 24、手机号 24 个字符，部门为丁 | 201，字段完整保存，用户直属丁 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L44 "UserCases.createUsers") |
| BE-R5c-03<a id="be-r5c-03"></a><br>用户名全局重复 | A/R | 在甲新增，用户名与乙已有用户相同，分别验证启用和停用账号 | 409，未新增用户，同名账号不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L44 "UserCases.createUsers") |
| BE-R5c-04<a id="be-r5c-04"></a><br>初始密码非法 | A | `initialPassword` 缺失、null 或空串 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L17 "UserCases.userInput") |
| BE-R5c-05<a id="be-r5c-05"></a><br>所属部门不存在 | A | `departmentId` 为不存在的正整数编号 | 404 `NOT_FOUND`，未新增用户 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L44 "UserCases.createUsers") |
| BE-R5c-06<a id="be-r5c-06"></a><br>越界新增 | S/A | 指定乙为所属部门 | 403 `FORBIDDEN`，乙未新增用户 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L174 "SecurityCases.departmentScope") |

### R5d 修改用户资料

`updateUser` · `PUT /api/v1/users/{userId}`，保留原 `departmentId`。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5d-01<a id="be-r5d-01"></a><br>保留原用户名 | A/R | 保留目标用户名，修改姓名和手机号，分别取 1、23、24 个字符 | 200，重新查询显示新资料，编号、角色和状态不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L291 "UserCases.editProfile") |
| BE-R5d-02<a id="be-r5d-02"></a><br>更换用户名 | A/R | 新用户名未占用，分别长 1、31、32 个字符 | 200，同一编号下保存新用户名 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L291 "UserCases.editProfile") |
| BE-R5d-03<a id="be-r5d-03"></a><br>用户名冲突 | A/R | 使用其他用户的用户名，同时更改姓名、手机号 | 409，原用户名、姓名和手机号均保留 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L121 "UserCases.moveUser") |
| BE-R5d-04<a id="be-r5d-04"></a><br>同时改密与修改姓名 | A/R | 目标用户已登录，管理者同时提交姓名和带首尾空格的密码 | 200，新姓名可查，直接角色保留。旧密码登录返回 401，修改后的密码可登录，已有会话仍可用。响应和操作日志均不含密码及摘要 | MVC [改密](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L431 "UserCases.updateUserPassword") · [日志](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L227 "SecurityCases.passwordChangeLog") |
| BE-R5d-05<a id="be-r5d-05"></a><br>保留密码与单独改密 | A/R | 修改手机号时省略 `password`，再传 `null`，最后仅将密码改为 1 个字符 | 前两次保存后原摘要不变，原密码仍可登录。最后一次保存不改变其他资料，修改后的密码可登录 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L461 "UserCases.keepUserPassword") |
| BE-R5d-06<a id="be-r5d-06"></a><br>密码边界与写入失败 | A/R | 随资料提交空串、UTF-8 编码为 73 字节的密码，或提交有效密码但用户名重名。另测恰好 72 字节 | 空串和超限返回 400，重名返回 409。失败时原资料和密码摘要均不变。72 字节可保存 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L484 "UserCases.rejectPasswordChange") |

### R5e 跨部门调动

`updateUser` · `PUT /api/v1/users/{userId}`，同时检查调出、调入部门。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5e-01<a id="be-r5e-01"></a><br>范围内调动 | D/S/A/R | 将持有多个角色的用户从丙调至丁 | 200，丙的直属名单移除该用户，丁的直属名单新增该用户，角色与操作权限不变 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151 "OrganizationBusinessTest.transferUser")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L121 "UserCases.moveUser") |
| BE-R5e-02<a id="be-r5e-02"></a><br>调出部门越界 | D/S/A | 将乙的用户调至甲并提交密码 | 403 `FORBIDDEN`，仍属乙，密码摘要不变 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151 "OrganizationBusinessTest.transferUser")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L174 "SecurityCases.departmentScope") |
| BE-R5e-03<a id="be-r5e-03"></a><br>调入部门越界 | D/S/A/R | 将丙的用户调至乙，同时修改手机号 | 403 `FORBIDDEN`，原部门和手机号不变 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151 "OrganizationBusinessTest.transferUser")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L174 "SecurityCases.departmentScope") |
| BE-R5e-04<a id="be-r5e-04"></a><br>调入部门不存在 | D/A/R | 将丙的用户调往不存在的部门 | 404 `NOT_FOUND`，仍属丙 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151 "OrganizationBusinessTest.transferUser")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L121 "UserCases.moveUser") |
| BE-R5e-05<a id="be-r5e-05"></a><br>调动管理者 | S/A | 根部门管理者将另一名有查询权限的管理者从甲调至乙，调动前后由后者查询丁和乙的用户 | 调动返回 200，丁的详情查询由 200 变为 403，乙由 403 变为 200 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L157 "DepartmentCases.movingScope") |

### R5f 启停用户

`changeUserStatus` · `PATCH /api/v1/users/{userId}/status`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5f-01<a id="be-r5f-01"></a><br>停用用户 | S/A | 已登录的启用用户，提交 `DISABLED` | 200，状态变为 DISABLED，重新登录及原会话后续受保护操作均被拒绝 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L147 "UserCases.userStatus") |
| BE-R5f-02<a id="be-r5f-02"></a><br>恢复启用 | S/A | 停用用户满足现有约束，保留目标应用登录权限，提交 `ACTIVE` | 200，状态变为 ACTIVE，使用正确凭据可重新登录 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L147 "UserCases.userStatus") |
| BE-R5f-03<a id="be-r5f-03"></a><br>启用触发基数约束 | D/A/R | 角色上限 1，停用用户原有该角色，另一名启用用户已占用名额 | 409，指出基数规则，原用户仍停用，角色配置不变 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L46 "StatusBusinessTest.restoreUserOverCapacity")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L153 "ConstraintCases.enableConflict") |
| BE-R5f-04<a id="be-r5f-04"></a><br>状态非法 | A | `status` 缺失、null、`active` 或 `UNKNOWN` | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L147 "UserCases.userStatus") |

### R5g 删除用户

`deleteUser` · `DELETE /api/v1/users/{userId}`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5g-01<a id="be-r5g-01"></a><br>删除无角色用户 | A/R | 范围内用户无直接角色 | 204，无响应体，列表中移除，查询详情返回 404 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L171 "UserCases.userDeletion") |
| BE-R5g-02<a id="be-r5g-02"></a><br>仍有直接角色 | A/R | 只剩 1 个直接角色，分别验证启用和停用的角色 | 409，提示角色引用，用户和分配关系均保留 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L171 "UserCases.userDeletion") |
| BE-R5g-03<a id="be-r5g-03"></a><br>解除最后一个角色 | D/A/R | 用户持有两个直接角色，撤销一个后尝试删除，再撤销最后一个后删除 | 首次 409，再次 204 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L167 "OrganizationBusinessTest.userDeletion")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L171 "UserCases.userDeletion") |
| BE-R5g-04<a id="be-r5g-04"></a><br>注销全部会话 | S/I | 用户在两个应用有会话，解除全部角色后删除，另有其他用户的有效会话 | 204，目标用户全部会话已注销，其他用户会话仍有效 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L171 "UserCases.userDeletion") |

### R5h 设置用户直接角色

`replaceUserRoles` · `PUT /api/v1/users/{userId}/roles`。以下用 A、B、C、D 表示不同角色，A→B 表示 A 继承 B。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5h-01<a id="be-r5h-01"></a><br>首次授权 | D/A/R | 无角色用户提交 `roleIds=[A]`，A 持有权限 P | 200，直接角色为 A，下一次鉴权即可使用 P | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L179 "OrganizationBusinessTest.replaceDirectRoles")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L76 "RoleCases.cacheRefresh") |
| BE-R5h-02<a id="be-r5h-02"></a><br>全量替换 | D/A/R | 原直接角色 A、B，提交 B、C | 200，直接角色仅为 B、C，A 独有的权限立即失效 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L179 "OrganizationBusinessTest.replaceDirectRoles")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L200 "UserCases.replaceRoles") |
| BE-R5h-03<a id="be-r5h-03"></a><br>撤销全部 | D/A/R | 有多个直接角色，提交 `roleIds=[]` | 200，直接角色为空，经这些角色获得的权限全部失效 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L179 "OrganizationBusinessTest.replaceDirectRoles")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L200 "UserCases.replaceRoles") |
| BE-R5h-04<a id="be-r5h-04"></a><br>撤销后仍可继承 | D/A | A→B，用户直接持有 A、B，仅保留 A | 200，B 不再是直接角色，经 A 继承的 B 及其权限仍生效 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L206 "OrganizationBusinessTest.retainInheritedRole")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L95 "RoleCases.multipleSources") |
| BE-R5h-05<a id="be-r5h-05"></a><br>角色集合非法 | A | `roleIds` 缺失、null、含空项、重复编号、0 或负数 | 400 `INVALID_INPUT`，不清空原角色 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L200 "UserCases.replaceRoles") |
| BE-R5h-06<a id="be-r5h-06"></a><br>部分角色不存在 | A/R | 同时提交有效角色和不存在的角色编号 | 404 `NOT_FOUND`，原集合完整保留 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L200 "UserCases.replaceRoles") |
| BE-R5h-07<a id="be-r5h-07"></a><br>继承后互斥 | D/A/R | A→B，B 与 C 互斥，提交 A、C | 409，指出互斥规则，原授权不变 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L52 "AuthorizationBusinessTest.inheritedMutex")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L53 "ConstraintCases.userRules") |
| BE-R5h-08<a id="be-r5h-08"></a><br>缺少前置角色 | D/A/R | C 依赖 A、B，原有三者，替换后仅保留 A、C，且无法继承 B | 409，指出共现规则，B 未被撤销 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L63 "AuthorizationBusinessTest.inheritedPrerequisite")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L309 "ConstraintCases.requiredRoles") |
| BE-R5h-09<a id="be-r5h-09"></a><br>继承满足共现 | D/A | C 依赖 B，A→B，提交 A、C | 200，继承的 B 满足前置条件，无须直接分配 B | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L63 "AuthorizationBusinessTest.inheritedPrerequisite")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L53 "ConstraintCases.userRules") |
| BE-R5h-10<a id="be-r5h-10"></a><br>停用时分配角色 | A/R | 为停用用户分配停用的登录角色，逐一检查用户与角色启停状态的四种组合 | 分配后两者仍停用。直接角色始终保留，仅双方均启用时角色和权限生效，用户可以登录 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L271 "BoundaryCases.assignDisabledRole") |

### R5i 批量分配与撤销角色

`batchAssignRoles` · `POST /api/v1/user-role-assignments`。按集合核对 `changedUserIds`，再逐人查询直接角色。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5i-01<a id="be-r5i-01"></a><br>批量增授 | A/R | 两人均有 A，向两人 `GRANT` B、C | 200，返回两人编号，两人均持有 A、B、C | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L226 "UserCases.batchDelta") |
| BE-R5i-02<a id="be-r5i-02"></a><br>批量撤销 | A/R | 两人均有 A、B、C，向两人 `REVOKE` A、B | 200，返回两人编号，两人均只保留 C | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L226 "UserCases.batchDelta") |
| BE-R5i-03<a id="be-r5i-03"></a><br>部分用户发生变化 | U/A/R | 一人已有 A，另一人没有，同时向两人授予 A | 200，`changedUserIds` 仅含后一人的编号 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L223 "OrganizationBusinessTest.grantOnlyMissingRole")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L226 "UserCases.batchDelta") |
| BE-R5i-04<a id="be-r5i-04"></a><br>重复提交 | U/A/R | 重复执行已成功的增授或撤销请求 | 200，第二次 `changedUserIds=[]`，授权结果不变 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L223 "OrganizationBusinessTest.grantOnlyMissingRole")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L226 "UserCases.batchDelta") |
| BE-R5i-05<a id="be-r5i-05"></a><br>名单或角色集合非法 | A | `userIds` 或 `roleIds` 缺失、null、空数组、含空项、重复编号、0 或负数 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L320 "UserCases.batchInput") |
| BE-R5i-06<a id="be-r5i-06"></a><br>操作非法 | A | `action` 缺失、null、`grant` 或 `UNKNOWN` | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L320 "UserCases.batchInput") |
| BE-R5i-07<a id="be-r5i-07"></a><br>批次内资源不存在 | A/R | 有效批次中加入不存在的用户或角色编号 | 404 `NOT_FOUND`，整批不生效 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L320 "UserCases.batchInput") |
| BE-R5i-08<a id="be-r5i-08"></a><br>批次内有人越界 | U/S/A/R | 同批包含丙和乙的用户，分别执行增授、撤销 | 403 `FORBIDDEN`，两人原授权均保留 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L248 "OrganizationBusinessTest.rejectMixedScopeBatch")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L174 "SecurityCases.departmentScope") |
| BE-R5i-09<a id="be-r5i-09"></a><br>恰好达到上限 | D/A | B 的有效持有人上限为 2，已有一人通过 A 继承 B，向该人和一名新用户直接授予 B | 200，按用户去重后恰好 2 人，两人的直接角色均更新 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L80 "AuthorizationBusinessTest.batchCardinality")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L178 "ConstraintCases.inheritedLimit") |
| BE-R5i-10<a id="be-r5i-10"></a><br>整批超过上限 | D/A/R | B 的上限为 2，已有 1 人通过继承获得 B。向另两名用户同时授予 B | 409，指出基数规则。两名新用户均未获权，占用量仍为 1 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L80 "AuthorizationBusinessTest.batchCardinality")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L178 "ConstraintCases.inheritedLimit") |
| BE-R5i-11<a id="be-r5i-11"></a><br>整批满足共现 | D/A | C 依赖 B，两名用户均未持有两者，按 C、B 的顺序一次增授 | 200，按最终集合校验，两人均获得 B、C | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L94 "AuthorizationBusinessTest.batchCooccurrence")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L132 "ConstraintCases.batchCooccurrence") |
| BE-R5i-12<a id="be-r5i-12"></a><br>单人冲突导致整批撤销失败 | D/A/R | 两人均有 B，仅一人持有依赖 B 的 C，批量撤销 B，均无其他 B 来源 | 409，指出共现规则，两人均保留 B | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L94 "AuthorizationBusinessTest.batchCooccurrence")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L132 "ConstraintCases.batchCooccurrence") |

### R5j 查看用户有效权限与来源

`getUserAuthorization` · `GET /api/v1/users/{userId}/authorization`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5j-01<a id="be-r5j-01"></a><br>无授权 | A | 范围内用户无直接角色 | 200，`roles=[]`、`permissions=[]` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L44 "UserCases.createUsers") |
| BE-R5j-02<a id="be-r5j-02"></a><br>直接与继承同时生效 | D/A | 用户直接持有 A、B，A→B，B 授予 P | 200，B 的 `direct`、`inherited`、`effective`、`inheritedEffective` 均为 true，P 仅一项，来源为 [B] 和 [A,B] | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L94 "RoleBusinessTest.directRoleSurvives")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L95 "RoleCases.multipleSources") |
| BE-R5j-03<a id="be-r5j-03"></a><br>菱形继承 | D/A | 用户直接持有 A，A→B→D、A→C→D，D 授予 P | 200，P 按 `permissionId` 去重，`rolePath` 分别为 [A,B,D]、[A,C,D] | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L59 "RoleBusinessTest.diamondSources")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L46 "RoleCases.diamond") |
| BE-R5j-04<a id="be-r5j-04"></a><br>部分路径失效 | D/A | 上述两条路径中仅 B 停用 | 200，P 仍生效，`sources` 仅保留 [A,C,D] | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L59 "RoleBusinessTest.diamondSources")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L46 "RoleCases.diamond") |
| BE-R5j-05<a id="be-r5j-05"></a><br>全部路径失效 | D/A | 上述两条路径均已配置，权限 P 停用 | 200，P 的 `effective=false`，管理端保留两条原配置路径 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L79 "RoleBusinessTest.inactiveSources")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L46 "RoleCases.diamond") |
| BE-R5j-06<a id="be-r5j-06"></a><br>继承途径失效 | D/A | 用户直接持有 A、B，A→B，仅 A 停用 | 200，B 仍直接生效，`inherited=true`、`inheritedEffective=false` | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L94 "RoleBusinessTest.directRoleSurvives")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L95 "RoleCases.multipleSources") |
| BE-R5j-07<a id="be-r5j-07"></a><br>按应用筛选 | D/A | 用户在两个应用均有权限，指定其中一个 `applicationId` | 200，权限列表只含目标应用的权限 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L110 "RoleBusinessTest.filterSourcesByApplication")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146 "ApplicationCases.previewAccess") |
| BE-R5j-08<a id="be-r5j-08"></a><br>权限关联多个 API | A | P 关联两个 API | 200，P 的 `apis` 列出两个接口的 `operationId`、`httpMethod` 和 `path` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L128 "RoleCases.permissionSources") |
| BE-R5j-09<a id="be-r5j-09"></a><br>应用编号非法 | A | 管理端和本人权限查询分别传 `applicationId=0`、-1 或非数字字符串 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L127 "ApplicationCases.previewInput") |

### R5k 查看本人有效权限与来源

`getMyAuthorization` · `GET /api/v1/me/permissions`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5k-01<a id="be-r5k-01"></a><br>普通用户自查 | S/A | 普通用户仅获登录权限和“我的权限”，另有其他用户独有的权限 | 200，仅返回当前用户的有效角色、权限及来源，不含他人授权 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L169 "BoundaryCases.leastPrivilege") |
| BE-R5k-02<a id="be-r5k-02"></a><br>管理者自查 | S/A | 管理者可查看下级用户的授权，调用本人接口 | 200，结果仅属于管理者本人 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L128 "RoleCases.permissionSources") |
| BE-R5k-03<a id="be-r5k-03"></a><br>多条有效来源 | D/A | P 由直接角色和继承角色同时提供，另有一条失效路径 | 200，P 仅出现一次，保留全部有效路径和关联 API，排除失效路径 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L110 "RoleBusinessTest.filterSourcesByApplication")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L128 "RoleCases.permissionSources") |
| BE-R5k-04<a id="be-r5k-04"></a><br>排除失效项 | D/A | 分别停用唯一来源角色、权限本身、按钮所属菜单 | 200，失效权限不展示，停用角色不列入有效角色 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L79 "RoleBusinessTest.inactiveSources")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L128 "RoleCases.permissionSources") |
| BE-R5k-05<a id="be-r5k-05"></a><br>指定应用 | D/A | 用户在两个应用均有权限，分别指定各自的 `applicationId` | 200，每次仅返回指定应用的有效权限和对应来源 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L110 "RoleBusinessTest.filterSourcesByApplication")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146 "ApplicationCases.previewAccess") |
| BE-R5k-06<a id="be-r5k-06"></a><br>撤销最后一个来源 | A/I | 保留权限中心登录资格，撤销业务权限 P 的最后一个来源，使用原会话重查 | 200，下一次查询中 P 及其来源均消失 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L128 "RoleCases.permissionSources") |

### R5l 预览本人应用访问资格

`previewMyAccess` · `GET /api/v1/me/application-access`。使用权限中心会话，按 `applicationCode` 指定目标应用。预览结果仅含 `loginAllowed` 和 `operationIds`。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R5l-01<a id="be-r5l-01"></a><br>有登录资格 | S/A | 普通用户和管理者分别预览启用应用，持有其有效 `application:login`，不指定接口 | 200，`loginAllowed=true`，列出本人在该应用可调用的全部接口标识 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L169 "BoundaryCases.leastPrivilege") |
| BE-R5l-02<a id="be-r5l-02"></a><br>预览不登录 | S/A/I | 目标应用原无本人会话，连续预览两次 | 两次均不返回令牌，不新增目标应用会话，权限中心会话仍可用 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146 "ApplicationCases.previewAccess") |
| BE-R5l-03<a id="be-r5l-03"></a><br>缺少登录权限 | D/S/A | 账号和目标应用均启用，仅有其他应用的登录权限 | 200，`loginAllowed=false` | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L61 "LoginBusinessTest.loginIsApplicationSpecific")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146 "ApplicationCases.previewAccess") |
| BE-R5l-04<a id="be-r5l-04"></a><br>目标应用停用 | S/A | 用户原有登录资格，目标应用已停用 | 200，`loginAllowed=false` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85 "ApplicationCases.appIsolation") |
| BE-R5l-05<a id="be-r5l-05"></a><br>指定可访问接口 | S/A | 有登录资格，指定的接口关联两项权限，用户只持有其中一项有效权限 | 200，`operationIds` 仅含指定标识 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146 "ApplicationCases.previewAccess") |
| BE-R5l-06<a id="be-r5l-06"></a><br>指定不可访问接口 | S/A | 有登录资格，指定已登记但本人无权调用的接口 | 200，`loginAllowed=true`，`operationIds=[]` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146 "ApplicationCases.previewAccess") |
| BE-R5l-07<a id="be-r5l-07"></a><br>不同应用同名接口 | S/A | 两个应用均可登录，均登记同一标识，仅在第一个应用有调用权 | 200，预览第一个应用时返回该标识，第二个应用不返回 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146 "ApplicationCases.previewAccess") |
| BE-R5l-08<a id="be-r5l-08"></a><br>合法编码边界 | A | 使用已登记且有权访问的应用和接口，应用编码长 1、64，接口标识长 1、128 | 200，均能按完整编码和标识匹配 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146 "ApplicationCases.previewAccess") |
| BE-R5l-09<a id="be-r5l-09"></a><br>应用编码非法 | A | `applicationCode` 缺失、空串、长 65、数字开头、含大写字母或下划线 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L127 "ApplicationCases.previewInput") |
| BE-R5l-10<a id="be-r5l-10"></a><br>接口标识非法 | A | `operationId` 为空串、长 129、含斜杠、为 `.` 或 `..` | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L127 "ApplicationCases.previewInput") |
| BE-R5l-11<a id="be-r5l-11"></a><br>目标应用不存在 | A | `applicationCode` 格式合法但未登记 | 404 `NOT_FOUND`，不签发令牌 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L127 "ApplicationCases.previewInput") |
| BE-R5l-12<a id="be-r5l-12"></a><br>撤销登录资格 | D/S/A | 预览成功后撤销目标应用的最后一条登录权限来源，再用原权限中心会话预览 | 200，`loginAllowed` 从 true 变为 false | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L100 "LoginBusinessTest.loginAndOperationAreIndependent")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146 "ApplicationCases.previewAccess") |
| BE-R5l-13<a id="be-r5l-13"></a><br>无登录资格但有接口权限 | D/A/R | 用户没有目标应用的登录权限，但持有其 `edit` 接口关联的有效权限，分别预览全部接口和指定 `edit` | 200，`loginAllowed=false`，两次均返回 `operationIds=["edit"]`，其他应用同名接口无权时不返回 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L100 "LoginBusinessTest.loginAndOperationAreIndependent")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146 "ApplicationCases.previewAccess") |

## 10. R6 角色管理与继承

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R6-01<a id="be-r6-01"></a><br>角色唯一性 | A/R | 角色停用后用首尾带空白的同名角色登记，再删除并重建 | 停用时仍冲突，删除后可复用名称 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L15 "RoleCases.roleLifecycle") |
| BE-R6-02<a id="be-r6-02"></a><br>防止继承环 | D/A/R | 父角色继承自身或后代 | 拒绝且父角色配置不变 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L44 "RoleBusinessTest.rejectCycle")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L31 "RoleCases.roleCycle") |
| BE-R6-03<a id="be-r6-03"></a><br>菱形继承 | D/A/R | 两条继承路径指向同一个权限，再停用其中一条 | 同一权限只出现一次，来源由两条变一条 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L59 "RoleBusinessTest.diamondSources")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L46 "RoleCases.diamond") |
| BE-R6-04<a id="be-r6-04"></a><br>删除保护 | D/A/R | 分别有直接用户、子角色、父角色或约束引用，再检查无引用的角色 | 存在任一引用均拒绝删除，无引用时通过。接口删除仍有子角色的角色返回 409，父子关系保留 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L162 "RoleBusinessTest.roleReferences")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L31 "RoleCases.roleCycle") |
| BE-R6-05<a id="be-r6-05"></a><br>角色名称与描述 | A/R | 名称长 1、23、24，描述长 0、1、47、48。分别以空名、全空格名、25 字符名称或 49 字符描述新增和编辑 | 合法内容原样保存。无效请求均返回 400，角色总数和原角色资料不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L183 "RoleCases.roleFieldBounds") |

## 11. R7 接入应用

范围为 MVC 的 `ApplicationUseCase`。除鉴权用例外，调用者持有权限中心有效会话和对应操作权限。甲、乙为两个独立的接入应用。各用例独立准备数据，同一行列出的输入分别验证。

### R7 公共校验

应用资料检查涉及 `id`、`code`、`name` 和 `status`。失败响应符合 `Problem`，写入失败后原数据不变。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R7-01<a id="be-r7-01"></a><br>未认证 | S/A | 6 个接口分别不传令牌、使用过期或已注销的令牌 | 401 `UNAUTHENTICATED` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L52 "BoundaryCases.missingAuthentication") |
| BE-R7-02<a id="be-r7-02"></a><br>会话所属应用错误 | S/A | 使用甲的有效令牌调用 6 个管理接口 | 拒绝访问，不返回应用资料 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L96 "BoundaryCases.otherApplication") |
| BE-R7-03<a id="be-r7-03"></a><br>无操作权限 | S/A | 逐个接口使用未持有该接口任一有效关联权限的账号 | 403 `FORBIDDEN` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L169 "BoundaryCases.leastPrivilege") |
| BE-R7-04<a id="be-r7-04"></a><br>应用编号非法 | A | 详情、修改、启停、删除的 `applicationId` 为 0、-1、`abc` 或超出 int64 上限 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110 "BoundaryCases.badInput") |
| BE-R7-05<a id="be-r7-05"></a><br>应用不存在 | A | 详情、修改、启停、删除使用不存在的正整数编号，其他参数合法 | 404 `NOT_FOUND` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L148 "BoundaryCases.missingResource") |
| BE-R7-06<a id="be-r7-06"></a><br>缺少请求体 | A | 登记、修改、启停时不传请求体 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L110 "BoundaryCases.badInput") |
| BE-R7-07<a id="be-r7-07"></a><br>名称非法 | A | 登记、修改时 `name` 缺失、null、空串、全空白或长 65 个字符 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50 "ApplicationCases.applicationInput") |

### R7a 查询应用列表

`listApplications` · `GET /api/v1/applications`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R7a-01<a id="be-r7a-01"></a><br>启用与停用应用并存 | A | 甲已启用，乙已停用 | 200，数组同时包含甲、乙，状态分别为 ACTIVE、DISABLED | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14 "ApplicationCases.applicationLifecycle") |
| BE-R7a-02<a id="be-r7a-02"></a><br>一次返回全部应用 | A | 已登记 101 个应用，不传分页参数 | 200，直接返回 101 个应用组成的数组，每个编号仅出现一次 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L117 "ApplicationCases.allApplications") |

### R7b 查询应用详情

`getApplication` · `GET /api/v1/applications/{applicationId}`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R7b-01<a id="be-r7b-01"></a><br>按编号下限查询 | A | 存在编号为 1 的启用应用 | 200，返回该应用，编号、编码、名称与列表一致，状态为 ACTIVE | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14 "ApplicationCases.applicationLifecycle") |
| BE-R7b-02<a id="be-r7b-02"></a><br>查询已停用应用 | A | 乙已停用，按其编号查询 | 200，编码和名称保留，状态为 DISABLED | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14 "ApplicationCases.applicationLifecycle") |

### R7c 登记应用

`createApplication` · `POST /api/v1/applications`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R7c-01<a id="be-r7c-01"></a><br>编码与名称下限 | A/R | 未占用的单字母编码 `a`，名称 1 个字符 | 201，返回新编号，默认 ACTIVE，按编号可查到该应用 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14 "ApplicationCases.applicationLifecycle") |
| BE-R7c-02<a id="be-r7c-02"></a><br>编码与名称上限 | A/R | 编码以小写字母开头，含数字和连字符，编码和名称均取 63、64 个字符 | 201，重新查询时两个字段均完整保存 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14 "ApplicationCases.applicationLifecycle") |
| BE-R7c-03<a id="be-r7c-03"></a><br>初始权限目录 | A/R | 登记新应用后立即查询其权限树 | 登记返回 201，查询返回 200，权限树为空，未自动创建 `application:login` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14 "ApplicationCases.applicationLifecycle") |
| BE-R7c-04<a id="be-r7c-04"></a><br>未登记登录权限 | D/S/A | 目标应用已启用，登录权限分别未登记、已登记但未授予、已授予但已停用。用户持有其他应用的同名权限 | 正确密码仍不能登录该应用，返回 `FORBIDDEN`，不签发令牌 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L61 "LoginBusinessTest.loginIsApplicationSpecific")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14 "ApplicationCases.applicationLifecycle") |
| BE-R7c-05<a id="be-r7c-05"></a><br>编码重复 | A/R | 用不同名称登记已占用的编码，分别验证原应用启用、停用两种状态 | 409，未新增应用，原应用的名称和状态不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14 "ApplicationCases.applicationLifecycle") |
| BE-R7c-06<a id="be-r7c-06"></a><br>编码缺失或超长 | A | `code` 缺失、null、空串或长 65 个字符 | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50 "ApplicationCases.applicationInput") |
| BE-R7c-07<a id="be-r7c-07"></a><br>编码首字符非法 | A | `code` 为 `1app`、`-app` 或 `App` | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50 "ApplicationCases.applicationInput") |
| BE-R7c-08<a id="be-r7c-08"></a><br>编码含非法字符 | A | `code` 为 `myApp`、`my_app`、`my.app` 或 `my app` | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50 "ApplicationCases.applicationInput") |
| BE-R7c-09<a id="be-r7c-09"></a><br>提交额外字段 | A | 登记时额外提交 `id` 或 `status=DISABLED` | 400 `INVALID_INPUT`，未新增应用 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50 "ApplicationCases.applicationInput") |

### R7d 修改应用名称

`updateApplication` · `PUT /api/v1/applications/{applicationId}`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R7d-01<a id="be-r7d-01"></a><br>修改名称 | A/R | 只提交新名称，分别长 1、63、64 个字符 | 200，列表和详情均显示新名称，编号、编码和状态不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14 "ApplicationCases.applicationLifecycle") |
| BE-R7d-02<a id="be-r7d-02"></a><br>改名后保留关联 | A/R | 甲已有权限及关联 API，修改甲的名称 | 200，原权限和 API 仍归属甲，关联关系不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L146 "ApplicationCases.previewAccess") |
| BE-R7d-03<a id="be-r7d-03"></a><br>尝试更换编码 | A/R | 提交新名称并附带未占用的合法新 `code` | 400 `INVALID_INPUT`，原名称和编码均保留 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50 "ApplicationCases.applicationInput") |
| BE-R7d-04<a id="be-r7d-04"></a><br>尝试同时停用 | A/R | 修改启用应用的名称时附带 `status=DISABLED` | 400 `INVALID_INPUT`，名称不变，应用仍启用 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50 "ApplicationCases.applicationInput") |

### R7e 启停应用

`changeApplicationStatus` · `PATCH /api/v1/applications/{applicationId}/status`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R7e-01<a id="be-r7e-01"></a><br>停用应用 | A/R | 甲已启用，提交 `DISABLED` | 200，列表和详情均为 DISABLED，编号、编码和名称不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14 "ApplicationCases.applicationLifecycle") |
| BE-R7e-02<a id="be-r7e-02"></a><br>停用后禁止登录 | D/S/A | 分别停用目标应用或账号，使用正确凭据登录，另预览已停用应用的登录资格 | 均不签发令牌。应用停用时预览返回 `loginAllowed=false` | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L75 "LoginBusinessTest.statusGatesLogin")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85 "ApplicationCases.appIsolation") |
| BE-R7e-03<a id="be-r7e-03"></a><br>已登录会话再次访问 | S/A/I | 用户已用甲的令牌成功调用受保护接口，停用甲后立即用原令牌重试 | 下一次访问被拒绝，缓存中的旧结果不能放行 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85 "ApplicationCases.appIsolation") |
| BE-R7e-04<a id="be-r7e-04"></a><br>跨应用权限隔离 | D/S/A | 同一角色持有甲、乙的权限，用户已分别登录两应用，仅停用甲 | 本人有效权限中甲的权限消失，乙的权限仍生效，乙的会话仍可访问原有接口 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L117 "LoginBusinessTest.isolateApplications")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85 "ApplicationCases.appIsolation") |
| BE-R7e-05<a id="be-r7e-05"></a><br>恢复启用 | D/S/A/R | 甲停用前用户拥有登录权限和业务权限，停用期间配置未变且满足约束，提交 `ACTIVE` | 200，状态为 ACTIVE，用户可重新登录并使用原有有效权限 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L75 "LoginBusinessTest.statusGatesLogin")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85 "ApplicationCases.appIsolation") |
| BE-R7e-06<a id="be-r7e-06"></a><br>启用后违反互斥约束 | D/A/R | 已停用的甲下有两项权限配置给同一角色，启用甲将使两项互斥权限同时生效 | 409 `CONSTRAINT_VIOLATION`，`violations` 指出互斥规则，甲仍停用，原配置保留 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L66 "StatusBusinessTest.restoreApplicationWithMutex")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L153 "ConstraintCases.enableConflict") |
| BE-R7e-07<a id="be-r7e-07"></a><br>状态非法 | A | `status` 缺失、null、`active` 或 `UNKNOWN` | 400 `INVALID_INPUT` | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50 "ApplicationCases.applicationInput") |
| BE-R7e-08<a id="be-r7e-08"></a><br>启停时夹带资料 | A | 提交合法状态并额外传入 `name` 或 `code` | 400 `INVALID_INPUT`，状态和资料均不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L50 "ApplicationCases.applicationInput") |

### R7f 删除应用

`deleteApplication` · `DELETE /api/v1/applications/{applicationId}`

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R7f-01<a id="be-r7f-01"></a><br>删除空应用 | D/A/R | 甲无权限、无 API，分别验证启用和停用状态 | 204，无响应体，列表中不再包含甲，查询详情返回 404 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L38 "CatalogBusinessTest.applicationReferences")<br>MVC [应用](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L14 "ApplicationCases.applicationLifecycle") · [权限](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L37 "CatalogCases.permissionLifecycle") |
| BE-R7f-02<a id="be-r7f-02"></a><br>仅剩一项权限 | D/A/R | 甲无 API，仅剩 1 项权限，分别验证启用权限、停用权限和登录权限 | 409，提示仍有权限，应用和权限均保留 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L38 "CatalogBusinessTest.applicationReferences")<br>MVC [权限](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L37 "CatalogCases.permissionLifecycle") · [会话](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85 "ApplicationCases.appIsolation") |
| BE-R7f-03<a id="be-r7f-03"></a><br>仅剩一个 API | D/A/R | 甲无权限，仍登记 1 个未关联权限的 API | 409，提示仍有 API，应用和 API 均保留 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L38 "CatalogBusinessTest.applicationReferences")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L70 "CatalogCases.apiLifecycle") |
| BE-R7f-04<a id="be-r7f-04"></a><br>同时存在权限和 API | D/A/R | 甲下有 1 项权限和 1 个与之关联的 API | 409，返回阻塞原因，应用、权限、API 及其关联均保留 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L38 "CatalogBusinessTest.applicationReferences")<br>MVC [权限](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L37 "CatalogCases.permissionLifecycle") · [关联](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L101 "CatalogCases.apiBinding") |
| BE-R7f-05<a id="be-r7f-05"></a><br>解除最后一项引用 | A/R | 仅剩 1 个 API，首次删除甲被拒后删除该 API，再删除甲 | 首次 409，再次 204 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L70 "CatalogCases.apiLifecycle") |
| BE-R7f-06<a id="be-r7f-06"></a><br>删除后清理会话 | S/A/I/R | 甲已无权限和 API，仍有多名用户的会话记录，其中一人同时登录乙 | 204，甲的会话记录全部清除，乙的会话保留且仍可用 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L214 "ApplicationCases.removeApplicationSessions") |
| BE-R7f-07<a id="be-r7f-07"></a><br>删除失败保留会话 | S/A/I | 甲仍有登录权限和有效会话，尝试删除甲 | 409，原会话未被清除，用户仍可访问原有受保护接口 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85 "ApplicationCases.appIsolation") |

## 12. R8 菜单与按钮权限

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R8-01<a id="be-r8-01"></a><br>菜单依赖 | D/A/R | 只授予有上级菜单的按钮，再直接授予或从父角色继承菜单。停用并恢复菜单，另授一项独立按钮 | 缺少菜单时拒绝配置。停用菜单后所属按钮失效但自身状态不变，独立按钮仍可用。恢复菜单后原授权再次生效 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L129 "RoleBusinessTest.inheritedMenu")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L19 "CatalogCases.menu") |
| BE-R8-02<a id="be-r8-02"></a><br>权限生命周期 | A/R | 新建无上级按钮，查列表和详情，修改名称并删除 | 关联字段保留，删除后返回 404 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L37 "CatalogCases.permissionLifecycle") |
| BE-R8-03<a id="be-r8-03"></a><br>菜单改挂 | D/A/R | 把有按钮的菜单改为按钮，或将按钮挂到角色未持有的菜单，最后解除菜单归属 | 两次非法修改均返回 409，原配置保留，解除归属成功 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L58 "CatalogBusinessTest.menuOwnership")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L131 "CatalogCases.menuChange") |
| BE-R8-04<a id="be-r8-04"></a><br>权限标识 | A/R | 创建 96 字符标识，改为 1、95、96 个字符。另用空串、全空格、`.`、`..`、`a/b`、97 字符标识新增和修改 | 合法值完整保存。非法输入均返回 400 `INVALID_INPUT`，仍只有原权限且内容不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L148 "CatalogCases.permissionCodeBounds") |
| BE-R8-05<a id="be-r8-05"></a><br>上级字段 | A/R | 菜单和独立按钮分别省略 `parentId` 新增，再显式提交 `null` 新增，最后省略该字段修改 | 省略时均返回 400，未新增或修改权限。显式提交 `null` 时返回 201，查询上级为空 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L227 "CatalogCases.permissionParent") |
| BE-R8-06<a id="be-r8-06"></a><br>菜单授权来源 | D | 甲从父角色继承菜单并直接持有按钮，乙也有菜单。停用甲的父角色，再停用甲并移除父角色的菜单 | 用户仍有乙的菜单，但甲的按钮不再生效。检查候选配置时，即使甲已停用，缺少所属菜单仍报 `CONFLICT` | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L145 "RoleBusinessTest.separateMenuSources") |
| BE-R8-07<a id="be-r8-07"></a><br>登录权限类型 | D | 将 `application:login` 分别建为菜单、从属按钮、独立按钮 | 前两种配置均报 `CONFLICT`。独立按钮可创建，上级为空 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L48 "CatalogBusinessTest.standaloneLogin") |
| BE-R8-08<a id="be-r8-08"></a><br>变更上级 | D | 尝试嵌套菜单、将按钮挂在自身、另一按钮或其他应用的菜单下，最后解除归属 | 嵌套和按钮作为上级均报 `CONFLICT`，外部菜单报 `NOT_FOUND`。失败时原上级不变，解除归属后上级为空 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L58 "CatalogBusinessTest.menuOwnership") |
| BE-R8-09<a id="be-r8-09"></a><br>删除权限的引用限制 | D | 分别只保留角色直接授权、API 关联、规则引用或下级按钮，最后清除所有引用 | 任一引用均导致 `CONFLICT`，全部清除后允许删除 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L76 "CatalogBusinessTest.permissionReferences") |

## 13. R9 应用 API

检查接口标识、路径和应用内唯一性。通过同一会话的 API 清单和单项鉴权结果，观察撤销授权的影响。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R9-01<a id="be-r9-01"></a><br>接口唯一键 | D/A/R | 同应用重复接口标识或重复方法与路径，另试同路径不同方法、跨应用同名同路由及原接口保存 | 前两种冲突，接口返回 409。其他三种情况通过唯一性检查 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L86 "CatalogBusinessTest.uniqueOperationAndRoute")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L70 "CatalogCases.apiLifecycle") |
| BE-R9-02<a id="be-r9-02"></a><br>权限关联 | D/A/R | 接口关联两项权限，将其中一项重复关联后再解除，最后清空全部关联 | 重复关联不产生变化。解除一项保留另一项，命中剩余权限可访问。全部解绑后不再放行，接口可删除 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L99 "CatalogBusinessTest.unlinkOnePermission")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L101 "CatalogCases.apiBinding") |
| BE-R9-03<a id="be-r9-03"></a><br>接口标识 | A/R | 标识取 1、127、128 个字符及 `a.b`、`a:b`。另用空串、全空格、`.`、`..`、`bad!`、129 字符标识新增和修改 | 合法标识原样保存。非法输入均返回 400，不新增记录，原配置保留 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L70 "CatalogCases.apiLifecycle") |
| BE-R9-04<a id="be-r9-04"></a><br>请求路径 | A/R | 登记 512 字符路径，修改为 `/`、`/courses/{courseId}`、511 和 512 字符路径。以空串、全空格、513 字符、缺首斜杠、含空格、`?` 或 `#` 的路径新增和编辑 | 首斜杠计入长度，合法值原样保存。非法输入均返回 400 `INVALID_INPUT`，总数和原接口详情不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L171 "CatalogCases.apiPathBounds") |
| BE-R9-05<a id="be-r9-05"></a><br>最后一个授权来源 | D/S/A | 一个 API 关联两项独立按钮权限，用户同时持有两项。依次撤销，再单独恢复第一项，均用原会话查清单和单项结果 | 持有两项和仅剩一项时，该 API 在清单各出现一次，单项均允许。全部撤销后不再列出，单项返回 `allowed=false`。恢复第一项后重新允许 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L128 "LoginBusinessTest.lastGrant")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L194 "CatalogCases.lastApiGrant") |
| BE-R9-06<a id="be-r9-06"></a><br>替换接口关联权限 | D | 用包含不存在编号或其他应用权限的集合替换原关联，再提交同应用的有效权限 | 不存在时报 `NOT_FOUND`，跨应用时报 `CONFLICT`，原关联均保留。合法集合完整替换原关联 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L115 "CatalogBusinessTest.rejectForeignPermission") |
| BE-R9-07<a id="be-r9-07"></a><br>接口组合筛选 | D | 关键字分别匹配接口标识、路径，另让方法、权限或关键字有一项不符。比较有无权限筛选时的未关联接口 | 标识或路径匹配时忽略大小写。所有条件均满足才命中，未关联接口仅在未限定权限时可见 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L127 "CatalogBusinessTest.filterApiList") |

## 14. R10 授权约束管理

UR 表示用户与角色关系，RP 表示角色与权限关系。分别测试基数、互斥、共现及批量失败后的数据一致性。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R10-01<a id="be-r10-01"></a><br>UR 基数 | D/A/R | 上限为 1，先提交两人，再仅提交一人 | 超限时整批拒绝，无人获权，等于上限时成功 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56 "ConstraintBusinessTest.cardinality")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L34 "ConstraintCases.batchLimit") |
| BE-R10-02<a id="be-r10-02"></a><br>UR 互斥 | D/A/R | 同组角色先不分配，再分配一项，最后直接或经继承同时获得两项 | 0、1 项均允许。2 项时返回 409，指出违规规则，保留原授权 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L91 "ConstraintBusinessTest.mutex")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L53 "ConstraintCases.userRules") |
| BE-R10-03<a id="be-r10-03"></a><br>UR 共现 | D/A/R | 单独授予依赖项，再同时授予前置项 | 缺失前置项拒绝，补齐后成功 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L115 "ConstraintBusinessTest.cooccurrence")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L53 "ConstraintCases.userRules") |
| BE-R10-04<a id="be-r10-04"></a><br>RP 基数 | D/A/R | 上限为 1，第二个角色尝试直接获得同一权限 | 409，第二个角色不获得权限 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56 "ConstraintBusinessTest.cardinality")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L78 "ConstraintCases.permissionRules") |
| BE-R10-05<a id="be-r10-05"></a><br>RP 互斥 | D/A/R | 分别配置空权限、继承一项、继承一项并直接授予同组另一项 | 0、1 项均允许。2 项时返回 409，指出违规规则，父角色和直接权限不变 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L91 "ConstraintBusinessTest.mutex")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L78 "ConstraintCases.permissionRules") |
| BE-R10-06<a id="be-r10-06"></a><br>RP 共现 | D/A/R | 只授予依赖权限，再同时授予前置权限 | 第一次拒绝，第二次成功 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L115 "ConstraintBusinessTest.cooccurrence")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L78 "ConstraintCases.permissionRules") |
| BE-R10-07<a id="be-r10-07"></a><br>约束生命周期 | A/R | 查询、修改、启停、删除约束，检查启用状态的删除保护 | 启用时拒绝删除，停用后允许删除 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L103 "ConstraintCases.ruleLifecycle") |
| BE-R10-08<a id="be-r10-08"></a><br>规则输入 | A | 负基数、互斥组少于两项、重复成员、空前置集合 | 400，未生成规则 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L121 "ConstraintCases.badRule") |
| BE-R10-09<a id="be-r10-09"></a><br>间接循环 | A/R | 甲依赖乙、乙依赖丙，新增丙依赖甲，停用中间规则后重试 | 两次均返回 409，仍只有两条规则 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L204 "ConstraintCases.ruleCycle") |
| BE-R10-10<a id="be-r10-10"></a><br>基数上限取值 | A/R | UR、RP 均以 2147483647 新增，再依次修改为 0、1、2147483646、2147483647。另用 −1 和 2147483648 新增或编辑 | 合法数值回读一致。越界返回 400 `INVALID_INPUT`，规则列表或原配置不变 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L219 "ConstraintCases.maxCountBounds") |
| BE-R10-11<a id="be-r10-11"></a><br>按已有授权检查 RP 基数 | D/A/R | 权限分别由 1、2、3 个角色直接持有，另各有一个角色仅继承该权限。新增上限为 2 的规则 | 前两组创建并启用，名单只含直接持有者。第三组返回 409，指出直接占用 3 个、上限 2 个，名单只列直接持有者。规则列表及原授权不变 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56 "ConstraintBusinessTest.cardinality")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L251 "ConstraintCases.existingPermissionCount") |
| BE-R10-12<a id="be-r10-12"></a><br>零名额 | D/A/R | UR、RP 上限均为 0，分别尝试分配首名用户和首个直接获权的角色 | 均返回 409，命中相应规则。用户的角色、角色的直接权限均为空，两条规则占用量均为 0 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56 "ConstraintBusinessTest.cardinality")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L288 "ConstraintCases.zeroCapacity") |
| BE-R10-13<a id="be-r10-13"></a><br>两个前置角色 | D/A/R | 先只授予一个前置角色，再授予全部前置角色和依赖角色，最后分别撤去任一前置角色 | 前两次成功。撤去任一前置角色均返回 409，只提示实际缺少的前置角色，三项原授权保留 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L115 "ConstraintBusinessTest.cooccurrence")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L309 "ConstraintCases.requiredRoles") |
| BE-R10-14<a id="be-r10-14"></a><br>两个前置权限 | D/A/R | 先只授予一项前置权限，授予依赖权限时分别缺少其中一项，再以直接和继承两种来源补齐 | 仅有前置权限时允许。依赖生效但缺任一项时返回 409 并保留原配置，补齐后三项权限均生效 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L115 "ConstraintBusinessTest.cooccurrence")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L333 "ConstraintCases.requiredPermissions") |
| BE-R10-15<a id="be-r10-15"></a><br>下调权限上限 | D/A/R | 唯一名额已占用，分别停用角色、权限和应用后恢复。将上限改为 0，停用规则后再改为 0 并尝试启用，最后解除直接授权 | 停用对象不释放名额。启用中修改返回 409，上限仍为 1。停用期间可改为 0，启用失败时仍停用且原授权保留。解除授权后可启用 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L83 "StatusBusinessTest.directPermissionKeepsSeat")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L357 "ConstraintCases.lowerCapacity") |
| BE-R10-16<a id="be-r10-16"></a><br>同时违反两条规则 | D/A/R | 用户持有甲，乙的上限为 0 且与甲互斥。提交甲、乙 | 409，返回两条违规信息，逐条提示违反的规则及超限数量、互斥角色，均无名单。重新查询仍只有甲 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L112 "AuthorizationBusinessTest.multipleViolations")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L386 "ConstraintCases.twoViolations") |
| BE-R10-17<a id="be-r10-17"></a><br>逐级共现 | D/A/R | 甲依赖乙，乙依赖丙。先提交甲、乙，再提交三项，最后单独撤去丙 | 首次返回 409，不自动补授。三项齐全时成功，撤去丙返回 409，三项均保留 | [单元](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L125 "AuthorizationBusinessTest.chainedPrerequisites")<br>[MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L415 "ConstraintCases.chainedRequirements") |
| BE-R10-18<a id="be-r10-18"></a><br>设置规则时的冲突用户 | A/R | 管理范围内外各有一人通过继承或直接分配持有教师角色。设置人数上限，再设置需要教研组长的共现规则 | 超额返回 409，全局计数，只列管理范围内用户。全部超出范围时名单为空。共现仅列缺少前置角色的用户。规则均未创建 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L434 "ConstraintCases.ruleUserConflicts") |
| BE-R10-19<a id="be-r10-19"></a><br>设置规则时的冲突角色 | A/R | 直接或继承后同时持有两项同名权限，修改和重新启用互斥规则 | 返回 409，仅列同时持有两项的角色，按编号区分同名权限。修改失败保留原规则，启用失败保留停用状态 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L479 "ConstraintCases.ruleRoleConflicts") |
| BE-R10-20<a id="be-r10-20"></a><br>授权失败的具体原因 | A/R | 单人和批量分配互斥角色，给角色分配缺少前置项的权限 | 返回 409，逐条给出规则名以及互斥角色或缺少的前置权限，不返回用户名单或角色名单。整批变更均不生效 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L511 "ConstraintCases.assignmentConflictReasons") |

## 15. R11 数据安全与完整性

验证凭据摘要、姓名和电话密文、资料与集合签名。修改一类数据后，原签名不得继续生效。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R11-01<a id="be-r11-01"></a><br>凭据与个人资料 | R/S | 注册已知密码、姓名和电话，分别查数据库和用户详情 | 密码通过 BCrypt 校验，姓名和电话以密文存储，读取可还原 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L26 "SecurityCases.protectedFields") |
| BE-R11-02<a id="be-r11-02"></a><br>三类完整性校验 | S/R | 分别修改个人资料、直接角色集合、直接权限集合，保留旧签名 | 三类不一致均被拒绝 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L47 "SecurityCases.integrity")<br>[WebFlux](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L206 "HighFrequencyTest.integrity") |

## 16. R12 Redis 读缓存

本地用内存缓存和可控版本值检查读取、命中和撤权。真实 Redis 的有效期和跨工程结果见 [IT-13](#it-13)～[IT-15](#it-15) 及 [IT-24](#it-24)。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R12-01<a id="be-r12-01"></a><br>缓存版本 | I/S | 重复读取后撤销角色权限，使用原会话再次查询 | 缓存不含明文资料，撤权后立即拒绝 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L76 "RoleCases.cacheRefresh")<br>[部分覆盖](#234-执行汇总与环境复核) |
| BE-R12-02<a id="be-r12-02"></a><br>异步缓存 | I/S | 冷读、热读、切换版本再查询 | 同一版本命中，切换后读取新授权 | [WebFlux](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L171 "HighFrequencyTest.reactiveCache")<br>[部分覆盖](#234-执行汇总与环境复核) |

## 17. R13 MongoDB 操作日志

本地使用模拟存储检查参数、调用次数和返回内容。真实 MongoDB 的读写、去重、筛选及时间边界见 [IT-18](#it-18)～[IT-22](#it-22)，存储不可用和同毫秒排序见 [IT-33](#it-33)、[IT-34](#it-34)。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R13-01<a id="be-r13-01"></a><br>内部日志 | I | 部门新增成功，删除根部门失败 | 记录操作名、成功或失败结果，不带原始请求 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L68 "SecurityCases.auditOutcome")<br>[部分覆盖](#234-执行汇总与环境复核) |
| BE-R13-02<a id="be-r13-02"></a><br>接入日志 | A/S | 合法写入、分页查询及携带敏感字段的写入 | 合法请求按当前应用处理，敏感请求被拒绝 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L88 "SecurityCases.auditRequest")<br>[部分覆盖](#234-执行汇总与环境复核) |
| BE-R13-03<a id="be-r13-03"></a><br>课程上下文与日期校验 | A | 课程上下文编号无效，操作对象为课程，提交有效学期信息。查询时另试起止时刻相同、倒序和缺少时区 | 从操作对象取得课程编号，保留学期编号，不返回班级编号。允许同一时刻，倒序或缺少时区时拒绝 | MVC [写入](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L88 "SecurityCases.auditRequest") · [时间](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L146 "SecurityCases.auditTimeBounds") |
| BE-R13-04<a id="be-r13-04"></a><br>日志摘要 | A | 用不同请求编号分别写入 1、499、500 个字符的摘要，另试空串、全空白和 501 个字符 | 合法请求各返回 201，送入存储和返回的摘要均完整。其余返回 400 `INVALID_INPUT`，不调用写入方法 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L88 "SecurityCases.auditRequest") |
| BE-R13-05<a id="be-r13-05"></a><br>查询时间 | A | 只给起点或终点。两端均给出时，终点比起点早 1 毫秒、相等但时区不同、晚 1 毫秒。另试缺少时区 | 时间倒置或缺少时区返回 400，不访问存储。其余返回 200，传给存储的时间范围与输入一致 | [MVC](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L146 "SecurityCases.auditTimeBounds") |

## 18. R14 MVC 三种实现的一致性

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R14-01<a id="be-r14-01"></a><br>三套实现 | A/R | 对同一批请求分别启用 Structured、DDD、FullPower | 三套实现满足相同的状态码、业务结果及回滚断言 | [Structured](../../rbac2-MVC/src/test/java/com/rbac2/unified/StructuredTest.java)<br>[DDD](../../rbac2-MVC/src/test/java/com/rbac2/unified/DddTest.java)<br>[FullPower](../../rbac2-MVC/src/test/java/com/rbac2/unified/FullPowerTest.java) |

## 19. R15 MVC 与 WebFlux 双工程一致性

本地分别验证两端的四项高频查询和会话失效行为。共用数据库、缓存和令牌时的结果见 [IT-02](#it-02)～[IT-05](#it-05)、[IT-25](#it-25) 和 [IT-32](#it-32)。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R15-01<a id="be-r15-01"></a><br>双工程高频契约 | A/S | 分别请求四个高频接口，检查未登录及注销后读取 | 未认证返回 401，已认证身份和授权语义一致 | MVC [身份](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L44 "SessionCases.identity") · [权限](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L55 "SessionCases.permissionDecision") · [接口](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L63 "SessionCases.apiDecision") · [注销](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L18 "SessionCases.logoutRevokesOnlyCurrentSession")<br>WebFlux [注销](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L115 "HighFrequencyTest.revokedSession") · [身份](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L124 "HighFrequencyTest.identity") · [权限](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L137 "HighFrequencyTest.permissionDecision") · [接口](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L149 "HighFrequencyTest.apiDecision")<br>[部分覆盖](#234-执行汇总与环境复核) |
| BE-R15-02<a id="be-r15-02"></a><br>会话有效性 | D/S/A | 令牌中的用户或应用与会话不符、会话过期，或依次停用再恢复账号和应用 | 失效期间拒绝认证，接口返回 401。恢复后，归属正确且尚未到期的原会话重新可用 | 单元 [令牌](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L60 "AccessBusinessTest.tokenMismatch") · [账号](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L71 "AccessBusinessTest.accountStatus") · [应用](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L84 "AccessBusinessTest.applicationStatus")<br>WebFlux [会话](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L186 "HighFrequencyTest.invalidSession") · [停用](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L194 "HighFrequencyTest.disabledAccount") |

## 20. R16 架构约束与开闭原则

在不修改核心流程的条件下，向三套校验器分别提供一个新策略，验证策略选择与拒绝原因传递。

| 用例 | 类型 | 条件与输入 | 预期结果 | 测试代码 |
|---|---|---|---|---|
| BE-R16-01<a id="be-r16-01"></a><br>约束策略扩展 | N/D | 向校验流程注入测试策略，输入符合该策略拒绝条件的授权数据 | 在不修改核心校验流程时识别新策略并返回对应违规原因 | 策略 [Structured](../../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java#L34 "StrategyExtensionTest.structuredExtension") · [DDD](../../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java#L57 "StrategyExtensionTest.dddExtension") · [FullPower](../../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java#L73 "StrategyExtensionTest.fullpowerExtension") |

## 21. 需求追踪矩阵

点击需求编号查看原文，点击后端用例查看输入、预期与源码。连续区间链接定位到首条。前端入口按单元和页面区分，后端单元列给出直接验证该规则的方法示例。横线表示该列未单独列项。35 个集成场景关联 83 项需求，验证范围以各场景的实际断言为准。

**快速定位**　[访问控制](#req-acc-01) · [公共规则](#req-com-01) · [登录](#req-aut-01) · [部门](#req-org-01) · [用户](#req-usr-01) · [应用](#req-app-01) · [权限](#req-per-01) · [接口](#req-api-01) · [角色](#req-rol-01) · [分配](#req-asn-01) · [约束](#req-cst-01) · [鉴权](#req-chk-01) · [日志](#req-log-01) · [安全](#req-sec-01) · [质量](#req-qua-01) · [界面](#req-ui-01)

### 21.1 按需求编号查找

| 需求 | 访问与通用规则 | 后端用例与前端入口 | 后端单元示例 | 集成 |
|---|---|---|---|---|
| <a id="req-acc-01"></a>[ACC-01](../01-requirements/需求规格说明书.md#L72) | 初始管理员和已有用户 | [BE-COM-04](#be-com-04) | — | [IT-30](#it-30) |
| <a id="req-acc-02"></a>[ACC-02](../01-requirements/需求规格说明书.md#L73) | 菜单、按钮和本人查询 | [BE-R5-03](#be-r5-03)<br>页面　[菜单加锁](../../frontend/e2e/app.spec.ts#L38) · [无权操作](../../frontend/e2e/app.spec.ts#L99) | — | [IT-14](#it-14) [IT-27](#it-27) [IT-28](#it-28) |
| <a id="req-acc-03"></a>[ACC-03](../01-requirements/需求规格说明书.md#L74) | 管理端凭据、应用归属和操作权限 | [BE-COM-01](#be-com-01)、[BE-R4-01～03](#be-r4-01)、[BE-R4-09](#be-r4-09)、[BE-R5-01～03](#be-r5-01)、[BE-R7-01～03](#be-r7-01) | — | — |
| <a id="req-acc-04"></a>[ACC-04](../01-requirements/需求规格说明书.md#L75) | 个人管理范围与整批越界 | [BE-R4e-03](#be-r4e-03)、[BE-R5-06](#be-r5-06)、[BE-R5a-05](#be-r5a-05)、[BE-R5c-06](#be-r5c-06)、[BE-R5e-01～05](#be-r5e-01)、[BE-R5i-08](#be-r5i-08) | [transferUser](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151 "OrganizationBusinessTest.transferUser") | [IT-08](#it-08) |
| <a id="req-acc-05"></a>[ACC-05](../01-requirements/需求规格说明书.md#L76) | 完整部门树与用户管理范围 | [BE-R4a-03](#be-r4a-03)、[BE-R5-06](#be-r5-06)、[BE-R3-01](#be-r3-01) | — | [IT-07](#it-07) |
| <a id="req-acc-06"></a>[ACC-06](../01-requirements/需求规格说明书.md#L77) | 按应用隔离身份与资格 | [BE-R2-01～03](#be-r2-01)、[BE-R5l-07](#be-r5l-07)、[BE-R7e-04](#be-r7e-04) | [isolateApplications](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L117 "LoginBusinessTest.isolateApplications") | [IT-02](#it-02) [IT-05](#it-05) [IT-14](#it-14) |
| <a id="req-com-01"></a>[COM-01](../01-requirements/需求规格说明书.md#L87) | 正整数编号、空列表、空项及重复项 | [BE-COM-02](#be-com-02)、[BE-R4-04](#be-r4-04)、[BE-R4-07](#be-r4-07)、[BE-R5-04](#be-r5-04)、[BE-R5-11](#be-r5-11)、[BE-R5h-03](#be-r5h-03)、[BE-R5h-05](#be-r5h-05)、[BE-R5i-05](#be-r5i-05)、[BE-R7-04](#be-r7-04)、[BE-R10-08](#be-r10-08) | [replaceDirectRoles](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L179 "OrganizationBusinessTest.replaceDirectRoles") | — |
| <a id="req-com-02"></a>[COM-02](../01-requirements/需求规格说明书.md#L88) | 各类名称长度 | [BE-COM-06](#be-com-06)、[BE-R4-06](#be-r4-06)、[BE-R4c-01～02](#be-r4c-01)、[BE-R5-09](#be-r5-09)、[BE-R5d-01](#be-r5d-01)、[BE-R6-05](#be-r6-05)、[BE-R7-07](#be-r7-07)、[BE-R7c-01～02](#be-r7c-01) | — | — |
| <a id="req-com-03"></a>[COM-03](../01-requirements/需求规格说明书.md#L89) | 应用编码格式和长度 | [BE-R5l-08～09](#be-r5l-08)、[BE-R7c-01～02](#be-r7c-01)、[BE-R7c-06～08](#be-r7c-06) | — | — |
| <a id="req-com-04"></a>[COM-04](../01-requirements/需求规格说明书.md#L90) | 权限和接口标识 | [BE-R2-04](#be-r2-04)、[BE-R5l-10](#be-r5l-10)、[BE-R8-04](#be-r8-04)、[BE-R9-03](#be-r9-03) | — | — |
| <a id="req-com-05"></a>[COM-05](../01-requirements/需求规格说明书.md#L91) | 分页大小、末页和越界页 | [BE-R5a-01](#be-r5a-01)、[BE-R5a-09～10](#be-r5a-09)、[BE-R5a-12](#be-r5a-12)<br>前端单元　[选项分页](../../frontend/src/api/http.test.ts#L116) | — | [IT-34](#it-34) |
| <a id="req-com-06"></a>[COM-06](../01-requirements/需求规格说明书.md#L92) | 组合筛选、排序和关键字长度 | [BE-R5a-01](#be-r5a-01)、[BE-R5a-03～08](#be-r5a-03)、[BE-R5a-11～12](#be-r5a-11)、[BE-R9-07](#be-r9-07) | [filterApiList](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L127 "CatalogBusinessTest.filterApiList") | — |
| <a id="req-com-07"></a>[COM-07](../01-requirements/需求规格说明书.md#L93) | 初始状态、重复启停与编辑 | [BE-COM-05](#be-com-05)、[BE-R5f-04](#be-r5f-04)、[BE-R7e-07～08](#be-r7e-07)<br>页面　[应用改名](../../frontend/e2e/app.spec.ts#L120) | — | — |
| <a id="req-com-08"></a>[COM-08](../01-requirements/需求规格说明书.md#L94) | 资料替换和专用操作 | [BE-R5-12](#be-r5-12)、[BE-R5h-02～03](#be-r5h-02)、[BE-R7d-01～04](#be-r7d-01) | [replaceDirectRoles](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L179 "OrganizationBusinessTest.replaceDirectRoles") | — |
| <a id="req-com-09"></a>[COM-09](../01-requirements/需求规格说明书.md#L95) | 成功状态码、拒绝与正常否定结果 | [BE-R1-01](#be-r1-01)、[BE-R2-02～03](#be-r2-02)、[BE-R4c-01](#be-r4c-01)、[BE-R4f-01](#be-r4f-01)、[BE-R13-04](#be-r13-04)<br>前端单元　[空响应](../../frontend/src/api/http.test.ts#L35) | — | — |
| <a id="req-err-01"></a>[ERR-01](../01-requirements/需求规格说明书.md#L99) | 参数不合法返回 400 | [BE-COM-02](#be-com-02)、[BE-R4-04～08](#be-r4-04)、[BE-R5-07～12](#be-r5-07)、[BE-R5d-06](#be-r5d-06)、[BE-R7-06～07](#be-r7-06) | — | [IT-20](#it-20) [IT-22](#it-22) |
| <a id="req-err-02"></a>[ERR-02](../01-requirements/需求规格说明书.md#L100) | 身份验证失败返回 401 | [BE-COM-01](#be-com-01)、[BE-R1-01～03](#be-r1-01)、[BE-R15-02](#be-r15-02)<br>页面　[登录失败](../../frontend/e2e/app.spec.ts#L27)<br>前端单元　[会话失效](../../frontend/src/api/http.test.ts#L39) · [过期清理](../../frontend/src/stores/session.test.ts#L44) | [credentialsFirst](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L50 "LoginBusinessTest.credentialsFirst") | [IT-01](#it-01) [IT-03](#it-03) [IT-06](#it-06) |
| <a id="req-err-03"></a>[ERR-03](../01-requirements/需求规格说明书.md#L101) | 登录或操作受限返回 403 | [BE-R4-03](#be-r4-03)、[BE-R5-03](#be-r5-03)、[BE-R5-06](#be-r5-06)、[BE-R5e-02～03](#be-r5e-02)、[BE-R7c-04](#be-r7c-04)<br>前端单元　[令牌保留](../../frontend/src/api/http.test.ts#L52) | [transferUser](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151 "OrganizationBusinessTest.transferUser") | [IT-06](#it-06) [IT-08](#it-08) [IT-20](#it-20) |
| <a id="req-err-04"></a>[ERR-04](../01-requirements/需求规格说明书.md#L102) | 资源不存在返回 404 | [BE-COM-03](#be-com-03)、[BE-R4b-03](#be-r4b-03)、[BE-R5-05](#be-r5-05)、[BE-R5h-06](#be-r5h-06)、[BE-R5i-07](#be-r5i-07)、[BE-R7-05](#be-r7-05)、[BE-R9-06](#be-r9-06) | [rejectForeignPermission](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L115 "CatalogBusinessTest.rejectForeignPermission") | [IT-07](#it-07) [IT-17](#it-17) |
| <a id="req-err-05"></a>[ERR-05](../01-requirements/需求规格说明书.md#L103) | 业务冲突和约束违规返回 409 | [BE-R4e-04～08](#be-r4e-04)、[BE-R6-01～02](#be-r6-01)、[BE-R9-01](#be-r9-01)、[BE-R10-16](#be-r10-16) | [rejectCycle](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L44 "RoleBusinessTest.rejectCycle") | [IT-09](#it-09) [IT-16](#it-16) |
| <a id="req-err-06"></a>[ERR-06](../01-requirements/需求规格说明书.md#L104) | 完整性错误与日志服务异常 | [BE-R11-02](#be-r11-02) | — | [IT-33](#it-33) [IT-35](#it-35) |

| 需求 | 登录与组织管理 | 后端用例与前端入口 | 后端单元示例 | 集成 |
|---|---|---|---|---|
| <a id="req-aut-01"></a>[AUT-01](../01-requirements/需求规格说明书.md#L110) | 登录参数和唯一目标应用 | [BE-R1-02](#be-r1-02)<br>页面　[登录与退出](../../frontend/e2e/app.spec.ts#L4)<br>前端单元　[建立会话](../../frontend/src/stores/session.test.ts#L18) | — | — |
| <a id="req-aut-02"></a>[AUT-02](../01-requirements/需求规格说明书.md#L111) | 凭据和目标登录资格 | [BE-R1-02](#be-r1-02)、[BE-R5d-04～05](#be-r5d-04)、[BE-R7c-04](#be-r7c-04)、[BE-R7e-02](#be-r7e-02) | [loginIsApplicationSpecific](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L61 "LoginBusinessTest.loginIsApplicationSpecific")<br>[statusGatesLogin](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L75 "LoginBusinessTest.statusGatesLogin") | [IT-04](#it-04) [IT-06](#it-06) |
| <a id="req-aut-03"></a>[AUT-03](../01-requirements/需求规格说明书.md#L112) | 单应用令牌与会话隔离 | [BE-R1-01](#be-r1-01)、[BE-R4-02](#be-r4-02)、[BE-R5-02](#be-r5-02)、[BE-R15-02](#be-r15-02)<br>前端单元　[携带令牌](../../frontend/src/api/http.test.ts#L10) · [登录不带旧令牌](../../frontend/src/api/http.test.ts#L24) | [tokenMismatch](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L60 "AccessBusinessTest.tokenMismatch") | [IT-03](#it-03) [IT-23](#it-23) |
| <a id="req-aut-04"></a>[AUT-04](../01-requirements/需求规格说明书.md#L113) | 会话到期与失效 | [BE-R1-03](#be-r1-03)、[BE-R7e-03](#be-r7e-03)、[BE-R15-02](#be-r15-02) | [sessionExpiry](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L50 "AccessBusinessTest.sessionExpiry")<br>[accountStatus](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L71 "AccessBusinessTest.accountStatus")<br>[applicationStatus](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L84 "AccessBusinessTest.applicationStatus") | [IT-04](#it-04) |
| <a id="req-aut-05"></a>[AUT-05](../01-requirements/需求规格说明书.md#L114) | 停用、恢复及单独撤销登录权限 | [BE-R5f-01～02](#be-r5f-01)、[BE-R5l-12～13](#be-r5l-12)、[BE-R7e-01～05](#be-r7e-01)、[BE-R15-02](#be-r15-02) | [loginAndOperationAreIndependent](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L100 "LoginBusinessTest.loginAndOperationAreIndependent") | [IT-04](#it-04) [IT-05](#it-05) |
| <a id="req-aut-06"></a>[AUT-06](../01-requirements/需求规格说明书.md#L115) | 只注销当前会话 | [BE-R1-01](#be-r1-01)、[BE-R15-01](#be-r15-01)<br>前端单元　[退出失败](../../frontend/src/stores/session.test.ts#L62) · [退出清理](../../frontend/src/stores/session.test.ts#L70) | [logoutIsSessionSpecific](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L147 "LoginBusinessTest.logoutIsSessionSpecific") | [IT-03](#it-03) [IT-25](#it-25) |
| <a id="req-aut-07"></a>[AUT-07](../01-requirements/需求规格说明书.md#L116) | 登录跳转、刷新和恢复失败 | 页面　[登录与退出](../../frontend/e2e/app.spec.ts#L4)<br>前端单元　[建立会话](../../frontend/src/stores/session.test.ts#L18) · [身份恢复](../../frontend/src/stores/session.test.ts#L37) · [断网重试](../../frontend/src/stores/session.test.ts#L52) | — | [IT-28](#it-28) |
| <a id="req-org-01"></a>[ORG-01](../01-requirements/需求规格说明书.md#L122) | 部门树和详情 | [BE-R4a-01～03](#be-r4a-01)、[BE-R4b-01～03](#be-r4b-01) | — | — |
| <a id="req-org-02"></a>[ORG-02](../01-requirements/需求规格说明书.md#L123) | 新增部门和根节点限制 | [BE-R4-05～08](#be-r4-05)、[BE-R4c-01～04](#be-r4c-01) | [uniqueRoot](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L65 "OrganizationBusinessTest.uniqueRoot") | [IT-31](#it-31) |
| <a id="req-org-03"></a>[ORG-03](../01-requirements/需求规格说明书.md#L124) | 改名、迁移及防止成环 | [BE-R4d-01～03](#be-r4d-01)、[BE-R4e-01～09](#be-r4e-01)<br>页面　[部门筛选](../../frontend/e2e/organization.spec.ts#L88) | [moveSubtree](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L99 "OrganizationBusinessTest.moveSubtree")<br>[moveToRoot](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L115 "OrganizationBusinessTest.moveToRoot")<br>[rejectedMoveKeepsNameAndParent](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L75 "OrganizationBusinessTest.rejectedMoveKeepsNameAndParent") | — |
| <a id="req-org-04"></a>[ORG-04](../01-requirements/需求规格说明书.md#L125) | 删除部门和解除引用 | [BE-R4f-01～07](#be-r4f-01)<br>页面　[删除确认](../../frontend/e2e/organization.spec.ts#L117) | [departmentDeletion](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129 "OrganizationBusinessTest.departmentDeletion") | [IT-16](#it-16) |
| <a id="req-usr-01"></a>[USR-01](../01-requirements/需求规格说明书.md#L131) | 查询和组合筛选 | [BE-R5a-01～12](#be-r5a-01)、[BE-R5b-01～03](#be-r5b-01) | [userQueryScope](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L139 "OrganizationBusinessTest.userQueryScope") | — |
| <a id="req-usr-02"></a>[USR-02](../01-requirements/需求规格说明书.md#L132) | 直属、下级和管理范围 | [BE-R5a-02～05](#be-r5a-02)、[BE-R5b-01](#be-r5b-01)<br>页面　[部门筛选](../../frontend/e2e/organization.spec.ts#L88) | [userQueryScope](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L139 "OrganizationBusinessTest.userQueryScope") | [IT-08](#it-08) |
| <a id="req-usr-03"></a>[USR-03](../01-requirements/需求规格说明书.md#L133) | 账号、姓名、手机号与唯一性 | [BE-R5-08～10](#be-r5-08)、[BE-R5c-01～03](#be-r5c-01)、[BE-R5d-01～03](#be-r5d-01)<br>页面　[编辑范围与电话](../../frontend/e2e/organization.spec.ts#L3) | — | [IT-06](#it-06) [IT-16](#it-16) |
| <a id="req-usr-04"></a>[USR-04](../01-requirements/需求规格说明书.md#L134) | 初始密码、所属部门与初始授权 | [BE-R5-11](#be-r5-11)、[BE-R5b-03](#be-r5b-03)、[BE-R5c-01～06](#be-r5c-01)<br>页面　[初始密码](../../frontend/e2e/organization.spec.ts#L67) | — | [IT-06](#it-06) |
| <a id="req-usr-05"></a>[USR-05](../01-requirements/需求规格说明书.md#L135) | 修改资料、密码和跨部门调动 | [BE-R5d-01～06](#be-r5d-01)、[BE-R5e-01～05](#be-r5e-01)<br>页面　[编辑范围与电话](../../frontend/e2e/organization.spec.ts#L3) · [修改密码](../../frontend/e2e/organization.spec.ts#L27) · [清空与取消](../../frontend/e2e/organization.spec.ts#L49) | [transferUser](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L151 "OrganizationBusinessTest.transferUser") | [IT-08](#it-08) |
| <a id="req-usr-06"></a>[USR-06](../01-requirements/需求规格说明书.md#L136) | 账号启停和授权保留 | [BE-R5b-02](#be-r5b-02)、[BE-R5f-01～04](#be-r5f-01)、[BE-R5h-10](#be-r5h-10) | [restoreUserOverCapacity](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L46 "StatusBusinessTest.restoreUserOverCapacity") | [IT-04](#it-04) [IT-28](#it-28) |
| <a id="req-usr-07"></a>[USR-07](../01-requirements/需求规格说明书.md#L137) | 删除账号和会话清理 | [BE-R5g-01～04](#be-r5g-01) | [userDeletion](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L167 "OrganizationBusinessTest.userDeletion") | [IT-16](#it-16) [IT-17](#it-17) [IT-21](#it-21) |
| <a id="req-usr-08"></a>[USR-08](../01-requirements/需求规格说明书.md#L138) | 本人账号的额外警告与取消 | 页面　[本人警告](../../frontend/e2e/organization.spec.ts#L196) | — | — |

| 需求 | 应用、权限与接口 | 后端用例与前端入口 | 后端单元示例 | 集成 |
|---|---|---|---|---|
| <a id="req-app-01"></a>[APP-01](../01-requirements/需求规格说明书.md#L144) | 应用列表与详情 | [BE-R7a-01～02](#be-r7a-01)、[BE-R7b-01～02](#be-r7b-01) | — | — |
| <a id="req-app-02"></a>[APP-02](../01-requirements/需求规格说明书.md#L145) | 登记、编码唯一与改名 | [BE-R7c-01～02](#be-r7c-01)、[BE-R7c-05～09](#be-r7c-05)、[BE-R7d-01～04](#be-r7d-01)<br>页面　[应用改名](../../frontend/e2e/app.spec.ts#L120) | — | [IT-31](#it-31) |
| <a id="req-app-03"></a>[APP-03](../01-requirements/需求规格说明书.md#L146) | 新应用登录资格 | [BE-R7c-03～04](#be-r7c-03)、[BE-R8-07](#be-r8-07)、[BE-R9-02](#be-r9-02) | [standaloneLogin](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L48 "CatalogBusinessTest.standaloneLogin") | [IT-05](#it-05) |
| <a id="req-app-04"></a>[APP-04](../01-requirements/需求规格说明书.md#L147) | 应用启停及影响 | [BE-R7e-01～08](#be-r7e-01) | [restoreApplicationWithMutex](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L66 "StatusBusinessTest.restoreApplicationWithMutex") | [IT-05](#it-05) |
| <a id="req-app-05"></a>[APP-05](../01-requirements/需求规格说明书.md#L148) | 删除前解除引用和会话清理 | [BE-R7f-01～07](#be-r7f-01) | [applicationReferences](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L38 "CatalogBusinessTest.applicationReferences") | [IT-16](#it-16) [IT-17](#it-17) |
| <a id="req-per-01"></a>[PER-01](../01-requirements/需求规格说明书.md#L154) | 权限目录和详情 | [BE-R8-02](#be-r8-02)、[BE-R8-04](#be-r8-04) | — | — |
| <a id="req-per-02"></a>[PER-02](../01-requirements/需求规格说明书.md#L155) | 名称、标识和关联配置 | [BE-COM-06](#be-com-06)、[BE-R8-02](#be-r8-02)、[BE-R8-04](#be-r8-04)、[BE-R9-02](#be-r9-02) | — | [IT-29](#it-29) |
| <a id="req-per-03"></a>[PER-03](../01-requirements/需求规格说明书.md#L156) | 菜单、按钮与登录权限的归属 | [BE-R8-01](#be-r8-01)、[BE-R8-03](#be-r8-03)、[BE-R8-05](#be-r8-05)、[BE-R8-07～08](#be-r8-07)<br>页面　[独立按钮](../../frontend/e2e/app.spec.ts#L137) | [menuOwnership](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L58 "CatalogBusinessTest.menuOwnership") | — |
| <a id="req-per-04"></a>[PER-04](../01-requirements/需求规格说明书.md#L157) | 菜单转换与改挂回滚 | [BE-R8-03](#be-r8-03)、[BE-R8-06](#be-r8-06) | [separateMenuSources](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L145 "RoleBusinessTest.separateMenuSources") | — |
| <a id="req-per-05"></a>[PER-05](../01-requirements/需求规格说明书.md#L158) | 停用菜单或权限 | [BE-R8-01](#be-r8-01)、[BE-R5j-05](#be-r5j-05)、[BE-R5k-04](#be-r5k-04)、[BE-R10-15](#be-r10-15) | [inheritedMenu](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L129 "RoleBusinessTest.inheritedMenu") | [IT-15](#it-15) |
| <a id="req-per-06"></a>[PER-06](../01-requirements/需求规格说明书.md#L159) | 权限删除和关联保护 | [BE-R8-01～02](#be-r8-01)、[BE-R8-09](#be-r8-09)、[BE-R9-02](#be-r9-02) | [permissionReferences](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L76 "CatalogBusinessTest.permissionReferences") | [IT-16](#it-16) |
| <a id="req-api-01"></a>[API-01](../01-requirements/需求规格说明书.md#L165) | 应用内清单与详情 | [BE-R9-01](#be-r9-01)、[BE-R9-04](#be-r9-04)、[BE-R9-07](#be-r9-07)<br>页面　[关联与删除](../../frontend/e2e/app.spec.ts#L153) | [filterApiList](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L127 "CatalogBusinessTest.filterApiList") | — |
| <a id="req-api-02"></a>[API-02](../01-requirements/需求规格说明书.md#L166) | 标识、路径和关联列表 | [BE-R9-03～04](#be-r9-03)<br>页面　[路径512字符](../../frontend/e2e/app.spec.ts#L262) | — | — |
| <a id="req-api-03"></a>[API-03](../01-requirements/需求规格说明书.md#L167) | 同应用两组唯一键 | [BE-R9-01](#be-r9-01) | [uniqueOperationAndRoute](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L86 "CatalogBusinessTest.uniqueOperationAndRoute") | [IT-16](#it-16) |
| <a id="req-api-04"></a>[API-04](../01-requirements/需求规格说明书.md#L168) | 多对多关联及最后一个有效来源 | [BE-R5j-08](#be-r5j-08)、[BE-R9-02](#be-r9-02)、[BE-R9-05～06](#be-r9-05)<br>页面　[关联与删除](../../frontend/e2e/app.spec.ts#L153) | [rejectForeignPermission](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L115 "CatalogBusinessTest.rejectForeignPermission") | [IT-15](#it-15) [IT-29](#it-29) |
| <a id="req-api-05"></a>[API-05](../01-requirements/需求规格说明书.md#L169) | 权限保存失败后复用已登记接口 | 页面　[独立按钮](../../frontend/e2e/app.spec.ts#L137) · [复用接口](../../frontend/e2e/app.spec.ts#L385) | — | [IT-29](#it-29) |
| <a id="req-api-06"></a>[API-06](../01-requirements/需求规格说明书.md#L170) | 删除前解除权限关联 | [BE-R9-02](#be-r9-02)<br>页面　[关联与删除](../../frontend/e2e/app.spec.ts#L153) | [unlinkOnePermission](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L99 "CatalogBusinessTest.unlinkOnePermission") | [IT-16](#it-16) |

| 需求 | 角色与有效授权 | 后端用例与前端入口 | 后端单元示例 | 集成 |
|---|---|---|---|---|
| <a id="req-rol-01"></a>[ROL-01](../01-requirements/需求规格说明书.md#L176) | 角色查询与停用筛选 | [BE-R6-01](#be-r6-01) | — | — |
| <a id="req-rol-02"></a>[ROL-02](../01-requirements/需求规格说明书.md#L177) | 角色名、描述和重名 | [BE-R6-01](#be-r6-01)、[BE-R6-05](#be-r6-05) | — | [IT-31](#it-31) |
| <a id="req-rol-03"></a>[ROL-03](../01-requirements/需求规格说明书.md#L178) | 角色授权与多应用来源 | [BE-R5j-07](#be-r5j-07)、[BE-R5k-03](#be-r5k-03)、[BE-R6-03](#be-r6-03) | [filterSourcesByApplication](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L110 "RoleBusinessTest.filterSourcesByApplication") | — |
| <a id="req-rol-04"></a>[ROL-04](../01-requirements/需求规格说明书.md#L179) | 多级继承及成环 | [BE-R6-02～03](#be-r6-02)、[BE-R5j-03](#be-r5j-03)<br>前端单元　[排除后代](../../frontend/src/domain/role-config.test.ts#L51) | [rejectCycle](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L44 "RoleBusinessTest.rejectCycle") | — |
| <a id="req-rol-05"></a>[ROL-05](../01-requirements/需求规格说明书.md#L180) | 按钮依赖的菜单 | [BE-R8-01](#be-r8-01)、[BE-R8-03](#be-r8-03)、[BE-R8-06](#be-r8-06) | [inheritedMenu](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L129 "RoleBusinessTest.inheritedMenu") | — |
| <a id="req-rol-06"></a>[ROL-06](../01-requirements/需求规格说明书.md#L181) | 菜单勾选和直接、继承来源 | 页面　[授权失败](../../frontend/e2e/app.spec.ts#L171) · [按钮联动](../../frontend/e2e/permission-tree.spec.ts#L4)<br>前端单元　[补选菜单](../../frontend/src/domain/role-config.test.ts#L41) · [取消菜单](../../frontend/src/domain/role-config.test.ts#L45) · [继承来源](../../frontend/src/domain/role-config.test.ts#L56) | — | — |
| <a id="req-rol-07"></a>[ROL-07](../01-requirements/需求规格说明书.md#L182) | 停用角色及生效路径 | [BE-R5h-10](#be-r5h-10)、[BE-R5j-04～06](#be-r5j-04)、[BE-R6-03](#be-r6-03)<br>前端单元　[继承来源](../../frontend/src/domain/role-config.test.ts#L56) | [directRoleSurvives](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L94 "RoleBusinessTest.directRoleSurvives") | — |
| <a id="req-rol-08"></a>[ROL-08](../01-requirements/需求规格说明书.md#L183) | 角色删除保护 | [BE-R6-01](#be-r6-01)、[BE-R6-04](#be-r6-04) | [roleReferences](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L162 "RoleBusinessTest.roleReferences") | [IT-16](#it-16) |
| <a id="req-asn-01"></a>[ASN-01](../01-requirements/需求规格说明书.md#L189) | 目录权限和授权操作 | 页面　[无分配权](../../frontend/e2e/organization.spec.ts#L127) · [无角色目录权](../../frontend/e2e/organization.spec.ts#L139) · [按编号查询](../../frontend/e2e/organization.spec.ts#L186) | — | — |
| <a id="req-asn-02"></a>[ASN-02](../01-requirements/需求规格说明书.md#L190) | 完整替换和清空直接角色 | [BE-R5h-01～06](#be-r5h-01)<br>页面　[清空角色](../../frontend/e2e/organization.spec.ts#L153) | [replaceDirectRoles](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L179 "OrganizationBusinessTest.replaceDirectRoles")<br>[retainInheritedRole](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L206 "OrganizationBusinessTest.retainInheritedRole") | — |
| <a id="req-asn-03"></a>[ASN-03](../01-requirements/需求规格说明书.md#L191) | 停用用户与停用角色 | [BE-R5h-10](#be-r5h-10) | — | — |
| <a id="req-asn-04"></a>[ASN-04](../01-requirements/需求规格说明书.md#L192) | 批量操作的选择和提交 | [BE-R5i-01～03](#be-r5i-01)、[BE-R5i-05～06](#be-r5i-05)<br>页面　[批量操作](../../frontend/e2e/organization.spec.ts#L171) | [grantOnlyMissingRole](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L223 "OrganizationBusinessTest.grantOnlyMissingRole") | — |
| <a id="req-asn-05"></a>[ASN-05](../01-requirements/需求规格说明书.md#L193) | 增授、撤销与重复提交 | [BE-R5i-01～05](#be-r5i-01) | [grantOnlyMissingRole](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L223 "OrganizationBusinessTest.grantOnlyMissingRole") | [IT-09](#it-09) |
| <a id="req-asn-06"></a>[ASN-06](../01-requirements/需求规格说明书.md#L194) | 整批范围检查、合并和回滚 | [BE-R5i-07～12](#be-r5i-07) | [rejectMixedScopeBatch](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L248 "OrganizationBusinessTest.rejectMixedScopeBatch")<br>[batchCooccurrence](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L94 "AuthorizationBusinessTest.batchCooccurrence") | [IT-08](#it-08) [IT-09](#it-09) |
| <a id="req-eff-01"></a>[EFF-01](../01-requirements/需求规格说明书.md#L202) | 直接与继承角色 | [BE-R5h-04](#be-r5h-04)、[BE-R5j-02～06](#be-r5j-02) | [directRoleSurvives](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L94 "RoleBusinessTest.directRoleSurvives") | [IT-10](#it-10) |
| <a id="req-eff-02"></a>[EFF-02](../01-requirements/需求规格说明书.md#L203) | 权限生效条件 | [BE-R5j-04～06](#be-r5j-04)、[BE-R5k-04](#be-r5k-04)、[BE-R7e-01](#be-r7e-01)、[BE-R8-01](#be-r8-01)、[BE-R8-06](#be-r8-06)、[BE-R2-02](#be-r2-02) | [menuDependency](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L98 "AccessBusinessTest.menuDependency") | [IT-12](#it-12) [IT-15](#it-15) |
| <a id="req-eff-03"></a>[EFF-03](../01-requirements/需求规格说明书.md#L204) | 去重和来源路径 | [BE-R5j-02～05](#be-r5j-02)、[BE-R5k-03](#be-r5k-03)、[BE-R6-03](#be-r6-03) | [diamondSources](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L59 "RoleBusinessTest.diamondSources") | — |
| <a id="req-eff-04"></a>[EFF-04](../01-requirements/需求规格说明书.md#L205) | 管理端查看授权与失效项 | [BE-R5-06](#be-r5-06)、[BE-R5j-01～08](#be-r5j-01)<br>页面　[角色来源](../../frontend/e2e/app.spec.ts#L196) | [inactiveSources](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L79 "RoleBusinessTest.inactiveSources") | — |
| <a id="req-eff-05"></a>[EFF-05](../01-requirements/需求规格说明书.md#L206) | 按应用筛选授权 | [BE-R5j-07](#be-r5j-07)、[BE-R5j-09](#be-r5j-09)、[BE-R5k-05](#be-r5k-05)<br>页面　[角色来源](../../frontend/e2e/app.spec.ts#L196) | [filterSourcesByApplication](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L110 "RoleBusinessTest.filterSourcesByApplication") | — |
| <a id="req-own-01"></a>[OWN-01](../01-requirements/需求规格说明书.md#L207) | 本人有效权限和来源 | [BE-R5-03](#be-r5-03)、[BE-R5k-01～06](#be-r5k-01)<br>页面　[本人预览](../../frontend/e2e/app.spec.ts#L67) · [撤权刷新](../../frontend/e2e/app.spec.ts#L87) | [filterSourcesByApplication](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L110 "RoleBusinessTest.filterSourcesByApplication") | [IT-14](#it-14) [IT-28](#it-28) |
| <a id="req-own-02"></a>[OWN-02](../01-requirements/需求规格说明书.md#L208) | 登录资格与访问预览 | [BE-R5-03](#be-r5-03)、[BE-R5l-01～04](#be-r5l-01)、[BE-R5l-08～09](#be-r5l-08)、[BE-R5l-11～13](#be-r5l-11) | [loginAndOperationAreIndependent](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L100 "LoginBusinessTest.loginAndOperationAreIndependent") | [IT-14](#it-14) [IT-24](#it-24) |
| <a id="req-own-03"></a>[OWN-03](../01-requirements/需求规格说明书.md#L209) | 指定接口及应用隔离 | [BE-R5l-05～07](#be-r5l-05)、[BE-R5l-10](#be-r5l-10)、[BE-R5l-13](#be-r5l-13)<br>页面　[本人预览](../../frontend/e2e/app.spec.ts#L67) | [loginAndOperationAreIndependent](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L100 "LoginBusinessTest.loginAndOperationAreIndependent") | — |

| 需求 | 基数、互斥与共现 | 后端用例与前端入口 | 后端单元示例 | 集成 |
|---|---|---|---|---|
| <a id="req-cst-01"></a>[CST-01](../01-requirements/需求规格说明书.md#L227) | 约束筛选和占用情况 | [BE-R10-07](#be-r10-07)、[BE-R10-11](#be-r10-11)<br>页面　[可见名单](../../frontend/e2e/app.spec.ts#L204)<br>前端单元　[保留前置项](../../frontend/src/views/ConstraintsView.test.ts#L114) | — | — |
| <a id="req-cst-02"></a>[CST-02](../01-requirements/需求规格说明书.md#L228) | 约束名称、类型和成员 | [BE-COM-06](#be-com-06)、[BE-R10-08](#be-r10-08)<br>页面　[两项前置](../../frontend/e2e/app.spec.ts#L212) · [跨应用权限](../../frontend/e2e/permission-tree.spec.ts#L21)<br>前端单元　[保留前置项](../../frontend/src/views/ConstraintsView.test.ts#L114) · [互斥成员](../../frontend/src/views/ConstraintsView.test.ts#L171) · [跨应用选择](../../frontend/src/views/ConstraintsView.test.ts#L192) · [切换关系](../../frontend/src/views/ConstraintsView.test.ts#L216) | — | — |
| <a id="req-cst-03"></a>[CST-03](../01-requirements/需求规格说明书.md#L229) | 以现有授权检验新规则 | [BE-R10-11](#be-r10-11)、[BE-R10-15](#be-r10-15)、[BE-R10-18～19](#be-r10-18)<br>页面　[同名占用者](../../frontend/e2e/constraint-conflicts.spec.ts#L16) · [规则与角色](../../frontend/e2e/constraint-conflicts.spec.ts#L55) · [范围外人数](../../frontend/e2e/constraint-conflicts.spec.ts#L87)<br>前端单元　[冲突明细](../../frontend/src/api/http.test.ts#L91) | [directPermissionKeepsSeat](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L83 "StatusBusinessTest.directPermissionKeepsSeat") | — |
| <a id="req-cst-04"></a>[CST-04](../01-requirements/需求规格说明书.md#L230) | 编辑、重新启用与删除 | [BE-R10-07](#be-r10-07)、[BE-R10-09](#be-r10-09)、[BE-R10-15](#be-r10-15)<br>页面　[可见名单](../../frontend/e2e/app.spec.ts#L204) | [directPermissionKeepsSeat](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L83 "StatusBusinessTest.directPermissionKeepsSeat") | [IT-16](#it-16) |
| <a id="req-cst-05"></a>[CST-05](../01-requirements/需求规格说明书.md#L231) | 上限取值和占用边界 | [BE-R10-01](#be-r10-01)、[BE-R10-04](#be-r10-04)、[BE-R10-10～12](#be-r10-10)、[BE-R10-15](#be-r10-15)<br>页面　[人数上下限](../../frontend/e2e/app.spec.ts#L298)<br>前端单元　[零名额](../../frontend/src/views/ConstraintsView.test.ts#L155) | [cardinality](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56 "ConstraintBusinessTest.cardinality") | [IT-09](#it-09) [IT-11](#it-11) |
| <a id="req-cst-06"></a>[CST-06](../01-requirements/需求规格说明书.md#L232) | 互斥与共现成员数 | [BE-R10-08](#be-r10-08)、[BE-R10-13～14](#be-r10-13)<br>页面　[两项前置](../../frontend/e2e/app.spec.ts#L212) · [前置项排除自身](../../frontend/e2e/permission-tree.spec.ts#L80)<br>前端单元　[共现请求](../../frontend/src/views/ConstraintsView.test.ts#L132) · [互斥成员](../../frontend/src/views/ConstraintsView.test.ts#L171) · [切换关系](../../frontend/src/views/ConstraintsView.test.ts#L216) | — | — |
| <a id="req-cst-07"></a>[CST-07](../01-requirements/需求规格说明书.md#L233) | 间接成环及停用规则 | [BE-R10-09](#be-r10-09) | — | — |
| <a id="req-cst-08"></a>[CST-08](../01-requirements/需求规格说明书.md#L250) | 多规则与逐级前置 | [BE-R10-16～17](#be-r10-16) | [chainedPrerequisites](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L125 "AuthorizationBusinessTest.chainedPrerequisites") | — |
| <a id="req-cst-09"></a>[CST-09](../01-requirements/需求规格说明书.md#L251) | 启用对象和授权变更 | [BE-R5f-03](#be-r5f-03)、[BE-R7e-06](#be-r7e-06)、[BE-R10-02](#be-r10-02)、[BE-R10-05](#be-r10-05)、[BE-R10-15](#be-r10-15) | [restoreApplicationWithMutex](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L66 "StatusBusinessTest.restoreApplicationWithMutex") | [IT-10](#it-10) [IT-11](#it-11) |
| <a id="req-cst-10"></a>[CST-10](../01-requirements/需求规格说明书.md#L252) | 整批结果及多条违规信息 | [BE-R5i-09～12](#be-r5i-09)、[BE-R10-16](#be-r10-16)、[BE-R10-20](#be-r10-20)<br>页面　[授权失败](../../frontend/e2e/constraint-conflicts.spec.ts#L109)<br>前端单元　[多条原因](../../frontend/src/api/http.test.ts#L68) | [multipleViolations](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L112 "AuthorizationBusinessTest.multipleViolations") | — |
| <a id="req-ur-01"></a>[UR-01](../01-requirements/需求规格说明书.md#L239) | 人数上限与多路径去重 | [BE-R5i-09～10](#be-r5i-09)、[BE-R10-01](#be-r10-01)、[BE-R10-12](#be-r10-12)、[BE-R10-18](#be-r10-18) | [batchCardinality](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L80 "AuthorizationBusinessTest.batchCardinality") | [IT-09](#it-09) |
| <a id="req-ur-02"></a>[UR-02](../01-requirements/需求规格说明书.md#L241) | 有效角色互斥 | [BE-R5h-07](#be-r5h-07)、[BE-R10-02](#be-r10-02)、[BE-R10-16](#be-r10-16)、[BE-R10-20](#be-r10-20) | [inheritedMutex](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L52 "AuthorizationBusinessTest.inheritedMutex") | [IT-10](#it-10) |
| <a id="req-ur-03"></a>[UR-03](../01-requirements/需求规格说明书.md#L243) | 角色共现及继承满足 | [BE-R5h-08～09](#be-r5h-08)、[BE-R10-03](#be-r10-03)、[BE-R10-13](#be-r10-13)、[BE-R10-17～18](#be-r10-17) | [inheritedPrerequisite](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L63 "AuthorizationBusinessTest.inheritedPrerequisite") | [IT-10](#it-10) |
| <a id="req-rp-01"></a>[RP-01](../01-requirements/需求规格说明书.md#L240) | 直接占用与释放 | [BE-R10-04](#be-r10-04)、[BE-R10-11～12](#be-r10-11)、[BE-R10-15](#be-r10-15) | [cardinality](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L56 "ConstraintBusinessTest.cardinality") | [IT-11](#it-11) |
| <a id="req-rp-02"></a>[RP-02](../01-requirements/需求规格说明书.md#L242) | 直接及继承权限互斥 | [BE-R7e-06](#be-r7e-06)、[BE-R10-05](#be-r10-05)、[BE-R10-19](#be-r10-19) | [mutex](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L91 "ConstraintBusinessTest.mutex") | [IT-12](#it-12) |
| <a id="req-rp-03"></a>[RP-03](../01-requirements/需求规格说明书.md#L244) | 权限共现与继承补齐 | [BE-R10-06](#be-r10-06)、[BE-R10-14](#be-r10-14)、[BE-R10-20](#be-r10-20) | [cooccurrence](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L115 "ConstraintBusinessTest.cooccurrence") | [IT-12](#it-12) |

| 需求 | 鉴权、目录与日志 | 后端用例与前端入口 | 后端单元示例 | 集成 |
|---|---|---|---|---|
| <a id="req-chk-01"></a>[CHK-01](../01-requirements/需求规格说明书.md#L266) | 身份与权限清单 | [BE-R2-01](#be-r2-01)、[BE-R15-01](#be-r15-01) | — | [IT-02](#it-02) [IT-23](#it-23) [IT-26](#it-26) |
| <a id="req-chk-02"></a>[CHK-02](../01-requirements/需求规格说明书.md#L267) | 单项权限判断 | [BE-R2-02](#be-r2-02)、[BE-R2-04](#be-r2-04)、[BE-R15-01](#be-r15-01) | [menuDependency](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L98 "AccessBusinessTest.menuDependency") | [IT-02](#it-02) [IT-14](#it-14) [IT-15](#it-15) |
| <a id="req-chk-03"></a>[CHK-03](../01-requirements/需求规格说明书.md#L268) | 接口清单去重和撤权 | [BE-R2-03](#be-r2-03)、[BE-R9-05](#be-r9-05)、[BE-R15-01](#be-r15-01) | [apiDecision](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L113 "AccessBusinessTest.apiDecision") | [IT-02](#it-02) [IT-15](#it-15) [IT-24](#it-24) |
| <a id="req-chk-04"></a>[CHK-04](../01-requirements/需求规格说明书.md#L269) | 单项接口判断 | [BE-R2-03～04](#be-r2-03)、[BE-R9-02](#be-r9-02)、[BE-R9-05](#be-r9-05)、[BE-R15-01](#be-r15-01) | [lastGrant](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L128 "LoginBusinessTest.lastGrant") | [IT-02](#it-02) [IT-14](#it-14) [IT-15](#it-15) [IT-24](#it-24) [IT-26](#it-26) |
| <a id="req-dir-01"></a>[DIR-01](../01-requirements/需求规格说明书.md#L275) | 逐层查询部门 | [BE-R3-01](#be-r3-01) | — | [IT-07](#it-07) |
| <a id="req-dir-02"></a>[DIR-02](../01-requirements/需求规格说明书.md#L276) | 直属用户范围 | [BE-R3-01](#be-r3-01) | — | [IT-07](#it-07) |
| <a id="req-dir-03"></a>[DIR-03](../01-requirements/需求规格说明书.md#L277) | 按统一编号查询用户 | [BE-R3-01](#be-r3-01) | — | [IT-07](#it-07) |
| <a id="req-log-01"></a>[LOG-01](../01-requirements/需求规格说明书.md#L285) | 外部日志请求与摘要长度 | [BE-R13-02](#be-r13-02)、[BE-R13-04](#be-r13-04) | — | [IT-20](#it-20) |
| <a id="req-log-02"></a>[LOG-02](../01-requirements/需求规格说明书.md#L286) | 拒绝敏感字段 | [BE-R13-02](#be-r13-02) | — | [IT-20](#it-20) |
| <a id="req-log-03"></a>[LOG-03](../01-requirements/需求规格说明书.md#L287) | 日志归属和操作人 | [BE-R13-02](#be-r13-02) | — | [IT-19](#it-19) [IT-21](#it-21) |
| <a id="req-log-04"></a>[LOG-04](../01-requirements/需求规格说明书.md#L288) | 同应用重试、不同应用同编号 | — | — | [IT-19](#it-19) |
| <a id="req-log-05"></a>[LOG-05](../01-requirements/需求规格说明书.md#L289) | 外部日志查询范围 | [BE-R13-02](#be-r13-02) | — | [IT-19](#it-19) [IT-20](#it-20) [IT-21](#it-21) [IT-26](#it-26) |
| <a id="req-log-06"></a>[LOG-06](../01-requirements/需求规格说明书.md#L290) | 时间参数与闭区间 | [BE-R13-03](#be-r13-03)、[BE-R13-05](#be-r13-05) | — | [IT-22](#it-22) [IT-34](#it-34) |
| <a id="req-log-07"></a>[LOG-07](../01-requirements/需求规格说明书.md#L291) | 课程上下文及回退 | [BE-R13-03](#be-r13-03) | — | [IT-21](#it-21) |
| <a id="req-log-08"></a>[LOG-08](../01-requirements/需求规格说明书.md#L292) | 内部日志及处理结果 | [BE-R5d-04](#be-r5d-04)、[BE-R13-01](#be-r13-01) | — | [IT-18](#it-18) [IT-33](#it-33) |

| 需求 | 安全、质量与界面 | 后端用例与前端入口 | 后端单元示例 | 集成 |
|---|---|---|---|---|
| <a id="req-sec-01"></a>[SEC-01](../01-requirements/需求规格说明书.md#L300) | 密码摘要 | [BE-R5d-04～06](#be-r5d-04)、[BE-R11-01](#be-r11-01) | — | [IT-06](#it-06) |
| <a id="req-sec-02"></a>[SEC-02](../01-requirements/需求规格说明书.md#L301) | 姓名与手机号的存储和读取 | [BE-R11-01](#be-r11-01) | — | [IT-06](#it-06) [IT-13](#it-13) [IT-21](#it-21) |
| <a id="req-sec-03"></a>[SEC-03](../01-requirements/需求规格说明书.md#L302) | 三类数据的完整性 | [BE-R5d-04](#be-r5d-04)、[BE-R11-02](#be-r11-02) | — | [IT-35](#it-35) |
| <a id="req-sec-04"></a>[SEC-04](../01-requirements/需求规格说明书.md#L303) | 令牌有效性及会话归属 | [BE-COM-01](#be-com-01)、[BE-R1-03](#be-r1-03)、[BE-R15-02](#be-r15-02) | [tokenMismatch](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L60 "AccessBusinessTest.tokenMismatch") | [IT-03](#it-03) [IT-17](#it-17) [IT-25](#it-25) |
| <a id="req-qua-01"></a>[QUA-01](../01-requirements/需求规格说明书.md#L309) | 三种业务实现 | [BE-R14-01](#be-r14-01) | — | [IT-09](#it-09) [IT-10](#it-10) [IT-11](#it-11) [IT-12](#it-12) |
| <a id="req-qua-02"></a>[QUA-02](../01-requirements/需求规格说明书.md#L310) | 双工程构建与高频业务结果 | [BE-R15-01～02](#be-r15-01) | — | [IT-02](#it-02) [IT-03](#it-03) [IT-25](#it-25) [IT-32](#it-32) |
| <a id="req-qua-03"></a>[QUA-03](../01-requirements/需求规格说明书.md#L311) | 读缓存与授权变更 | [BE-R9-05](#be-r9-05)、[BE-R12-01～02](#be-r12-01) | — | [IT-04](#it-04) [IT-13](#it-13) [IT-14](#it-14) [IT-15](#it-15) [IT-24](#it-24) |
| <a id="req-qua-04"></a>[QUA-04](../01-requirements/需求规格说明书.md#L312) | 日志存储和历史检索 | [BE-R13-01～02](#be-r13-01)、[BE-R13-05](#be-r13-05) | — | [IT-18](#it-18) [IT-19](#it-19) [IT-22](#it-22) [IT-33](#it-33) [IT-34](#it-34) |
| <a id="req-qua-05"></a>[QUA-05](../01-requirements/需求规格说明书.md#L313) | 新增约束策略 | [BE-R16-01](#be-r16-01) | [dddExtension](../../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java#L57 "StrategyExtensionTest.dddExtension") | — |
| <a id="req-qua-06"></a>[QUA-06](../01-requirements/需求规格说明书.md#L314) | 双工程独立运行 | [BE-R14-01](#be-r14-01)、[BE-R15-01](#be-r15-01) | — | [IT-01](#it-01) [IT-30](#it-30) [IT-32](#it-32) |
| <a id="req-qua-07"></a>[QUA-07](../01-requirements/需求规格说明书.md#L315) | 集群部署和课程系统对接 | — | — | [IT-01](#it-01) [IT-23](#it-23) [IT-24](#it-24) [IT-25](#it-25) [IT-26](#it-26) |
| <a id="req-ui-01"></a>[UI-01](../01-requirements/需求规格说明书.md#L321) | 导航宽度与菜单授权 | 页面　[窄屏布局](../../frontend/e2e/app.spec.ts#L236) · [900与901像素](../../frontend/e2e/app.spec.ts#L320) | — | [IT-27](#it-27) |
| <a id="req-ui-02"></a>[UI-02](../01-requirements/需求规格说明书.md#L322) | 确认、取消及失败后的表单 | 页面　[授权失败](../../frontend/e2e/app.spec.ts#L171) · [删除确认](../../frontend/e2e/organization.spec.ts#L117) · [清空角色](../../frontend/e2e/organization.spec.ts#L153)<br>前端单元　[代理错误](../../frontend/src/api/http.test.ts#L112) | — | [IT-29](#it-29) |
| <a id="req-ui-03"></a>[UI-03](../01-requirements/需求规格说明书.md#L323) | 页面搜索上限和接口边界 | [BE-R5a-08](#be-r5a-08)、[BE-R5a-11](#be-r5a-11)<br>页面　[搜索上限](../../frontend/e2e/app.spec.ts#L350) | — | — |
| <a id="req-ui-04"></a>[UI-04](../01-requirements/需求规格说明书.md#L324) | 加锁菜单、直接访问和返回 | [BE-R5-03](#be-r5-03)<br>页面　[菜单加锁](../../frontend/e2e/app.spec.ts#L38) · [转至有权页](../../frontend/e2e/app.spec.ts#L54) · [本人预览](../../frontend/e2e/app.spec.ts#L67) · [撤权刷新](../../frontend/e2e/app.spec.ts#L87) | — | [IT-27](#it-27) [IT-28](#it-28) |
| <a id="req-ui-05"></a>[UI-05](../01-requirements/需求规格说明书.md#L325) | 无权提示与未选择时禁用 | 页面　[无权操作](../../frontend/e2e/app.spec.ts#L99) · [提示时长](../../frontend/e2e/app.spec.ts#L366) · [禁止删除](../../frontend/e2e/organization.spec.ts#L106) · [无分配权](../../frontend/e2e/organization.spec.ts#L127) · [批量操作](../../frontend/e2e/organization.spec.ts#L171) | — | [IT-27](#it-27) |

### 21.2 按后端测试组统计

247 条后端用例按编号计数。R12 有 2 条、R13 有 2 条、R15 有 1 条在本地部分覆盖，详见[集群汇总](#234-执行汇总与环境复核)。点击组别查看首条用例，点击业务名称查看对应的用例接口，测试代码列链接到执行类或场景文件。

| 组别 | 业务或接口 | 对应需求 | 数量 | 测试代码 |
|---|---|---|---:|---|
| [COM](#be-com-01) | 初始化与请求校验 | ACC-01 ACC-03 COM-01 COM-02 COM-07 ERR-01 ERR-02 ERR-04 PER-02 CST-02 SEC-04 | 6 | [MVC·边界](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java "BoundaryCases") |
| [R1](#be-r1-01) | [登录与会话](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/SessionUseCase.java "SessionUseCase") | COM-09 ERR-02 AUT-01 AUT-02 AUT-03 AUT-04 AUT-06 SEC-04 | 3 | [单元·高频鉴权](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java "AccessBusinessTest")、[单元·登录](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java "LoginBusinessTest")、[MVC·会话](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java "SessionCases") |
| [R2](#be-r2-01) | [查询与鉴权](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/PermissionCheckUseCase.java "PermissionCheckUseCase") | ACC-06 COM-04 COM-09 EFF-02 CHK-01 CHK-02 CHK-03 CHK-04 | 4 | [单元·高频鉴权](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java "AccessBusinessTest")、[WebFlux](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java "HighFrequencyTest")、[MVC·会话](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java "SessionCases") |
| [R3](#be-r3-01) | [身份目录](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/IdentityDirectoryUseCase.java "IdentityDirectoryUseCase") | ACC-05 DIR-01 DIR-02 DIR-03 | 1 | [MVC·会话](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java "SessionCases") |
| [R4](#be-r4-01) | [部门公共校验](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java "DepartmentUseCase") | ACC-03 COM-01 COM-02 ERR-01 ERR-03 AUT-03 ORG-02 | 9 | [MVC·边界](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java "BoundaryCases")、[MVC·部门](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java "DepartmentCases") |
| [R4a](#be-r4a-01) / [R4b](#be-r4b-01) | [部门树](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java#L11 "DepartmentUseCase.listDepartments") · [详情](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java#L17 "DepartmentUseCase.getDepartment") | ACC-05 ERR-04 ORG-01 | 6 | [MVC·边界](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java "BoundaryCases")、[MVC·部门](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java "DepartmentCases") |
| [R4c](#be-r4c-01) | [新增部门](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java#L14 "DepartmentUseCase.createDepartment") | COM-02 COM-09 ORG-02 | 4 | [单元·部门与用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java "OrganizationBusinessTest")、[MVC·部门](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java "DepartmentCases") |
| [R4d](#be-r4d-01) / [R4e](#be-r4e-01) | [改名与迁移](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java#L20 "DepartmentUseCase.updateDepartment") | ACC-04 ERR-05 ORG-03 | 12 | [单元·部门与用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java "OrganizationBusinessTest")、[MVC·部门](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java "DepartmentCases") |
| [R4f](#be-r4f-01) | [删除部门](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java#L23 "DepartmentUseCase.deleteDepartment") | COM-09 ORG-04 | 7 | [单元·部门与用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java "OrganizationBusinessTest")、[MVC·边界](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java "BoundaryCases")、[MVC·部门](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java "DepartmentCases") |
| [R5](#be-r5-01) | [用户公共校验](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java "UserUseCase") | ACC-02 ACC-03 ACC-04 ACC-05 COM-01 COM-02 COM-08 ERR-01 ERR-03 ERR-04 AUT-03 USR-03 USR-04 EFF-04 OWN-01 OWN-02 UI-04 | 12 | [MVC·边界](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java "BoundaryCases")、[MVC·安全与日志](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java "SecurityCases")、[MVC·用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java "UserCases") |
| [R5a](#be-r5a-01) / [R5b](#be-r5b-01) | [用户列表](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L20 "UserUseCase.listUsers") · [详情](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L26 "UserUseCase.getUser") | ACC-04 COM-05 COM-06 USR-01 USR-02 USR-04 USR-06 UI-03 | 15 | [单元·部门与用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java "OrganizationBusinessTest")、[MVC·边界](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java "BoundaryCases")、[MVC·部门](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java "DepartmentCases")、[MVC·安全与日志](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java "SecurityCases")、[MVC·用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java "UserCases") |
| [R5c](#be-r5c-01) | [新增用户](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L23 "UserUseCase.createUser") | ACC-04 USR-03 USR-04 | 6 | [MVC·安全与日志](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java "SecurityCases")、[MVC·用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java "UserCases") |
| [R5d](#be-r5d-01) / [R5e](#be-r5e-01) | [编辑与调动](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L29 "UserUseCase.updateUser") | ACC-04 AUT-02 COM-02 ERR-01 ERR-03 LOG-08 SEC-01 SEC-03 USR-03 USR-05 | 11 | [单元·部门与用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java "OrganizationBusinessTest")、[MVC·部门](../../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java "DepartmentCases")、[MVC·安全与日志](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java "SecurityCases")、[MVC·用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java "UserCases") |
| [R5f](#be-r5f-01) / [R5g](#be-r5g-01) | [启停](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L35 "UserUseCase.changeUserStatus") · [删除](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L32 "UserUseCase.deleteUser") | COM-07 AUT-05 USR-06 USR-07 CST-09 | 8 | [单元·部门与用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java "OrganizationBusinessTest")、[单元·状态](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java "StatusBusinessTest")、[MVC·授权约束](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java "ConstraintCases")、[MVC·用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java "UserCases") |
| [R5h](#be-r5h-01) / [R5i](#be-r5i-01) | [设置角色](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L38 "UserUseCase.replaceUserRoles") · [批量授权](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L41 "UserUseCase.batchAssignRoles") | ACC-04 COM-01 COM-08 ERR-04 USR-06 ROL-07 ASN-02 ASN-03 ASN-04 ASN-05 ASN-06 EFF-01 CST-10 UR-01 UR-02 UR-03 | 22 | [单元·授权](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java "AuthorizationBusinessTest")、[单元·部门与用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java "OrganizationBusinessTest")、[MVC·边界](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java "BoundaryCases")、[MVC·授权约束](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java "ConstraintCases")、[MVC·角色](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java "RoleCases")、[MVC·安全与日志](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java "SecurityCases")、[MVC·用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java "UserCases") |
| [R5j](#be-r5j-01) / [R5k](#be-r5k-01) | [用户授权](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L44 "UserUseCase.getUserAuthorization") · [本人权限](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L47 "UserUseCase.getMyAuthorization") | PER-05 API-04 ROL-03 ROL-04 ROL-07 EFF-01 EFF-02 EFF-03 EFF-04 EFF-05 OWN-01 | 15 | [单元·角色继承](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java "RoleBusinessTest")、[MVC·应用](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java "ApplicationCases")、[MVC·边界](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java "BoundaryCases")、[MVC·角色](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java "RoleCases")、[MVC·用户](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java "UserCases") |
| [R5l](#be-r5l-01) | [访问预览](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L50 "UserUseCase.previewMyAccess") | ACC-06 COM-03 COM-04 AUT-05 OWN-02 OWN-03 | 13 | [单元·登录](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java "LoginBusinessTest")、[MVC·应用](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java "ApplicationCases")、[MVC·边界](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java "BoundaryCases") |
| [R6](#be-r6-01) | [角色与继承](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/role/RoleUseCase.java "RoleUseCase") | COM-02 ERR-05 ROL-01 ROL-02 ROL-03 ROL-04 ROL-07 ROL-08 EFF-03 | 5 | [单元·角色继承](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java "RoleBusinessTest")、[MVC·角色](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java "RoleCases") |
| [R7](#be-r7-01) | [应用公共校验](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java "ApplicationUseCase") | ACC-03 COM-01 COM-02 ERR-01 ERR-04 | 7 | [MVC·应用](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java "ApplicationCases")、[MVC·边界](../../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java "BoundaryCases") |
| [R7a](#be-r7a-01) / [R7b](#be-r7b-01) | [应用列表](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java#L12 "ApplicationUseCase.listApplications") · [详情](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java#L18 "ApplicationUseCase.getApplication") | APP-01 | 4 | [MVC·应用](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java "ApplicationCases") |
| [R7c](#be-r7c-01) | [登记应用](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java#L15 "ApplicationUseCase.createApplication") | COM-02 COM-03 ERR-03 AUT-02 APP-02 APP-03 | 9 | [单元·登录](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java "LoginBusinessTest")、[MVC·应用](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java "ApplicationCases") |
| [R7d](#be-r7d-01) | [修改应用](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java#L21 "ApplicationUseCase.updateApplication") | COM-08 APP-02 | 4 | [MVC·应用](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java "ApplicationCases") |
| [R7e](#be-r7e-01) | [启停应用](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java#L27 "ApplicationUseCase.changeApplicationStatus") | ACC-06 COM-07 AUT-02 AUT-04 AUT-05 APP-04 EFF-02 CST-09 RP-02 | 8 | [单元·登录](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java "LoginBusinessTest")、[单元·状态](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java "StatusBusinessTest")、[MVC·应用](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java "ApplicationCases")、[MVC·授权约束](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java "ConstraintCases") |
| [R7f](#be-r7f-01) | [删除应用](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java#L24 "ApplicationUseCase.deleteApplication") | APP-05 | 7 | [单元·资源目录](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java "CatalogBusinessTest")、[MVC·应用](../../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java "ApplicationCases")、[MVC·资源目录](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java "CatalogCases") |
| [R8](#be-r8-01) | [菜单与按钮](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/permission/PermissionUseCase.java "PermissionUseCase") | COM-04 APP-03 PER-01 PER-02 PER-03 PER-04 PER-05 PER-06 ROL-05 EFF-02 | 9 | [单元·资源目录](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java "CatalogBusinessTest")、[单元·角色继承](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java "RoleBusinessTest")、[MVC·资源目录](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java "CatalogCases") |
| [R9](#be-r9-01) | [接口与关联](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/api/ApiUseCase.java "ApiUseCase") | COM-04 COM-06 ERR-04 ERR-05 APP-03 PER-02 PER-06 API-01 API-02 API-03 API-04 API-06 CHK-03 CHK-04 QUA-03 | 7 | [单元·资源目录](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java "CatalogBusinessTest")、[单元·登录](../../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java "LoginBusinessTest")、[MVC·资源目录](../../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java "CatalogCases") |
| [R10](#be-r10-01) | [授权约束](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/constraint/ConstraintUseCase.java "ConstraintUseCase") | COM-01 ERR-05 PER-05 CST-01 CST-02 CST-03 CST-04 CST-05 CST-06 CST-07 CST-08 CST-09 CST-10 UR-01 UR-02 UR-03 RP-01 RP-02 RP-03 | 20 | [单元·授权](../../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java "AuthorizationBusinessTest")、[单元·约束策略](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java "ConstraintBusinessTest")、[单元·状态](../../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java "StatusBusinessTest")、[MVC·授权约束](../../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java "ConstraintCases") |
| [R11](#be-r11-01) | 密码、密文和完整性 | ERR-06 SEC-01 SEC-02 SEC-03 | 2 | [WebFlux](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java "HighFrequencyTest")、[MVC·安全与日志](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java "SecurityCases") |
| [R12](#be-r12-01) | 缓存与失效 | QUA-03 | 2 | [WebFlux](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java "HighFrequencyTest")、[MVC·角色](../../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java "RoleCases") |
| [R13](#be-r13-01) | [日志](../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/audit/AuditLogUseCase.java "AuditLogUseCase") | COM-09 LOG-01 LOG-02 LOG-03 LOG-05 LOG-06 LOG-07 LOG-08 QUA-04 | 5 | [MVC·安全与日志](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java "SecurityCases") |
| [R14](#be-r14-01) | 三套 MVC | QUA-01 QUA-06 | 1 | [Structured](../../rbac2-MVC/src/test/java/com/rbac2/unified/StructuredTest.java "StructuredTest")、[DDD](../../rbac2-MVC/src/test/java/com/rbac2/unified/DddTest.java "DddTest")、[FullPower](../../rbac2-MVC/src/test/java/com/rbac2/unified/FullPowerTest.java "FullPowerTest") |
| [R15](#be-r15-01) | 跨工程鉴权 | ERR-02 AUT-03 AUT-04 AUT-05 AUT-06 CHK-01 CHK-02 CHK-03 CHK-04 SEC-04 QUA-02 QUA-06 | 2 | [单元·高频鉴权](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java "AccessBusinessTest")、[WebFlux](../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java "HighFrequencyTest")、[MVC·会话](../../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java "SessionCases") |
| [R16](#be-r16-01) | 策略扩展 | QUA-05 | 1 | [策略扩展](../../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java "StrategyExtensionTest") |
| **合计** | 全部测试组 | — | **247** | 含 5 条本地部分覆盖 |

## 22. 集成测试用例与实测结果

### 22.1 环境、账号与执行方式

**本节只记录 2026 年 12 月 21 日 16:43～17:10（北京时间）的集群联调。** 编号、样本和判定来自当次环境。每条记录下方的“复测”链接指向后来整理的检查代码。脚本在本轮未连接集群，不能用历史的“通过”判断新脚本或新版本。

| 环境 | 版本及范围 | 验证方式 |
|---|---|---|
| 已部署集群，IT-01～IT-29 | 1 台 Manager、6 台 Worker。后端镜像标签 `20261221-8ed8c67a`，前端标签 `20261221-8ed8c67a-r2`。MySQL 8.4.8、Redis 7.4.12、MongoDB 8.0.40 | 从 Manager 访问 Worker 上的 Nginx，使用实际登录令牌请求受保护接口。在数据节点核对业务表、缓存和日志。浏览器通过临时 SSH 通道访问组合入口，Chrome 和 Playwright 直接使用已部署的页面和后端。 |
| 集群节点上的隔离环境，IT-30～IT-35 | 从相同发布镜像启动临时容器，单独使用空库、缓存和密钥。仅容器组内部可通信，无对外端口 | 单独执行迁移、数据库约束、独立启动、故障和数据边界测试。只在此环境停止测试容器、模拟存储不可用、设置日志时间或异常校验值。 |

| 入口 | 登录、退出和管理 | 四项高频查询 |
|---|---|---|
| Node5 的 8088、8089、8090 | 分别由 Structured、DDD、FullPower MVC 处理 | 与各自的 MVC 一致 |
| Node5 的 8091 | FullPower MVC | WebFlux |
| Node6 的 8089 | 课程登录经过课程后端，统一身份退出经过 FullPower MVC | WebFlux |

四项查询为 `GET /auth/me`、`GET /auth/permissions/{permission}`、`GET /auth/api-permissions` 和 `GET /auth/api-permissions/{operationId}`。用 `X-RBAC-Backend` 确认请求去向，再核对状态码、身份字段、有效权限、API 清单和单项判断。角色与权限按集合比较，API 清单另查排序和重复项。下文的“四个入口”指 Node5 的四个端口，“五个入口”还包括课程入口。

- **操作身份**　管理员维护测试配置。甲、乙在同一临时部门，丙用于跨部门检查。甲另绑定临时教师，乙在学生用例中另绑定临时学号。角色按各用例需要授予和撤回，原有师生的角色不变。
- **数据范围**　本轮资源前缀为 `it122116441ee2`。临时应用内的权限 P、Q、R 及角色 A、B、C、D 均为测试对象。课程操作使用已登记的新增学期标识 `TC`，为甲保留学期菜单和新增按钮（`MTR`、`MTRC`），另用两个临时角色各授予一次 `TC`。
- **复测准备**　[部署指南](../../deploy/README.md#62-验收)中的 [smoke.py](../../deploy/smoke.py#L35) 用于检查基本可用性。跨入口复用令牌、授权变更和数据复查按[集成复测指南](#24-集成测试复测指南)准备账号及环境。

本地 [H2 测试数据](../../rbac2-MVC/src/test/resources/db/migration/V1__rbac2_schema.sql) 仅预置权限中心，审计用例运行前另行登记 `writeAuditLog` 和 `listAuditLogs`。集群使用[正式 V1](../../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql)，两个应用分别登记这两个接口。课程库的 Flyway 迁移已执行到 V14，迁移记录均成功。时间字段末尾的 `Z` 表示 UTC。

### 22.2 应用入口与会话

<a id="it-01"></a>

#### IT-01　集群、入口和未登录访问

[QUA-07](#req-qua-07) · [QUA-06](#req-qua-06) · [ERR-02](#req-err-02)

- **操作**　核对节点、服务副本和运行位置。逐个访问五个入口的首页、`/healthz` 和未带令牌的 `/auth/me`。
- **预期**　项目服务均运行在 Worker。首页和健康检查可访问，身份查询须认证。
- **当次通过**　7 个节点均为 Ready，10 个服务均为 1/1。五组状态码均为 200、200、401。四个权限入口按表分流，课程查询进入 WebFlux。
- **复测**　[权限入口](../../tests/integration/test_sessions.py#L28 "test_it_01_gateways") · [课程入口](../../tests/integration/test_sessions.py#L34 "test_it_01_course")　脚本检查首页、健康页、未认证响应及分流。节点状态、服务副本和运行位置由 Swarm 管理端核对。

<a id="it-02"></a>

#### IT-02　四项查询结果一致

[QUA-02](#req-qua-02) · [CHK-01](#req-chk-01) · [CHK-02](#req-chk-02) · [CHK-03](#req-chk-03) · [CHK-04](#req-chk-04) · [ACC-06](#req-acc-06)

- **操作**　保持授权配置不变，用同一令牌访问四个权限入口。分别用管理员、临时账号和课程会话比较四项查询。
- **预期**　身份和有效权限一致。API 清单升序且无重复，单项判断与清单相符。
- **当次通过**　四个入口均返回 200。管理员在各入口的清单均有 57 项。追加目录权限后，甲的权限中心和课程会话分别有 20 和 26 项，各入口在同一应用内结果一致。
- **复测**　[管理员](../../tests/integration/test_sessions.py#L71 "test_it_02_admin") · [普通账号](../../tests/integration/test_sessions.py#L77 "test_it_02_user") · [课程账号](../../tests/integration/test_sessions.py#L83 "test_it_02_course")　每个账号只登录一次。四个入口共用该令牌，分别比对身份、权限、接口清单和单项判断。不同环境的清单长度可以不同。

<a id="it-03"></a>

#### IT-03　只退出当前会话

[AUT-03](#req-aut-03) · [AUT-06](#req-aut-06) · [SEC-04](#req-sec-04) · [ERR-02](#req-err-02) · [QUA-02](#req-qua-02)

- **操作**　甲同时持有两份权限中心令牌和一份课程令牌。从 Structured 退出第二份中心会话，再在四个入口分别使用旧令牌和空凭据请求四项查询。
- **预期**　退出返回 204。旧令牌和空凭据都被拒绝，其余两份令牌仍可用。
- **当次通过**　注销返回 204。旧令牌 16 次、空凭据 16 次均返回 401。另两份令牌查询身份均返回 200。
- **复测**　[HTTP 测试](../../tests/integration/test_sessions.py#L101 "test_it_03_logout_one_session")　复用注销前的三份会话，核对旧令牌与缺失凭据的 32 个拒绝结果，再复查两份保留的会话。

<a id="it-04"></a>

#### IT-04　停用与恢复账号

[AUT-02](#req-aut-02) · [AUT-04](#req-aut-04) · [AUT-05](#req-aut-05) · [USR-06](#req-usr-06) · [QUA-03](#req-qua-03)

- **操作**　甲已登录两个应用。通过 DDD 停用甲的账号，检查原令牌、新登录和乙的身份，再通过 Structured 恢复甲的账号。
- **预期**　停用期间不签发新令牌，已有会话暂时失效，乙不受影响。恢复后未注销的令牌仍有效。
- **当次通过**　MySQL 中甲的 2 条会话仍在。新登录返回 403，两个应用复查原会话均返回 401，乙返回 200。恢复后甲的两份原令牌均返回 200。
- **复测**　[HTTP 测试](../../tests/integration/test_lifecycle.py#L25 "test_it_04_disable_account")　脚本验证两种登录和原会话的行为。停用期间的会话条数另查 MySQL。

<a id="it-05"></a>

#### IT-05　停用应用与撤销登录权

[APP-03](#req-app-03) · [APP-04](#req-app-04) · [AUT-05](#req-aut-05) · [ACC-06](#req-acc-06)

- **操作**　乙同时登录临时应用和权限中心。停用再恢复临时应用。随后只撤销该应用的 `application:login`，保留业务权限。
- **预期**　停用只影响目标应用。恢复后原会话可用。单独撤销登录权阻止新登录，保留原会话的有效业务权限。
- **当次通过**　停用时新登录为 403，四个入口复用原令牌均为 401，权限中心仍为 200。恢复后四项查询与停用前一致。单独撤销登录权后新登录为 403，原令牌的业务 API 鉴权仍为 `true`。
- **复测**　[HTTP 测试](../../tests/integration/test_lifecycle.py#L52 "test_it_05_disable_application")　依次停用、恢复应用和撤销登录授权，分别复查新登录、原会话及另一应用的访问结果。

### 22.3 身份目录、数据保护与授权约束

<a id="it-06"></a>

#### IT-06　账号初始状态与资料保护

[USR-03](#req-usr-03) · [USR-04](#req-usr-04) · [SEC-01](#req-sec-01) · [SEC-02](#req-sec-02) · [AUT-02](#req-aut-02) · [ERR-02](#req-err-02) · [ERR-03](#req-err-03)

- **操作**　新建甲、乙。未分配角色时登录，给甲授权后分别输入正确和错误密码。对照用户详情与 MySQL 中的资料。
- **预期**　仅凭正确密码不能越过登录资格。错误密码被拒绝，获授权后可读原资料，密码及摘要不随详情返回。
- **当次通过**　无角色时两人均为 403。授权后正确密码可登录，错误密码为 401。存储摘要长 60 字符且以 `$2` 开头。姓名、电话密文字段均未检出对应明文，详情还原了两项原值，未含密码及摘要。
- **复测**　[HTTP 测试](../../tests/integration/test_lifecycle.py#L93 "test_it_06_initial_profile")　脚本覆盖登录、资料回显和密码字段排除。摘要和密文字段须在隔离 MySQL 中另查。

<a id="it-07"></a>

#### IT-07　身份目录和直属用户

[DIR-01](#req-dir-01) · [DIR-02](#req-dir-02) · [DIR-03](#req-dir-03) · [ACC-05](#req-acc-05) · [ERR-04](#req-err-04)

- **操作**　甲通过课程入口查乙，授予目录查询权后重试。按上级和关键字查部门。丙在子部门时查直属名单，调出丙并停用乙后再查，最后查已删除对象。
- **预期**　授权前拒绝，授权后只列直属用户，包含停用者。单人查询限于编号、账号、姓名。删除后按编号查不到。
- **当次通过**　查乙从 403 变为 200，仅返回 `userId`、`no`、`name`。父部门的下级标志为真，直属名单不含丙、包含停用的乙。空部门用户数和叶节点的下级数均为 0。查已删除的丙及其原部门，均为 404。
- **复测**　[HTTP 测试](../../tests/integration/test_lifecycle.py#L110 "test_it_07_directory")　通过课程入口查目录，核对人员范围、停用状态、删除后查询和未授权响应。

<a id="it-08"></a>

#### IT-08　跨部门调动和整批越界

[ACC-04](#req-acc-04) · [USR-02](#req-usr-02) · [USR-05](#req-usr-05) · [ASN-06](#req-asn-06) · [ERR-03](#req-err-03)

- **操作**　甲有用户查看和批量授权权限。管理员将丙从甲的下级部门调至平级部门。甲再次查丙，并给乙、丙一起分配角色。
- **预期**　调动后甲无权查看丙。批量授权只要有一人越界就整批拒绝。
- **当次通过**　调动前可查丙。调动后详情与批量请求均为 403。核对 MySQL，乙和丙的直接角色均与请求前相同。
- **复测**　[HTTP 测试](../../tests/integration/test_authorization.py#L7 "test_it_08_department_scope")　通过接口重读两名用户的直接角色。原表比对须在清理临时账号前另查 MySQL。

<a id="it-09"></a>

#### IT-09　用户与角色的名额及重复提交

[UR-01](#req-ur-01) · [CST-05](#req-cst-05) · [ASN-05](#req-asn-05) · [ASN-06](#req-asn-06) · [ERR-05](#req-err-05) · [QUA-01](#req-qua-01)

- **操作**　新角色只有 1 个名额。三个 MVC 入口分别尝试同时分配给甲、乙。随后单独给乙分配两次，再对甲、乙整批撤销两次。
- **预期**　超限时整批失败，并指出违反的规则。恰好满额可保存。重复提交只报告实际发生变化的用户。
- **当次通过**　三次超限均为 409 `CONSTRAINT_VIOLATION`，均指出目标规则，数据库两人原授权不变。后四次返回的变更名单依次为乙、空、乙、空。
- **复测**　[HTTP 测试](../../tests/integration/test_authorization.py#L30 "test_it_09_batch_limit")　从三套 MVC 依次提交超限请求，检查违规规则和变更名单。脚本复查用户详情，原表另查。

<a id="it-10"></a>

#### IT-10　角色继承中的互斥和共现

[UR-02](#req-ur-02) · [UR-03](#req-ur-03) · [EFF-01](#req-eff-01) · [CST-09](#req-cst-09) · [QUA-01](#req-qua-01)

- **操作**　角色 A 与 B 互斥，D 要求具备 A，子角色 C 继承 A。各 MVC 入口按相同初始状态依次为乙添加 B+C、仅 D、D+C。
- **预期**　继承的 A 既参与互斥，也可满足前置要求。拒绝时保留此前的直接角色。
- **当次通过**　三套实现均依次返回 409、409、200。前两次均命中相应规则，复查数据库无新增分配。最后一次只追加 D 和 C。
- **复测**　[HTTP 测试](../../tests/integration/test_authorization.py#L50 "test_it_10_inherited_roles")　三套实现依次验证互斥与共现。接口读取直接角色和继承结果，原表另查。

<a id="it-11"></a>

#### IT-11　权限直接授予名额

[RP-01](#req-rp-01) · [CST-05](#req-cst-05) · [CST-09](#req-cst-09) · [QUA-01](#req-qua-01)

- **操作**　权限 P 最多直接授予一个角色。首个角色已占用名额，第二个角色分别尝试直接取得和继承取得。再停用首个角色，恢复后解除其直接授权。
- **预期**　继承不占用名额，停用角色不释放名额，解除直接授权才释放。
- **当次通过**　三套实现均拒绝第二次直接授予，返回 409，改为继承均成功。FullPower 复查时，停用首个角色仍为 409，解除直接授权后为 200。
- **复测**　[HTTP 测试](../../tests/integration/test_authorization.py#L70 "test_it_11_direct_permission_limit")　区分直接授权和继承所得的权限，验证停用与解除直接授权对名额的不同影响。

<a id="it-12"></a>

#### IT-12　角色所持权限的互斥和共现

[RP-02](#req-rp-02) · [RP-03](#req-rp-03) · [EFF-02](#req-eff-02) · [QUA-01](#req-qua-01)

- **操作**　P 与 Q 互斥，R 要求 Q。三套实现分别给同一角色配置继承 P 并直接授予 Q、只授予 R、同时授予 R 和 Q。
- **预期**　前两种配置被拒绝，不保存新父角色或直接权限。第三种满足前置条件。
- **当次通过**　各实现均返回 409、409、200。被拒时错误包含相应规则编号，复查父角色和直接权限均为空。第三种配置保存了 R 和 Q。
- **复测**　[HTTP 测试](../../tests/integration/test_authorization.py#L97 "test_it_12_permission_rules")　三个 MVC 入口分别尝试继承冲突、前置缺失和满足前置条件的授权，失败后重读配置。

### 22.4 缓存、接口鉴权与删除保护

<a id="it-13"></a>

#### IT-13　四项查询复用缓存及到期

[QUA-03](#req-qua-03) · [SEC-02](#req-sec-02)

- **操作**　从 Structured 查询甲的身份、`permission:viewOwn`、API 清单和未登记的 `getMyPermissions`。记录 Redis 的键、值和剩余毫秒数，依次从 WebFlux、DDD、FullPower、Structured 重读，跟踪最初的 4 个键。
- **预期**　四项查询都能复用同版本缓存。缓存值不含可直接读出的个人资料，约 5 分钟后原键过期。
- **当次通过**　新增 4 个键，首次读取剩余 299.785～299.840 秒。复查键和值相同，剩余时间减少，未见测试账号、姓名或电话明文。第 291 秒还剩约 8 秒，第 313 秒复查时 4 个原键均返回 `PTTL=-2`。
- **复测**　[HTTP 测试](../../tests/integration/test_observation.py#L9 "test_it_13_query_consistency")　脚本只复查同一会话的四项查询结果。是否命中缓存、值是否含明文以及原键何时过期，须在 Redis 中观察。

<a id="it-14"></a>

#### IT-14　用户、应用与查询条件隔离

[ACC-02](#req-acc-02) · [ACC-06](#req-acc-06) · [OWN-01](#req-own-01) · [OWN-02](#req-own-02) · [CHK-02](#req-chk-02) · [CHK-04](#req-chk-04) · [QUA-03](#req-qua-03)

- **操作**　甲有 `permission:viewOwn`，乙起初仅有中心登录权。交替查本人权限和应用预览。再用甲的两个应用令牌检查 `TC`，另查未登记标识。
- **预期**　用户、目标应用和查询参数各自生效。无权打开本人页面须拒绝，单项鉴权的正常否定返回 200。
- **当次通过**　四个权限入口的两项本人接口对甲均为 200、对乙均为 403。甲在课程应用检查 `TC` 为 `true`，在权限中心为 `false`。未登记的 API 返回 200 和 `allowed=false`。
- **复测**　[HTTP 测试](../../tests/integration/test_lifecycle.py#L146 "test_it_14_query_isolation")　交替使用两名用户的会话和同一用户的两个应用会话，核对本人查询、访问预览及单项鉴权。

<a id="it-15"></a>

#### IT-15　一个 API 有两项关联权限

[API-04](#req-api-04) · [PER-05](#req-per-05) · [CHK-02](#req-chk-02) · [CHK-03](#req-chk-03) · [CHK-04](#req-chk-04) · [EFF-02](#req-eff-02) · [QUA-03](#req-qua-03)

- **操作**　给临时应用的一个 API 关联 P、Q。用原令牌依次检查持有两项、仅 Q、无、仅 P 四种状态。恢复两项后停用 P。
- **预期**　清单不重复。撤去最后一项，清单和单项判断随即变化。仅停用 P 时 Q 仍可授权。
- **当次通过**　每次保存后先查 WebFlux，再查三套 MVC。清单出现次数依次为 1、1、0、1，对应判定为允许、允许、拒绝、允许。停用 P 后，P 的判断为否，API 仍可用。
- **复测**　[HTTP 测试](../../tests/integration/test_authorization.py#L115 "test_it_15_two_permissions_one_api")　保持同一令牌，在每次授权变更后先查 WebFlux，再查三套 MVC，分别核对权限、清单和单项判断。

<a id="it-16"></a>

#### IT-16　唯一性及引用保护

[ORG-04](#req-org-04) · [USR-03](#req-usr-03) · [USR-07](#req-usr-07) · [APP-05](#req-app-05) · [PER-06](#req-per-06) · [API-03](#req-api-03) · [API-06](#req-api-06) · [ROL-08](#req-rol-08) · [CST-04](#req-cst-04) · [ERR-05](#req-err-05)

- **操作**　重复提交用户名、同应用的接口标识、同应用的相同请求方法与路径组合。分别尝试删除含用户的部门、有角色的用户、有人持有的角色、仍有配置的应用、相互关联的权限和 API、启用中的约束。
- **预期**　重复项不能写入。存在依赖或状态不允许时，删除失败，原有授权保留。
- **当次通过**　各请求均返回 409。复查原 API 仍关联两项权限，四个入口的单项鉴权均为允许。解除引用后逐项删除成功。
- **复测**　[HTTP 测试](../../tests/integration/test_authorization.py#L142 "test_it_16_unique_and_referenced")　检查用户名和接口的唯一性、七种受引用或启用状态的删除请求及原有授权。清理时解除引用并确认删除后为 404。

<a id="it-17"></a>

#### IT-17　删除应用和用户的会话处理

[APP-05](#req-app-05) · [USR-07](#req-usr-07) · [ERR-04](#req-err-04) · [SEC-04](#req-sec-04)

- **操作**　先解除乙在临时应用的授权并删除临时角色，再清空权限和接口并删除该应用。分别清空甲乙的直接角色后删除用户。
- **预期**　删除应用只注销该应用的会话，删除用户注销该用户全部会话。删除后按编号查不到用户。
- **当次通过**　应用删除前旧令牌仍可读身份，删除后返回 401，乙的中心会话仍为 200。甲、乙删除前分别有 1、2 条会话，删除后各为 0。详情均为 404，原中心令牌的四项查询均为 401。
- **复测**　[HTTP 测试](../../tests/integration/test_lifecycle.py#L170 "test_it_17_delete_sessions")　脚本用原令牌复查会话范围与用户详情。物理会话记录的增减须在 MySQL 中另查。

### 22.5 MongoDB 操作日志

<a id="it-18"></a>

#### IT-18　管理操作成功和拒绝

[LOG-08](#req-log-08) · [QUA-04](#req-qua-04)

- **操作**　管理员新增临时部门。部门有直属用户时尝试删除。核对两条内部记录、成功和失败的登录记录，再在外部日志读写前后统计内部记录。
- **预期**　内部记录应反映业务结果和操作人，登录不保存操作人快照。外部读写不再另记内部操作。
- **当次通过**　`createDepartment` 为 `SUCCESS`，`deleteDepartment` 为 `FAILURE`。两条都有管理员和时间，`before`、`after` 均为空。登录记录没有操作人快照。外部日志测试前后内部记录均为 88 条。
- **复测**　[HTTP 测试](../../tests/integration/test_observation.py#L34 "test_it_18_internal_events")　脚本只产生可比对的登录、部门操作和拒绝结果。MongoDB 中的操作人、结果、快照及内外部计数须单独核对。

<a id="it-19"></a>

#### IT-19　重复提交和应用隔离

[LOG-03](#req-log-03) · [LOG-04](#req-log-04) · [LOG-05](#req-log-05) · [QUA-04](#req-qua-04)

- **操作**　甲在权限中心与课程应用使用同一 UUID 分别写入不同摘要，再从另一 MVC 入口以原编号、不同摘要重试中心写入。按相同摘要前缀查询。
- **预期**　两应用各有一条外部记录。合法重试返回首次写入的记录，不改写内容和时间，查询范围仅限当前应用。
- **当次通过**　三次均为 201，返回日志编号依次为 89、90、89。重试响应与首次相同，检索新摘要为 0 条。两应用各自查到 1 条，MongoDB 中用该 UUID 查到 2 条。
- **复测**　[HTTP 测试](../../tests/integration/test_audit.py#L53 "test_it_19_retry_and_isolation")　两个应用使用同一请求编号，跨入口重试并查询。若要核对物理文档数，另查 MongoDB。

<a id="it-20"></a>

#### IT-20　非法内容与无权读写

[LOG-01](#req-log-01) · [LOG-02](#req-log-02) · [LOG-05](#req-log-05) · [ERR-01](#req-err-01) · [ERR-03](#req-err-03)

- **操作**　依次提交嵌套的 `password` 字段、含模拟 Bearer 凭据的摘要、长 501 个字符的摘要和非法请求编号。乙未取得中心日志权限时再试查询和写入。
- **预期**　非法内容返回 400，不能入库。缺少对应权限的读写请求均须拒绝。
- **当次通过**　4 次均为 400 `INVALID_INPUT`，按测试请求编号在 MongoDB 中查到 0 条。乙的查询和写入均为 403。
- **复测**　[无效请求](../../tests/integration/test_audit.py#L71 "test_it_20_invalid_payload") · [未授权账号](../../tests/integration/test_audit.py#L87 "test_it_20_forbidden")　分别验证参数拒绝和无权访问，复查没有成功写入的记录。原始存储的计数另查。

<a id="it-21"></a>

#### IT-21　组合筛选与历史操作人

[LOG-03](#req-log-03) · [LOG-05](#req-log-05) · [LOG-07](#req-log-07) · [SEC-02](#req-sec-02) · [USR-07](#req-usr-07)

- **操作**　按甲的编号、姓名或大写账号、大小写不同的摘要交叉检索。写入时给出有效学期、错误的上下文课程编号和有效课程对象。甲改名并删除后由管理员重查。
- **预期**　条件取交集。上下文缺少有效课程编号时使用操作对象。账号变动不改写历史，删除后标明状态。
- **当次通过**　两应用正确条件各命中 1 条，换乙的编号为 0 条。返回 `cpm-term-2`、`cpm-course-7`，无班级编号。库内姓名快照为二进制。管理员复查日志 89，原账号、姓名、角色和时间不变，删除标记从 `false` 变为 `true`。
- **复测**　[HTTP 测试](../../tests/integration/test_audit.py#L95 "test_it_21_actor_and_context")　脚本验证操作人快照、筛选条件和课程编号回退。历史账号改名、删除后的标记及库内姓名快照由隔离环境另验。

<a id="it-22"></a>

#### IT-22　时间闭区间

[LOG-06](#req-log-06) · [QUA-04](#req-qua-04) · [ERR-01](#req-err-01)

- **操作**　分别取日志 89 和 90 的返回时间 T。按同一摘要前缀，依次查 `[T,T]`、仅起点 T+1 毫秒、仅终点 T−1 毫秒、`[T−1,T+1]`，最后反置起止时间。
- **预期**　包含两个端点，区间外的记录不返回。起点晚于终点时拒绝查询。
- **当次通过**　两应用的命中条数都依次为 1、0、0、1，倒序时间均为 400。时间 T 分别为 `08:51:58.702Z`、`08:51:58.820Z`。
- **复测**　[HTTP 测试](../../tests/integration/test_audit.py#L118 "test_it_22_inclusive_time")　使用本次返回的实际时间，分别核对同一毫秒、前后各一毫秒和起止倒序。

### 22.6 课程系统和真实浏览器

<a id="it-23"></a>

#### IT-23　统一身份与教师登录

[QUA-07](#req-qua-07) · [CHK-01](#req-chk-01) · [AUT-03](#req-aut-03)

- **操作**　按工号和学号核对原名册与统一用户编号。甲以临时教师身份通过课程系统登录，比较课程响应和统一身份，再查询学期。
- **预期**　原账号绑定正确。课程登录与统一身份中的用户编号、工号及姓名一致，可按权限访问课程业务。
- **当次通过**　191 名教师和 9811 名学生的统一账号均与课程库绑定一致。甲的三个身份字段逐一相同。`GET /api/terms` 返回 200。
- **复测**　[HTTP 测试](../../tests/integration/test_sessions.py#L123 "test_it_23_teacher")　验证已绑定教师的登录身份与学期查询。教师及学生名册的对应关系仍须查课程库。

<a id="it-24"></a>

#### IT-24　撤销课程操作的最后一个授权来源

[QUA-07](#req-qua-07) · [QUA-03](#req-qua-03) · [CHK-03](#req-chk-03) · [CHK-04](#req-chk-04) · [OWN-02](#req-own-02)

- **操作**　甲经两个不同角色获得新增学期 API `TC`，先创建一个非当前学期。用 Structured 撤去一个来源，再用 DDD 撤去最后一个。全撤后复用原令牌再次新增，最后由 FullPower 恢复授权。每次变更后复查清单、单项判断和本人预览。
- **预期**　有任一来源时允许。最后一个来源撤销后立即拒绝，学期不增加。恢复后原会话重新可用。
- **当次通过**　首次创建为 201。两项、剩一项、全撤、恢复时，清单中 `TC` 依次出现 1、1、0、1 次。五个入口及本人预览一致。全撤后首次鉴权即为 `false`，新增为 403 `FORBIDDEN`，总数保持 4 条。删除临时学期返回 204，总数恢复为 3。
- **复测**　[HTTP 测试](../../tests/integration/test_observation.py#L50 "test_it_24_last_course_grant")　脚本仅用临时角色和账号检查两次撤权、恢复、清单、单项鉴权和预览。课程端创建、拒绝和清理临时学期仍需现场操作。

<a id="it-25"></a>

#### IT-25　课程退出与跨端注销

[QUA-07](#req-qua-07) · [QUA-02](#req-qua-02) · [AUT-06](#req-aut-06) · [SEC-04](#req-sec-04)

- **操作**　通过课程入口退出。将原课程令牌分别用于四个权限入口及课程入口的四项查询，另查甲在权限中心的会话。
- **预期**　注销后所有入口均拒绝该令牌，甲在权限中心的独立会话仍可用。
- **当次通过**　退出返回 204。五个入口共 20 次查询均为 401，甲的中心会话查询身份仍为 200。
- **复测**　[HTTP 测试](../../tests/integration/test_sessions.py#L129 "test_it_25_course_logout")　通过课程入口注销，逐一复查五个入口的四项查询，再确认原中心会话仍有效。

<a id="it-26"></a>

#### IT-26　学生身份与操作范围

[QUA-07](#req-qua-07) · [CHK-01](#req-chk-01) · [CHK-04](#req-chk-04) · [LOG-05](#req-log-05)

- **操作**　乙绑定临时学号，在课程应用中只保留学生角色。以学生身份登录并读取本人课程，检查新增学期和日志查询权。
- **预期**　返回乙的统一编号和学号，可列出本人课程，不能新增学期或读取课程审计日志。
- **当次通过**　两端身份相符，五个入口对学生课程接口均判为允许。`GET /api/me/courses` 为 200，`TC` 为 `false`，日志查询为 403。退出为 204，原令牌复查为 401。
- **复测**　[HTTP 测试](../../tests/integration/test_sessions.py#L142 "test_it_26_student")　使用已绑定、仅持学生角色的测试账号，复查本人课程、单项鉴权、日志拒绝和退出。

<a id="it-27"></a>

#### IT-27　加锁菜单和无权按钮

[ACC-02](#req-acc-02) · [UI-01](#req-ui-01) · [UI-04](#req-ui-04) · [UI-05](#req-ui-05)

- **操作**　乙只有中心登录权时，点击加锁的角色管理，直接打开 `/me/`。核对 901 和 900 像素下的导航。授予应用查看权但不授予新增权，点击“新增应用”。
- **预期**　无权菜单仍显示，进入受限页时提示无权且不请求业务数据。窄屏能打开和关闭导航。无权按钮只提示，不提交请求。
- **当次通过**　六个菜单均带锁，两页都显示“暂时无法访问”，未发出 `/api/v1/` 请求。901 像素时导航常驻，900 像素时可展开再收起，锁数不变。点击新增应用提示“当前账号没有此操作权限”，弹窗和新增请求均为 0。
- **复测**　[真实浏览器](../../frontend/integration/access.mjs#L132 "run")　用两个预配置账号分别复现两种权限状态，不改变账号授权。同一账号现场授权后的切换过程仍需人工复核。

<a id="it-28"></a>

#### IT-28　授权、撤权和停用后的页面

[ACC-02](#req-acc-02) · [OWN-01](#req-own-01) · [UI-04](#req-ui-04) · [AUT-07](#req-aut-07) · [USR-06](#req-usr-06)

- **操作**　乙停留在无权页面。授予本人查看权和应用菜单等权限后重新加载。撤销这两项后点击“刷新权限”。再停用乙并刷新浏览器。
- **预期**　授权后显示本人数据。撤权后不再展示原数据。停用后会话恢复失败，清除令牌并回到登录页。
- **当次通过**　重新加载后有 14 条授权明细、4 个锁图标。撤权刷新后明细为 0、锁图标为 6 个，不再请求本人权限明细。停用后 `/auth/me` 为 401，标签页令牌清空并跳转至登录页。
- **复测**　[HTTP 测试](../../tests/integration/test_observation.py#L80 "test_it_28_refresh_after_revoke")　脚本验证授权、撤权、停用后的 HTTP 响应。页面文字、锁图标、令牌清除及登录跳转需用真实浏览器复核。

<a id="it-29"></a>

#### IT-29　登记 API 后权限保存失败

[API-05](#req-api-05) · [API-04](#req-api-04) · [PER-02](#req-per-02) · [UI-02](#req-ui-02)

- **操作**　乙在临时应用内新增权限，同时登记一个新 API，权限标识故意与已有项重复。取消后重新加载，在 API 清单中找到该接口，换用新权限标识并选择原接口。
- **预期**　接口登记独立生效，冲突不产生关联。修正后可直接复用原接口。
- **当次通过**　登记接口返回 201，保存权限返回 409。页面提示“应用内权限标识已存在”。重载后接口 147 显示“未关联”。再次保存为 201，未重复登记。接口 147 和权限 87 双向查询均能找到对方，MySQL 关联一致。
- **复测**　[HTTP 测试](../../tests/integration/test_observation.py#L103 "test_it_29_reuse_api_after_conflict")　脚本验证登记、冲突、复用及双向关联。页面提示、取消后重载和 MySQL 关联需现场核对。

### 22.7 隔离环境专项验证

<a id="it-30"></a>

#### IT-30　空库迁移和重复启动

[ACC-01](#req-acc-01) · [QUA-06](#req-qua-06)

- **操作**　在空的 MySQL 库上启动 FullPower MVC，启用管理员初始化。核对迁移历史及初始数据，保留数据库并再次启动。
- **预期**　首启自动完成迁移和初始化，再次启动不重复建表或新增管理员。
- **当次通过**　启动前为 0 张表。V1 成功，校验值与联调库均为 `-1440782399`。初始有 2 个应用、82 项权限、145 个 API。两次启动后均为 1 条迁移记录、1 个用户及 1 个角色。
- **复测**　[对比初始化数据](../../tests/integration/inspect.sql#L2 "IT-30")　只读 SQL 核对迁移和初始数据。准备空库、首次启动和保留数据重启由操作员执行。

<a id="it-31"></a>

#### IT-31　MySQL 唯一键、外键和回滚

[ORG-02](#req-org-02) · [APP-02](#req-app-02) · [ROL-02](#req-rol-02)

- **操作**　在迁移后的隔离库中开启事务，依次插入第二个根部门、上级不存在的部门、重复应用编码、重复角色名。再增加一个合法下级，回滚事务。
- **预期**　三项重复值均触发唯一性检查，缺失上级触发外键检查。合法插入在事务内可见，回滚后消失。
- **当次通过**　根节点函数索引为唯一索引。按操作顺序取得 MySQL 错误 1062、1452、1062、1062。部门数在事务前、合法插入后、回滚后依次为 1、2、1。
- **复测**　[核对索引和外键](../../tests/integration/inspect.sql#L15 "IT-31")　只读 SQL 查看唯一索引、部门外键和行数。冲突插入、错误号和回滚仅在一次性数据库中手工验证。

<a id="it-32"></a>

#### IT-32　两个后端分别运行

[QUA-02](#req-qua-02) · [QUA-06](#req-qua-06)

- **操作**　未启动 WebFlux 时用 MVC 登录、查询并创建部门。随后停止隔离环境的 MVC，保留 MySQL，使用空 Redis 启动 WebFlux，复用原令牌和四个请求。
- **预期**　MVC 独立完成登录、配置和查询。WebFlux 无须调用 MVC 也能从共享数据识别会话并完成查询。
- **当次通过**　MVC 登录为 200，新增部门为 201。两个后端各自的四项查询均为 200，身份、权限、57 项 API 及单项判断一致。WebFlux 查询后隔离 Redis 的键数由 0 变为 4。
- **复测**　[切换前后复查](../../tests/integration/test_isolation.py#L16 "test_it_32_independent_services")　先单独运行 FullPower MVC，再按终端提示切换到 WebFlux。脚本比较同一会话的四项结果，服务状态与缓存由操作员检查。

<a id="it-33"></a>

#### IT-33　MongoDB 不可用

[LOG-08](#req-log-08) · [ERR-06](#req-err-06) · [QUA-04](#req-qua-04)

- **操作**　隔离网络内不启动 MongoDB。管理员登录、新增部门，再分别调用 `GET /auth/audit-logs` 和 `POST /auth/audit-logs`。
- **预期**　内部日志写入失败不阻断业务。外部日志查询和写入要明确报告存储不可用。
- **当次通过**　登录返回 200，新增返回 201，数据库部门数从 1 变为 2。日志读写均返回 503 `IDENTITY_SERVICE_UNAVAILABLE`。
- **复测**　[HTTP 测试](../../tests/integration/test_audit.py#L152 "test_it_33_mongo_unavailable")　脚本只在已准备好故障的隔离环境中验证业务仍可写、外部日志读写均返回 503。测试前后部门数另查 MySQL。

<a id="it-34"></a>

#### IT-34　同毫秒排序及跨页边界

[LOG-06](#req-log-06) · [QUA-04](#req-qua-04) · [COM-05](#req-com-05)

- **操作**　启动隔离 MongoDB。通过接口写入四条日志，仅在该副本把时间依次设为 T−1 毫秒、T、T、T+1 毫秒。取 T 为 `2026-12-01T13:14:15.500Z`。用 `[T,T]` 检索，再按每页 2 条查询全部。
- **预期**　同一毫秒按日志编号降序，精确边界只命中这两条。翻页无重复和遗漏，越界页为空且总数不变。
- **当次通过**　四次写入均为 201，编号为 1 至 4。精确边界返回 3、2。第 1 页为 4、3，第 2 页为 2、1，第 3 页为空，三页总数均为 4。
- **复测**　[HTTP 测试](../../tests/integration/test_audit.py#L138 "test_it_34_paging")　脚本以四条新日志的实际时间和编号验证排序及翻页。要证明同毫秒的次序与闭区间，仍须准备有相同时间的样本。

<a id="it-35"></a>

#### IT-35　资料和授权集合完整性

[SEC-03](#req-sec-03) · [ERR-06](#req-err-06)

- **操作**　在隔离库为测试用户分配角色。逐一将用户资料、用户直接角色集合、角色直接权限集合的校验值置为全零。每次读取对应详情后恢复该项再查。
- **预期**　数据校验失败时中止读取，返回统一错误，不回显受保护字段。恢复后可正常读取。
- **当次通过**　三次异常均返回 500 `INTERNAL_ERROR`，均未携带姓名、手机号、用户名、角色编号列表或权限编号列表。三次恢复后读取均为 200。
- **复测**　[异常与恢复](../../tests/integration/test_isolation.py#L45 "test_it_35_integrity_response")　只读取预置的异常或已恢复样本，核对响应和敏感字段。三种样本及其恢复由操作员管理，脚本不改动校验值。

## 23. 运行与结果

第 23.1～23.3 节记录 2026 年 12 月 23 日整理编号后的本地回归。命令在仓库根目录执行，后端使用 JDK 21、Maven 3.9.11 和离线模式（`-o`）。各工程的 `target/surefire-reports/` 保存逐方法结果。集群验证及清理结果见[第 23.4 节](#234-执行汇总与环境复核)。

### 23.1 单独运行业务单元测试

下面两条命令只运行各工程中的 `*BusinessTest`，无需配置数据服务。

```shell
mvn -o -f rbac2-MVC/pom.xml test "-Dtest=*BusinessTest"
mvn -o -f rbac2-WebFlux/pom.xml test "-Dtest=*BusinessTest"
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

下表包含第 23.1 节的业务单元测试，另列 3 项策略扩展测试。其余测试通过 MockMvc 或 WebTestClient 请求接口，使用 H2 内存数据库。本次复核执行两个工程的 `test` 阶段。完整构建可用 `clean verify`。

```shell
mvn -o -f rbac2-MVC/pom.xml test
mvn -o -f rbac2-WebFlux/pom.xml test
```

接口测试按执行类选择实现。例如，[删除部门](#be-r4f-04)的场景定义在 `DepartmentCases`，由三个测试类分别执行。可以只跑其中一个，也可以一次比较三个实现。

```shell
mvn -o -f rbac2-MVC/pom.xml test "-Dtest=StructuredTest#batchLimit"
mvn -o -f rbac2-MVC/pom.xml test "-Dtest=StructuredTest#deleteDepartment,DddTest#deleteDepartment,FullPowerTest#deleteDepartment"
```

WebFlux 完整性测试主动构造三类签名不一致的数据，预期返回 500，并断言响应不包含权限数据。此类测试会触发异常日志。

| 工程 | 测试类 | 执行 | 失败 | 错误 | 跳过 |
|---|---|---:|---:|---:|---:|
| rbac2-MVC | 业务单元测试（7 个测试类） | 80 | 0 | 0 | 0 |
| rbac2-MVC | `DddTest` | 92 | 0 | 0 | 0 |
| rbac2-MVC | `FullPowerTest` | 92 | 0 | 0 | 0 |
| rbac2-MVC | `StrategyExtensionTest` | 3 | 0 | 0 | 0 |
| rbac2-MVC | `StructuredTest` | 92 | 0 | 0 | 0 |
| rbac2-WebFlux | `AccessBusinessTest` | 6 | 0 | 0 | 0 |
| rbac2-WebFlux | `HighFrequencyTest` | 18 | 0 | 0 | 0 |
| 合计 | 全部 | 383 | 0 | 0 | 0 |

### 23.3 前端测试

前端使用项目已安装的依赖和 Chrome，在仓库根目录执行以下命令。Playwright 通过本地开发服务器加载页面，使用模拟接口检查浏览器行为及请求内容。

```shell
npm --prefix frontend run test
npm --prefix frontend run test:e2e
```

| 测试工具 | 测试范围 | 执行 | 通过 | 失败 | 跳过 |
|---|---|---:|---:|---:|---:|
| Vitest | [请求](../../frontend/src/api/http.test.ts)、[会话](../../frontend/src/stores/session.test.ts)、[角色配置](../../frontend/src/domain/role-config.test.ts)、[约束表单](../../frontend/src/views/ConstraintsView.test.ts) | 25 | 25 | 0 | 0 |
| Playwright | [应用与权限](../../frontend/e2e/app.spec.ts)、[组织与授权](../../frontend/e2e/organization.spec.ts)、[权限树](../../frontend/e2e/permission-tree.spec.ts)、[约束冲突](../../frontend/e2e/constraint-conflicts.spec.ts) | 50 | 50 | 0 | 0 |

本轮 41 处页面测试声明按视口、操作和输入组合展开为 50 项。默认端口的首次运行结束后进程未退出，改用独立的本地 Vite 端口 17173 完整重跑，50 项全部通过。页面请求由 [测试数据与模拟接口](../../frontend/e2e/fixtures.ts)提供响应。

### 23.4 执行汇总与环境复核

以下为 2026 年 12 月 21 日的实测汇总。12 月 23 日仅运行本地回归和集成脚本的离线检查。

| 统计范围 | 执行 | 通过 | 失败 | 跳过 |
|---|---:|---:|---:|---:|
| 已部署集群，IT-01～IT-29 | 29 | 29 | 0 | 0 |
| 隔离环境，IT-30～IT-35 | 6 | 6 | 0 | 0 |
| 集成测试合计 | 35 | 35 | 0 | 0 |

12 月 21 日联调前有 241 条后端设计用例，当时后端通过 362 项（含业务单元 86 项），前端通过单元 22 项、模拟接口浏览器 39 项。随后加入 BE-R5d-04～06 和 BE-R10-18～20，设计用例增至 247 条。下列两节保留各次增量回归结果，当前总数见[本地回归](#232-后端全量回归)。

本地标为“部分覆盖”的 5 条用例在本轮补充了以下验证。

| 本地用例 | 补充验证 | 集成用例 |
|---|---|---|
| `BE-R12-01`、`BE-R12-02` | Redis 实际有效期、跨工程读取、撤权后使用原会话查询 | [IT-13](#it-13)、[IT-14](#it-14)、[IT-15](#it-15)、[IT-24](#it-24) |
| `BE-R13-01` | MongoDB 内部成功与失败记录、存储故障时的业务结果。集群用“删除仍有直属用户的临时部门”触发拒绝，本地用例保留删除根部门的场景 | [IT-18](#it-18)、[IT-33](#it-33) |
| `BE-R13-02` | 外部写入、重试去重、隔离、筛选、历史快照、排序和存储不可用 | [IT-19](#it-19)～[IT-22](#it-22)、[IT-33](#it-33)、[IT-34](#it-34) |
| `BE-R15-01` | 复用同一令牌比较四项结果，退出后跨入口复查，两个工程分别独立运行 | [IT-02](#it-02)、[IT-03](#it-03)、[IT-25](#it-25)、[IT-32](#it-32) |

**环境复核**　按测试前缀和当次资源编号清理临时数据，保留系统生成的审计记录。数据库自增编号按正常写入递增，清理时未重置。

| 检查对象 | 清理后的实测结果 |
|---|---|
| 权限中心 | 12 张业务及关联表的记录数与测试前一致。用户 10003 人、角色 5 个、应用 2 个、权限 82 项、API 145 项。临时用户和临时应用的会话均为 0 条。 |
| 课程系统 | 教师 191 人、学生 9811 人，按账号与统一用户编号复核均匹配。学期 3 条，其中 1 条为当前学期。临时师生、学期均为 0 条。 |
| 服务与测试环境 | 项目 10 个服务均为 1/1，五个入口健康检查均为 200，无令牌访问身份接口均为 401。隔离容器剩余 0 个，临时浏览器通道已关闭。 |
| Redis | 17:14 复查，3 个临时用户及临时应用的授权查询缓存均已自然过期，剩余 0 条。 |
| MongoDB | 从测试前记录的最大日志编号 61 起，至复核时新增内部日志 186 条、外部日志 2 条。外部记录 89、90 分属两个应用，均保留。 |

### 23.5 编辑用户密码的本地回归

2026 年 12 月 23 日，新增 BE-R5d-04～06，并在 BE-R5e-02 中检查越界提交密码后原摘要保持不变。此次回归使用 H2 内存库和测试替身，未重跑第 22 节的集群场景。

| 范围 | 通过数 | 验证内容 |
|---|---:|---|
| MVC | 350 / 350 | Structured、DDD、FullPower 各运行 89 项验收测试，均包含改密、保留摘要、失败回滚、日志脱敏和部门越界场景。 |
| WebFlux | 24 / 24 | 回归共享用户数据的读取与鉴权。 |
| 前端单元测试 | 22 / 22 | 回归现有页面与请求处理逻辑。 |
| 浏览器测试 | 42 / 42 | 使用模拟接口检查编辑时的占位符、密码提交和清空、取消后切换用户，以及新增时初始密码必填。见[用户与部门页面测试](../../frontend/e2e/organization.spec.ts)。 |

### 23.6 约束冲突提示的本地回归

2026 年 12 月 23 日，新增 BE-R10-18～20，补充 BE-R10-11、13、16 的断言。后端使用本地测试库，浏览器使用模拟接口，未重跑第 22 节的集群场景。

| 范围 | 通过数 | 验证内容 |
|---|---:|---|
| MVC | 359 / 359 | Structured、DDD、FullPower 各运行 92 项接口验收测试。设置规则时校验名单可见范围、直接和继承授权、同名权限和失败回滚。配置授权时逐条校验原因，确认响应不含名单。 |
| WebFlux | 24 / 24 | 回归鉴权与权限查询。 |
| 前端单元测试 | 23 / 23 | 保留冲突明细，按规则分行显示授权失败原因。 |
| 浏览器测试 | 47 / 47 | [约束与授权页面](../../frontend/e2e/constraint-conflicts.spec.ts)覆盖新增、编辑、重新启用、范围外用户、同名用户、长名单及单人和批量授权失败。 |

## 24. 集成测试复测指南

### 24.1 入口和账号

[第 22 节](#22-集成测试用例与实测结果)的每条记录都附有复测入口。32 个场景有 Python 方法，IT-27 使用独立的真实浏览器脚本，IT-30、IT-31 提供只读 SQL。需要人工切换服务、准备特殊样本或查看存储的步骤仍须现场执行。

Python 脚本只使用标准库，本次用 Python 3.13 检查。真实浏览器脚本使用前端已安装的 Playwright 和 Chrome。未启用时，脚本跳过真实请求。按需要在当前进程的环境中设置以下变量，账号均使用测试专用账号，凭证不写入脚本或仓库。

| 场景 | 变量 | 预备条件 |
|---|---|---|
| 真实入口 | `IT_RUN=1`、`IT_RBAC_URLS` | 四个不同的完整入口地址，用英文逗号分隔，依次为 Structured、DDD、FullPower、FullPower + WebFlux。地址包含协议和端口，末尾无业务路径 |
| 课程入口 | `IT_COURSE_URL` | 指向课程系统前端。IT-01、02、03、07、23、25、26 中涉及课程入口的方法使用它 |
| 管理员 | `IT_ADMIN` | IT-02 的管理员对比和隔离用例。需具备对应测试对象的管理权限 |
| 跨应用账号 | `IT_USER` | IT-02、03、25。能登录中心，课程端已绑定同一账号的教师身份 |
| 教师与学生 | `IT_TEACHER`、`IT_STUDENT` | 已绑定的教师可查学期。学生只具备学生角色，能查看本人课程，无新增学期和查日志权限 |
| 临时数据 | `IT_ISOLATED=1` | 仅用于专用隔离环境。启用前核对四个入口共用隔离数据源，课程代理也须指向该环境。使用正式 V1 权限目录，保留课程目录和学期授权项 |
| 外部日志 | `IT_AUDITOR`、`IT_NO_AUDIT` | 前者在中心和课程应用均有登录、日志读写权。后者可登录中心但无日志读写权，仅用于 IT-20 |
| 真实浏览器 | `IT_LOGIN_ONLY`、`IT_READ_ONLY` | 两个不同账号，前者仅能登录，后者可查应用但不能新增应用 |

每个账号另配同名加 `_PASSWORD` 的密码变量，例如 `IT_ADMIN_PASSWORD`。只配置所选用例需要的账号。IT-07 和 IT-14 使用预置的课程应用权限。IT-24 还要保留 `MTR`、`MTRC`、`TC` 的原有菜单归属与接口关联。

### 24.2 执行与清理

**先查编号与链接。** 在仓库根目录运行下列命令。第一条核对需求、后端用例、JUnit 方法、前端声明和集成入口。后两条在未设置 `IT_RUN` 时只检查测试发现和默认跳过行为。

```shell
python -B tests/check_traceability.py
python -B -m unittest discover -s tests/integration -v
node frontend/integration/access.mjs
```

**按场景复测。** 配置入口和测试账号后按需执行。前两行分别检查真实入口和跨实现查询，第三行检查真实浏览器。最后一行会创建临时数据，需要隔离开关。

```shell
python -B -m unittest discover -s tests/integration -p test_sessions.py -v
python -B -m unittest discover -s tests/integration -k test_it_02 -v
node frontend/integration/access.mjs
python -B -m unittest discover -s tests/integration -k test_it_09 -v
```

| 代码入口 | 负责的场景 | 需要注意 |
|---|---|---|
| [入口和会话](../../tests/integration/test_sessions.py) | IT-01～03、23、25、26 | 登录会创建会话和日志。只注销当前测试取得的令牌 |
| [账号、应用与目录](../../tests/integration/test_lifecycle.py) | IT-04～07、14、17 | 使用新建用户，核对启停、原会话和跨应用隔离 |
| [授权与引用保护](../../tests/integration/test_authorization.py) | IT-08～12、15、16 | 变更后从接口重读配置。需要比对原表时，在清理前检查 |
| [跨入口及页面相关接口](../../tests/integration/test_observation.py) | IT-13、18、24、28、29 | 提供请求与断言，缓存命中、内部日志、课程写入和页面表现另查 |
| [外部日志](../../tests/integration/test_audit.py) | IT-19～22、33、34 | 成功写入的日志保留。IT-33 使用独立的故障环境 |
| [浏览器权限检查](../../frontend/integration/access.mjs) | IT-27 | 使用组合入口和两个账号，不加载本地模拟接口 |
| [只读数据库检查](../../tests/integration/inspect.sql) | IT-30、31 | 在隔离权限库按段执行并对比结果 |
| [服务独立性与异常样本](../../tests/integration/test_isolation.py) | IT-32、35 | 需操作员准备现场，按下节单独运行 |

[HTTP 客户端](../../tests/integration/support.py)按用例登记登录会话。[临时数据准备](../../tests/integration/fixtures.py)使用随机前缀，仅对本次创建的资源登记清理动作。清理按依赖关系逆序执行。如请求中断或清理报错，需核对残留数据。已写入的审计记录不清除。

**判定方式**　`skipped` 表示缺少开关、账号或环境条件。检查汇总时同时看通过、失败、错误、跳过四项。脚本只验证该场景的一部分时，仍须比对原记录所列存储或界面结果。记录环境版本、时间、实测值和判定后，再计入该轮通过数。

### 24.3 专项复核

| 场景 | 现场操作与判定 |
|---|---|
| [IT-13](#it-13) | 在独立 Redis 实例中跟踪最初的四个键。比较跨入口读取前后的键和值，记录剩余有效期，过期后复查原键。仅比较响应不足以证明缓存命中 |
| [IT-18](#it-18)、[IT-21](#it-21)、[IT-34](#it-34) | 核对内部成功和失败记录、删除后的历史操作人及同毫秒排序。外部写入与内部计数的对照要限定测试时间窗 |
| [IT-24](#it-24)、[IT-28](#it-28)、[IT-29](#it-29) | 用真实课程页或权限页复查课程新增、会话恢复、授权失败后的表单和重载行为。第 23.3 节的模拟接口测试不能代替这些步骤 |
| [IT-30](#it-30)、[IT-31](#it-31) | 首次启动及重启后分别执行 SQL。另在一次性数据库中按原用例检查冲突写入和回滚。索引存在只说明结构符合预期 |
| [IT-32](#it-32) | 设置 `IT_MANUAL=32`，先只启用 FullPower MVC，保留网关与存储。在交互终端运行下方命令，将服务切至 WebFlux 并确认缓存起始状态，按提示恢复 MVC 后清理 |
| [IT-33](#it-33) | 仅在已准备好 MongoDB 不可用的隔离环境设置 `IT_MONGO_DOWN=1`。脚本检查状态码与写后读取，不会启停数据库 |
| [IT-35](#it-35) | 设置 `IT_MANUAL=35`。对 `IT_SAMPLE=profile`、`user_roles`、`role_permissions` 分别准备测试数据。`IT_SAMPLE_ID` 对前两种填用户编号，第三种填角色编号。每种样本先以 `IT_SAMPLE_STATE=invalid` 检查 500，恢复后用 `restored` 复查 200 |

以下三条命令按各自条件单独执行。完成后撤销本轮启用的环境变量。

```shell
python -B -m unittest discover -s tests/integration -k test_it_32 -v
python -B -m unittest discover -s tests/integration -k test_it_33 -v
python -B -m unittest discover -s tests/integration -k test_it_35 -v
```
