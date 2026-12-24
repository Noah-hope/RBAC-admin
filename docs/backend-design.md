# RBAC2 权限管理系统后端设计说明书

权限中心回答两个不同的问题。用户能否登录某个应用，取决于该应用的登录权限。登录后能否执行一项操作，还要看会话所属应用、角色继承路径和目标接口关联的权限。课程管理系统维护课程与项目数据，权限中心负责身份和授权判断。

本文以[需求规格说明书](01-requirements/需求规格说明书.md)、[双工程 OpenAPI](03-api/RBAC2-双工程.openapi.yaml)、[数据库设计说明书](database-design.md)和后端源码为依据。第 9 章围绕[单个接口鉴权](#92-单个接口鉴权)、[修改角色](#93-修改角色)和[登录与会话签发](#94-登录与会话签发)，对照三套 MVC 实现的顺序图和源码，说明业务判断与数据读写分别由谁负责。

## 目录

| 章节 | 章内导航 |
| --- | --- |
| [1. 设计目标与技术栈](#1-设计目标与技术栈) | 应用边界、技术栈与共用数据 |
| [2. 总体体系结构与 Swarm 拓扑](#2-总体体系结构与-swarm-拓扑) | [请求路径](#21-系统边界与请求路径) · [部署拓扑](#22-节点与服务分布) |
| [3. 四套实现架构与切换方式](#3-四套实现架构与切换方式) | [实现装配](#31-启动时选择-mvc-实现) · [端口与路由](#32-按入口和路径分流) |
| [4. 共享用例契约与包结构](#4-共享用例契约与包结构) | [包结构](#41-包结构与依赖关系) · [用例索引](#42-用例契约索引) · [部门目录](#43-身份目录与直属用户查询) |
| [5. 核心机制设计](#5-核心机制设计) | [角色继承](#51-多父角色继承与菜单归属) · [授权约束](#52-rbac2-约束与策略分派) · [完整性](#53-用户资料与授权关系的完整性) · [Redis](#54-redis-鉴权缓存与提交后失效) · [MongoDB](#55-mongodb-操作日志与重复请求) |
| [6. MySQL 物理设计约定](#6-mysql-物理设计约定) | [概念 ER 图](#61-概念-er-图) · [物理 ER 图](#62-物理-er-图与外键) · [索引与初始化](#63-唯一性索引与初始化) |
| [7. 事务、安全与统一错误映射](#7-事务安全与统一错误映射) | [事务回滚](#71-写事务与回滚边界) · [认证与权限](#72-认证接口权限与管理范围) · [错误映射](#73-统一错误映射) |
| [8. 领域模型与状态机图](#8-领域模型与状态机图) | [领域模型](#81-统一领域模型与仓储) · [用户](#82-user-用户状态机图) · [角色](#83-role-角色状态机图) · [应用](#84-businessapplication-应用状态机图) · [权限](#85-permission-权限状态机图) · [约束](#86-authorizationrule-约束状态机图) · [删除与会话](#87-删除条件与会话有效期) |
| [9. 同一用例的三套架构对比](#9-同一用例的三套架构对比) | [用例与职责分工](#91-用例与职责分工) · [单个接口鉴权](#92-单个接口鉴权) · [修改角色](#93-修改角色) · [登录与会话签发](#94-登录与会话签发) · [函数式设计](#95-webflux-的函数式设计) |
| [10. 七大面向对象设计原则](#10-七大面向对象设计原则) | [SRP](#101-单一职责原则-srp) · [OCP](#102-开闭原则-ocp) · [LSP](#103-里氏替换原则-lsp) · [ISP](#104-接口隔离原则-isp) · [DIP](#105-依赖倒置原则-dip) · [LoD](#106-迪米特法则-lod) · [CRP](#107-合成复用原则-crp) |
| [11. Java EE 平台技术要点](#11-java-ee-平台技术要点) | [条件装配](#111-bean-选择与事务代理) · [身份传递](#112-同一请求中的身份传递) · [缓存执行时机](#113-持久化与缓存的执行时机) |
| [12. 六个业务场景的职责对比](#12-六个业务场景的职责对比) | [删除部门](#121-部门组织与删除条件) · [批量授权](#122-用户管理与批量授权) · [应用启停](#123-接入应用与跨应用依赖) · [移动按钮](#124-菜单与按钮的归属变更) · [编辑接口](#125-应用接口与权限关联) · [人数上限](#126-新增角色人数上限) · [冲突](#127-配置冲突与授权冲突) · [扩展](#128-新增约束类型的影响范围) |
| [13. GRASP 职责分配原则](#13-grasp-职责分配原则) | [信息专家](#131-信息专家-information-expert) · [创建者](#132-创建者-creator) · [控制器](#133-控制器-controller) · [低耦合](#134-低耦合-low-coupling) · [高内聚](#135-高内聚-high-cohesion) · [多态](#136-多态-polymorphism) · [纯虚构](#137-纯虚构-pure-fabrication) · [间接性](#138-间接性-indirection) · [防止变化](#139-防止变化-protected-variations) |

## 1. 设计目标与技术栈

**按应用隔离身份和权限。** 同一用户可以获得多个应用的权限。每次登录只签发目标应用的会话，鉴权时使用该会话的应用编号。两个应用即使登记了同名接口，也分别判断。

**让授权结果可解释。** 系统保存用户的直接角色、角色的父角色和直接权限。查询时按有效路径展开，写入时检查菜单归属、角色继承环以及用户与角色、角色与权限两类约束。

**保持实现之间的业务结果一致。** 三套 MVC 复用同一组用例契约。WebFlux 对其中四项读操作提供独立实现。比较时固定请求、身份和授权数据，分别核对返回值、异常和写入结果。

两个工程使用 Java 21 和 Spring Boot 3.5.15。依赖版本见 [MVC 构建文件](../rbac2-MVC/pom.xml#L6-L18)和 [WebFlux 构建文件](../rbac2-WebFlux/pom.xml#L6-L18)。

| 工程 | 业务范围 | 调用与数据访问 |
| --- | --- | --- |
| [`rbac2-MVC`](../rbac2-MVC/src/main/java/com/rbac2/unified/RbacMvcApplication.java) | 登录、退出、身份目录、权限管理、授权约束、操作日志及四项高频查询 | Spring MVC 接收请求。业务数据通过 Spring Data JPA 读写 MySQL，日志通过 Spring Data MongoDB 保存。 |
| [`rbac2-WebFlux`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/RbacWebFluxApplication.java) | 读取已有会话，查询当前身份、单项权限、可调用接口清单和单个接口的访问资格 | Spring WebFlux 通过函数式路由调用 Handler。领域对象经 Spring Data R2DBC 读取同一业务库。 |

权限中心使用 MySQL 8.4 保存业务数据，Redis 保存鉴权结果及版本号，MongoDB 保存操作日志。MVC 通过 Flyway 执行[数据库迁移](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql)。WebFlux 只读已有业务表。

## 2. 总体体系结构与 Swarm 拓扑

### 2.1 系统边界与请求路径

浏览器访问权限管理页面时，页面请求由权限前端的 Nginx 分发。课程前端将 `/api/` 请求交给课程后端，将 `/auth/` 请求交给权限网关。课程后端需要查询统一身份时，也通过同一个网关访问权限中心。

[![图 2-1　权限中心与课程系统的请求路径](design/architecture/overview.png)](design/architecture/overview.png)

*图 2-1　权限中心与课程系统的请求路径。图中数据层仅列出权限中心使用的存储*　[矢量图](design/architecture/overview.svg)

两套 Nginx 分别随各自的前端部署。权限前端在集群网络中的别名是 `rbac2-gateway`。课程系统调用该地址的 80 端口，即可使用 MVC FullPower 和 WebFlux 的组合入口。路由依据见[课程前端配置](../deploy/course.conf#L21-L28)、[课程后端配置](../deploy/stack-course.yml#L5-L15)与[权限网关配置](../deploy/rbac.conf.template#L2-L18)。

### 2.2 节点与服务分布

Docker Swarm 中一台 Manager 负责调度，六台 Worker 运行十个单副本服务。每个服务同时受 Worker 身份和节点标签约束。图中的连线表示部署位置。

[![图 2-2　Swarm 节点、调度标签与服务分布](design/architecture/swarm.png)](design/architecture/swarm.png)

*图 2-2　Swarm 节点、调度标签与服务分布*　[矢量图](design/architecture/swarm.svg)

| Stack | 服务数 | 运行边界 |
| --- | ---: | --- |
| [`infra`](../deploy/stack-infra.yml) | 3 | MySQL 和 Redis 在数据节点，MongoDB 在 WebFlux 节点。操作日志由 MVC 写入 MongoDB。 |
| [`rbac2`](../deploy/stack.yml) | 5 | 三个 MVC 实例、一个 WebFlux 实例和一个权限前端。各后端共享同一套权限数据。 |
| [`course-project`](../deploy/stack-course.yml) | 2 | 课程前端与课程单体后端位于课程节点。课程系统和权限中心分别使用独立的数据库和数据库账号。 |

应用服务经 `javaee-proxy` 通信，后端通过 `rbac2-data` 访问存储。权限中心使用 Redis DB 0，课程系统使用 DB 1。部署方式见[部署说明](../deploy/README.md#L5-L28)，集群测试的版本和范围见[集成测试记录](test/backend-test-cases.md#L846-L855)。

## 3. 四套实现架构与切换方式

### 3.1 启动时选择 MVC 实现

MVC 启动时，Spring 根据 `@ConditionalOnProperty` 声明的 `app.backend-strategy` 值装配用例实现。以用户模块为例，[`structured`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L46-L48) 是未指定配置时的默认值，另外两项为 [`ddd`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L51-L54) 和 [`fullpower`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L25-L27)。三者使用同一组 Controller、用例接口和业务表。独立部署三套实例时，每个实例只装配一种业务实现。

三种设计的区别可以从删除部门看出。结构化 Service 自己检查删除条件。DDD 应用服务取齐数据，交给部门对象判断。满血模型先由目录服务（Catalog）加载部门并装配仓储等协作者，再由部门对象自行查询、判断和删除。[第 12.1 节](#121-部门组织与删除条件)给出了同一请求对应的三段源码。

[Swarm 服务定义](../deploy/stack.yml#L46-L81)为三个 MVC 服务设置不同的 `APP_BACKEND_STRATEGY`，因此同一镜像可以同时运行三种实现。浏览器改变访问端口时，请求进入另一个已经启动的实例。

WebFlux 延续满血模型的职责划分，用函数组合和响应式数据流组织查询。两个工程分别声明 [MVC 查询契约](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/PermissionCheckUseCase.java) 和 [WebFlux 查询契约](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/port/auth/PermissionCheckUseCase.java)。方法名与业务含义一致，MVC 直接返回结果，WebFlux 返回 `Mono<T>`。管理操作、登录和退出均由 MVC 提供。

### 3.2 按入口和路径分流

| 入口所在节点 | 默认发布端口 | 登录、管理、身份目录和日志 | 四项鉴权查询 |
| --- | ---: | --- | --- |
| 权限前端 | 8088 | MVC 结构化 | MVC 结构化 |
| 权限前端 | 8089 | MVC DDD | MVC DDD |
| 权限前端 | 8090 | MVC 满血模型 | MVC 满血模型 |
| 权限前端 | 8091 | MVC 满血模型 | WebFlux |
| 课程前端 | 8089 | 课程业务进入课程后端，统一身份由 MVC 满血模型处理 | WebFlux |

两个 `8089` 对应不同主机。权限前端将宿主机的 `8091` 映射到容器端口 `80`。在这个入口，Nginx 将下列查询交给 WebFlux，其余 `/auth/` 和 `/api/v1/` 业务请求交给 MVC FullPower。

| 请求 | 返回内容 | 四套 Service 源码 |
| --- | --- | --- |
| `GET /auth/me` | 当前用户、有效角色和本应用的权限标识 | [结构化](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredPermissionCheckService.java#L37) · [DDD](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L42) · [满血模型](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L22) · [WebFlux](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L20) |
| `GET /auth/permissions/{permission}` | 是否拥有指定权限 | [结构化](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredPermissionCheckService.java#L48) · [DDD](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L57) · [满血模型](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L28) · [WebFlux](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L26) |
| `GET /auth/api-permissions` | 当前可调用的接口标识列表 | [结构化](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredPermissionCheckService.java#L54) · [DDD](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L75) · [满血模型](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L34) · [WebFlux](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L32) |
| `GET /auth/api-permissions/{operationId}` | 指定接口是否可调用 | [结构化](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredPermissionCheckService.java#L62) · [DDD](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L84) · [满血模型](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L40) · [WebFlux](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L38) |

例如从 `8091` 登录并查询单个接口，签发会话的是 MVC，读取这一会话并判断接口资格的是 WebFlux。访问“我的权限”的 `GET /api/v1/me/permissions` 仍由 MVC 处理。端口与分流规则见[权限前端发布端口](../deploy/stack.yml#L100-L116)、[课程前端发布端口](../deploy/stack-course.yml#L50-L53)和 [Nginx 路由](../deploy/rbac.conf.template#L40-L46)。

## 4. 共享用例契约与包结构

### 4.1 包结构与依赖关系

在 MVC 工程中，`api` 包负责 HTTP 契约，`service/port` 定义用例和输入输出，`service/structured`、`service/ddd` 和 `service/fullpower` 分别实现用例。`infrastructure` 提供持久化、认证、缓存和日志能力。DDD 与满血模型在各自的 `domain` 中定义领域对象和仓储接口，基础设施适配器负责在领域对象与存储记录之间转换。包与模块的对应关系见[项目解读指南](ProjectMarkdown/README.md)和[共享基础能力](ProjectMarkdown/共享基础能力.md)。

WebFlux 的 [函数式路由](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/AuthRoutes.java)决定请求交给哪个 [Handler](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/PermissionCheckHandler.java)。Handler 解析参数、调用 [鉴权用例](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/port/auth/PermissionCheckUseCase.java)并组装 HTTP 响应。应用服务返回 `Mono`，查询过程中按需要使用 `Flux` 逐项筛选。仓储接口及其 R2DBC 适配器分别位于领域层和基础设施层。

### 4.2 用例契约索引

MVC 的 9 个模块包含 11 组用例契约，共 58 个方法。其中 57 个对应 HTTP 操作，`SessionUseCase.authenticate` 供请求认证使用。`auth` 模块按登录与会话、权限检查、身份目录拆分。表中模块链接指向业务规则，用例名称链接到正文。顺序图源文件依次包含结构化、DDD 和满血模型三页。

正文类图只展示当前用例涉及的对象和方法，省略操作参数。点击配图可放大，各用例旁的“完整类图”链接保留模块全貌。

| 业务范围 | 模块 | 用例接口 | 方法数 | 对照用例 | 顺序图 |
| --- | --- | --- | ---: | --- | --- |
| 权限检查 | [`auth`](ProjectMarkdown/auth/README.md) | [`PermissionCheckUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/PermissionCheckUseCase.java) | 4 | [`getApiAuthority`](#92-单个接口鉴权) | [图稿](ProjectMarkdown/auth/sequence/07-getApiAuthority.drawio) |
| 登录与会话 | [`auth`](ProjectMarkdown/auth/README.md) | [`SessionUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/SessionUseCase.java) | 3 | [`login`](#94-登录与会话签发) | [图稿](ProjectMarkdown/auth/sequence/01-login.drawio) |
| 身份目录 | [`auth`](ProjectMarkdown/auth/README.md) | [`IdentityDirectoryUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/IdentityDirectoryUseCase.java) | 3 | [`listIdentityDepartmentUsers`](#43-身份目录与直属用户查询) | [图稿](ProjectMarkdown/auth/sequence/09-listIdentityDepartmentUsers.drawio) |
| 部门组织 | [`department`](ProjectMarkdown/department/README.md) | [`DepartmentUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java) | 5 | [`deleteDepartment`](#121-部门组织与删除条件) | [图稿](ProjectMarkdown/department/sequence/05-deleteDepartment.drawio) |
| 用户与授权 | [`user`](ProjectMarkdown/user/README.md) | [`UserUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java) | 11 | [`batchAssignRoles`](#122-用户管理与批量授权) | [图稿](ProjectMarkdown/user/sequence/08-batchAssignRoles.drawio) |
| 角色与继承 | [`role`](ProjectMarkdown/role/README.md) | [`RoleUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/role/RoleUseCase.java) | 7 | [`updateRole`](#93-修改角色) | [图稿](ProjectMarkdown/role/sequence/04-updateRole.drawio) |
| 接入应用 | [`app`](ProjectMarkdown/app/README.md) | [`ApplicationUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java) | 6 | [`changeApplicationStatus`](#123-接入应用与跨应用依赖) | [图稿](ProjectMarkdown/app/sequence/05-changeApplicationStatus.drawio) |
| 菜单与按钮 | [`permission`](ProjectMarkdown/permission/README.md) | [`PermissionUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/permission/PermissionUseCase.java) | 6 | [`updatePermission`](#124-菜单与按钮的归属变更) | [图稿](ProjectMarkdown/permission/sequence/04-updatePermission.drawio) |
| 应用接口 | [`api`](ProjectMarkdown/api/README.md) | [`ApiUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/api/ApiUseCase.java) | 5 | [`updateApi`](#125-应用接口与权限关联) | [图稿](ProjectMarkdown/api/sequence/04-updateApi.drawio) |
| 授权约束 | [`constraint`](ProjectMarkdown/constraint/README.md) | [`ConstraintUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/constraint/ConstraintUseCase.java) | 6 | [`createConstraint`](#126-新增角色人数上限) | [图稿](ProjectMarkdown/constraint/sequence/02-createConstraint.drawio) |
| 操作日志 | [`audit`](ProjectMarkdown/audit/README.md) | [`AuditLogUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/audit/AuditLogUseCase.java) | 2 | [`writeAuditLog`](#55-mongodb-操作日志与重复请求) | [图稿](ProjectMarkdown/audit/sequence/01-writeAuditLog.drawio) |

### 4.3 身份目录与直属用户查询

[`GET /auth/departments/{departmentId}/users`](03-api/RBAC2-双工程.openapi.yaml#L368) · [`IdentityDirectoryUseCase.listIdentityDepartmentUsers`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/IdentityDirectoryUseCase.java#L18)

DIR-02　[业务规则](ProjectMarkdown/auth/README.md#L263) · [三版顺序图](ProjectMarkdown/auth/sequence/09-listIdentityDepartmentUsers.drawio)

[DDD 完整类图](design/domain/auth-directory-ddd.drawio.png) · [满血模型完整类图](design/domain/auth-directory-fullpower.drawio.png) · [Draw.io 源文件，第 5、6 页](ProjectMarkdown/auth/auth-domain.drawio)

某部门有两名直属用户，其中一人已停用，下级部门另有一人。未传关键字且首页容量足够时，应返回两名直属用户。部门不存在返回 404，存在但无直属用户则返回空页。

| 设计与 Service 入口 | 如何限定候选用户 | 如何返回当前页 |
| --- | --- | --- |
| 结构化<br>[`StructuredIdentityDirectoryService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredIdentityDirectoryService.java#L51) | 先确认部门存在，只用该部门编号查询用户实体。`identityOf` 生成身份数据，`StructuredPages.matches` 按姓名或账号筛选。 | Service 补上部门编号和名称，通过 `StructuredPages.page` 分页。 |
| DDD<br>[`DddIdentityDirectoryApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddIdentityDirectoryApplicationService.java#L54) | 应用服务读取部门与直属用户。调用 [`User.matchesQuery`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L50) 时将状态及角色条件置空，只保留关键字。 | 应用服务统计匹配数、截取当前页并组装目录结果。 |
| 满血模型<br>[`FullPowerIdentityDirectoryApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerIdentityDirectoryApplicationService.java#L32) | [`IdentityDirectoryCatalogService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/IdentityDirectoryCatalogService.java#L49) 调用两个仓储，查询范围限定在给定部门，[`User.matchesQuery`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L63) 判断单项是否匹配。 | Catalog 负责分页和转换，应用服务直接返回查询结果。 |

目录查询从部门编号开始。Catalog 先通过仓储取得候选对象，再让每个用户判断自身是否符合条件。[接口列表](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java#L48-L62)也采用这一分工，`requireApplication` 查应用是否存在，`findByApplicationId` 取得对应的 API，`Api.matchesQuery` 负责单项匹配。

[![图 4-1　满血模型的身份目录查询](design/classes/directory-fullpower.png)](design/classes/directory-fullpower.png)

*图 4-1　满血模型的身份目录查询。目录服务取得候选用户，用户对象判断自身是否匹配*　[矢量图](design/classes/directory-fullpower.svg)

**验证**　[部门直属范围](../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L85) · [IT-07](test/backend-test-cases.md#it-07)

## 5. 核心机制设计

### 5.1 多父角色继承与菜单归属

角色可有多个父角色。保存时，[`RoleHierarchy.validateInheritance`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/RoleHierarchy.java#L62) 从候选父角色向上检查，拒绝自继承和间接成环。鉴权时，系统以**一个直接角色及其有效祖先**为单位检查菜单与按钮的归属。

下图取自 [`separateMenuSources` 的测试数据](../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L144-L158)。用户直接持有角色 1 和角色 2。角色 1 自带菜单 10，角色 2 的按钮 11 依赖同一菜单，但角色 2 只通过父角色 3 获得菜单。

[![图 5-1　停用父角色前后的授权结果](design/domain/menu-sources.png)](design/domain/menu-sources.png)

*图 5-1　停用父角色前后的授权结果。角色 1 的菜单不能补足角色 2 缺少的菜单*　[矢量图](design/domain/menu-sources.svg)

1. 从用户的每个直接角色分别出发，沿父角色向上查找。遇到停用角色时停止沿该分支上溯，其他有效路径仍可到达同一祖先。[角色展开与权限合并](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/RoleHierarchy.java#L72-L87)
2. 合并该直接角色及其有效祖先的权限。排除已停用的应用和权限。若按钮有上级菜单，该菜单须在同一组权限内且处于启用状态。[菜单有效性检查](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/PermissionCatalog.java#L53-L66)
3. 各直接角色分别完成菜单检查后，再对结果取并集。同一个直接角色的多条有效继承路径可以共同提供菜单和按钮。两个独立的直接角色各提供一项时，不能相互补足。[两种路径的单元测试](../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L97-L109)
4. 只保留会话所属应用的有效权限。请求的 API 只要有一项关联权限在集合中即可调用。登录资格单独按该应用的 `application:login` 判断，这项权限必须配置为独立按钮。[应用范围与登录资格](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L119-L131)、[登录权限的配置限制](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Permission.java#L119-L123)

配置检查与运行时鉴权使用不同的角色集合。[保存角色配置时](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/RoleHierarchy.java#L91-L97)连停用角色的菜单归属也要检查，避免恢复后出现缺少菜单的按钮。运行时仅沿启用的路径计算。菜单被停用后，按钮和授权关系仍可查到，接口访问资格则随有效权限重新计算。

### 5.2 RBAC2 约束与策略分派

约束先确定检查的关系，再选择判定方式。用户与角色记作 UR，角色与权限记作 RP。两类关系各支持基数、互斥和共现，形成六种组合。

| 约束 | UR 以一个用户为持有人 | RP 以一个角色为持有人 |
| --- | --- | --- |
| [基数](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/CardinalityPolicy.java#L30-L45) | 统计全系统有效持有指定角色的用户，直接和继承来源按用户去重。 | 统计直接配置指定权限的角色。仅继承该权限不占名额，停用角色、应用或权限也不释放已有直接名额。 |
| [互斥](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/MutualExclusionPolicy.java#L28-L40) | 每名用户的有效角色与互斥组最多有一个共同成员。 | 每个角色的有效权限与互斥组最多有一个共同成员。分别由两个角色持有互斥权限时，按角色各自判断。 |
| [共现](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/CooccurrencePolicy.java#L44-L57) | 用户取得依赖角色时，须已取得全部前置角色。 | 角色取得依赖权限时，须已取得全部前置权限。其他无继承关系的角色不能代为满足。 |

持有人数等于基数上限时允许保存，超过上限即发生冲突。上限为 0 时不能有持有人。互斥和共现按有效集合判断，共现只检查前置项，系统不会自动授予缺失项。[约束服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L43-L61)汇总每条启用规则的冲突，保留规则、成员、持有人数及适用的数量上限。

[策略注册与配置检查](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L23-L29)按 `kind` 选取策略。[基数策略](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/CardinalityPolicy.java)计算持有人数，[互斥策略](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/MutualExclusionPolicy.java)检查同一持有人是否命中多项，[共现策略](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/CooccurrencePolicy.java)检查依赖项是否缺少前置项。[新增角色人数上限](#126-新增角色人数上限)说明检查范围与返回名单为何可能不同。

### 5.3 用户资料与授权关系的完整性

| 数据 | 写入与读取方式 | 代码位置 |
| --- | --- | --- |
| 登录凭据与会话 | 密码按 BCrypt 生成摘要。编辑用户时未提交新密码则保留原摘要。登录成功后返回本次令牌，持久化会话保存令牌摘要、用户、应用及到期时间。 | [密码处理](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/BCryptPasswordHasher.java#L9-L20)、[资料修改](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L207-L222)、[会话写入](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/JpaLoginSessionRepositoryAdapter.java#L33-L40) |
| 用户资料 | 姓名、手机号以 AES-GCM 密文保存。资料校验值覆盖编号、部门、账号、密码摘要、启停状态及两段密文。 | [数据保护](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/ProtectedData.java#L26-L76)、[MVC 读取](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/JpaUserRepositoryAdapter.java#L74-L85)、[WebFlux 读取](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/persistence/adapter/R2dbcUserRepositoryAdapter.java#L30-L34) |
| 用户与角色、角色与权限 | 分别为两类直接分配集合计算 HMAC。读取时核对完整集合，包括空集合。角色的直接权限集合和父角色关系分别维护。 | [集合校验](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/ProtectedData.java#L79-L94)、[用户角色同步](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/JpaUserRepositoryAdapter.java#L110-L120)、[角色权限同步](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/JpaRoleRepositoryAdapter.java#L99-L104)、[响应式读取](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/persistence/adapter/R2dbcRoleRepositoryAdapter.java#L41-L48) |

完整性校验失败会中止读取并进入服务端错误处理。此时不能把异常当作“用户没有权限”写入鉴权缓存。服务端错误的响应边界见 [MVC](../rbac2-MVC/src/main/java/com/rbac2/unified/api/shared/error/ApiExceptionHandler.java#L76) 和 [WebFlux](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/shared/error/ApiExceptionHandler.java#L67)。

登录成功时，[令牌签发器](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/JwtTokenAdapter.java#L39-L46)把用户编号、目标应用、唯一标识和过期时间写入 JWT。服务端通过 [签名校验与摘要计算](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/JwtTokenAdapter.java#L53-L73)定位持久化会话。即使 JWT 尚未到期，用户退出后对应会话已删除，原令牌也无法继续使用。

### 5.4 Redis 鉴权缓存与提交后失效

两端通过 Spring Cache 访问 Redis 的 `rbac:auth`。[MVC 配置](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/config/InfrastructureConfiguration.java#L52-L56)和 [WebFlux 配置](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/config/InfrastructureConfiguration.java#L22-L29)都将有效期设为 5 分钟。键按相同顺序组合用户编号、应用编码、全局版本、用户版本、方法名和序列化参数。不同的应用或 `operationId` 不会共用一条判断结果。

以一条已缓存的允许结果为例。用户 8 仅凭有效权限 22 获得 `editCourse` 的调用资格。接口原先关联权限 22 和 23，管理员随后移除 22。

1. 用户用有效令牌查询接口。[MVC 读缓存](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/cache/AuthorizationCache.java#L54-L69)命中时解密并恢复结果，未命中时执行查询，将成功返回的结果加密后写入缓存。`false` 也是一次正常完成的查询。
2. 管理者从接口移除权限 22。[写入通知](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/cache/AuthorizationCache.java#L39-L45)覆盖新增、编辑、删除、状态变更、替换和批量操作。成功写入后[更新全局版本](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/cache/AuthorizationCache.java#L98-L113)，有活动事务同步时等到提交后执行。旧键对应的数据可等到自然过期。
3. 用户用原令牌访问 WebFlux。会话校验仍然先执行，[缓存读取](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/cache/AuthorizationCache.java#L50-L73)按新版本取值。若尚无新结果，就重新计算并得到 `false`，无须等待原有条目过期。跨越异步缓存加载器时，`contextWrite` 把订阅上下文传给实际查询。
4. 用户退出后，[当前会话被删除](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/LoginSession.java#L68)。再次使用同一令牌，认证失败，即使授权结果仍在 Redis 中也不能取得该结果。

因此，对比四套 Service 内部执行路径时应区分命中与未命中。共享缓存可以直接给出相同响应，仅凭四次 HTTP 返回值相同，无法判断四个 Service 是否都执行过查询。

**验证**　[缓存版本](../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L171) · [IT-13](test/backend-test-cases.md#it-13)、[IT-14](test/backend-test-cases.md#it-14)

### 5.5 MongoDB 操作日志与重复请求

权限中心用 [`operation_logs` 集合](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/logging/OperationLogDocument.java#L17-L30)保存内部记录与接入应用主动提交的日志。两类记录共用存储，写入方、可见范围和失败处理各有区别。

| 项目 | 权限中心内部记录 | 接入应用外部日志 |
| --- | --- | --- |
| 来源 | [操作日志切面](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/logging/OperationLogAspect.java#L33-L49)记录进入用例的登录、退出及管理变更，排除查询、认证和外部日志接口。 | 接入应用使用 [写入接口](../rbac2-MVC/src/main/java/com/rbac2/unified/api/audit/AuditLogController.java#L40-L50)主动提交。[输入校验](../rbac2-MVC/src/main/java/com/rbac2/unified/api/audit/dto/WriteAuditLogDTO.java#L31-L55)检查操作字段以及嵌套对象、列表中的凭据。 |
| 身份与结果 | 变更前读取操作人快照。登录时尚未建立身份，操作人留空。用例结束时记录成功或失败。 | 服务端从会话确认应用和操作人。账号删除后保留历史快照，并在返回时标记删除情况。 |
| 可见范围 | 归属权限中心，不提供内部日志查询入口。 | [查询条件](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/logging/MongoOperationLogStore.java#L96-L106)固定为当前应用编号和 `EXTERNAL`，再叠加操作人、对象摘要与时间条件。 |
| 存储异常 | [记录写入异常](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/logging/OperationLogAspect.java#L63-L73)，保留原业务结果或原异常。 | [指定的数据源不可用或瞬时访问异常](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/logging/MongoOperationLogStore.java#L172-L178)转换为 HTTP 503。重试沿用原请求编号。 |

日志由 MongoDB 保存，业务数据由 MySQL 保存。外部日志写入时，[Service 的只读事务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/audit/FullPowerAuditLogApplicationService.java#L16-L26)用于读取业务身份，日志另经 [MongoDB 适配器](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/MongoAuditLogRepositoryAdapter.java#L23-L25)写入。两种存储各有自己的提交和失败处理方式。

#### 同一应用重复提交日志

[`POST /auth/audit-logs`](03-api/RBAC2-双工程.openapi.yaml#L588) · [`AuditLogUseCase.writeAuditLog`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/audit/AuditLogUseCase.java#L12)

LOG-01～LOG-04、LOG-07　[业务规则](ProjectMarkdown/audit/README.md#L36) · [三版顺序图](ProjectMarkdown/audit/sequence/01-writeAuditLog.drawio)

[DDD 完整类图](design/domain/audit-ddd.drawio.png) · [满血模型完整类图](design/domain/audit-fullpower.drawio.png) · [Draw.io 源文件，第 1、2 页](ProjectMarkdown/audit/audit-domain.drawio)

课程应用提交一条操作日志后未收到响应，使用相同的请求编号重试。两次合法请求均返回 201，日志编号、时间、操作人快照和操作内容以首次记录为准。另一个应用使用相同请求编号可独立写入。

| 设计与 Service 入口 | 取数与判定 | 写入与返回 |
| --- | --- | --- |
| 结构化<br>[`StructuredAuditLogService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/audit/StructuredAuditLogService.java#L47) | Service 从会话取得应用与用户，校验用户资料，调用 [`actorSnapshot`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/audit/StructuredAuditLogService.java#L82) 记录当时的身份与去重后的有效角色。 | 直接构造 `OperationLogDocument`，调用 `store.insert`，按实际返回的文档构造结果。 |
| DDD<br>[`DddAuditLogApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/audit/DddAuditLogApplicationService.java#L43) | 应用服务准备用户、应用、角色层级及操作数据。[`AuditLog.create`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/AuditLog.java#L28) 根据这些数据生成操作人快照。 | 应用服务调用 `logs.save(entry)`，使用仓储返回的记录判断原操作人是否已删除。 |
| 满血模型<br>[`FullPowerAuditLogApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/audit/FullPowerAuditLogApplicationService.java#L24) | [Catalog](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/audit/AuditLogCatalogService.java#L39) 取得会话、用户、角色和应用，构造操作数据。[`ActorSnapshot`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuditLog.java#L67-L85) 固定操作时的用户和角色信息。 | [`AuditLog.save`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuditLog.java#L62) 调用日志仓储，Catalog 以保存结果为准返回记录。 |

三条路径最终共用 [外部日志写入逻辑](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/logging/MongoOperationLogStore.java#L53-L61)。MongoDB 通过[仅对外部日志生效的联合唯一索引](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/logging/OperationLogDocument.java#L18-L23)约束应用编号与请求编号。重复键异常发生后，只有按该组合查到记录时才返回首次结果。重试者即使换了账号，也不会覆盖首次记录的操作人。

课程日志另有三个可选范围标识。[响应映射](../rbac2-MVC/src/main/java/com/rbac2/unified/api/audit/AuditLogApiMapper.java#L37-L59)优先从上下文取得格式正确的学期、课程和教学班编号，缺少有效值时再尝试使用同类操作对象的编号。

[![图 5-2　DDD 的外部日志写入](design/classes/audit-ddd.png)](design/classes/audit-ddd.png)

*图 5-2　DDD 的外部日志写入。应用服务准备用户和角色数据，AuditLog 固定操作人快照，仓储保存文档*　[矢量图](design/classes/audit-ddd.svg)

**验证**　[外部日志参数与会话](../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java#L88) · [IT-19](test/backend-test-cases.md#it-19)、[IT-20](test/backend-test-cases.md#it-20)

## 6. MySQL 物理设计约定

### 6.1 概念 ER 图

概念图从“用户通过哪些角色获得哪个应用的接口访问资格”展开。从图中部的用户出发，沿角色、权限两项关系即可找到关联接口。沿上方的登录会话，可以确定本次判断只涉及哪个应用。

[![图 6-1　权限中心概念 ER 图](design/database/concept.png)](design/database/concept.png)

*图 6-1　权限中心概念 ER 图。矩形表示实体，菱形表示联系，椭圆只列实体标识*　[矢量图](design/database/concept.svg)

除根部门外，每个部门恰有一个上级。角色可同时继承多个父角色。菜单与按钮同属权限实体，按钮可以独立存在，也可归属一个同应用的菜单。图中的“角色成员”和“权限成员”对应两类成员来源，每条约束只选其中一类。

### 6.2 物理 ER 图与外键

权限库采用 InnoDB 和 `utf8mb4`。以下 13 张表和 16 条外键取自 [Flyway 初始迁移](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L2-L144)。图中同一张表的多个 PK 标记表示联合主键，连线只表示数据库实际声明的外键。

[![图 6-2　MySQL 物理 ER 图](design/database/physical.png)](design/database/physical.png)

*图 6-2　MySQL 物理 ER 图。叉脚表示多，圆圈表示允许零个，双竖线表示恰好一个*　[矢量图](design/database/physical.svg)

| 数据分组 | 关系落表方式 | 约束的作用 |
| --- | --- | --- |
| 组织和账号 | [部门表](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L2-L9)自关联，[用户表](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L21-L35)以 `department_id` 指向部门。 | 用户必须属于一个部门。函数唯一索引限制空父部门至多一条，初始化插入根部门。 |
| 角色和授权 | [角色表](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L37-L46)保存角色资料。[用户角色、角色权限、角色继承](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L88-L113)三张表保存直接关系。 | 联合主键消除重复关系。继承表两端都引用角色，是否成环由业务层判断。 |
| 应用和资源 | [应用](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L11-L19)分别由[权限与接口](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L48-L75)引用。[接口权限表](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L115-L122)保存多对多关系。 | 数据库保证目标行存在。跨应用关联、按钮归属和同一角色分支上的菜单完整性由业务层检查。 |
| 会话 | [会话表](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L77-L86)用 `token_hash BINARY(32)` 作主键，另存用户、应用和过期时间。 | 退出时删除对应行。仅会话的用户、应用两条外键声明级联删除，过期时间建普通索引。 |
| 约束 | [规则与成员表](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L124-L144)用 `rule_id` 关联。成员表的联合主键是 `(rule_id, member_id)`。 | `target_type` 决定成员编号属于角色还是权限。数据库只为 `rule_id` 建外键，由规则服务检查每个成员是否存在。 |

例如角色 2 继承角色 3。继承表只写入 `(role_id=2, parent_role_id=3)`。若角色 3 有菜单 10，系统读取继承图后即可得到角色 2 的继承权限，不会把菜单 10 复制为角色 2 的直接权限。这也是 RP 基数只统计直接授权的依据。

### 6.3 唯一性、索引与初始化

- **全局唯一。** 用户名、角色名和应用编码分别在各自的表中唯一。应用编码使用 `utf8mb4_bin` 排序规则。
- **应用内唯一。** 权限标识以 `(application_id, code)` 唯一。API 同时受 `(application_id, operation_id)` 和 `(application_id, http_method, path)` 两组唯一约束。权限标识、接口标识和路径按区分大小写的排序规则保存。
- **双向查询。** 直接分配、直接授权、继承和接口权限四张关联表都为联合主键的第二列建立反向索引。例如按角色查持有人可使用 `ix_user_role_reverse`。
- **值域检查。** 五类资源的状态均为 `VARCHAR(8)`，只接受 `ACTIVE` 和 `DISABLED`。规则的 `target_type` 限定为 `UR` 或 `RP`，只有基数规则必须填写 `max_count`，其他类型须留空。

初始迁移创建[根部门和权限中心](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L146-L155)，并登记[课程应用及其权限](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L300-L309)。[管理员初始化程序](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/config/InitialAdministrator.java#L27-L44)仅在 `rbac.bootstrap.enabled=true` 且用户表为空时创建初始账号。字段长度、空值和业务限制见[数据库设计说明书](database-design.md#L47-L159)。

以课程应用为例，初始化脚本把[权限 73](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L342)与[接口 65](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L363)关联起来。两者由[接口权限表初始记录](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L455)配对。接口标识是 `CE`，请求为 `PATCH /courses/{courseId}`。[第 9.2 节](#92-单个接口鉴权)使用单元测试自建的 `editCourse` 数据，两组编号各自独立。

## 7. 事务、安全与统一错误映射

### 7.1 写事务与回滚边界

MVC 将写事务放在公开的 Service 用例方法上。以 [批量分配角色](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L80-L85)为例，应用服务调用管理者对象，管理者再委托多个用户保存。整个调用仍处于同一个用例事务中。[业务异常](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/error/BusinessException.java#L9)向外传播时，已执行的数据库修改随事务回滚。

| 用例 | 在哪一步校验 | 未通过时保留的数据 |
| --- | --- | --- |
| 批量分配角色 | 先在内存中替换整批候选关系，校验 UR，再保存有变化的用户。 | 每一名用户原来的直接角色。 |
| 修改角色 | 在事务中同步父角色和直接权限，按新继承关系复核菜单、UR 和 RP。 | 原角色资料、父角色、直接权限及关联校验值。 |
| 调整按钮菜单 | 在同一事务中保存权限并同步 API 关联，菜单发生变化时复核角色权限。 | 原菜单、权限资料和原 API 关联。 |
| 新增约束 | 先检查规则配置，再用已取得编号的规则检查存量授权。 | 原规则集及已有授权。 |

[WebFlux 会话校验](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerSessionApplicationService.java#L11-L20)和 [高频权限查询](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L12-L20)各自声明只读事务。会话校验先完成，随后才执行查询。授权计算所需的角色与权限目录按依赖顺序读取。表结构、外键和索引详见[数据库设计说明书](database-design.md)。

以修改角色为例，先写入候选关系是为了用更新后的完整继承图复核所有受影响的角色。只要后续检查抛出业务异常，角色资料、父角色和直接权限就一起回滚。[三版顺序图](#93-修改角色)标出了谁负责发起保存与复核。

### 7.2 认证、接口权限与管理范围

1. **确认身份。** [MVC 拦截器](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/ApiPermissionWebConfiguration.java#L14)按注册顺序执行。[`SessionAuthentication.preHandle`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/SessionAuthentication.java#L27) 允许登录请求直接进入 Controller，其余业务请求先验证 Bearer 令牌。管理接口要求会话属于 `permission-center`。身份查询和外部日志沿用会话所属应用。
2. **核对操作权限。** [`ApiPermissionInterceptor.preHandle`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/ApiPermissionInterceptor.java#L18) 读取处理方法上的 `@ApiPermission`，将注解中的 `operationId` 交给 `getApiAuthority`。判定为否时返回 403。[“我的权限”和本人访问预览](../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/UserController.java#L189-L201)分别检查 `getMyAuthorization`、`previewMyAccess`，两项操作都受权限控制。[身份目录](../rbac2-MVC/src/main/java/com/rbac2/unified/api/auth/IdentityDirectoryController.java#L32-L77)和[外部日志](../rbac2-MVC/src/main/java/com/rbac2/unified/api/audit/AuditLogController.java#L39-L54)按会话所属应用逐项鉴权。[四项高频查询](../rbac2-MVC/src/main/java/com/rbac2/unified/api/auth/PermissionCheckController.java#L25-L53)与退出当前会话只要求会话有效。
3. **执行用例。** Controller 将请求转换为命令或查询条件。用例仍需检查目标资源和管理范围。例如，拥有 `batchAssignRoles` 的调用权限，只代表可以发起批量授权，每一名目标用户还须位于管理者本部门或下级部门。

WebFlux 只匹配 [四条 GET 路由](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/AuthRoutes.java#L16-L31)。[`SessionAuthenticationFilter.filter`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/SessionAuthenticationFilter.java#L26) 先调用 [内部会话校验](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/port/auth/SessionUseCase.java#L9)，再将用户编号与应用编码写入本次订阅的 Reactor Context。查询从这个上下文取得身份。

### 7.3 统一错误映射

两端使用 `application/problem+json` 返回错误，客户端可按 HTTP 状态和业务错误码处理。[MVC 异常处理器](../rbac2-MVC/src/main/java/com/rbac2/unified/api/shared/error/ApiExceptionHandler.java#L94-L121)覆盖管理操作与身份服务。[WebFlux 异常处理器](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/shared/error/ApiExceptionHandler.java#L46-L71)处理鉴权查询中的认证失败、输入或协议错误及服务端异常。

| HTTP | 业务错误码 | 触发条件与结果 |
| ---: | --- | --- |
| 400 | `INVALID_INPUT` | 必填项缺失、参数格式错误或业务输入不合法。 |
| 401 | `UNAUTHENTICATED` | 登录凭据不正确或会话已过期、已注销。需要令牌的请求未提供有效令牌时也在此处终止。 |
| 403 | `FORBIDDEN` | MVC 已确认身份，但用户无权执行目标操作或超出管理范围。 |
| 404 | `NOT_FOUND` | 指定的业务资源不存在，或按应用限定查询时未找到目标资源。 |
| 409 | `CONFLICT` | 例如同应用内接口标识重复，或新的父角色关系使继承图出现环。 |
| 409 | `CONSTRAINT_VIOLATION` | 候选授权违反启用的约束。响应带有违规项，事务回滚。 |
| 500 | `INTERNAL_ERROR` | 内部异常，例如持久化资料的完整性校验失败。响应不含内部堆栈。 |
| 503 | `IDENTITY_SERVICE_UNAVAILABLE` | 外部日志读写遇到已识别的存储不可用或瞬时访问异常。 |

请求方法或请求内容类型不受支持时，协议错误处理器分别返回 405 或 415，业务错误码均为 `INVALID_INPUT`。详见 [MVC 协议错误处理](../rbac2-MVC/src/main/java/com/rbac2/unified/api/shared/error/ApiExceptionHandler.java#L45-L50)与 [WebFlux 协议错误处理](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/shared/error/ApiExceptionHandler.java#L54-L62)。

**鉴权查询的否定结果与操作被拒绝要分开处理。** 用户持有效会话查询格式合法但未登记的接口标识时，服务器返回 HTTP 200 和 `allowed=false`。若相同的否定判断发生在管理操作的权限拦截器中，服务器会返回 403，目标用例不执行。

## 8. 领域模型与状态机图

### 8.1 统一领域模型与仓储

权限中心保存直接分配关系。每次计算授权时，系统沿当前有效的角色继承关系展开，再按应用筛选权限。同一角色可以获得多个应用的权限，每次登录建立的会话只对应一个应用。

[![图 8-1　DDD 与满血模型的核心领域对象](design/domain/overview.png)](design/domain/overview.png)

*图 8-1　DDD 与满血模型的核心领域对象。箭头指向被引用的对象，图中省略操作参数。日志保存操作时的快照*　[矢量图](design/domain/overview.svg)

| 对象 | 关系与业务职责 |
| --- | --- |
| `Department`、`DepartmentTree`、`User` | 部门组成一棵树，每个用户属于一个部门。管理者所在部门及其子树决定用户管理范围。该范围限制操作对象，系统仍按全体用户统计角色名额。 |
| `User`、`Role`、`RoleHierarchy` | 用户与角色多对多。一个角色可继承多个父角色。角色关系必须无环，同一祖先可经多条路径到达。 |
| `BusinessApplication`、`Permission`、`Api` | 权限和 API 分别属于一个应用。权限分菜单与按钮，按钮可独立存在，也可挂到同应用的菜单。权限与 API 在同一应用内多对多。 |
| `AuthorizationRule`、`ConstraintPolicy` | 规则指明约束用户与角色（UR）还是角色与权限（RP），并保存类型、成员及适用的上限。策略负责校验配置并找出违规的持有人。 |
| `LoginSession`、`AuditLog` | 会话把用户与目标应用绑定。外部日志记录操作发生时的身份快照，后续角色调整不会改写历史记录。 |

图中带下划线的 [`AuditLog.create`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/AuditLog.java#L28) 是静态工厂方法，调用它即可创建日志对象。角色用父角色集合表达多父继承，`RoleHierarchy` 负责展开路径。接口持有相关权限的标识，`Api.allows` 根据应用和有效权限作出判断。下图把同一批对象与存取它们的仓储对应起来。

[![图 8-2　九个聚合根及其仓储](design/domain/repositories.png)](design/domain/repositories.png)

*图 8-2　九个聚合根及其仓储。虚线三角指向仓储接口。两种 MVC 设计分别声明各自的同名接口与适配器*　[矢量图](design/domain/repositories.svg)

以角色为例。[`RoleRepository`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/repository/RoleRepository.java) 以角色为存取单位，[JPA 适配器](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/JpaRoleRepositoryAdapter.java)同步角色、父角色和直接权限三组记录。[日志适配器](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/MongoAuditLogRepositoryAdapter.java)将操作快照写入 MongoDB。WebFlux 仅读取鉴权所需的信息，例如权限通过 [`PermissionCatalogGateway`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/gateway/PermissionCatalogGateway.java) 取得。

#### 状态机的读法

用户、角色、接入应用、权限和约束共用 [`ResourceStatus`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/common/ResourceStatus.java#L4-L7)。新建成功后为 `ACTIVE`，停用后为 `DISABLED`。数据库按[枚举名称](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/entity/UserEntity.java#L47-L50)保存，无独立的数字状态码。初始黑点表示对象创建成功。左侧箭头表示停用，右侧箭头表示启用。方括号内的 `targetDisabled` 与 `targetActive` 表示请求的目标状态，其他条件须同时满足。图中列出改变状态的迁移，省略重复提交相同状态的请求。校验失败时保留原状态。

### 8.2 User 用户状态机图

[![User 用户状态机图](design/state/user.png)](design/state/user.png)

`inScope` 表示目标用户在管理者所在部门或其下级部门内。`urValid` 表示变更后的有效角色满足全部启用的 UR 规则，包括基数、互斥和共现。

[启停用户](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L233)先检查管理范围。停用账号后保留直接角色，用户原先占用的角色名额随之释放。若另一人已占用最后一个名额，重新启用会失败，原有角色分配仍保留。对应 USR-06、UR-01。　[矢量图](design/state/user.svg)

### 8.3 Role 角色状态机图

[![Role 角色状态机图](design/state/role.png)](design/state/role.png)

`urValid` 表示用户的有效角色满足 UR 约束，`rpValid` 表示角色的权限配置和有效权限满足菜单归属及 RP 约束。

[启停角色](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Role.java#L113-L129)同时影响持有该角色的用户和继承它的下级角色。停用可能使用户失去共现要求的前置角色，启用可能使下级角色同时拥有两项互斥权限，两种情况都要拒绝。对应 ROL-07、CST-09。　[矢量图](design/state/role.svg)

### 8.4 BusinessApplication 应用状态机图

[![BusinessApplication 应用状态机图](design/state/app.png)](design/state/app.png)

应用通过 [`register`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/BusinessApplication.java#L39-L40) 登记。`rpValid` 表示按新的应用状态重算角色权限后，菜单归属和 RP 约束仍然成立。

[停用应用](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/BusinessApplication.java#L67)会使所属权限失效，用户、角色、权限配置及会话记录均保留。若另一应用的有效权限依赖其中一项权限，停用会破坏 RP 共现关系。此时事务回滚，应用保持启用。对应 APP-04、RP-03。　[矢量图](design/state/app.svg)

### 8.5 Permission 权限状态机图

[![Permission 权限状态机图](design/state/permission.png)](design/state/permission.png)

`inApp` 要求权限属于请求指定的应用，由[目录服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/PermissionCatalogService.java#L33-L37)在装配权限时确认。`rpValid` 表示变更后各角色仍满足菜单归属和 RP 约束。

[启停权限](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Permission.java#L203-L217)要复核角色的权限集合。停用菜单只改变菜单自身的状态。菜单恢复后，仍被停用的按钮继续失效，其他按钮按现有授权重新判断。对应 PER-05、CST-09。　[矢量图](design/state/permission.svg)

### 8.6 AuthorizationRule 约束状态机图

[![AuthorizationRule 约束状态机图](design/state/constraint.png)](design/state/constraint.png)

`assignmentsValid` 表示现有授权满足待启用的规则。创建新规则时同样要通过[配置与存量授权检查](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationRule.java#L149-L164)。

[启用规则](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationRule.java#L168-L186)时若存在冲突，规则保持停用。停用规则不会撤销已有授权。编辑已停用的规则时，仍要核对成员并检查共现关系是否成环。对应 CST-03、CST-04。　[矢量图](design/state/constraint.svg)

### 8.7 删除条件与会话有效期

删除会移除记录，模型没有 `DELETED` 状态。五类资源的删除条件各不相同。

| 资源 | 允许删除的条件及后续处理 |
| --- | --- |
| [用户](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L225) | 已解除全部直接角色，包括停用角色。删除前清除此用户在所有应用的会话，保留历史日志。 |
| [角色](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Role.java#L132) | 没有用户直接持有，没有父子角色关系，也没有 UR 规则引用。删除直接授权关系，保留权限本身。 |
| [接入应用](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/BusinessApplication.java#L88) | 应用下已无权限和 API。删除时清理该应用的会话。 |
| [权限](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Permission.java#L220) | 已解除角色、API、规则及下级按钮关联。 |
| [约束](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationRule.java#L132) | 先停用再删除。停用规则仍可引用角色或权限，因此仍会阻止被引用对象删除。 |

部门和 API 没有启停字段。[部门](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L71-L81)须满足非根、无下级、无直属用户三个条件才可删除。[API](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Api.java#L139)须先解除全部权限关联。

会话是否可用由[到期时间、注销情况、用户及应用状态](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/LoginSession.java#L54-L72)共同决定。当前时间等于到期时间即失效。停用用户或应用期间，原会话不能使用，恢复后仍存在且未过期的会话可继续使用。退出登录会删除本次会话。单独撤销登录权限会阻止再次登录，已有会话的每项操作仍按当前权限判断。日志中的成功与失败记录的是操作结果。这些情况均无独立的资源状态枚举。

## 9. 同一用例的三套架构对比

### 9.1 用例与职责分工

三个用例分别涉及权限判断、关系变更和会话创建。每组采用同一份输入，对照结构化、DDD 和满血模型（FullPower）三套 MVC 实现。点击表中的实现可跳转到对应的图和源码。

| 用例 | 结构化 MVC | DDD MVC | FullPower MVC |
| --- | --- | --- | --- |
| [单个接口鉴权](#92-单个接口鉴权) | [`StructuredGrants` 查找匹配权限](#921-结构化-mvc) | [应用服务取数，`User` 和 `Api` 判断](#922-ddd-mvc) | [目录服务取数，`User` 和 `Api` 判断](#923-fullpower-mvc) |
| [修改角色](#93-修改角色) | [服务逐条增删关系](#931-结构化-mvc) | [`Role` 配置关系，应用服务保存并复核](#932-ddd-mvc) | [`Role` 取数、保存并发起复核](#933-fullpower-mvc) |
| [登录与会话签发](#94-登录与会话签发) | [服务创建并保存会话](#941-结构化-mvc) | [`User` 创建会话，应用服务保存](#942-ddd-mvc) | [`User` 创建并保存会话](#943-fullpower-mvc) |

**读图说明**　每张简化顺序图只画示例成功时的关键调用，编号沿用紧随其后的完整顺序图。例如图 9-1 从第 1 步跳到第 10 步，中间取得用户和应用的过程见完整图第 2～9 步。`opt` 表示条件成立才执行，`alt` 表示分支选择，`loop` 表示重复执行。点击图片可放大查看。

每个用例的 DDD 和 FullPower 小节都先给出简化领域类图，再展示模块原图。简图保留本次调用涉及的主要类型，原图还展示其他操作、仓储及适配器。带角色名的实线表示对象持有的引用，虚线开放箭头表示使用关系，虚线空心三角指向所实现的接口。方法名下划线表示静态方法。

WebFlux 提供[四项鉴权查询](#32-按入口和路径分流)。[第 9.5 节](#95-webflux-的函数式设计)沿用第 9.2 节的鉴权数据，说明 WebFlux 如何用函数组合完成同一项判断。

### 9.2 单个接口鉴权

[`GET /auth/api-permissions/{operationId}`](03-api/RBAC2-双工程.openapi.yaml#L249-L254) · [`PermissionCheckUseCase.getApiAuthority`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/PermissionCheckUseCase.java#L18-L19) · [三页顺序图源文件](ProjectMarkdown/auth/sequence/07-getApiAuthority.drawio)

**输入与输出**　调用者只传接口标识 `operationId`。用户编号和应用编码取自当前会话。用例返回 `boolean`，[控制器](../rbac2-MVC/src/main/java/com/rbac2/unified/api/auth/PermissionCheckController.java#L49-L58)将接口标识和判断结果放入响应。

**示例**　沿用 [`AccessBusinessTest.apiDecision` 的测试数据](../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L111-L147)，假定当前身份是课程应用的用户 8，鉴权缓存未命中。用户有编辑权限，缺少删除权限，能否调用 `editCourse`？

| 判断依据 | 本例数据 |
| --- | --- |
| 用户从哪些角色取得权限 | [用户 8 直接持有教师角色 3](../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L157-L159)，该角色没有父角色 |
| 用户在课程应用中有哪些有效权限 | 查看 21、编辑 22。账号、应用、角色和权限均启用 |
| `editCourse` 关联哪些权限 | 编辑 22、删除 23。示例中的三项权限都没有上级菜单 |

只要用户持有接口关联的任一有效权限即可调用。本例中两组权限的交集是 `{22}`，预期返回 HTTP 200、`allowed=true`。以下对照三套实现怎样找到这项权限。

#### 9.2.1 结构化 MVC

[![图 9-1　结构化 MVC 单个接口鉴权 · 简化顺序图](design/sequence/getApiAuthority-structured-simple.drawio.png)](design/sequence/getApiAuthority-structured-simple.drawio.png)

**先查接口需要哪些权限，再逐项核对用户的授权。** 简图中，第 12 步得到的是接口关联的两个编号，第 13 步才取得这两项权限的资料。第 14 步开始检查用户能否通过自己的角色获得其中一项。[结构化业务规则](ProjectMarkdown/auth/README.md#L214-L234)

[![图 9-1　结构化 MVC 单个接口鉴权顺序图](design/sequence/getApiAuthority-structured.drawio.png)](design/sequence/getApiAuthority-structured.drawio.png)

*图 9-1　从接口的关联权限中查找用户持有的任意一项*

- **第 1～6 步，确定用户。** [`StructuredPermissionCheckService.getApiAuthority`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredPermissionCheckService.java#L62-L76) 调用 `currentUser()`，从当前身份取出用户编号 8，查询账号，按资料重新计算签名并与存储值核对。
- **第 7～9 步，确定应用。** `currentApplication()` 按会话中的应用编码查出课程应用。后续查询同时使用应用编号和 `editCourse`，其他应用的同名接口不会参与判断。
- **第 10～13 步，取得候选权限。** [`StructuredGrants.canAccessApi`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L86-L92) 在第 11 步查找接口，第 12 步读出关联编号 `{22, 23}`，第 13 步按编号读取权限。若接口未登记，第 11 步就返回 `false`。若接口已登记但没有关联权限，第 12 步得到空集合，到此结束。
- **第 14～17 步，排除不可用的权限。** [`hasAny`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L94-L115) 检查账号和应用是否启用，只保留属于当前应用且已启用的候选项。第 16 步核验用户的直接角色集合，得到 `{3}`。22、23 都没有上级菜单，跳过第 17 步的菜单查询。
- **第 18～19 步，读取角色授权。** [`loadRoleHierarchy`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L132-L153) 从直接角色沿父角色向上读取，遇到停用角色就停止沿该路径继承。[`verifiedGrants`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L318-L327) 核验每个角色的完整直接权限集合。即使接口只关心 22、23，核验教师角色的签名仍要用 `{21, 22}`。
- **第 20～21 步，判断是否命中。** [`activeRoles` 和 `held`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L119-L130) 每次只从一个直接角色出发。教师角色授予了 22，[`menuAvailable`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L156-L165) 发现 22 无上级菜单，返回 `true`。如果按钮有上级菜单，还需从同一个直接角色及其有效祖先中取得该菜单，不能从另一个直接角色补足。

#### 9.2.2 DDD MVC

[![图 9-2　DDD MVC 单个接口鉴权 · 简化领域类图](design/domain/auth-check-ddd-simple.drawio.png)](design/domain/auth-check-ddd-simple.drawio.png)

**简化领域类图**　`User` 知道自己持有哪些角色，`Api` 知道自己关联哪些权限。`DddPermissionCheckApplicationService` 先向用户取得有效权限集合，再把集合交给接口判断。`User` 和 `Api` 无须相互引用。

[![图 9-2　DDD MVC 单个接口鉴权 · 领域类图原图](design/domain/auth-check-ddd.drawio.png)](design/domain/auth-check-ddd.drawio.png)

**领域类图原图**　沿 `apis` 找到 `ApiRepository`，再看 `Api` 的权限关联。[仓储适配器恢复接口对象时](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaApiRepositoryAdapter.java#L67-L81)会一起读取关联编号。因此完整顺序图中只画一次接口查询，应用服务收到的 `Api` 已经带有 `{22, 23}`。[DDD 业务规则](ProjectMarkdown/auth/README.md#L419-L434)

[![图 9-2　DDD MVC 单个接口鉴权 · 简化顺序图](design/sequence/getApiAuthority-ddd-simple.drawio.png)](design/sequence/getApiAuthority-ddd-simple.drawio.png)

**读简图**　第 8 步取回接口，第 13、16 步计算用户的有效权限。第 17 步的箭头从应用服务指向 `api: Api`，最终的交集判断由接口完成。

[![图 9-2　DDD MVC 单个接口鉴权顺序图](design/sequence/getApiAuthority-ddd.drawio.png)](design/sequence/getApiAuthority-ddd.drawio.png)

*图 9-2　用户计算有效权限，接口判断集合是否相交*

- **第 1～8 步，取得身份和目标接口。** [`DddPermissionCheckApplicationService.getApiAuthority`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L84-L108) 分别用当前身份中的用户编号和应用编码查询用户、应用。任一对象已不存在，按身份失效处理。第 8 步在课程应用中查找 `editCourse`。找不到接口就返回 `false`，也就无须读取角色。
- **第 9～12 步，准备两组数据。** 应用服务读取全部角色，构造 `RoleHierarchy`，供后续沿父角色查找权限。`applicationPermissions(app)` 只查询课程应用下的权限，再调用 `PermissionCatalog.forApplications` 建立目录。这里要能查到用户可能获得的权限，范围包括未关联到 `editCourse` 的查看权限 21。
- **第 13～16 步，计算用户拥有什么。** [`User.effectivePermissions`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L114-L122) 在账号或应用停用时返回空集。二者均启用时，[`RoleHierarchy.effectivePermissions`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/RoleHierarchy.java#L71-L88) 从每个直接角色分别展开有效祖先，交给 [`PermissionCatalog.filterActivePermissions`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/PermissionCatalog.java#L52-L67) 检查权限和上级菜单。各组过滤后再合并，用户最终得到课程应用的 `{21, 22}`。
- **第 17 步，判断接口是否允许调用。** [`Api.allows`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Api.java#L124-L126) 先核对应用编号，再判断自身的 `{22, 23}` 与传入的 `{21, 22}` 是否相交。两边都有 22，因此返回 `true`。如果接口存在但关联集合为空，这一步返回 `false`。

#### 9.2.3 FullPower MVC

[![图 9-3　FullPower MVC 单个接口鉴权 · 简化领域类图](design/domain/auth-check-fullpower-simple.drawio.png)](design/domain/auth-check-fullpower-simple.drawio.png)

**简化领域类图**　对照图 9-2 所在小节的 DDD 类图，连接 `ApiRepository`、`User` 和 `Api` 的对象换成了 `PermissionCheckCatalogService`。应用服务把查询交给目录服务，`User` 和 `Api` 仍然只使用传入的数据作判断。

[![图 9-3　FullPower MVC 单个接口鉴权 · 领域类图原图](design/domain/auth-check-fullpower.drawio.png)](design/domain/auth-check-fullpower.drawio.png)

**领域类图原图**　图中有两个名称带 `Catalog` 的类型。`PermissionCheckCatalogService` 使用当前身份和仓储组织查询。`PermissionCatalog` 保存已读入的权限及应用状态，供角色层级筛选权限。前者决定查什么，后者决定查到的权限能否生效。[FullPower 业务规则](ProjectMarkdown/auth/README.md#L604-L619)

[![图 9-3　FullPower MVC 单个接口鉴权 · 简化顺序图](design/sequence/getApiAuthority-fullpower-simple.drawio.png)](design/sequence/getApiAuthority-fullpower-simple.drawio.png)

**读简图**　从第 2 步开始沿 `catalog` 的执行条向下看。第 9 步查接口、第 14 步请用户计算权限、第 18 步请接口判断是否允许访问，三次调用都由目录服务发起。

[![图 9-3　FullPower MVC 单个接口鉴权顺序图](design/sequence/getApiAuthority-fullpower.drawio.png)](design/sequence/getApiAuthority-fullpower.drawio.png)

*图 9-3　目录服务组织查询，用户计算有效权限，接口判断是否允许访问*

- **第 1～8 步，转交查询。** [`FullPowerPermissionCheckApplicationService.getApiAuthority`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L40-L42) 将 `operationId` 交给 [`PermissionCheckCatalogService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/PermissionCheckCatalogService.java#L77-L101)。目录服务依次取得用户 8 和本次会话所属的课程应用。
- **第 9～13 步，查接口并准备授权数据。** 目录服务按应用编号和接口标识读取 `Api`。若查不到，直接返回 `false`。找到接口后再读取角色和课程应用的权限，分别构造 `RoleHierarchy` 和 `PermissionCatalog`。原图中第 13 步的 `forApplications` 是创建权限目录的静态方法。
- **第 14～17 步，计算有效权限。** [`User.effectivePermissions`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L118-L126) 先检查用户和应用状态，再调用 [`RoleHierarchy.effectivePermissions`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/RoleHierarchy.java#L71-L88)。教师角色只有直接授予的 21、22，过滤后的结果仍为 `{21, 22}`。这里的角色层级和权限目录都由第 14 步传入。
- **第 18 步，返回结果。** 目录服务把应用编号和有效权限传给 [`Api.allows`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Api.java#L133-L136)。接口确认属于课程应用，且关联的 22 已生效，返回 `true`。应用服务将这个布尔值原样返回。

**换一个接口，判断会在哪一步结束？**

| 接口标识 | 条件 | 结构化 MVC | DDD MVC | FullPower MVC |
| --- | --- | --- | --- | --- |
| `editCourse` | 命中 22 | 第 21 步通过 | 第 17 步通过 | 第 18 步通过 |
| `deleteCourse` | 只关联 23，用户未持有 | 第 20 步后找不到匹配项，跳过第 21 步 | 第 17 步无交集 | 第 18 步无交集 |
| `exportCourses` | 接口已登记，关联集合为空 | 第 12 步结束 | 第 17 步无交集 | 第 18 步无交集 |
| `unknown` | 应用中未登记该接口 | 第 11 步结束 | 第 8 步结束 | 第 9 步结束 |

持有效会话发起上述查询，响应均为 HTTP 200，后三项的 `allowed` 为 `false`。失效令牌在认证阶段返回 401。实际执行受保护操作时，[权限拦截器](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/ApiPermissionInterceptor.java#L17-L25)遇到否定结果会返回 403。

**验证与追踪**　CHK-03、CHK-04、QUA-02 · [MVC 单项鉴权与列表一致](../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L64-L72) · [IT-15 多权限关联](test/backend-test-cases.md#it-15) · [结构化类图](design/classes/structured.svg) · [领域类图源文件，第 3、4 页](ProjectMarkdown/auth/auth-domain.drawio)

### 9.3 修改角色

[`PUT /api/v1/roles/{roleId}`](03-api/RBAC2-双工程.openapi.yaml#L1248-L1254) · [`RoleUseCase.updateRole`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/role/RoleUseCase.java#L22-L23) · [三页顺序图源文件](ProjectMarkdown/role/sequence/04-updateRole.drawio)

**输入与输出**　路径中的 `roleId` 指定要修改的角色。[`ConfigureRoleCommand`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/role/command/ConfigureRoleCommand.java#L5-L10) 提供名称、描述、父角色编号和直接权限编号。两组编号表示修改后的完整配置，传空集合表示清空该组关系。成功后返回 `RoleResult`，其中列出直接父角色和直接权限，角色编号与状态保持不变。

**示例**　“课程编辑”直接拥有编辑按钮，按钮所属的课程菜单只从父角色“课程查看”继承。管理员要解除继承并保留编辑能力。假定名称、描述不变，其他约束均满足。两次尝试都从同一份原配置开始。

| 配置 | 直接父角色 | 直接权限 | 课程菜单的来源 | 结果 |
| --- | --- | --- | --- | --- |
| 修改前 | 课程查看 | 编辑按钮 | 从“课程查看”继承 | 配置合法 |
| 方案 A，解除继承 | 无 | 编辑按钮 | 无 | HTTP 409，`CONFLICT`，原配置保留 |
| 方案 B，解除继承并补授菜单 | 无 | 课程菜单、编辑按钮 | “课程编辑”直接获得 | 修改成功 |

简图沿方案 B 展开。阅读完整图时，可对照方案 A 找出菜单检查在哪一步阻止了本次修改。

#### 9.3.1 结构化 MVC

[![图 9-4　结构化 MVC 修改角色 · 简化顺序图](design/sequence/updateRole-structured-simple.drawio.png)](design/sequence/updateRole-structured-simple.drawio.png)

**读简图**　`StructuredRoleService` 同时掌握新旧两组关系。第 16 步删除“课程编辑”与“课程查看”的继承关系，第 19 步补一条菜单授权。原来的编辑按钮继续保留。[结构化业务规则](ProjectMarkdown/role/README.md#L121-L144)

[![图 9-4　结构化 MVC 修改角色顺序图](design/sequence/updateRole-structured.drawio.png)](design/sequence/updateRole-structured.drawio.png)

*图 9-4　服务比较新旧集合，分别维护继承关系和直接权限*

- **第 1～7 步，检查提交内容。** [`updateRole`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L88-L92) 按编号查找原角色，查不到就返回 `NOT_FOUND`。进入 [`save`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L123-L134) 后，服务去掉名称首尾空白，排除角色自身再查重，随后检查父角色和直接权限是否存在。两个方案都保留原名，查到“课程编辑”自身可以继续。
- **第 8～13 步，取得变更前的配置。** [`result(role)`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L170-L180) 分别查询原父角色和原直接权限，并核对权限集合签名。这里读到的直接权限只有编辑按钮。菜单来自父角色，没有对应的直接授权记录。
- **第 14～20 步，按差异写入。** [服务保存基本资料并检查自继承](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L135-L147)，然后分别比较两组编号。两个方案都执行第 16 步。没有新增父角色，也没有撤销编辑按钮，所以第 17、18 步的循环均为空。只有方案 B 执行第 19 步。第 20 步按新的直接权限集合重新计算签名。
- **第 21～25 步，复核并返回。** [`StructuredConstraints.validateRoleChange`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraints.java#L63-L68) 先检查角色与权限（RP），再检查用户与角色（UR）。第 22 步 [`rolePermissionViolations`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraints.java#L81-L92) 会先调用 [`validateRoleConfiguration`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L335-L349)。方案 A 已找不到课程菜单，立即抛出 `CONFLICT`，事务回滚。方案 B 继续执行第 23、24 步，确认没有违规后，第 25 步组装结果。

#### 9.3.2 DDD MVC

[![图 9-5　DDD MVC 修改角色 · 简化领域类图](design/domain/role-ddd-simple.drawio.png)](design/domain/role-ddd-simple.drawio.png)

**简化领域类图**　`Role` 保存自己的直接父角色和直接权限。它需要 `RoleHierarchy` 检查继承关系，需要 `PermissionCatalog` 确认权限存在。`DddRoleApplicationService` 持有 `RoleRepository` 和 `AuthorizationConstraints`，负责把一次角色修改放回整个授权关系中检查。

[![图 9-5　DDD MVC 修改角色 · 领域类图原图](design/domain/role-ddd.drawio.png)](design/domain/role-ddd.drawio.png)

**领域类图原图**　从 `RoleRepository` 沿实现关系找到 `JpaRoleRepositoryAdapter`。应用服务调用一次 [`save(role)`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaRoleRepositoryAdapter.java#L85-L105)，适配器内部仍会[比较新旧关系，逐项增删](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaRoleRepositoryAdapter.java#L121-L133)。这解释了为什么结构化图的第 16～19 步在 DDD 顺序图里合成一次仓储调用。[DDD 业务规则](ProjectMarkdown/role/README.md#L272-L287)

[![图 9-5　DDD MVC 修改角色 · 简化顺序图](design/sequence/updateRole-ddd-simple.drawio.png)](design/sequence/updateRole-ddd-simple.drawio.png)

**读简图**　第 8、12 步的箭头指向 `role: Role`，修改的是角色自身的两组配置。第 15、20 步的箭头从应用服务发出，先保存，再用更新后的关系复核。

[![图 9-5　DDD MVC 修改角色顺序图](design/sequence/updateRole-ddd.drawio.png)](design/sequence/updateRole-ddd.drawio.png)

*图 9-5　角色维护自身配置，应用服务保存角色并组织全局校验*

- **第 1～7 步，加载角色并准备原有层级。** [`DddRoleApplicationService.updateRole`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L83-L90) 取得“课程编辑”，调用 `updateBasicInfo` 修改名称和描述。[`configureAndSave`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L130-L140) 排除自身后查重，再读取所有角色构建角色层级。这次读取用于判断新父角色是否合法。
- **第 8～10 步，替换父角色。** [`Role.configureParents`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Role.java#L64-L69) 调用 [`validateInheritance`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/RoleHierarchy.java#L61-L69)，逐个检查父角色是否存在、是否会出现自继承或间接成环。本例传入空集合，第 10 步循环不执行，原父角色集合被清空。
- **第 11～13 步，替换直接权限。** 应用服务加载权限目录，[`Role.configurePermissions`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Role.java#L59-L63) 调用 `ensureAllExist` 检查提交的编号。方案 A 的编辑按钮确实存在，所以这一步也能通过。菜单能否从父角色取得，要结合修改后的角色层级判断。
- **第 14～19 步，保存并重新读取角色。** [`saveRole`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L142-L150) 先保存角色，再取得授权规则。只有第 17 步找到适用的 UR 规则，第 18 步才读取全部用户。第 19 步重新查询所有角色，此时“课程编辑”已失去原来的父角色。若仍按第 7 步的旧关系检查，就会误以为可以继承课程菜单。
- **第 20～23 步，检查菜单来源。** [`AuthorizationConstraints.requireValid`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/AuthorizationConstraints.java#L80-L86) 校验规则配置，再调用 [`RoleHierarchy.validateMenus`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/RoleHierarchy.java#L90-L97)。它逐个角色合并自身和全部祖先的配置，包括暂时停用的角色。方案 A 只剩编辑按钮，[`ensureMenusIncluded`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/PermissionCatalog.java#L42-L50) 抛出 `CONFLICT`，刚才的写入一并回滚。
- **第 24～27 步，检查规则并返回。** 方案 B 的按钮和菜单都由“课程编辑”直接取得。菜单检查通过后，[约束服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/AuthorizationConstraints.java#L87-L103)检查 UR、RP 规则并汇总违规项。没有违规时，应用服务调用 `toResult(saved)` 返回新配置。

#### 9.3.3 FullPower MVC

[![图 9-6　FullPower MVC 修改角色 · 简化领域类图](design/domain/role-fullpower-simple.drawio.png)](design/domain/role-fullpower-simple.drawio.png)

**简化领域类图**　`Role` 通过 `RoleDependencies` 取得角色仓储和约束服务。对照 DDD 简图，原来由应用服务调用的 `save` 和 `requireValid`，现在由 `Role` 在一次 `update` 中先后调用。

[![图 9-6　FullPower MVC 修改角色 · 领域类图原图](design/domain/role-fullpower.drawio.png)](design/domain/role-fullpower.drawio.png)

**领域类图原图**　沿 `catalog` 找到 `RoleCatalogService`。它负责加载角色并装配[`RoleDependencies`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/RoleDependencies.java#L10-L18)，其中还包括读取权限目录、规则和用户所需的接口。`Role` 取得这些协作者后，可以自己决定何时查询和保存。[FullPower 业务规则](ProjectMarkdown/role/README.md#L396-L411)

[![图 9-6　FullPower MVC 修改角色 · 简化顺序图](design/sequence/updateRole-fullpower-simple.drawio.png)](design/sequence/updateRole-fullpower-simple.drawio.png)

**读简图**　第 2 步由应用服务请目录服务加载角色。第 5 步开始，沿 `role: Role` 的执行条可以看到第 17 步保存、第 22 步复核。第 29 步回到应用服务，由它调用目录服务转换结果。

[![图 9-6　FullPower MVC 修改角色顺序图](design/sequence/updateRole-fullpower.drawio.png)](design/sequence/updateRole-fullpower.drawio.png)

*图 9-6　角色主动取得校验数据，保存自身并复核变更后的授权*

- **第 1～4 步，取得可以执行修改的角色。** [`FullPowerRoleApplicationService.updateRole`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/FullPowerRoleApplicationService.java#L45-L52) 调用 [`RoleCatalogService.load`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/RoleCatalogService.java#L45-L50)。目录服务查出“课程编辑”，再调用 [`attach(dependencies)`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Role.java#L26-L33)。到这里，角色的原配置尚未变化。
- **第 5～9 步，角色开始处理修改。** [`Role.update`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Role.java#L95-L110) 更新名称和描述，再调用自身的 `configureAndSave`。第 8 步角色通过仓储查询同名角色并排除自己，第 9 步取得角色层级。对应 DDD 图第 6、7 步，查询的发起者已从应用服务换成角色。
- **第 10～15 步，替换两组关系。** [`configureParents` 和 `configurePermissions`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Role.java#L71-L81) 分别检查继承关系与权限引用。清空父角色时跳过第 12 步。第 13 步由角色取得权限目录，随后把直接权限换成方案 A 的单个按钮或方案 B 的菜单和按钮。
- **第 16～21 步，角色主动保存。** [`Role.saveAndValidate`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Role.java#L121-L129) 在第 17 步调用 `dependencies.roles().save(this)`，并为仓储返回的角色装配依赖。之后读取规则，按需加载用户，再查询更新后的角色图。保存和后续校验都在应用服务开启的同一事务内。
- **第 22～29 步，复核授权并转换结果。** 角色发起 [`requireValid`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L80-L103)。方案 A 在第 25 步[检查菜单归属](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/RoleHierarchy.java#L90-L97)时失败，触发[配置冲突](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/PermissionCatalog.java#L42-L50)。方案 B 继续检查 UR 和 RP 规则，校验通过后 `Role.update` 才返回。第 29 步由 [`RoleCatalogService.toResult`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/RoleCatalogService.java#L86-L90) 返回角色资料、直接父角色和直接权限。

**为什么保存后还要检查？**　一个角色可能同时是其他角色的父角色。即使被修改的角色没有按钮，撤掉它的菜单也可能让下级角色的按钮失去菜单。三套实现都要检查修改后的完整配置。下表中的步骤号对应各自的完整顺序图。

| 检查点 | 结构化 MVC | DDD MVC | FullPower MVC |
| --- | --- | --- | --- |
| 谁发起关系写入 | 第 16～19 步，服务按差异增删 | 第 15 步，应用服务保存角色 | 第 17 步，角色保存自身 |
| 方案 A 在何处失败 | 第 22 步检查角色配置 | 第 23 步校验菜单 | 第 25 步校验菜单 |
| 菜单完整，但违反了授权规则 | 第 24 步汇总处理 | 第 26 步汇总处理 | 第 28 步汇总处理 |

缺少所属菜单属于 `CONFLICT`，即使没有启用任何授权规则也会被拒绝。违反互斥、共现等授权规则时才返回图中的 `CONSTRAINT_VIOLATION`。两种失败都会撤销本次修改。

**验证与追踪**　ROL-02～ROL-05、ROL-07、CST-09 · [领域类图源文件](ProjectMarkdown/role/role-domain.drawio)

- 菜单来源与配置完整性　[继承菜单与跨角色授权](../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L127-L158) · [新建角色时拒绝孤立按钮](../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L19-L33) · [撤去祖先菜单失败，补授后成功](../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L277-L301)
- 修改失败后的数据核对　[继承成环时保留原配置](../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L29-L42) · [继承引入用户互斥时回滚](../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L765-L791)
- 集群验证　[IT-10 角色继承中的互斥和共现](test/backend-test-cases.md#it-10) · [IT-12 角色所持权限的互斥和共现](test/backend-test-cases.md#it-12)

### 9.4 登录与会话签发

[`POST /auth/login`](03-api/RBAC2-双工程.openapi.yaml#L43-L48) · [`SessionUseCase.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/SessionUseCase.java#L10-L11) · [三页顺序图源文件](ProjectMarkdown/auth/sequence/01-login.drawio)

**输入与输出**　请求中的 `systems` 只能包含一个应用编码。通过校验后，[`SessionController.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/api/auth/SessionController.java#L24-L33) 将请求转为 [`LoginCommand`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/command/LoginCommand.java#L3-L8)，其中包括用户名、密码和目标应用编码。成功时返回 [`LoginResult`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/result/LoginResult.java#L3-L8)，包含访问令牌、令牌类型 `Bearer` 和有效秒数。

**示例**　某教师的账号已启用，密码正确。课程应用和权限中心也都已启用，教师只获得了课程应用的 `application:login`。同一个账号登录课程应用应当成功，改为登录权限中心应当返回 403。两次请求只改变目标应用。

| 需要核对的问题 | 对应的判断 |
| --- | --- |
| 能否确认用户身份 | 账号存在且密码匹配。失败返回 401 |
| 能否登录指定应用 | 账号和目标应用均启用，用户持有该应用有效的 `application:login`。应用不存在或不具备资格时返回 403 |
| 何时可以返回令牌 | 身份和资格检查均通过，签发令牌并成功保存会话。会话记录保存令牌摘要，令牌原文随本次响应返回 |

#### 9.4.1 结构化 MVC

[![图 9-7　结构化 MVC 登录与会话签发 · 简化顺序图](design/sequence/login-structured-simple.drawio.png)](design/sequence/login-structured-simple.drawio.png)

**读简图**　沿 `StructuredSessionService` 的执行条向下看。第 5 步核对密码，第 7 步检查目标应用的登录权。两次判断都通过，才执行第 17、18 步的签发和保存。[结构化业务规则](ProjectMarkdown/auth/README.md#L64-L92)

[![图 9-7　结构化 MVC 登录与会话签发顺序图](design/sequence/login-structured.drawio.png)](design/sequence/login-structured.drawio.png)

*图 9-7　同一个服务完成密码校验、令牌签发和会话写入*

- **第 1～5 步，确认账号和密码。** [`StructuredSessionService.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredSessionService.java#L43-L52) 按用户名查询账号。第 3、4 步重新计算并核对用户资料签名，第 5 步才调用 `PasswordHasher.matches` 比较密码。找不到账号或密码不匹配时都返回 401。
- **第 6～8 步，查找目标应用的登录权限。** [登录服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredSessionService.java#L53-L57) 按编码查询应用，找不到应用时返回 403。找到后，[`StructuredGrants.hasPermission`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L78-L83) 同时按应用编号和 `application:login` 查找权限。把目标换成权限中心，第 8 步查到的就是权限中心自己的登录权限。
- **第 9～16 步，判断教师是否获得该权限。** [`hasAny`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L94-L130) 复用图 9-1 的角色检查，这次候选集合只有一项。第 10、11 步检查应用并取得直接角色。[登录权限必须是独立按钮](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Permission.java#L101-L106)，因此跳过第 12 步。第 13～16 步沿启用的角色路径查找授权。教师只持有课程应用的登录权，改为登录权限中心时检查失败，后面两步都不会执行。
- **第 17～18 步，签发令牌并保存会话。** [服务计算到期时间并调用 `issueToken`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredSessionService.java#L58-L66)，再创建 `SessionEntity`，填入用户编号、应用编号、令牌摘要和到期时间。`SessionJpaRepository.save` 成功后，服务用签发结果中的令牌原文组装响应。

#### 9.4.2 DDD MVC

[![图 9-8　DDD MVC 登录与会话签发 · 简化领域类图](design/domain/auth-session-ddd-simple.drawio.png)](design/domain/auth-session-ddd-simple.drawio.png)

**简化领域类图**　`DddSessionApplicationService` 持有会话仓储。`User` 接收校验密码和签发令牌所需的服务，决定能否创建 `LoginSession`。观察 `sessions` 这条关联，可以看出保存会话的职责仍在应用服务。

[![图 9-8　DDD MVC 登录与会话签发 · 领域类图原图](design/domain/auth-session-ddd.drawio.png)](design/domain/auth-session-ddd.drawio.png)

**领域类图原图**　`User.login` 的返回类型是 `LoginSession`，应用服务的 `login` 返回 `LoginResult`。前者包含刚建立的会话，后者只包含客户端需要的令牌信息。`LoginSession.create` 的下划线表示静态工厂方法，在完整顺序图里对应 `«MetaClass» : LoginSession`。[DDD 业务规则](ProjectMarkdown/auth/README.md#L310-L325)

[![图 9-8　DDD MVC 登录与会话签发 · 简化顺序图](design/sequence/login-ddd-simple.drawio.png)](design/sequence/login-ddd-simple.drawio.png)

**读简图**　第 6 步应用服务把登录请求交给用户。第 16 步 `User` 创建会话并返回。第 17 步的保存箭头从应用服务发出，此时 `User.login` 已执行完毕。

[![图 9-8　DDD MVC 登录与会话签发顺序图](design/sequence/login-ddd.drawio.png)](design/sequence/login-ddd.drawio.png)

*图 9-8　用户判断登录资格并创建会话，应用服务负责保存*

- **第 1～5 步，准备登录数据。** [`DddSessionApplicationService.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddSessionApplicationService.java#L45-L56) 先查询用户。账号不存在时立即返回 401。查到用户后，服务查询目标应用、计算到期时间、构造角色层级并加载权限目录。第 3 步查不到应用时先保留 `null`，让用户先校验密码。
- **第 6～8 步，先核对密码。** [`User.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L147-L157) 接收用户输入的密码、目标应用、角色层级、权限目录、密码校验器、令牌服务和到期时间。第 7 步密码错误，直接返回 401。第 8 步 `canLogin` 才检查目标应用是否存在，缺少应用时拒绝登录。
- **第 9～14 步，按应用筛选后再比较编码。** [`User.hasPermission`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L108-L127) 通过 `effectivePermissions` 检查用户和应用状态。第 13 步[展开有效角色](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/RoleHierarchy.java#L71-L88)并计算权限，用户只保留属于目标应用的权限。第 14 步逐项查出权限编码，命中 `application:login` 即结束。目标是权限中心时，课程应用的同名权限已被筛掉，结果为 403。
- **第 15～16 步，创建会话。** `User` 请求令牌服务按用户编号、目标应用编码和到期时间签发令牌，再通过 [`LoginSession.create`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/LoginSession.java#L31-L36) 创建会话。对象保留令牌摘要和本次签发结果，此时尚未写入数据库。
- **第 17 步，保存后返回。** [应用服务执行 `sessions.save(session)`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddSessionApplicationService.java#L55-L58)。[仓储适配器](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaLoginSessionRepositoryAdapter.java#L31-L41)只把摘要、用户编号、应用编号和到期时间写入会话表。应用服务从刚创建的对象取出原始令牌并返回。

#### 9.4.3 FullPower MVC

[![图 9-9　FullPower MVC 登录与会话签发 · 简化领域类图](design/domain/auth-session-fullpower-simple.drawio.png)](design/domain/auth-session-fullpower-simple.drawio.png)

**简化领域类图**　沿 `User → UserDependencies → LoginSessionRepository` 可以找到保存会话的路径。这里由用户对象决定何时保存。应用服务只需调用 `SessionCatalogService.login`，再将返回的会话转换为响应。

[![图 9-9　FullPower MVC 登录与会话签发 · 领域类图原图](design/domain/auth-session-fullpower.drawio.png)](design/domain/auth-session-fullpower.drawio.png)

**领域类图原图**　目录服务持有两组协作者。[`UserDependencies`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/UserDependencies.java#L12-L21) 供用户核对密码、签发令牌和保存会话。[`LoginSessionDependencies`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/LoginSessionDependencies.java#L5-L8) 只提供会话仓储，供会话在[注销时删除自身](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/LoginSession.java#L66-L71)。这两组依赖分别在完整顺序图的第 4 步和第 20 步装配。[FullPower 业务规则](ProjectMarkdown/auth/README.md#L498-L513)

[![图 9-9　FullPower MVC 登录与会话签发 · 简化顺序图](design/sequence/login-fullpower-simple.drawio.png)](design/sequence/login-fullpower-simple.drawio.png)

**读简图**　第 18 步创建会话，第 19 步保存会话。两条箭头都从 `user: User` 发出。对照图 9-8 的第 17 步，可以看到保存操作移到了 `User.login` 返回之前。

[![图 9-9　FullPower MVC 登录与会话签发顺序图](design/sequence/login-fullpower.drawio.png)](design/sequence/login-fullpower.drawio.png)

*图 9-9　用户在登录方法返回前完成会话保存*

- **第 1～4 步，装配用户。** [`FullPowerSessionApplicationService.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerSessionApplicationService.java#L27-L34) 计算到期时间，将登录命令和到期时间交给 [`SessionCatalogService.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/SessionCatalogService.java#L32-L40)。目录服务按用户名查询账号。查到用户后，第 4 步调用 [`User.attach`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L37-L41) 装配 `UserDependencies`。
- **第 5～8 步，准备登录所需的数据。** 目录服务查询目标应用，读取角色并建立角色层级，加载权限目录。第 8 步调用 `User.login`，传入密码、应用、角色层级、权限目录和到期时间。与图 9-8 的第 6 步相比，密码校验器和令牌服务已在第 4 步装配。
- **第 9～16 步，核验登录资格。** [`User.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L151-L159) 先通过 `dependencies.hasher()` 核对密码，再由 [`canLogin` 和 `hasPermission`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L112-L131) 按目标应用筛选有效权限并匹配登录编码。密码正确但选择权限中心时，用户找不到可用的登录权限，返回 403，流程在签发令牌之前结束。
- **第 17～19 步，用户创建并保存会话。** [用户调用令牌服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L160-L164)签发令牌，用 [`LoginSession.create`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/LoginSession.java#L41-L46) 创建会话，随即调用 `dependencies.sessions().save(session)`。只有保存完成，用户才把会话交还目录服务。
- **第 20 步，装配会话并返回。** 目录服务调用 [`LoginSession.attach`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/LoginSession.java#L25-L29) 为会话装配协作者。该方法返回同一个会话对象，没有再次写入。应用服务读取本次签发结果，生成 `LoginResult`。

**沿会话的创建和保存对照三套实现**

| 实现 | 谁核对密码 | 谁请求签发令牌并创建会话 | 谁调用会话仓储 |
| --- | --- | --- | --- |
| 结构化 MVC | 第 5 步，登录服务 | 第 17 步签发后，登录服务创建 `SessionEntity` | 第 18 步，登录服务 |
| DDD MVC | 第 7 步，`User` 使用传入的校验器 | 第 15、16 步，`User` 请求签发并调用 `LoginSession.create` | 第 17 步，应用服务 |
| FullPower MVC | 第 9 步，`User` 使用已装配的校验器 | 第 17、18 步，`User` 请求签发并调用 `LoginSession.create` | 第 19 步，`User` |

三套实现查询应用的时机不同。结构化服务先校验密码，再查询应用。DDD 和 FullPower 先查询应用，等密码通过后才判断应用是否可用。因此，密码错误且应用已停用时，三套实现都会返回 401，均不签发令牌。

**验证与追踪**　AUT-01～AUT-03 · [失败请求不新增会话](../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L30-L43) · [密码校验优先、同名权限隔离和会话归属](../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L49-L90) · [应用停用与恢复](../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L84-L113) · [IT-05](test/backend-test-cases.md#it-05) · [领域类图源文件，第 1、2 页](ProjectMarkdown/auth/auth-domain.drawio)

### 9.5 WebFlux 的函数式设计

WebFlux 沿用 FullPower 中领域对象与目录服务的职责分工。它[验证已有会话](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/SessionCatalogService.java#L24-L31)，登录签发和角色修改仍由 MVC 处理。以第 9.2 节的 `editCourse` 为例，图 9-3 中的 MVC 目录服务先按标识找出目标接口。WebFlux 则生成用户可调用的接口标识流，再判断其中是否包含 `editCourse`。

| 设计要点 | 本次查询中的调用 |
| --- | --- |
| 函数组合 | [`PermissionCheckCatalogService.allowedOperations`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/PermissionCheckCatalogService.java#L23-L47) 通过 `flatMap` 衔接身份和用户查询。[`User.grants`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L45-L51) 读取角色和权限，算出本次授权结果。目录服务再用 `flatMapMany` 把一次授权结果展开为接口标识流。 |
| 纯函数 | [`Api.allows`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/Api.java#L9-L11) 只核对应用编号和两组权限的交集。给定同一个接口、应用编号与有效权限集合，结果固定。这里命中 22，返回 `true`。仓储读取在这个方法之外完成。 |
| 柯里化与高阶函数 | [`CAN_ACCESS`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L18-L19) 先接收本次授权结果，返回一个 `Predicate<Api>`。[`User.allowedOperations`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L66-L71) 把它交给 `filter` 逐个判断接口，再用 `map` 取出标识、`distinct` 去重。 |

[`FullPowerPermissionCheckApplicationService.getApiAuthority`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L32-L40) 使用 `any(operationId::equals)`，看到 `editCourse` 即可返回 `true`。同一条流用于列表查询时，`collectSortedList()` 收集并排序，得到 `["editCourse", "listCourses"]`。这里提前结束的是标识匹配，[数据适配器](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/persistence/adapter/R2dbcApiRepositoryAdapter.java#L23-L28) 已先读取接口与权限的关联。

[WebFlux 鉴权类图](design/classes/webflux.svg) · [函数式设计与 FullPower 实现](ProjectMarkdown/auth/WebFlux函数式设计与FullPower实现.md) · [WebFlux 接口测试](../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L148-L157) · [IT-02 四项查询结果一致](test/backend-test-cases.md#it-02)

## 10. 七大面向对象设计原则

以下七个例子分别说明一条设计原则。每个例子都给出对应的代码和判断依据。

### 10.1 单一职责原则 SRP

DDD 的 [`JpaDepartmentRepositoryAdapter`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaDepartmentRepositoryAdapter.java#L17-L53) 只负责**部门聚合的持久化**。查询时，`findById` 和 `findAll` 通过 `restore` 将持久化实体还原为部门对象。保存时，`save` 将部门名称和上级编号写回实体。

以[删除部门（ORG-04）](01-requirements/需求规格说明书.md#L125)为例。[`DddDepartmentApplicationService.deleteDepartment`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L62-L66) 加载部门树，查询该部门是否有直属用户，再由 [`Department.requireDeletable`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java#L67-L77) 判断能否删除。假设一个非根部门没有下级，唯一的直属用户已停用。停用账号不会解除部门归属，因此删除请求仍会被拒绝。调走该用户后再次删除，应用服务才会调用仓储的删除方法。

[`JpaDepartmentRepositoryAdapter.delete`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaDepartmentRepositoryAdapter.java#L48-L52) 只按部门编号删除记录。

```java
  @Override
  @Transactional
  public void delete(Department value) {
    department.deleteById(value.getId());
  }
```

**删除条件与存储方式可以独立变化。** 如果调整部门的删除条件，仓储仍按编号删除记录，无须修改。反过来，如果上级关系改由独立的关系表保存，适配器需要调整读写方式，领域对象的删除规则保持不变。[部门删除单元测试](../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129-L135)直接验证根部门、下级部门和直属用户对删除的限制，无须连接数据库。

同样，[`JpaRoleRepositoryAdapter`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaRoleRepositoryAdapter.java#L27) 和 [`JpaUserRepositoryAdapter`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaUserRepositoryAdapter.java#L24) 分别负责角色聚合和用户聚合的持久化。

部分适配器未能完全体现单一职责原则，例如 [`JpaUserRepositoryAdapter`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaUserRepositoryAdapter.java#L89-L110) 既负责用户数据映射，又明确指定要加密的字段，因此表结构和加密范围的变化都可能要求修改这个类。

### 10.2 开闭原则 OCP

[需求 QUA-05](01-requirements/需求规格说明书.md#L313) 要求新增约束类型时，原有的授权校验流程保持不变。FullPower 将**如何判定违规**交给各个策略，将**选择适用规则、调用策略和汇总冲突**交给 `AuthorizationConstraints`。

[![FullPower 约束策略类图。授权校验服务通过同一接口调用基数、互斥和共现三种策略。](design/classes/constraint-policy-fullpower.svg)](design/classes/constraint-policy-fullpower.svg)

[查看 Draw.io 源图](design/其他设计图.drawio) · [查看三种策略的注册配置](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/config/FullPowerConstraintConfiguration.java#L10-L18)

**对扩展开放。** 图中三条虚线都指向 [`ConstraintPolicy`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/ConstraintPolicy.java#L9-L18)。每种策略用 `kind()` 声明类型，用 `validateConfiguration()` 检查规则配置，用 `evaluate()` 判断整批授权变更后是否违规。新增约束算法时，实现同一接口并注册独立的类型标识即可接入校验流程。

以角色分配为例，当前注册的三种策略分别检查人数、互斥关系和前置条件。

| 策略实现 | 规则示例 | 何时判定违规 |
| --- | --- | --- |
| [基数 `CardinalityPolicy`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/CardinalityPolicy.java#L30-L45) | 角色甲最多分配给 1 人 | 变更后有效持有甲的用户超过 1 人 |
| [互斥 `MutualExclusionPolicy`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/MutualExclusionPolicy.java#L28-L41) | 甲与乙互斥 | 同一用户的有效角色同时包含甲和乙 |
| [共现 `CooccurrencePolicy`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/CooccurrencePolicy.java#L44-L58) | 持有丙必须同时持有甲 | 同一用户的有效角色包含丙，却不包含甲 |

**对修改关闭。** 图中的实线表示授权校验服务持有一组策略，`0..*` 表示服务可关联的策略数量不限于三种。服务在[构造时按类型建立索引](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L23-L25)，校验时由 [`policy(rule)`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L170-L176) 按约束类型取出策略。[校验循环](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L48-L59)统一调用 `policy(rule).evaluate(rule, effective, direct)` 并汇总冲突。新增策略时，无须在循环中增加类型判断，也无须修改已有的三个策略类。

若要让管理员在界面上配置新类型，还需支持相应的请求参数和规则映射，详见[第 12.8 节](#128-新增约束类型的影响范围)。

**测试验证。** [`StrategyExtensionTest.fullpowerExtension`](../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java#L71-L85) 注入一个仅供测试的模拟策略 `TEST_ONLY`，并把规则限定在用户与角色之间（UR）。校验 UR 时，原流程能找到该策略并返回预设冲突。校验角色与权限的关系（RP）时，同一条规则被跳过，结果为空。[基数测试](../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L34-L51)和[互斥、共现测试](../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L53-L76)分别检查三种内置策略的判定结果。

### 10.3 里氏替换原则 LSP

**里氏替换原则要求，在使用父类型的地方，换用任何符合该类型约定的子类型对象，调用方原有的逻辑仍然成立。** 在 Java 中，接口与实现类也是这种类型关系。对调用方来说，替换实现后，原来合法的请求仍应被接受，返回结果、数据变化和失败处理也要符合原来的约定。

**项目中的替换位置是 `UserController` 的 `useCase` 字段。** [控制器声明的字段](../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/UserController.java#L49-L51)使用 [`UserUseCase` 接口](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L17)作为类型。

```java
  private final UserUseCase useCase;
```

下列三个类都声明了 `implements UserUseCase`，彼此之间没有继承关系。三个类的实例都可以用在这个字段上。每个 MVC 实例[启动时](#31-启动时选择-mvc-实现)，Spring 根据 `app.backend-strategy` 选择其中一个实现注入控制器。

| 配置值 | 注入 `useCase` 的实现类 | 批量分配时，谁判断用户的角色是否变化 |
| --- | --- | --- |
| `structured`（默认） | [`StructuredUserService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L47-L48) | [服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L185-L196)根据角色集合的 `addAll` 返回值判断。 |
| `ddd` | [`DddUserApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L53-L54) | [应用服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L163-L176)根据目标用户的 `grantRoles` 返回值判断。 |
| `fullpower` | [`FullPowerUserApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L26-L27) | [应用服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L82-L85)将批量授权交给[当前管理者对象](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L256-L277)，由它比较每个目标用户授权前后的角色集合。 |

例如，把配置从 `structured` 改为 `ddd` 后重新启动，`UserController` 使用的服务就从 `StructuredUserService` 换成了 `DddUserApplicationService`。再换成 `fullpower`，[控制器处理批量授权的这三行代码](../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/UserController.java#L169-L171)仍然完全相同。

```java
    BatchAssignRolesCommand command = UserApiMapper.toCommand(input);
    AssignmentResult result = useCase.batchAssignRoles(command);
    return UserApiMapper.toVO(result);
```

**为什么换了实现，控制器仍能正确处理同一请求？** 三个实现都必须遵守[批量授权的业务约定（ASN-05、ASN-06）](01-requirements/需求规格说明书.md#L193-L194)。以[第 12.2 节的批量分配](#122-用户管理与批量授权)为例，甲已直接持有目标角色，乙尚未持有，其他条件均满足。

- **输入条件保持一致。** 控制器可以把甲、乙一起提交。如果换成某个实现后，必须先剔除已持有角色的甲才能成功，该实现就对调用方增加了限制。
- **返回结果与实际变更一致。** 第一次分配只改变乙的直接角色，`changedUserIds` 只包含乙的编号。原样再提交一次，返回空列表。如果某个实现把甲也列为变更用户，控制器就会向前端报告错误的结果。
- **失败时保留整批原分配。** [接口约定](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L40-L41)要求按整批最终结果校验约束。若其中一人的变更违反规则，即使其他人可以单独完成变更，也不能只保存其中一部分。

**如何验证替换前后的行为？** [`StructuredTest`](../rbac2-MVC/src/test/java/com/rbac2/unified/StructuredTest.java#L6-L9)、[`DddTest`](../rbac2-MVC/src/test/java/com/rbac2/unified/DddTest.java#L6-L9) 和 [`FullPowerTest`](../rbac2-MVC/src/test/java/com/rbac2/unified/FullPowerTest.java#L6-L9) 分别选择三套实现，复用相同的请求和断言。[`UserCases.batchDelta`](../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L224-L240) 检查首次分配只返回乙、重复提交返回空列表。[`ConstraintCases.batchCooccurrence`](../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L132-L151) 检查批量撤销前置角色违反共现规则时返回 409，并重新查询甲、乙的角色，确认两人的原分配都保留。

### 10.4 接口隔离原则 ISP

**接口隔离原则要求调用者只依赖自己需要的操作。** 以 FullPower 的[删除部门（ORG-04）](01-requirements/需求规格说明书.md#L125)为例，`Department` 根据自身的上级编号和部门树就能判断它是否为根部门、是否有下级。它只需向用户模块确认该部门是否还有直属用户。只要还有一人归属该部门，即使其账号已停用，部门也不能删除。

**为什么不直接使用用户仓储？** [`UserRepository`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/repository/UserRepository.java#L9-L31) 提供按账号查找、按部门查询、保存和删除用户等操作。如果让 `Department` 调用 `findByDepartmentIds` 再判断列表是否为空，部门就要依赖整套用户存取接口，还要处理 `List<User>`。按[现有仓储实现](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/JpaUserRepositoryAdapter.java#L45-L61)，查到用户后还会加载其直接角色并还原用户对象。用户是谁、获得了哪些角色，都不影响部门能否删除。

因此，项目从部门的角度定义了 `DepartmentUsageGateway`。调用者给出一个部门编号，接口只返回是否存在直属用户。

[`DepartmentUsageGateway.java` 第 4–8 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUsageGateway.java#L4-L8)

```java
public interface DepartmentUsageGateway {

  /** 检查是否有直接归属该部门的用户，包括停用账号。 */
  boolean hasUsers(Long departmentId);
}
```

[`DepartmentDependencies`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/DepartmentDependencies.java#L6-L10) 分别提供部门仓储和 `DepartmentUsageGateway`。在 [`Department.delete`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L102-L106) 中，两者的用途清晰可见。

```java
  public void delete() {
    requireDeletable(new DepartmentTree(dependencies.departments().findAll()),
        dependencies.usageGateway().hasUsers(id));
    dependencies.departments().delete(this);
  }
```

[`JpaDepartmentUsageGateway.hasUsers`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/gateway/shared/JpaDepartmentUsageGateway.java#L11-L17) 调用 `existsByDepartmentId`，只按部门编号检查用户记录，不按账号状态过滤。[`Department.requireDeletable`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L70-L81) 结合这个布尔值和部门树判断能否删除。只有三项条件都满足，才会调用部门仓储执行删除。

**这里隔离的是部门对用户管理操作的依赖。** 即使把 `hasUsers` 加进 `UserRepository`，部门仍会依赖包含用户读写操作的完整接口。单独定义这个接口后，只要“是否还有直属用户”的含义不变，用户列表的返回类型、角色加载方式或保存方法发生变化，都不影响部门的删除逻辑。

[接口测试 `DepartmentCases.deleteDepartment`](../rbac2-MVC/src/test/java/com/rbac2/unified/DepartmentCases.java#L140-L153) 验证了停用账号与调离部门对删除结果的影响。移除下级部门后，测试分别在唯一的直属用户启用和停用时请求删除，两次都收到 409。将该用户调到其他部门后，原部门才可以删除。

### 10.5 依赖倒置原则 DIP

在[删除部门（ORG-04）](01-requirements/需求规格说明书.md#L125)时，[结构化服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L64-L76)和 [DDD 应用服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L62-L66)最终执行的都是 `departmentRepository.delete(department)`。两者的差别在于**由哪一层定义删除操作的接口**。

[![DDD 部门仓储类图。上方的应用服务使用 DepartmentRepository 接口，下方的 JpaDepartmentRepositoryAdapter 实现该接口。](design/classes/department-repository-ddd.svg)](design/classes/department-repository-ddd.svg)

**两个箭头都指向中间的领域接口。** 上方的实线箭头向下，表示[应用服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L22-L25)持有 `DepartmentRepository`。下方带空心三角的虚线箭头向上，表示[基础设施层的适配器](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaDepartmentRepositoryAdapter.java#L14-L18)实现该接口声明的四个方法。

[查看 Draw.io 源图](design/DDD设计图.drawio) · [删除部门顺序图（DDD 见第 2 页）](ProjectMarkdown/department/sequence/05-deleteDepartment.drawio)

**从字段声明看依赖。** 两个仓储接口的名称只相差 `Jpa` 三个字母，接收的对象却分别是持久化实体和领域对象。

| 实现 | 服务中的字段声明 | 接口由谁定义 |
| --- | --- | --- |
| [结构化 MVC](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L22-L25) | `private final DepartmentJpaRepository departmentRepository;` | [基础设施层](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/repository/DepartmentJpaRepository.java#L3-L9)基于 Spring Data JPA 定义仓储，操作 `DepartmentEntity` |
| [DDD MVC](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L22-L25) | `private final DepartmentRepository departmentRepository;` | [领域层](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/repository/DepartmentRepository.java#L3-L21)按业务需要定义仓储，操作部门聚合 `Department` |

结构化服务[直接引用基础设施层的仓储](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L3-L5)。DDD 应用服务则[引用领域层的接口](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L3-L6)。在[适配器的声明](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaDepartmentRepositoryAdapter.java#L17-L18)中，`implements` 左侧的 `JpaDepartmentRepositoryAdapter` 是实现类，右侧的 `DepartmentRepository` 是领域层定义的接口。

```java
public class JpaDepartmentRepositoryAdapter implements DepartmentRepository {
  private final DepartmentJpaRepository department;
```

**领域仓储、适配器与持久化仓储的分工。** `JpaDepartmentRepositoryAdapter` 实现领域层的 `DepartmentRepository`，同时持有持久化层的 `DepartmentJpaRepository`。前者供应用服务调用，后者供适配器访问数据库。

| 角色与源码 | 职责 | 删除部门时的作用 |
| --- | --- | --- |
| 领域仓储接口 [`DepartmentRepository`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/repository/DepartmentRepository.java#L8-L21) | 用领域对象 `Department` 定义查询、保存和删除操作。 | 约定 `delete(Department department)`，应用服务传入已通过业务校验的部门对象。 |
| 仓储适配器 [`JpaDepartmentRepositoryAdapter`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaDepartmentRepositoryAdapter.java#L17-L52) | 实现领域仓储接口，负责在领域对象 `Department` 和持久化实体 `DepartmentEntity` 之间转换数据。 | 从领域对象取出部门编号，将删除请求转为 `deleteById(value.getId())`。 |
| 持久化层仓储接口 [`DepartmentJpaRepository`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/repository/DepartmentJpaRepository.java#L3-L13) | 继承 `JpaRepository<DepartmentEntity, Long>`，由 Spring Data JPA 提供数据访问实现。 | 接收部门编号，由 JPA 删除对应的部门记录。 |

**运行时的调用方向。** 应用服务 [`DddDepartmentApplicationService` 的 `deleteDepartment` 方法](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L62-L66)先从仓储加载 **`Department` 领域对象**，再调用该对象的 [`requireDeletable` 方法](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java#L67-L77)。领域对象根据自身是否为根部门、有无下级部门和直属用户，判断自己能否被删除。

校验通过后，应用服务调用 `departmentRepository.delete(department)`，将该领域对象传给仓储。[JPA 适配器的 `delete` 方法](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaDepartmentRepositoryAdapter.java#L48-L52)用参数 `value` 接收这个对象，再调用 `department.deleteById(value.getId())`。这里的 `department` 指适配器持有的 [`DepartmentJpaRepository` 仓储字段](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaDepartmentRepositoryAdapter.java#L17-L18)。

**倒置的是源码依赖方向。** 应用服务无须引用 JPA。适配器则必须[引入领域层的仓储接口](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaDepartmentRepositoryAdapter.java#L3-L6)，遵守领域层规定的 `void delete(Department department)`。部门持久化的源码依赖由“业务层 → 基础设施层”变为“应用层 → 领域层 ← 基础设施层”。如果更换持久化技术，只要新适配器遵守同一契约，删除用例和部门的删除条件都可以保持不变。

**测试验证。** [`OrganizationBusinessTest.rejectedMoveKeepsNameAndParent`](../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L73-L95) 在同一个应用服务的部门迁移用例中，用 Mockito 创建 `DepartmentRepository` 的模拟对象并注入服务。测试无须创建 JPA 适配器，就能验证上级成环或不存在时部门名称和归属保持不变，并通过 `verify(departments, never()).save(any())` 确认服务没有提交保存请求。

### 10.6 迪米特法则 LoD

**什么是直接朋友。** 迪米特法则要求一个方法尽量只与直接朋友通信，减少对其他对象内部结构的依赖。一个方法可以调用当前对象自身的方法，也可以直接使用当前对象持有的成员对象、传入的参数对象和方法内创建的对象。这些对象都是该方法的直接朋友。

**为什么 Catalog 是直接朋友。** 在查询接口列表时，应用服务 `FullPowerApiApplicationService` 直接持有 `ApiCatalogService` 类型的成员变量 `catalog`。`@RequiredArgsConstructor` 为这个 `final` 字段生成构造器参数，Spring 在创建应用服务时注入目录服务。

[`FullPowerApiApplicationService.java` 第 17–28 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/FullPowerApiApplicationService.java#L17-L28)

```java
  private final ApiCatalogService catalog;

  /** 按方法、关联权限及关键词筛选接口。 */
  @Override
  public PageResult<ApiResult> listApis(Long applicationId, ListApisQuery query) {
    return catalog.listApis(applicationId, query);
  }
```

`applicationId` 和 `query` 都是方法参数，属于直接朋友。这里应用服务将它们原样传给 `catalog.listApis`，直接返回分页结果。应用服务无须先向 `catalog` 索取仓储，再自行组织查询。

**哪些对象是间接协作者。** 从 `FullPowerApiApplicationService.listApis` 看，以下对象都参与了查询，但应用服务在这个方法中没有直接调用它们。

| 间接协作者 | 职责 | 目录服务如何使用它 |
| --- | --- | --- |
| 应用仓储 `BusinessApplicationRepository` | 按应用编号查找应用 | [目录服务的 `requireApplication`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java#L48-L50) 调用 `applications.findById`。若应用不存在，目录服务终止查询。 |
| 协作者集合 `ApiDependencies` | 向目录服务提供接口仓储 | [目录服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java#L22-L25)持有 `dependencies` 字段，通过 [`dependencies.apis()`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/ApiDependencies.java#L7-L10) 取得 `ApiRepository`。 |
| 接口仓储 `ApiRepository` | 按应用编号加载候选接口 | [目录服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java#L53-L56)调用 `findByApplicationId(applicationId)`。 |
| 领域对象 `Api` | 判断自身是否符合请求方法、关联权限和关键词条件 | 目录服务在筛选时逐个调用 [`api.matchesQuery(…)`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Api.java#L52-L66)。 |

同一个 `BusinessApplicationRepository`，对直接持有它的目录服务是直接朋友，对发起列表查询的应用服务则是间接协作者。应用服务只需要知道如何请求一页接口数据。只要查询约定不变，目录服务就可以独立调整[排序和分页的实现](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java#L57-L62)。

### 10.7 合成复用原则 CRP

**合成复用原则主张优先通过对象组合或聚合来复用已有功能。** 当一个对象需要另一个对象提供的能力时，可以持有对方的引用，把相应工作委托给它。继承适合表达“某类对象是另一类对象的一种”，仅仅为了使用同一段校验逻辑，无须建立继承关系。

**为什么应用和权限需要同一套校验？** 假设“编辑”角色拥有应用 A 的查看权限和应用 B 的编辑权限。系统规定，持有编辑权限的角色必须同时持有有效的查看权限。停用应用 A，或只停用其中的查看权限，都会使“编辑”角色失去前置权限。两次操作修改的对象不同，却都需要检查同一条角色与权限（RP）共现规则。

FullPower 中，`BusinessApplication` 和 `Permission` 各自管理自身状态。两者都需要使用约束服务，但都不属于约束服务的子类型。因此，项目让它们通过各自的依赖对象持有 `AuthorizationConstraints` 的引用，将校验委托给这个服务。

| 领域对象 | 持有的依赖对象 | 如何复用校验逻辑 |
| --- | --- | --- |
| [`BusinessApplication`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/BusinessApplication.java#L19-L26) | [`BusinessApplicationDependencies`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/BusinessApplicationDependencies.java#L12-L19) | `changeStatus` 保存应用后，直接调用约束服务。 |
| [`Permission`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Permission.java#L31-L38) | [`PermissionDependencies`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/PermissionDependencies.java#L12-L19) | `changeStatus` 保存权限后，通过 `checkRolePermissions` 调用约束服务。 |

两种依赖对象都声明了 `AuthorizationConstraints constraints`。下面两段源码中的 `dependencies.constraints()` 取得的就是这个协作者。

**应用启停**　[`BusinessApplication.changeStatus`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/BusinessApplication.java#L67-L77) 在状态发生变化后执行以下操作。

```java
    this.status = status;
    BusinessApplication saved = save();
    PermissionCatalog catalog = dependencies.permissionCatalogGateway().loadAll();
    dependencies.constraints().requireValidRolePermissions(
        dependencies.rules().findAll(), dependencies.roles().findAll(), catalog);
    return saved;
```

**权限启停**　[`Permission.changeStatus`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Permission.java#L202-L217) 在保存权限后调用以下方法。

```java
  private void checkRolePermissions() {
    PermissionCatalog catalog = dependencies.permissionCatalogGateway().loadAll();
    dependencies.constraints().requireValidRolePermissions(
        dependencies.rules().findAll(), dependencies.roles().findAll(), catalog);
  }
```

**复用的是判断角色授权是否合法的算法。** 两个对象都在保存后重新加载权限目录，让校验反映本次状态变化。它们把规则、角色和新目录交给 [`AuthorizationConstraints.requireValidRolePermissions`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L105-L111)。约束服务筛选出 RP 规则，再[检查菜单完整性、计算各角色的有效权限并判定是否违规](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L80-L103)。这样，应用和权限只需决定何时发起检查。将来调整共现规则的判定方式，两处启停逻辑都能复用更新后的算法。

[`ConstraintCases.crossApplicationPrerequisite`](../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L668-L691) 用开头的场景分别尝试停用应用和停用查看权限。测试要求两次请求都返回 HTTP 409，并指出违反了同一条共现规则。每次请求失败后，测试还会重新查询状态和角色配置，确认应用或权限仍处于启用状态，角色的授权也保持原样。

## 11. Java EE 平台技术要点

### 11.1 Bean 选择与事务代理

**同一接口有三个实现，Controller 如何选定一个？** 以 `UserUseCase` 为例，三个 Service 分别声明生效条件。未设置配置项时，结构化 Service 上的 `matchIfMissing = true` 生效。设置为 `fullpower` 时，Spring 装配下面的实现。Controller 按接口取得 Bean，调用时不需要检查实现名称。

[`FullPowerUserApplicationService.java` 第 23–27 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L23-L27)

```java
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "app.backend-strategy", havingValue = "fullpower")
public class FullPowerUserApplicationService implements UserUseCase {
```

**领域对象调用仓储，事务从哪里开始？** 类上的 `readOnly = true` 给出默认值，[批量授权方法](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L80-L85)以写事务覆盖它。请求经过应用服务的事务代理后进入领域对象。对象内部调用 `save` 时继续使用本次用例的事务，任一步校验失败都能撤销本次变更。

### 11.2 同一请求中的身份传递

**请求中的用户身份保存在哪里？** MVC 的 [`SessionAuthentication`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/SessionAuthentication.java#L41-L50) 把用户编号和应用编码放进当前请求属性。用例通过 `CurrentIdentityGateway` 读取。WebFlux 的 [过滤器](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/SessionAuthenticationFilter.java#L26-L37)在调用后续处理链时将身份写入 Reactor Context，查询在订阅时读取。

[`ReactiveIdentityGateway.java` 第 14–20 行](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/security/ReactiveIdentityGateway.java#L14-L20)

```java
  @Override
  public Mono<CurrentIdentity> currentIdentity() {
    return Mono.deferContextual(context -> {
      Optional<CurrentIdentity> identity = context.getOrEmpty(CurrentIdentity.class);
      return Mono.justOrEmpty(identity);
    }).switchIfEmpty(Mono.error(BusinessException.unauthenticated("未认证")));
  }
```

两端都先验证令牌。切换到 WebFlux 后，当前身份与本次订阅关联。缺少身份时，这个方法返回未认证错误，查询不会以匿名身份继续。

### 11.3 持久化与缓存的执行时机

**命中缓存时，哪一步可以省略？** [MVC 缓存切面](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/cache/AuthorizationCache.java#L54-L69)在命中时先解密并返回结果，只有未命中才调用 `call.proceed()`。[WebFlux 切面](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/cache/AuthorizationCache.java#L38-L47)先取得描述查询过程的 `Mono`。取得这个对象时，查询结果还没有产生。

[`AuthorizationCache.java` 第 65–74 行](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/cache/AuthorizationCache.java#L65-L74)

```java
  private Mono<String> retrieve(String key, Mono<?> query) {
    Cache cache = caches.getCache("rbac:auth");
    return Mono.deferContextual(context -> {
      Supplier<CompletableFuture<String>> loadOnMiss = () -> query
          .map(this::encode)
          .contextWrite(context)
          .toFuture();
      return Mono.fromFuture(cache.retrieve(key, loadOnMiss));
    });
  }
```

`loadOnMiss` 是交给缓存的加载函数。缓存需要数据时才调用它，通过 `contextWrite` 恢复本次订阅的身份，随后订阅查询并把结果交给缓存。两端都能省去命中后的授权计算，身份验证和版本读取仍须执行。

**WebFlux 能否脱离 MVC 完成鉴权？** 已有会话可以。[会话服务](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerSessionApplicationService.java)与 [用户仓储适配器](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/persistence/adapter/R2dbcUserRepositoryAdapter.java)直接读取共享存储。已有的 [IT-32](test/backend-test-cases.md#it-32) 在隔离环境停掉 MVC，用空缓存启动 WebFlux，原令牌仍能完成四项查询。签发新会话依然需要 MVC。

## 12. 六个业务场景的职责对比

本章每节固定一个业务场景，对照结构化、DDD 和满血模型的 Service。六项操作都需要写入，WebFlux 只在更新后的鉴权查询中体现结果。

### 12.1 部门组织与删除条件

[`DELETE /api/v1/departments/{departmentId}`](03-api/RBAC2-双工程.openapi.yaml#L1084) · [`DepartmentUseCase.deleteDepartment`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java#L23)

ORG-04　[业务规则](ProjectMarkdown/department/README.md#L123) · [三版顺序图](ProjectMarkdown/department/sequence/05-deleteDepartment.drawio)

[DDD 完整类图](design/domain/department-ddd.drawio.png) · [满血模型完整类图](design/domain/department-fullpower.drawio.png) · [Draw.io 源文件，第 1、2 页](ProjectMarkdown/department/department-domain.drawio)

目标部门没有下级，但仍有一名停用用户。三套实现都应返回 409。将这名用户调出后，再次删除这个非根部门才可成功。

| 设计与 Service 入口 | 取数与判定 | 写入与返回 |
| --- | --- | --- |
| 结构化<br>[`StructuredDepartmentService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L64) | Service 读部门实体，检查 `parentId`，再分别查有无下级部门和直属用户。 | 任一条件不满足就中止。全部通过后直接调用 JPA 仓储删除。 |
| DDD<br>[`DddDepartmentApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L62) | 应用服务读取部门、构造部门树，并向 `DepartmentUsageGateway` 查询占用情况。[`Department.requireDeletable`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java#L67) 接受树和布尔值作出判断。 | 应用服务在校验通过后调用部门仓储的 `delete`。 |
| 满血模型<br>[`FullPowerDepartmentApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L52) | [`DepartmentCatalogService.load`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/DepartmentCatalogService.java#L27) 取得并装配目标部门。[`Department.delete`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L102) 自行取得部门树和占用情况。 | 部门在内部完成检查，随后调用部门仓储删除自身。 |

三段 Service 源码的区别在于部门树和用户占用情况由谁查询，以及最终由谁调用删除方法。

**结构化。** 三个判断直接写在用例方法里，前一个条件未通过时，后续查询不再执行。

[`StructuredDepartmentService.java` 第 62–76 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L62-L76)

```java
  @Override
  @Transactional
  public void deleteDepartment(Long departmentId) {
    DepartmentEntity department = requireDepartment(departmentId);
    if (department.getParentId() == null) {
      throw BusinessException.conflict("根部门不能删除");
    }
    if (departmentRepository.existsByParentId(departmentId)) {
      throw BusinessException.conflict("请先调整下级部门");
    }
    if (userRepository.existsByDepartmentId(departmentId)) {
      throw BusinessException.conflict("请先调出部门所属用户");
    }
    departmentRepository.delete(department);
  }
```

**DDD。** 应用服务准备部门树和用户占用情况。部门决定能否删除，实际删除仍由应用服务发起。

[![图 12-1　DDD 的部门删除依赖](design/classes/department-ddd.png)](design/classes/department-ddd.png)

*图 12-1　DDD 的部门删除依赖。应用服务持有部门仓储和用户占用查询端口*　[矢量图](design/classes/department-ddd.svg)

[`DddDepartmentApplicationService.java` 第 60–66 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L60-L66)

```java
  @Override
  @Transactional
  public void deleteDepartment(Long departmentId) {
    Department department = requireDepartment(departmentId);
    department.requireDeletable(loadTree(), usageGateway.hasUsers(departmentId));
    departmentRepository.delete(department);
  }
```

**满血模型。** 应用服务确定删除对象和事务范围。部门对象收到 `delete` 请求后，通过仓储和网关取得部门树与用户占用情况。

[![图 12-2　满血模型的部门删除依赖](design/classes/department-fullpower.png)](design/classes/department-fullpower.png)

*图 12-2　满血模型的部门删除依赖。Department 经由装配的协作者取得下级部门与用户占用情况*　[矢量图](design/classes/department-fullpower.svg)

[`FullPowerDepartmentApplicationService.java` 第 50–54 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L50-L54)

```java
  @Override
  @Transactional
  public void deleteDepartment(Long departmentId) {
    catalog.load(departmentId).delete();
  }
```

[`Department.java` 第 102–106 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L102-L106)

```java
  public void delete() {
    requireDeletable(new DepartmentTree(dependencies.departments().findAll()),
        dependencies.usageGateway().hasUsers(id));
    dependencies.departments().delete(this);
  }
```

**验证**　[部门删除条件](../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L129) · [IT-16](test/backend-test-cases.md#it-16)

### 12.2 用户管理与批量授权

[`POST /api/v1/user-role-assignments`](03-api/RBAC2-双工程.openapi.yaml#L2521) · [`UserUseCase.batchAssignRoles`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L41)

ASN-03～ASN-06、UR-01、CST-09、CST-10　[业务规则](ProjectMarkdown/user/README.md#L230) · [三版顺序图](ProjectMarkdown/user/sequence/08-batchAssignRoles.drawio)

[DDD 完整类图](design/domain/user-ddd.drawio.png) · [满血模型完整类图](design/domain/user-fullpower.drawio.png) · [Draw.io 源文件，第 1、2 页](ProjectMarkdown/user/user-domain.drawio)

管理者对甲、乙同时执行 `GRANT`。甲已有目标角色，乙尚未持有，其他条件均满足。第一次只返回乙的编号，第二次原样提交返回空列表。若乙超出管理范围，即使甲本次也需要新增角色，甲的分配仍应保持原样。

| 设计与 Service 入口 | 取数与判定 | 写入与返回 |
| --- | --- | --- |
| 结构化<br>[`StructuredUserService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L172) | 批量读用户及原角色。Service 逐人检查部门范围，对集合求并集或差集。`changes` 保存直接分配的变化，`active` 保存参与 UR 检查的候选值。 | [约束检查](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraints.java#L49)通过后，[`saveRoles`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/user/StructuredUserService.java#L278) 按差集增删关联并更新角色集合的完整性校验值。 |
| DDD<br>[`DddUserApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L155) | 应用服务取得管理者部门和部门树。每个目标 `User` 通过 [`grantRoles`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L95) 或 [`revokeRoles`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L102) 返回是否发生变化。 | 应用服务汇总变化对象。[`checkUserChanges`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L226) 用新值替换原用户后统一检查 UR，随后逐个保存。 |
| 满血模型<br>[`FullPowerUserApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L82) | [Catalog](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L46) 装配的是管理者。[管理者对象](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L256)加载目标用户、检查范围并比较操作前后的直接角色集合。 | 管理者调用 [`validateChanges`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L280) 检查整批结果，变化的目标用户各自执行 `save`。应用服务把编号列表封装成 `AssignmentResult`。 |

**校验单位是一整批。** 假设名额只剩一个，甲、乙均未持有目标角色，且本次增授对两人都立即生效。按原占用量单独检查每一人都可能通过。三套实现都在保存前合并本次变化，以最终有效人数判断，超限则两人都不获得该角色。停用用户可以保留新的直接分配，恢复时再按有效角色统计。

满血模型的应用服务把命令交给管理者对象。管理者先校验整批候选关系，再保存发生变化的用户。

[`FullPowerUserApplicationService.java` 第 82–85 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/FullPowerUserApplicationService.java#L82-L85)

```java
  public AssignmentResult batchAssignRoles(BatchAssignRolesCommand command) {
    return new AssignmentResult(catalog.currentUser().batchAssignRoles(
        command.userIds(), Set.copyOf(command.roleIds()), command.action()));
  }
```

[`User.java` 第 271–277 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L271-L277)

```java
    requireRoles(ids);
    if (!changed.isEmpty()) {
      validateChanges(changed);
      changed.forEach(User::save);
    }
    return changed.stream().map(User::getId).toList();
  }
```

**验证**　[重复提交](../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L226)、[管理范围](../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L248)、[最后一个名额](../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L80) · [IT-08](test/backend-test-cases.md#it-08)、[IT-09](test/backend-test-cases.md#it-09)

### 12.3 接入应用与跨应用依赖

[`PATCH /api/v1/applications/{applicationId}/status`](03-api/RBAC2-双工程.openapi.yaml#L1557) · [`ApplicationUseCase.changeApplicationStatus`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java#L27)

APP-04、RP-03、CST-09　[业务规则](ProjectMarkdown/app/README.md#L105) · [三版顺序图](ProjectMarkdown/app/sequence/05-changeApplicationStatus.drawio)

[DDD 完整类图](design/domain/app-ddd.drawio.png) · [满血模型完整类图](design/domain/app-fullpower.drawio.png) · [Draw.io 源文件，第 1、2 页](ProjectMarkdown/app/app-domain.drawio)

同一角色拥有应用甲的“发布”权限和应用乙的“复核”权限。启用的 RP 共现规则要求“发布”必须同时具备“复核”。单独停用乙后，“发布”仍然有效而“复核”失效。三套实现均应拒绝停用，乙保持启用。

| 设计与 Service 入口 | 取数与判定 | 写入与返回 |
| --- | --- | --- |
| 结构化<br>[`StructuredApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/app/StructuredApplicationService.java#L65) | Service 查出应用实体并设置目标状态，调用 [`validateRolePermissions`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraints.java#L71)，按更新后的应用状态检查角色权限。 | 事务提交时由 JPA 同步受管实体。即使提交相同状态，方法仍执行检查。 |
| DDD<br>[`DddBusinessApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/app/DddBusinessApplicationService.java#L73) | [`BusinessApplication.changeStatus`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/BusinessApplication.java#L51) 报告状态是否改变，未改变时应用服务直接返回。 | 状态改变后由应用服务保存，重新加载权限目录，连同规则、角色一并交给约束服务。 |
| 满血模型<br>[`FullPowerBusinessApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/FullPowerBusinessApplicationService.java#L53) | Catalog 加载应用，[`BusinessApplication.changeStatus`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/BusinessApplication.java#L67) 自行比较状态。相同则返回自身。 | 应用对象保存自身，再读取更新后的权限目录、规则和角色，发起 RP 检查。 |

三个方法都需考虑乙以外的权限。只加载乙的权限会遗漏仍然有效的“发布”。相同状态重复提交时，三者在检查工作量上有差异。

**验证**　[应用隔离](../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L85)、[恢复时的冲突](../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L66) · [IT-05](test/backend-test-cases.md#it-05)

### 12.4 菜单与按钮的归属变更

[`PUT /api/v1/applications/{applicationId}/permissions/{permissionId}`](03-api/RBAC2-双工程.openapi.yaml#L1729) · [`PermissionUseCase.updatePermission`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/permission/PermissionUseCase.java#L21)

PER-02～PER-04、API-04、CST-09　[业务规则](ProjectMarkdown/permission/README.md#L111) · [三版顺序图](ProjectMarkdown/permission/sequence/04-updatePermission.drawio)

[DDD 完整类图](design/domain/permission-ddd.drawio.png) · [满血模型完整类图](design/domain/permission-fullpower.drawio.png) · [Draw.io 源文件，第 1、2 页](ProjectMarkdown/permission/permission-domain.drawio)

把“导出”按钮从菜单甲移到菜单乙，关联接口从 A、B 改为 B、C。只要仍有角色配置了该按钮却无法直接或通过继承取得乙，本次更新就应整体失败。原菜单甲和关联 A、B 都应保留。

| 设计与 Service 入口 | 取数与判定 | 写入与返回 |
| --- | --- | --- |
| 结构化<br>[`StructuredPermissionService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/permission/StructuredPermissionService.java#L76) | [`savePermission`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/permission/StructuredPermissionService.java#L103) 校验应用内标识、菜单和全部接口，暂存原菜单及关联集合。 | 保存权限实体，按差集删除 A、增加 C。发现菜单变化后调用 `validateRolePermissions`。 |
| DDD<br>[`DddPermissionApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/permission/DddPermissionApplicationService.java#L80) | 应用服务提供候选菜单和下级按钮占用情况。[`Permission.update`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Permission.java#L47) 检查最终类型与归属，返回菜单是否改变。 | [应用服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/permission/DddPermissionApplicationService.java#L122-L141)汇总新旧 API，逐项调用 `Api.synchronizePermission`，仅保存有变化的接口。按返回标记决定是否复核 RP。 |
| 满血模型<br>[`FullPowerPermissionApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/permission/FullPowerPermissionApplicationService.java#L45) | [`Permission.update`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Permission.java#L151-L165) 记住原菜单，自己查重、取新菜单并判断有无下属按钮。 | [`saveWithApis`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Permission.java#L181) 先校验目标接口，再保存权限、同步关联。`saveConfiguration` 比较新旧菜单编号并决定是否复核。 |

B 的关联始终不变。若仅调整接口且菜单归属未变，这条更新路径不会重新检查所有角色的菜单归属。另一项限制来自请求边界，编辑页若先单独登记了接口 C，随后保存权限失败，已登记的 C 仍保留，只回滚本次权限更新中的关联变更。

**验证**　[变更菜单](../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L131)、[菜单停用](../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L129) · [IT-15](test/backend-test-cases.md#it-15)

### 12.5 应用接口与权限关联

[`PUT /api/v1/applications/{applicationId}/apis/{apiId}`](03-api/RBAC2-双工程.openapi.yaml#L2046) · [`ApiUseCase.updateApi`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/api/ApiUseCase.java#L21)

API-02～API-04、CHK-04　[业务规则](ProjectMarkdown/api/README.md#L93) · [三版顺序图](ProjectMarkdown/api/sequence/04-updateApi.drawio)

[DDD 完整类图](design/domain/api-ddd.drawio.png) · [满血模型完整类图](design/domain/api-fullpower.drawio.png) · [Draw.io 源文件，第 1、2 页](ProjectMarkdown/api/api-domain.drawio)

保留 `editCourse` 的标识、方法和路径，把关联权限从 22、23 改为 23。按第 9.2 节的用户数据，更新提交后，用户 8 再查询该接口会得到 `allowed=false`。接口仍然登记在课程应用中。

| 设计与 Service 入口 | 取数与判定 | 写入与返回 |
| --- | --- | --- |
| 结构化<br>[`StructuredApiService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/api/StructuredApiService.java#L77) | [Service](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/api/StructuredApiService.java#L109-L130) 遍历同应用的接口，跳过自身，检查标识以及方法与路径组合。再批量读取并检查全部目标权限。 | [`saveApi`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/api/StructuredApiService.java#L93) 保存接口实体，按新旧权限差集更新关联表。 |
| DDD<br>[`DddApiApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/api/DddApiApplicationService.java#L65) | [`Api.update`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Api.java#L59) 修改基本信息。应用服务加载同应用接口和权限目录，交由接口对象检查唯一性与权限归属。 | [`configureAndSave`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/api/DddApiApplicationService.java#L81) 调用接口仓储保存完整配置。 |
| 满血模型<br>[`FullPowerApiApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/FullPowerApiApplicationService.java#L46) | [Catalog](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java#L33) 核对应用归属并装配接口。四参数的 [`Api.update`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Api.java#L151-L162) 完成资料变更，调用 `saveWithPermissions` 读取查重和授权所需的数据。 | `Api` 校验后替换自身权限集合，并通过仓储保存。 |

同应用已有另一个接口使用相同标识，或使用相同方法与路径组合时，均返回 409。只保留自己的原值可通过。空权限列表表示解除全部关联。通过权限端或接口端维护的是同一组关联，修改范围由本次请求的目标对象确定。

[![图 12-3　DDD 的接口配置](design/classes/api-ddd.png)](design/classes/api-ddd.png)

*图 12-3　DDD 的接口配置。应用服务提供同应用的候选接口与权限，Api 核对业务规则*　[矢量图](design/classes/api-ddd.svg)

**验证**　[应用内查重](../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogBusinessTest.java#L86)、[最后一个授权来源](../rbac2-MVC/src/test/java/com/rbac2/unified/CatalogCases.java#L194) · [IT-15](test/backend-test-cases.md#it-15)、[IT-16](test/backend-test-cases.md#it-16)

### 12.6 新增角色人数上限

[`POST /api/v1/constraints`](03-api/RBAC2-双工程.openapi.yaml#L2219) · [`ConstraintUseCase.createConstraint`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/constraint/ConstraintUseCase.java#L16)

CST-02、CST-03、CST-10、UR-01　[业务规则](ProjectMarkdown/constraint/README.md#L80) · [三版顺序图](ProjectMarkdown/constraint/sequence/02-createConstraint.drawio)

[DDD 完整类图](design/domain/constraint-ddd.drawio.png) · [满血模型完整类图](design/domain/constraint-fullpower.drawio.png) · [Draw.io 源文件，第 1、2 页](ProjectMarkdown/constraint/constraint-domain.drawio)

管理范围内的用户通过“导师”继承“教师”，范围外另有一人直接持有“教师”。给“教师”新增上限为 1 的 UR 基数规则，应返回 409。冲突人数为 2，可见名单只列范围内的一人。两人的原有角色不变，也不会留下新规则。

| 设计与 Service 入口 | 取数与判定 | 写入与返回 |
| --- | --- | --- |
| 结构化<br>[`StructuredConstraintService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraintService.java#L81) | Service 创建启用的规则实体。[`saveConstraint`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraintService.java#L135-L151) 选择策略，将请求转换为上限和成员，检查成员存在性与配置。 | 保存规则并同步成员，按适用关系校验现有授权。发生冲突时由 [`UsageLookup.visibleHolders`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraintService.java#L202-L214) 取得可见名单。 |
| DDD<br>[`DddConstraintApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/constraint/DddConstraintApplicationService.java#L74) | [应用服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/constraint/DddConstraintApplicationService.java#L142) 根据 `RuleSpec` 选择 `RuleMapping`，创建领域规则并加入候选规则集。检查成员存在性和候选配置。 | [`saveRule`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/constraint/DddConstraintApplicationService.java#L113-L140) 保存后调用 `checkAssignments`。针对 UR 加载全体用户及角色层级，并向校验器提供可见用户查询函数。 |
| 满血模型<br>[`FullPowerConstraintApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/FullPowerConstraintApplicationService.java#L39) | [Catalog](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/ConstraintCatalogService.java#L44) 构造并装配 `AuthorizationRule`。规则在 [`saveConfiguration`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationRule.java#L150) 内读取其他规则并核对成员和配置。 | 保存得到规则编号后，[规则对象](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationRule.java#L174)自行检查现有授权。发生冲突时才按管理者部门筛选可见用户。 |

先保存再检查，可以在冲突详情中使用实际规则编号。检查与写入位于同一事务内。[冲突组装](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L43-L60)分别计算持有人总数和可见名单，因此不能用名单长度代替占用人数。普通授权失败时返回违规规则及原因，规则设置失败时才附带相应名单。

**验证**　[冲突名单](../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintCases.java#L434)、[直接授权名额](../rbac2-MVC/src/test/java/com/rbac2/unified/StatusBusinessTest.java#L83) · [IT-09](test/backend-test-cases.md#it-09)、[IT-11](test/backend-test-cases.md#it-11)

### 12.7 配置冲突与授权冲突

同样返回 409，缺少上级菜单与超过人数上限的处理依据不同。

| 场景 | 判断依据 | 业务错误码与回滚范围 |
| --- | --- | --- |
| [修改角色](#93-修改角色)时移除唯一能提供菜单的父角色，仍保留该菜单的按钮 | [菜单归属校验](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/PermissionCatalog.java#L43-L49)发现角色的配置不完整。即使没有启用的 UR 或 RP 规则，这项检查仍成立。 | `CONFLICT`。父角色和直接权限维持原值。 |
| [创建规则](#126-新增角色人数上限)时，角色已有两人持有，拟将人数上限设为 1 | [约束服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L163-L168)发现已有授权违反拟启用的基数规则。 | `CONSTRAINT_VIOLATION`。返回具体违规项，撤销新规则，保留两人的分配。 |

### 12.8 新增约束类型的影响范围

系统已经实现的规则类型是基数、互斥和共现。[策略扩展测试](../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java#L33-L85)向三种实现分别注入测试策略，检验原校验流程能否分派到新策略。这个测试覆盖服务内部的扩展能力。

外部请求还要经过 [输入类型](../rbac2-MVC/src/main/java/com/rbac2/unified/api/constraint/dto/ConstraintDTO.java#L16-L21) 和 [规则映射](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/RuleMapping.java#L11-L24)。在满血模型中，[Spring 配置](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/config/FullPowerConstraintConfiguration.java#L10-L18)负责注册策略。因此，测试里的 `TEST_ONLY` 可以参与一次校验，实际管理接口仍只接受既有规则类型。

## 13. GRASP 职责分配原则

GRASP（General Responsibility Assignment Software Patterns）用于判断一项职责应交给哪个对象。以下九节各选一个业务场景，沿调用过程分析对象掌握的信息、承担的判断和依赖的协作者。每节末尾给出验证该行为的测试，并简列两处同类实现。

### 13.1 信息专家 Information Expert

信息专家原则主张把一项职责交给掌握所需信息的对象。以 DDD 的接口鉴权为例，**`User` 负责计算用户在目标应用中有哪些有效权限，`Api` 负责判断这些权限是否足以调用当前接口。**

**业务场景。** 用户查询可调用接口清单，或按 `operationId` 检查某个接口时，两处结果必须一致。按照[需求 CHK-03、CHK-04](01-requirements/需求规格说明书.md#L268-L269)，接口必须属于当前应用，且用户至少拥有一项对该接口生效的关联权限。

**职责分配。** 判断接口能否访问，需要同时考虑用户的授权情况和接口自身的配置。

| 对象 | 掌握或取得的信息 | 承担的职责 |
| --- | --- | --- |
| [应用服务 `DddPermissionCheckApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L73-L98) | 当前用户、目标应用、角色层次、权限目录和候选接口 | 准备鉴权所需的对象。单项查询未找到接口时，直接返回 `false`。 |
| [用户领域对象 `User`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L114-L122) | 自身的启用状态和直接角色编号 | 结合角色层次和权限目录，计算用户在目标应用中的有效权限。 |
| [接口领域对象 `Api`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Api.java#L17-L23) | 所属应用编号 `applicationId` 和关联权限集合 `permissionIds` | 核对应用归属，判断用户的有效权限与接口关联的权限是否有交集。 |

**业务源码。** [`getApiAuthority`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L84-L94) 找到目标接口后，先向用户对象取得有效权限，再将判断交给接口对象。

```java
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
    Set<Long> effective = user.effectivePermissions(app, hierarchy, applicationPermissions(app));
    return api.allows(app.getId(), effective);
```

[`Api.allows`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Api.java#L123-L126) 使用自身保存的两项信息完成判断。

```java
  public boolean allows(Long appId, Set<Long> effectivePermissions) {
    return belongsTo(appId) && !Collections.disjoint(permissionIds, effectivePermissions);
  }
```

[`belongsTo`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Api.java#L135-L138) 比较接口所属应用与本次访问的应用。两者一致时，`!Collections.disjoint` 检查两个权限集合是否至少有一个共同元素。接口未关联任何权限时，两组权限没有交集，访问被拒绝。

**为什么由 `Api` 判断。** 接口属于哪个应用、关联哪些权限，都由 `Api` 自己记录。调用方只需提供本次访问的应用编号和用户的有效权限。查询清单时，[`User.allowedOperations`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L135-L145) 也用 `api.allows(app.getId(), effective)` 逐个筛选接口。这样，清单查询和单项鉴权共用同一条规则，两个调用方都无须读取 `Api` 的关联权限集合或自行判断命中几项才允许访问。

**类似实现**

- [`LoginSession.isExpired`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/LoginSession.java#L43-L46) 根据会话自身的到期时刻和传入的当前时间判断会话是否过期。
- [`Department.requireDeletable`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java#L66-L77) 根据自身是否为根部门，结合部门树和直属用户情况判断能否删除。

**测试验证。** [`LoginBusinessTest.lastGrant`（BE-R9-05）](../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L126-L143) 将课程列表接口 `listCourses` 关联到“查询”和“管理”两项权限。用户拥有两项或仅保留任意一项时，清单中都只有一个 `listCourses`，`Api.allows` 返回 `true`。撤销最后一项后，清单为空，`Api.allows` 返回 `false`。

### 13.2 创建者 Creator

创建者原则建议优先让包含某个对象或掌握其初始化信息的类负责创建它。满血模型中，**授权规则类 `AuthorizationRule` 负责创建规则成员 `Member`**。每条规则都[持有成员集合](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationRule.java#L33)，也知道每个成员的编号和用途。

以[角色共现规则](01-requirements/需求规格说明书.md#L243)为例，用户拥有角色 A 时必须同时拥有 B 和 C。这三个角色已经存在。[应用层](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/RuleMapping.java#L93-L96)将依赖项 A 和前置项集合 `{B, C}` 交给静态工厂方法 [`AuthorizationRule.requires`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationRule.java#L84-L89)。该方法**先创建三个规则成员，再创建包含它们的规则对象**。

```java
    Set<Member> members = new HashSet<>();
    members.add(new Member(dependent, MemberKind.DEPENDENT));
    required.forEach(id -> members.add(new Member(id, MemberKind.REQUIRED)));
    return create(name, COOCCURRENCE, target, null, members);
```

其中，A 对应的成员标为依赖项（`DEPENDENT`），B 和 C 对应的成员标为前置项（`REQUIRED`）。应用层无须逐个构造 `Member`。

[创建互斥组成员的类似实现](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationRule.java#L77-L81) · [共现规则测试](../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L112-L136)

### 13.3 控制器 Controller

GRASP 控制器负责接收业务请求，协调相关对象完成用例。**在 DDD 和 FullPower 中，这项职责由应用服务承担。**

以修改部门为例，[`DepartmentController`](../rbac2-MVC/src/main/java/com/rbac2/unified/api/department/DepartmentController.java#L62-L74) 接收 HTTP 请求，将部门名称和上级编号转换为修改命令，调用 `useCase.updateDepartment(departmentId, command)`。两套应用服务接收同一条命令，协调方式有所不同。

| 实现 | 应用服务如何协调修改 |
| --- | --- |
| [DDD · `DddDepartmentApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L49-L57) | 加载部门，仅在上级变化时加载部门树并调用 `moveUnder`。随后调用 `rename` 改名，再通过仓储保存。 |
| [FullPower · `FullPowerDepartmentApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L41-L47) | 通过 `catalog.load` 加载部门，调用领域对象的 [`Department.update`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L84-L90) 完成迁移、改名和保存，再由目录服务转换结果。 |

### 13.4 低耦合 Low Coupling

低耦合强调**减少一个模块的变化对其他模块的影响**。在 DDD 中，[部门应用服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L50-L57)通过 [`DepartmentRepository`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/repository/DepartmentRepository.java#L8-L21) 的 `save` 方法保存部门。如何将部门名称和上级编号写入数据库，由 [`JpaDepartmentRepositoryAdapter`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaDepartmentRepositoryAdapter.java#L37-L46) 负责。

**如果省去领域仓储接口和适配器，谁来直接调用 `DepartmentJpaRepository`？**

- 交给 `DepartmentController`，HTTP 入口就得处理数据库读写，持久化实体的变化也可能影响请求处理代码。
- 交给 `ApplicationService`，应用服务就得直接操作 `DepartmentEntity`。例如[结构化实现](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L52-L59)在修改部门时直接设置实体的上级编号和名称，再调用 JPA 仓储保存。
- 交给领域对象 `Department`，部门类就得依赖 JPA 仓储。更换持久化技术时，即使部门迁移规则没变，也可能要改动领域类。

只要仓储接口的约定不变，调整数据表映射时就无须修改部门业务流程。[单元测试](../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L73-L95)也可以直接用模拟仓储替换 JPA 适配器，验证迁移失败时应用服务不会保存部门。

### 13.5 高内聚 High Cohesion

高内聚强调**一个类中的数据和方法围绕同一项职责组织**。以 DDD 的 [`LoginSession`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/LoginSession.java#L13-L19) 为例，判断一次登录是否仍然有效所需的状态和操作都集中在会话对象中。

- [`isExpired`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/LoginSession.java#L43-L46) 根据会话的到期时间判断是否过期。
- [`logout`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/LoginSession.java#L57-L61) 将当前会话标记为已注销。
- [`authenticate`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/LoginSession.java#L48-L55) 检查注销状态，调用 `isExpired` 判断是否过期，并核对用户和应用。

**如果把这些操作分散到其他类中，会有什么问题？**

- 由各个 `Controller` 判断是否过期，有的入口可能在到期时刻就拒绝请求，有的却要等到超过该时刻才拒绝。
- 由各个应用服务分别校验会话，每个服务都要重复检查。若某处只检查到期时间，便可能漏掉注销状态。
- 把注销状态统一记在 `User` 上，同一账号的多次登录就难以区分。用户在一台设备上退出，可能连另一台设备也一起退出。

将这些操作集中在 `LoginSession` 中，[应用服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddSessionApplicationService.java#L61-L83)在验证身份时调用会话的 `authenticate`，退出时调用 `logout` 并删除该会话。同一账号登录两次时，[注销其中一个会话](../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L145-L157)，另一个仍可正常使用。

### 13.6 多态 Polymorphism

多态是指不同对象可以用各自的方式响应同一个方法调用。DDD 的授权校验器 **`AuthorizationConstraints`** [按规则类型选出策略对象](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/AuthorizationConstraints.java#L171-L177)，统一调用 [`ConstraintPolicy.evaluate`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/ConstraintPolicy.java#L16-L18)。具体如何判断违规，由各个策略自己决定。

**如果把所有约束的判断都写进授权校验器，会怎样？**

- 校验器除了筛选规则、汇总违规信息，还要负责统计角色持有人数、检查互斥角色是否被同时授予等具体工作。
- 新增一种约束时，即使检查规则的顺序和汇总方式都不变，也要修改校验器，增加相应的判断分支。

以[一次授权同时违反两条规则](../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L110-L121)为例，用户已有角色甲，管理员准备再授予角色乙。校验器在[同一处调用 `evaluate`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/AuthorizationConstraints.java#L48-L59)，两次执行的算法却不同。[基数策略](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/CardinalityPolicy.java#L29-L45)算出授权后将有 1 人持有乙，超过设定的上限 0。[互斥策略](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/MutualExclusionPolicy.java#L27-L41)发现同一用户将同时持有互斥的甲和乙。校验器汇总两条违规信息，拒绝本次授权。

### 13.7 纯虚构 Pure Fabrication

纯虚构是指为一组相关职责专门设计一个在业务领域中没有直接对应概念的类。权限管理中有用户和角色，却没有“用户接口映射器”这一业务概念。引入 **`UserApiMapper`**，是为了集中处理接口与业务层之间的数据转换。

**如果没有 `UserApiMapper`，这项转换工作可以交给谁？**

- 交给控制器（Controller），控制器除了接收请求、调用业务用例，还要逐项转换请求和响应字段。
- 交给应用服务（Service），业务层就要依赖 HTTP 接口定义的请求和响应类型。
- 交给领域对象（`User`），用户对象就要了解前端的请求和响应格式。即使授权规则不变，调整接口字段也可能需要修改 `User`。

以[批量分配角色](../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/UserController.java#L163-L172)为例，控制器将两次转换都交给 `UserApiMapper`。[`toCommand`](../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/UserApiMapper.java#L48-L51) 将请求中的用户编号、角色编号和操作类型封装成业务命令。业务层判断哪些用户的角色发生了变化，[`toVO`](../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/UserApiMapper.java#L66-L69) 再将这些用户的编号写入响应。

### 13.8 间接性 Indirection

间接性是指引入一个中间对象，协调两个对象之间的交互，减少双方的直接依赖。在 MVC 工程中，**`ApiPermissionInterceptor`** 负责衔接控制器和鉴权用例。控制器用注解声明操作标识，鉴权用例根据这个标识判断当前用户能否执行该操作。

**拦截器的作用是根据鉴权结果决定是否放行请求。** 会话认证确认当前用户的身份。执行带有 `@ApiPermission` 注解的控制器方法前，[`preHandle`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/ApiPermissionInterceptor.java#L18-L26) 调用 [`getApiAuthority`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/PermissionCheckUseCase.java#L18-L19) 检查操作权限。鉴权通过后，请求继续交给控制器处理。鉴权失败时，拦截器抛出“无权执行该操作”异常，系统返回 HTTP 403。即使用户绕过前端按钮直接请求接口，也无法执行未获授权的操作。

**如果没有 `ApiPermissionInterceptor`，控制器和鉴权用例如何配合？**

- 如果由各个控制器直接调用鉴权用例，每个受保护的接口都要在执行业务前检查权限，并处理无权访问的情况。新增接口时，开发者容易漏掉这一步。
- 如果让鉴权用例自己读取操作标识，它就要依赖 Spring MVC 的 `HandlerMethod`，还要解析控制器方法上的注解。

以查询[“我的权限”](../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/UserController.java#L188-L197)为例，`UserController` 用 `@ApiPermission("getMyAuthorization")` 声明操作标识。[会话认证通过后](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/ApiPermissionWebConfiguration.java#L13-L17)，[拦截器](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/ApiPermissionInterceptor.java#L18-L26)读取注解，将 `getMyAuthorization` 交给[鉴权用例](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L82-L94)判断。用户[缺少 `permission:viewOwn` 权限](../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L167-L207)时，请求在进入控制器前就会被拒绝，返回 HTTP 403。

### 13.9 防止变化 Protected Variations

防止变化是指用稳定的接口隔离可能发生变化的部分，让调用方无须随内部实现一起修改。三套 MVC 实现登记应用时，负责检查编码和保存应用的对象各不相同。控制器只依赖 [`ApplicationUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java#L8-L15) 约定的登记命令和返回结果。

**如果没有统一的登记接口，切换实现会怎样影响控制器？**

- 如果控制器直接依赖结构化实现的 `StructuredApplicationService`，切换到 DDD 时，就要把依赖改成 `DddBusinessApplicationService`。
- 如果由控制器根据配置选择具体服务，每增加一套实现，控制器都要增加一个分支，即使前端提交的字段完全相同。

以登记应用为例，[结构化服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/app/StructuredApplicationService.java#L44-L53)查重后直接保存 JPA 实体，[DDD 应用服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/app/DddBusinessApplicationService.java#L53-L59)查重后将领域对象交给仓储保存，满血模型则由 [`BusinessApplication.save`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/BusinessApplication.java#L79-L85) 在首次保存时查重。无论启动时选择哪套实现，[控制器](../rbac2-MVC/src/main/java/com/rbac2/unified/api/app/ApplicationController.java#L35-L45)都只调用 `applications.createApplication(command)`。三套实现也遵守同一约定，重复登记已有编码时[均返回 HTTP 409](../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L12-L36)。

## 14. 各模块领域类图

### 14.1 用户管理

[![图 14-1　DDD · 用户管理领域类图](ProjectMarkdown/user/user-domain-ddd.drawio.png)](ProjectMarkdown/user/user-domain-ddd.drawio.png)

[![图 14-2　FullPower · 用户管理领域类图](ProjectMarkdown/user/user-domain-fullpower.drawio.png)](ProjectMarkdown/user/user-domain-fullpower.drawio.png)

### 14.2 部门组织

[![图 14-3　DDD · 部门组织领域类图](ProjectMarkdown/department/department-domain-ddd.drawio.png)](ProjectMarkdown/department/department-domain-ddd.drawio.png)

[![图 14-4　FullPower · 部门组织领域类图](ProjectMarkdown/department/department-domain-fullpower.drawio.png)](ProjectMarkdown/department/department-domain-fullpower.drawio.png)

### 14.3 角色与角色继承

[![图 14-5　DDD · 角色与角色继承领域类图](ProjectMarkdown/role/role-domain-ddd.drawio.png)](ProjectMarkdown/role/role-domain-ddd.drawio.png)

[![图 14-6　FullPower · 角色与角色继承领域类图](ProjectMarkdown/role/role-domain-fullpower.drawio.png)](ProjectMarkdown/role/role-domain-fullpower.drawio.png)

### 14.4 授权约束

[![图 14-7　DDD · 授权约束领域类图](ProjectMarkdown/constraint/constraint-domain-ddd.drawio.png)](ProjectMarkdown/constraint/constraint-domain-ddd.drawio.png)

[![图 14-8　FullPower · 授权约束领域类图](ProjectMarkdown/constraint/constraint-domain-fullpower.drawio.png)](ProjectMarkdown/constraint/constraint-domain-fullpower.drawio.png)

### 14.5 菜单与按钮权限

[![图 14-9　DDD · 菜单与按钮权限领域类图](ProjectMarkdown/permission/permission-domain-ddd.drawio.png)](ProjectMarkdown/permission/permission-domain-ddd.drawio.png)

[![图 14-10　FullPower · 菜单与按钮权限领域类图](ProjectMarkdown/permission/permission-domain-fullpower.drawio.png)](ProjectMarkdown/permission/permission-domain-fullpower.drawio.png)

### 14.6 应用 API

[![图 14-11　DDD · 应用 API 领域类图](ProjectMarkdown/api/api-domain-ddd.drawio.png)](ProjectMarkdown/api/api-domain-ddd.drawio.png)

[![图 14-12　FullPower · 应用 API 领域类图](ProjectMarkdown/api/api-domain-fullpower.drawio.png)](ProjectMarkdown/api/api-domain-fullpower.drawio.png)

### 14.7 接入应用

[![图 14-13　DDD · 接入应用领域类图](ProjectMarkdown/app/app-domain-ddd.drawio.png)](ProjectMarkdown/app/app-domain-ddd.drawio.png)

[![图 14-14　FullPower · 接入应用领域类图](ProjectMarkdown/app/app-domain-fullpower.drawio.png)](ProjectMarkdown/app/app-domain-fullpower.drawio.png)

### 14.8 登录、鉴权与身份目录

#### 登录与会话

[![图 14-15　DDD · 登录与会话领域类图](ProjectMarkdown/auth/auth-domain-session-ddd.drawio.png)](ProjectMarkdown/auth/auth-domain-session-ddd.drawio.png)

[![图 14-16　FullPower · 登录与会话领域类图](ProjectMarkdown/auth/auth-domain-session-fullpower.drawio.png)](ProjectMarkdown/auth/auth-domain-session-fullpower.drawio.png)

#### 权限检查

[![图 14-17　DDD · 权限检查领域类图](ProjectMarkdown/auth/auth-domain-check-ddd.drawio.png)](ProjectMarkdown/auth/auth-domain-check-ddd.drawio.png)

[![图 14-18　FullPower · 权限检查领域类图](ProjectMarkdown/auth/auth-domain-check-fullpower.drawio.png)](ProjectMarkdown/auth/auth-domain-check-fullpower.drawio.png)

#### 身份目录

[![图 14-19　DDD · 身份目录领域类图](ProjectMarkdown/auth/auth-domain-directory-ddd.drawio.png)](ProjectMarkdown/auth/auth-domain-directory-ddd.drawio.png)

[![图 14-20　FullPower · 身份目录领域类图](ProjectMarkdown/auth/auth-domain-directory-fullpower.drawio.png)](ProjectMarkdown/auth/auth-domain-directory-fullpower.drawio.png)

### 14.9 操作日志

[![图 14-21　DDD · 操作日志领域类图](ProjectMarkdown/audit/audit-domain-ddd.drawio.png)](ProjectMarkdown/audit/audit-domain-ddd.drawio.png)

[![图 14-22　FullPower · 操作日志领域类图](ProjectMarkdown/audit/audit-domain-fullpower.drawio.png)](ProjectMarkdown/audit/audit-domain-fullpower.drawio.png)

## 15. 各模块业务方法顺序图

| 业务模块 | 业务方法 |
| --- | --- |
| [用户管理](#151-用户管理) | [查询用户列表](#1511-查询用户列表-listusers) · [新增用户](#1512-新增用户-createuser) · [查询用户详情](#1513-查询用户详情-getuser) · [修改资料、密码与所属部门](#1514-修改资料密码与所属部门-updateuser) · [删除用户](#1515-删除用户-deleteuser) · [启停用户](#1516-启停用户-changeuserstatus) · [替换用户的直接角色](#1517-替换用户的直接角色-replaceuserroles) · [批量分配或撤销角色](#1518-批量分配或撤销角色-batchassignroles) · [查看用户有效权限与来源](#1519-查看用户有效权限与来源-getuserauthorization) · [查看本人有效权限与来源](#15110-查看本人有效权限与来源-getmyauthorization) · [预览本人应用访问资格](#15111-预览本人应用访问资格-previewmyaccess) |
| [部门组织](#152-部门组织) | [查询部门树](#1521-查询部门树-listdepartments) · [新增部门](#1522-新增部门-createdepartment) · [查询部门详情](#1523-查询部门详情-getdepartment) · [修改名称与调整上级](#1524-修改名称与调整上级-updatedepartment) · [删除部门](#1525-删除部门-deletedepartment) |
| [角色与角色继承](#153-角色与角色继承) | [查询角色列表](#1531-查询角色列表-listroles) · [查询角色详情](#1532-查询角色详情-getrole) · [新增角色](#1533-新增角色-createrole) · [修改角色](#1534-修改角色-updaterole) · [启停角色](#1535-启停角色-changerolestatus) · [查看角色有效权限与来源](#1536-查看角色有效权限与来源-getroleauthorization) · [删除角色](#1537-删除角色-deleterole) |
| [授权约束](#154-授权约束) | [查询授权约束列表](#1541-查询授权约束列表-listconstraints) · [新增授权约束](#1542-新增授权约束-createconstraint) · [查询授权约束详情](#1543-查询授权约束详情-getconstraint) · [修改授权约束](#1544-修改授权约束-updateconstraint) · [删除授权约束](#1545-删除授权约束-deleteconstraint) · [启停授权约束](#1546-启停授权约束-changeconstraintstatus) |
| [菜单与按钮权限](#155-菜单与按钮权限) | [查询权限树](#1551-查询权限树-listpermissions) · [查询权限详情](#1552-查询权限详情-getpermission) · [新增权限](#1553-新增权限-createpermission) · [修改权限](#1554-修改权限-updatepermission) · [启停权限](#1555-启停权限-changepermissionstatus) · [删除权限](#1556-删除权限-deletepermission) |
| [应用 API](#156-应用-api) | [查询接口列表](#1561-查询接口列表-listapis) · [查询接口详情](#1562-查询接口详情-getapi) · [新增接口](#1563-新增接口-createapi) · [修改接口](#1564-修改接口-updateapi) · [删除接口](#1565-删除接口-deleteapi) |
| [接入应用](#157-接入应用) | [查询接入应用列表](#1571-查询接入应用列表-listapplications) · [查询接入应用详情](#1572-查询接入应用详情-getapplication) · [新增接入应用](#1573-新增接入应用-createapplication) · [修改应用名称](#1574-修改应用名称-updateapplication) · [启停接入应用](#1575-启停接入应用-changeapplicationstatus) · [删除接入应用](#1576-删除接入应用-deleteapplication) |
| [登录、鉴权与身份目录](#158-登录鉴权与身份目录) | [登录指定应用](#1581-登录指定应用-login) · [校验登录会话](#1582-校验登录会话-authenticate) · [退出当前会话](#1583-退出当前会话-logout) · [查看本人身份和有效权限](#1584-查看本人身份和有效权限-getidentitycurrentuser) · [检查菜单或按钮权限](#1585-检查菜单或按钮权限-checkidentitypermission) · [列出可调用的 API](#1586-列出可调用的-api-listapiauthorities) · [检查单个 API 权限](#1587-检查单个-api-权限-getapiauthority) · [逐级查询部门](#1588-逐级查询部门-listidentitydepartments) · [查询部门直属用户](#1589-查询部门直属用户-listidentitydepartmentusers) · [按 ID 查询用户身份](#15810-按-id-查询用户身份-lookupidentityuser) |
| [操作日志](#159-操作日志) | [写入本应用的操作日志](#1591-写入本应用的操作日志-writeauditlog) · [查询本应用的操作日志](#1592-查询本应用的操作日志-listauditlogs) |

### 15.1 用户管理

#### 15.1.1 查询用户列表 `listUsers`

[![图 15-1　结构化 · listUsers 顺序图](ProjectMarkdown/user/sequence/01-listUsers-structured.drawio.png)](ProjectMarkdown/user/sequence/01-listUsers-structured.drawio.png)

[![图 15-2　DDD · listUsers 顺序图](ProjectMarkdown/user/sequence/01-listUsers-ddd.drawio.png)](ProjectMarkdown/user/sequence/01-listUsers-ddd.drawio.png)

[![图 15-3　FullPower · listUsers 顺序图](ProjectMarkdown/user/sequence/01-listUsers-fullpower.drawio.png)](ProjectMarkdown/user/sequence/01-listUsers-fullpower.drawio.png)

#### 15.1.2 新增用户 `createUser`

[![图 15-4　结构化 · createUser 顺序图](ProjectMarkdown/user/sequence/02-createUser-structured.drawio.png)](ProjectMarkdown/user/sequence/02-createUser-structured.drawio.png)

[![图 15-5　DDD · createUser 顺序图](ProjectMarkdown/user/sequence/02-createUser-ddd.drawio.png)](ProjectMarkdown/user/sequence/02-createUser-ddd.drawio.png)

[![图 15-6　FullPower · createUser 顺序图](ProjectMarkdown/user/sequence/02-createUser-fullpower.drawio.png)](ProjectMarkdown/user/sequence/02-createUser-fullpower.drawio.png)

#### 15.1.3 查询用户详情 `getUser`

[![图 15-7　结构化 · getUser 顺序图](ProjectMarkdown/user/sequence/03-getUser-structured.drawio.png)](ProjectMarkdown/user/sequence/03-getUser-structured.drawio.png)

[![图 15-8　DDD · getUser 顺序图](ProjectMarkdown/user/sequence/03-getUser-ddd.drawio.png)](ProjectMarkdown/user/sequence/03-getUser-ddd.drawio.png)

[![图 15-9　FullPower · getUser 顺序图](ProjectMarkdown/user/sequence/03-getUser-fullpower.drawio.png)](ProjectMarkdown/user/sequence/03-getUser-fullpower.drawio.png)

#### 15.1.4 修改资料、密码与所属部门 `updateUser`

[![图 15-10　结构化 · updateUser 顺序图](ProjectMarkdown/user/sequence/04-updateUser-structured.drawio.png)](ProjectMarkdown/user/sequence/04-updateUser-structured.drawio.png)

[![图 15-11　DDD · updateUser 顺序图](ProjectMarkdown/user/sequence/04-updateUser-ddd.drawio.png)](ProjectMarkdown/user/sequence/04-updateUser-ddd.drawio.png)

[![图 15-12　FullPower · updateUser 顺序图](ProjectMarkdown/user/sequence/04-updateUser-fullpower.drawio.png)](ProjectMarkdown/user/sequence/04-updateUser-fullpower.drawio.png)

#### 15.1.5 删除用户 `deleteUser`

[![图 15-13　结构化 · deleteUser 顺序图](ProjectMarkdown/user/sequence/05-deleteUser-structured.drawio.png)](ProjectMarkdown/user/sequence/05-deleteUser-structured.drawio.png)

[![图 15-14　DDD · deleteUser 顺序图](ProjectMarkdown/user/sequence/05-deleteUser-ddd.drawio.png)](ProjectMarkdown/user/sequence/05-deleteUser-ddd.drawio.png)

[![图 15-15　FullPower · deleteUser 顺序图](ProjectMarkdown/user/sequence/05-deleteUser-fullpower.drawio.png)](ProjectMarkdown/user/sequence/05-deleteUser-fullpower.drawio.png)

#### 15.1.6 启停用户 `changeUserStatus`

[![图 15-16　结构化 · changeUserStatus 顺序图](ProjectMarkdown/user/sequence/06-changeUserStatus-structured.drawio.png)](ProjectMarkdown/user/sequence/06-changeUserStatus-structured.drawio.png)

[![图 15-17　DDD · changeUserStatus 顺序图](ProjectMarkdown/user/sequence/06-changeUserStatus-ddd.drawio.png)](ProjectMarkdown/user/sequence/06-changeUserStatus-ddd.drawio.png)

[![图 15-18　FullPower · changeUserStatus 顺序图](ProjectMarkdown/user/sequence/06-changeUserStatus-fullpower.drawio.png)](ProjectMarkdown/user/sequence/06-changeUserStatus-fullpower.drawio.png)

#### 15.1.7 替换用户的直接角色 `replaceUserRoles`

[![图 15-19　结构化 · replaceUserRoles 顺序图](ProjectMarkdown/user/sequence/07-replaceUserRoles-structured.drawio.png)](ProjectMarkdown/user/sequence/07-replaceUserRoles-structured.drawio.png)

[![图 15-20　DDD · replaceUserRoles 顺序图](ProjectMarkdown/user/sequence/07-replaceUserRoles-ddd.drawio.png)](ProjectMarkdown/user/sequence/07-replaceUserRoles-ddd.drawio.png)

[![图 15-21　FullPower · replaceUserRoles 顺序图](ProjectMarkdown/user/sequence/07-replaceUserRoles-fullpower.drawio.png)](ProjectMarkdown/user/sequence/07-replaceUserRoles-fullpower.drawio.png)

#### 15.1.8 批量分配或撤销角色 `batchAssignRoles`

[![图 15-22　结构化 · batchAssignRoles 顺序图](ProjectMarkdown/user/sequence/08-batchAssignRoles-structured.drawio.png)](ProjectMarkdown/user/sequence/08-batchAssignRoles-structured.drawio.png)

[![图 15-23　DDD · batchAssignRoles 顺序图](ProjectMarkdown/user/sequence/08-batchAssignRoles-ddd.drawio.png)](ProjectMarkdown/user/sequence/08-batchAssignRoles-ddd.drawio.png)

[![图 15-24　FullPower · batchAssignRoles 顺序图](ProjectMarkdown/user/sequence/08-batchAssignRoles-fullpower.drawio.png)](ProjectMarkdown/user/sequence/08-batchAssignRoles-fullpower.drawio.png)

#### 15.1.9 查看用户有效权限与来源 `getUserAuthorization`

[![图 15-25　结构化 · getUserAuthorization 顺序图](ProjectMarkdown/user/sequence/09-getUserAuthorization-structured.drawio.png)](ProjectMarkdown/user/sequence/09-getUserAuthorization-structured.drawio.png)

[![图 15-26　DDD · getUserAuthorization 顺序图](ProjectMarkdown/user/sequence/09-getUserAuthorization-ddd.drawio.png)](ProjectMarkdown/user/sequence/09-getUserAuthorization-ddd.drawio.png)

[![图 15-27　FullPower · getUserAuthorization 顺序图](ProjectMarkdown/user/sequence/09-getUserAuthorization-fullpower.drawio.png)](ProjectMarkdown/user/sequence/09-getUserAuthorization-fullpower.drawio.png)

#### 15.1.10 查看本人有效权限与来源 `getMyAuthorization`

[![图 15-28　结构化 · getMyAuthorization 顺序图](ProjectMarkdown/user/sequence/10-getMyAuthorization-structured.drawio.png)](ProjectMarkdown/user/sequence/10-getMyAuthorization-structured.drawio.png)

[![图 15-29　DDD · getMyAuthorization 顺序图](ProjectMarkdown/user/sequence/10-getMyAuthorization-ddd.drawio.png)](ProjectMarkdown/user/sequence/10-getMyAuthorization-ddd.drawio.png)

[![图 15-30　FullPower · getMyAuthorization 顺序图](ProjectMarkdown/user/sequence/10-getMyAuthorization-fullpower.drawio.png)](ProjectMarkdown/user/sequence/10-getMyAuthorization-fullpower.drawio.png)

#### 15.1.11 预览本人应用访问资格 `previewMyAccess`

[![图 15-31　结构化 · previewMyAccess 顺序图](ProjectMarkdown/user/sequence/11-previewMyAccess-structured.drawio.png)](ProjectMarkdown/user/sequence/11-previewMyAccess-structured.drawio.png)

[![图 15-32　DDD · previewMyAccess 顺序图](ProjectMarkdown/user/sequence/11-previewMyAccess-ddd.drawio.png)](ProjectMarkdown/user/sequence/11-previewMyAccess-ddd.drawio.png)

[![图 15-33　FullPower · previewMyAccess 顺序图](ProjectMarkdown/user/sequence/11-previewMyAccess-fullpower.drawio.png)](ProjectMarkdown/user/sequence/11-previewMyAccess-fullpower.drawio.png)

### 15.2 部门组织

#### 15.2.1 查询部门树 `listDepartments`

[![图 15-34　结构化 · listDepartments 顺序图](ProjectMarkdown/department/sequence/01-listDepartments-structured.drawio.png)](ProjectMarkdown/department/sequence/01-listDepartments-structured.drawio.png)

[![图 15-35　DDD · listDepartments 顺序图](ProjectMarkdown/department/sequence/01-listDepartments-ddd.drawio.png)](ProjectMarkdown/department/sequence/01-listDepartments-ddd.drawio.png)

[![图 15-36　FullPower · listDepartments 顺序图](ProjectMarkdown/department/sequence/01-listDepartments-fullpower.drawio.png)](ProjectMarkdown/department/sequence/01-listDepartments-fullpower.drawio.png)

#### 15.2.2 新增部门 `createDepartment`

[![图 15-37　结构化 · createDepartment 顺序图](ProjectMarkdown/department/sequence/02-createDepartment-structured.drawio.png)](ProjectMarkdown/department/sequence/02-createDepartment-structured.drawio.png)

[![图 15-38　DDD · createDepartment 顺序图](ProjectMarkdown/department/sequence/02-createDepartment-ddd.drawio.png)](ProjectMarkdown/department/sequence/02-createDepartment-ddd.drawio.png)

[![图 15-39　FullPower · createDepartment 顺序图](ProjectMarkdown/department/sequence/02-createDepartment-fullpower.drawio.png)](ProjectMarkdown/department/sequence/02-createDepartment-fullpower.drawio.png)

#### 15.2.3 查询部门详情 `getDepartment`

[![图 15-40　结构化 · getDepartment 顺序图](ProjectMarkdown/department/sequence/03-getDepartment-structured.drawio.png)](ProjectMarkdown/department/sequence/03-getDepartment-structured.drawio.png)

[![图 15-41　DDD · getDepartment 顺序图](ProjectMarkdown/department/sequence/03-getDepartment-ddd.drawio.png)](ProjectMarkdown/department/sequence/03-getDepartment-ddd.drawio.png)

[![图 15-42　FullPower · getDepartment 顺序图](ProjectMarkdown/department/sequence/03-getDepartment-fullpower.drawio.png)](ProjectMarkdown/department/sequence/03-getDepartment-fullpower.drawio.png)

#### 15.2.4 修改名称与调整上级 `updateDepartment`

[![图 15-43　结构化 · updateDepartment 顺序图](ProjectMarkdown/department/sequence/04-updateDepartment-structured.drawio.png)](ProjectMarkdown/department/sequence/04-updateDepartment-structured.drawio.png)

[![图 15-44　DDD · updateDepartment 顺序图](ProjectMarkdown/department/sequence/04-updateDepartment-ddd.drawio.png)](ProjectMarkdown/department/sequence/04-updateDepartment-ddd.drawio.png)

[![图 15-45　FullPower · updateDepartment 顺序图](ProjectMarkdown/department/sequence/04-updateDepartment-fullpower.drawio.png)](ProjectMarkdown/department/sequence/04-updateDepartment-fullpower.drawio.png)

#### 15.2.5 删除部门 `deleteDepartment`

[![图 15-46　结构化 · deleteDepartment 顺序图](ProjectMarkdown/department/sequence/05-deleteDepartment-structured.drawio.png)](ProjectMarkdown/department/sequence/05-deleteDepartment-structured.drawio.png)

[![图 15-47　DDD · deleteDepartment 顺序图](ProjectMarkdown/department/sequence/05-deleteDepartment-ddd.drawio.png)](ProjectMarkdown/department/sequence/05-deleteDepartment-ddd.drawio.png)

[![图 15-48　FullPower · deleteDepartment 顺序图](ProjectMarkdown/department/sequence/05-deleteDepartment-fullpower.drawio.png)](ProjectMarkdown/department/sequence/05-deleteDepartment-fullpower.drawio.png)

### 15.3 角色与角色继承

#### 15.3.1 查询角色列表 `listRoles`

[![图 15-49　结构化 · listRoles 顺序图](ProjectMarkdown/role/sequence/01-listRoles-structured.drawio.png)](ProjectMarkdown/role/sequence/01-listRoles-structured.drawio.png)

[![图 15-50　DDD · listRoles 顺序图](ProjectMarkdown/role/sequence/01-listRoles-ddd.drawio.png)](ProjectMarkdown/role/sequence/01-listRoles-ddd.drawio.png)

[![图 15-51　FullPower · listRoles 顺序图](ProjectMarkdown/role/sequence/01-listRoles-fullpower.drawio.png)](ProjectMarkdown/role/sequence/01-listRoles-fullpower.drawio.png)

#### 15.3.2 查询角色详情 `getRole`

[![图 15-52　结构化 · getRole 顺序图](ProjectMarkdown/role/sequence/02-getRole-structured.drawio.png)](ProjectMarkdown/role/sequence/02-getRole-structured.drawio.png)

[![图 15-53　DDD · getRole 顺序图](ProjectMarkdown/role/sequence/02-getRole-ddd.drawio.png)](ProjectMarkdown/role/sequence/02-getRole-ddd.drawio.png)

[![图 15-54　FullPower · getRole 顺序图](ProjectMarkdown/role/sequence/02-getRole-fullpower.drawio.png)](ProjectMarkdown/role/sequence/02-getRole-fullpower.drawio.png)

#### 15.3.3 新增角色 `createRole`

[![图 15-55　结构化 · createRole 顺序图](ProjectMarkdown/role/sequence/03-createRole-structured.drawio.png)](ProjectMarkdown/role/sequence/03-createRole-structured.drawio.png)

[![图 15-56　DDD · createRole 顺序图](ProjectMarkdown/role/sequence/03-createRole-ddd.drawio.png)](ProjectMarkdown/role/sequence/03-createRole-ddd.drawio.png)

[![图 15-57　FullPower · createRole 顺序图](ProjectMarkdown/role/sequence/03-createRole-fullpower.drawio.png)](ProjectMarkdown/role/sequence/03-createRole-fullpower.drawio.png)

#### 15.3.4 修改角色 `updateRole`

[![图 15-58　结构化 · updateRole 顺序图](ProjectMarkdown/role/sequence/04-updateRole-structured.drawio.png)](ProjectMarkdown/role/sequence/04-updateRole-structured.drawio.png)

[![图 15-59　DDD · updateRole 顺序图](ProjectMarkdown/role/sequence/04-updateRole-ddd.drawio.png)](ProjectMarkdown/role/sequence/04-updateRole-ddd.drawio.png)

[![图 15-60　FullPower · updateRole 顺序图](ProjectMarkdown/role/sequence/04-updateRole-fullpower.drawio.png)](ProjectMarkdown/role/sequence/04-updateRole-fullpower.drawio.png)

#### 15.3.5 启停角色 `changeRoleStatus`

[![图 15-61　结构化 · changeRoleStatus 顺序图](ProjectMarkdown/role/sequence/05-changeRoleStatus-structured.drawio.png)](ProjectMarkdown/role/sequence/05-changeRoleStatus-structured.drawio.png)

[![图 15-62　DDD · changeRoleStatus 顺序图](ProjectMarkdown/role/sequence/05-changeRoleStatus-ddd.drawio.png)](ProjectMarkdown/role/sequence/05-changeRoleStatus-ddd.drawio.png)

[![图 15-63　FullPower · changeRoleStatus 顺序图](ProjectMarkdown/role/sequence/05-changeRoleStatus-fullpower.drawio.png)](ProjectMarkdown/role/sequence/05-changeRoleStatus-fullpower.drawio.png)

#### 15.3.6 查看角色有效权限与来源 `getRoleAuthorization`

[![图 15-64　结构化 · getRoleAuthorization 顺序图](ProjectMarkdown/role/sequence/06-getRoleAuthorization-structured.drawio.png)](ProjectMarkdown/role/sequence/06-getRoleAuthorization-structured.drawio.png)

[![图 15-65　DDD · getRoleAuthorization 顺序图](ProjectMarkdown/role/sequence/06-getRoleAuthorization-ddd.drawio.png)](ProjectMarkdown/role/sequence/06-getRoleAuthorization-ddd.drawio.png)

[![图 15-66　FullPower · getRoleAuthorization 顺序图](ProjectMarkdown/role/sequence/06-getRoleAuthorization-fullpower.drawio.png)](ProjectMarkdown/role/sequence/06-getRoleAuthorization-fullpower.drawio.png)

#### 15.3.7 删除角色 `deleteRole`

[![图 15-67　结构化 · deleteRole 顺序图](ProjectMarkdown/role/sequence/07-deleteRole-structured.drawio.png)](ProjectMarkdown/role/sequence/07-deleteRole-structured.drawio.png)

[![图 15-68　DDD · deleteRole 顺序图](ProjectMarkdown/role/sequence/07-deleteRole-ddd.drawio.png)](ProjectMarkdown/role/sequence/07-deleteRole-ddd.drawio.png)

[![图 15-69　FullPower · deleteRole 顺序图](ProjectMarkdown/role/sequence/07-deleteRole-fullpower.drawio.png)](ProjectMarkdown/role/sequence/07-deleteRole-fullpower.drawio.png)

### 15.4 授权约束

#### 15.4.1 查询授权约束列表 `listConstraints`

[![图 15-70　结构化 · listConstraints 顺序图](ProjectMarkdown/constraint/sequence/01-listConstraints-structured.drawio.png)](ProjectMarkdown/constraint/sequence/01-listConstraints-structured.drawio.png)

[![图 15-71　DDD · listConstraints 顺序图](ProjectMarkdown/constraint/sequence/01-listConstraints-ddd.drawio.png)](ProjectMarkdown/constraint/sequence/01-listConstraints-ddd.drawio.png)

[![图 15-72　FullPower · listConstraints 顺序图](ProjectMarkdown/constraint/sequence/01-listConstraints-fullpower.drawio.png)](ProjectMarkdown/constraint/sequence/01-listConstraints-fullpower.drawio.png)

#### 15.4.2 新增授权约束 `createConstraint`

[![图 15-73　结构化 · createConstraint 顺序图](ProjectMarkdown/constraint/sequence/02-createConstraint-structured.drawio.png)](ProjectMarkdown/constraint/sequence/02-createConstraint-structured.drawio.png)

[![图 15-74　DDD · createConstraint 顺序图](ProjectMarkdown/constraint/sequence/02-createConstraint-ddd.drawio.png)](ProjectMarkdown/constraint/sequence/02-createConstraint-ddd.drawio.png)

[![图 15-75　FullPower · createConstraint 顺序图](ProjectMarkdown/constraint/sequence/02-createConstraint-fullpower.drawio.png)](ProjectMarkdown/constraint/sequence/02-createConstraint-fullpower.drawio.png)

#### 15.4.3 查询授权约束详情 `getConstraint`

[![图 15-76　结构化 · getConstraint 顺序图](ProjectMarkdown/constraint/sequence/03-getConstraint-structured.drawio.png)](ProjectMarkdown/constraint/sequence/03-getConstraint-structured.drawio.png)

[![图 15-77　DDD · getConstraint 顺序图](ProjectMarkdown/constraint/sequence/03-getConstraint-ddd.drawio.png)](ProjectMarkdown/constraint/sequence/03-getConstraint-ddd.drawio.png)

[![图 15-78　FullPower · getConstraint 顺序图](ProjectMarkdown/constraint/sequence/03-getConstraint-fullpower.drawio.png)](ProjectMarkdown/constraint/sequence/03-getConstraint-fullpower.drawio.png)

#### 15.4.4 修改授权约束 `updateConstraint`

[![图 15-79　结构化 · updateConstraint 顺序图](ProjectMarkdown/constraint/sequence/04-updateConstraint-structured.drawio.png)](ProjectMarkdown/constraint/sequence/04-updateConstraint-structured.drawio.png)

[![图 15-80　DDD · updateConstraint 顺序图](ProjectMarkdown/constraint/sequence/04-updateConstraint-ddd.drawio.png)](ProjectMarkdown/constraint/sequence/04-updateConstraint-ddd.drawio.png)

[![图 15-81　FullPower · updateConstraint 顺序图](ProjectMarkdown/constraint/sequence/04-updateConstraint-fullpower.drawio.png)](ProjectMarkdown/constraint/sequence/04-updateConstraint-fullpower.drawio.png)

#### 15.4.5 删除授权约束 `deleteConstraint`

[![图 15-82　结构化 · deleteConstraint 顺序图](ProjectMarkdown/constraint/sequence/05-deleteConstraint-structured.drawio.png)](ProjectMarkdown/constraint/sequence/05-deleteConstraint-structured.drawio.png)

[![图 15-83　DDD · deleteConstraint 顺序图](ProjectMarkdown/constraint/sequence/05-deleteConstraint-ddd.drawio.png)](ProjectMarkdown/constraint/sequence/05-deleteConstraint-ddd.drawio.png)

[![图 15-84　FullPower · deleteConstraint 顺序图](ProjectMarkdown/constraint/sequence/05-deleteConstraint-fullpower.drawio.png)](ProjectMarkdown/constraint/sequence/05-deleteConstraint-fullpower.drawio.png)

#### 15.4.6 启停授权约束 `changeConstraintStatus`

[![图 15-85　结构化 · changeConstraintStatus 顺序图](ProjectMarkdown/constraint/sequence/06-changeConstraintStatus-structured.drawio.png)](ProjectMarkdown/constraint/sequence/06-changeConstraintStatus-structured.drawio.png)

[![图 15-86　DDD · changeConstraintStatus 顺序图](ProjectMarkdown/constraint/sequence/06-changeConstraintStatus-ddd.drawio.png)](ProjectMarkdown/constraint/sequence/06-changeConstraintStatus-ddd.drawio.png)

[![图 15-87　FullPower · changeConstraintStatus 顺序图](ProjectMarkdown/constraint/sequence/06-changeConstraintStatus-fullpower.drawio.png)](ProjectMarkdown/constraint/sequence/06-changeConstraintStatus-fullpower.drawio.png)

### 15.5 菜单与按钮权限

#### 15.5.1 查询权限树 `listPermissions`

[![图 15-88　结构化 · listPermissions 顺序图](ProjectMarkdown/permission/sequence/01-listPermissions-structured.drawio.png)](ProjectMarkdown/permission/sequence/01-listPermissions-structured.drawio.png)

[![图 15-89　DDD · listPermissions 顺序图](ProjectMarkdown/permission/sequence/01-listPermissions-ddd.drawio.png)](ProjectMarkdown/permission/sequence/01-listPermissions-ddd.drawio.png)

[![图 15-90　FullPower · listPermissions 顺序图](ProjectMarkdown/permission/sequence/01-listPermissions-fullpower.drawio.png)](ProjectMarkdown/permission/sequence/01-listPermissions-fullpower.drawio.png)

#### 15.5.2 查询权限详情 `getPermission`

[![图 15-91　结构化 · getPermission 顺序图](ProjectMarkdown/permission/sequence/02-getPermission-structured.drawio.png)](ProjectMarkdown/permission/sequence/02-getPermission-structured.drawio.png)

[![图 15-92　DDD · getPermission 顺序图](ProjectMarkdown/permission/sequence/02-getPermission-ddd.drawio.png)](ProjectMarkdown/permission/sequence/02-getPermission-ddd.drawio.png)

[![图 15-93　FullPower · getPermission 顺序图](ProjectMarkdown/permission/sequence/02-getPermission-fullpower.drawio.png)](ProjectMarkdown/permission/sequence/02-getPermission-fullpower.drawio.png)

#### 15.5.3 新增权限 `createPermission`

[![图 15-94　结构化 · createPermission 顺序图](ProjectMarkdown/permission/sequence/03-createPermission-structured.drawio.png)](ProjectMarkdown/permission/sequence/03-createPermission-structured.drawio.png)

[![图 15-95　DDD · createPermission 顺序图](ProjectMarkdown/permission/sequence/03-createPermission-ddd.drawio.png)](ProjectMarkdown/permission/sequence/03-createPermission-ddd.drawio.png)

[![图 15-96　FullPower · createPermission 顺序图](ProjectMarkdown/permission/sequence/03-createPermission-fullpower.drawio.png)](ProjectMarkdown/permission/sequence/03-createPermission-fullpower.drawio.png)

#### 15.5.4 修改权限 `updatePermission`

[![图 15-97　结构化 · updatePermission 顺序图](ProjectMarkdown/permission/sequence/04-updatePermission-structured.drawio.png)](ProjectMarkdown/permission/sequence/04-updatePermission-structured.drawio.png)

[![图 15-98　DDD · updatePermission 顺序图](ProjectMarkdown/permission/sequence/04-updatePermission-ddd.drawio.png)](ProjectMarkdown/permission/sequence/04-updatePermission-ddd.drawio.png)

[![图 15-99　FullPower · updatePermission 顺序图](ProjectMarkdown/permission/sequence/04-updatePermission-fullpower.drawio.png)](ProjectMarkdown/permission/sequence/04-updatePermission-fullpower.drawio.png)

#### 15.5.5 启停权限 `changePermissionStatus`

[![图 15-100　结构化 · changePermissionStatus 顺序图](ProjectMarkdown/permission/sequence/05-changePermissionStatus-structured.drawio.png)](ProjectMarkdown/permission/sequence/05-changePermissionStatus-structured.drawio.png)

[![图 15-101　DDD · changePermissionStatus 顺序图](ProjectMarkdown/permission/sequence/05-changePermissionStatus-ddd.drawio.png)](ProjectMarkdown/permission/sequence/05-changePermissionStatus-ddd.drawio.png)

[![图 15-102　FullPower · changePermissionStatus 顺序图](ProjectMarkdown/permission/sequence/05-changePermissionStatus-fullpower.drawio.png)](ProjectMarkdown/permission/sequence/05-changePermissionStatus-fullpower.drawio.png)

#### 15.5.6 删除权限 `deletePermission`

[![图 15-103　结构化 · deletePermission 顺序图](ProjectMarkdown/permission/sequence/06-deletePermission-structured.drawio.png)](ProjectMarkdown/permission/sequence/06-deletePermission-structured.drawio.png)

[![图 15-104　DDD · deletePermission 顺序图](ProjectMarkdown/permission/sequence/06-deletePermission-ddd.drawio.png)](ProjectMarkdown/permission/sequence/06-deletePermission-ddd.drawio.png)

[![图 15-105　FullPower · deletePermission 顺序图](ProjectMarkdown/permission/sequence/06-deletePermission-fullpower.drawio.png)](ProjectMarkdown/permission/sequence/06-deletePermission-fullpower.drawio.png)

### 15.6 应用 API

#### 15.6.1 查询接口列表 `listApis`

[![图 15-106　结构化 · listApis 顺序图](ProjectMarkdown/api/sequence/01-listApis-structured.drawio.png)](ProjectMarkdown/api/sequence/01-listApis-structured.drawio.png)

[![图 15-107　DDD · listApis 顺序图](ProjectMarkdown/api/sequence/01-listApis-ddd.drawio.png)](ProjectMarkdown/api/sequence/01-listApis-ddd.drawio.png)

[![图 15-108　FullPower · listApis 顺序图](ProjectMarkdown/api/sequence/01-listApis-fullpower.drawio.png)](ProjectMarkdown/api/sequence/01-listApis-fullpower.drawio.png)

#### 15.6.2 查询接口详情 `getApi`

[![图 15-109　结构化 · getApi 顺序图](ProjectMarkdown/api/sequence/02-getApi-structured.drawio.png)](ProjectMarkdown/api/sequence/02-getApi-structured.drawio.png)

[![图 15-110　DDD · getApi 顺序图](ProjectMarkdown/api/sequence/02-getApi-ddd.drawio.png)](ProjectMarkdown/api/sequence/02-getApi-ddd.drawio.png)

[![图 15-111　FullPower · getApi 顺序图](ProjectMarkdown/api/sequence/02-getApi-fullpower.drawio.png)](ProjectMarkdown/api/sequence/02-getApi-fullpower.drawio.png)

#### 15.6.3 新增接口 `createApi`

[![图 15-112　结构化 · createApi 顺序图](ProjectMarkdown/api/sequence/03-createApi-structured.drawio.png)](ProjectMarkdown/api/sequence/03-createApi-structured.drawio.png)

[![图 15-113　DDD · createApi 顺序图](ProjectMarkdown/api/sequence/03-createApi-ddd.drawio.png)](ProjectMarkdown/api/sequence/03-createApi-ddd.drawio.png)

[![图 15-114　FullPower · createApi 顺序图](ProjectMarkdown/api/sequence/03-createApi-fullpower.drawio.png)](ProjectMarkdown/api/sequence/03-createApi-fullpower.drawio.png)

#### 15.6.4 修改接口 `updateApi`

[![图 15-115　结构化 · updateApi 顺序图](ProjectMarkdown/api/sequence/04-updateApi-structured.drawio.png)](ProjectMarkdown/api/sequence/04-updateApi-structured.drawio.png)

[![图 15-116　DDD · updateApi 顺序图](ProjectMarkdown/api/sequence/04-updateApi-ddd.drawio.png)](ProjectMarkdown/api/sequence/04-updateApi-ddd.drawio.png)

[![图 15-117　FullPower · updateApi 顺序图](ProjectMarkdown/api/sequence/04-updateApi-fullpower.drawio.png)](ProjectMarkdown/api/sequence/04-updateApi-fullpower.drawio.png)

#### 15.6.5 删除接口 `deleteApi`

[![图 15-118　结构化 · deleteApi 顺序图](ProjectMarkdown/api/sequence/05-deleteApi-structured.drawio.png)](ProjectMarkdown/api/sequence/05-deleteApi-structured.drawio.png)

[![图 15-119　DDD · deleteApi 顺序图](ProjectMarkdown/api/sequence/05-deleteApi-ddd.drawio.png)](ProjectMarkdown/api/sequence/05-deleteApi-ddd.drawio.png)

[![图 15-120　FullPower · deleteApi 顺序图](ProjectMarkdown/api/sequence/05-deleteApi-fullpower.drawio.png)](ProjectMarkdown/api/sequence/05-deleteApi-fullpower.drawio.png)

### 15.7 接入应用

#### 15.7.1 查询接入应用列表 `listApplications`

[![图 15-121　结构化 · listApplications 顺序图](ProjectMarkdown/app/sequence/01-listApplications-structured.drawio.png)](ProjectMarkdown/app/sequence/01-listApplications-structured.drawio.png)

[![图 15-122　DDD · listApplications 顺序图](ProjectMarkdown/app/sequence/01-listApplications-ddd.drawio.png)](ProjectMarkdown/app/sequence/01-listApplications-ddd.drawio.png)

[![图 15-123　FullPower · listApplications 顺序图](ProjectMarkdown/app/sequence/01-listApplications-fullpower.drawio.png)](ProjectMarkdown/app/sequence/01-listApplications-fullpower.drawio.png)

#### 15.7.2 查询接入应用详情 `getApplication`

[![图 15-124　结构化 · getApplication 顺序图](ProjectMarkdown/app/sequence/02-getApplication-structured.drawio.png)](ProjectMarkdown/app/sequence/02-getApplication-structured.drawio.png)

[![图 15-125　DDD · getApplication 顺序图](ProjectMarkdown/app/sequence/02-getApplication-ddd.drawio.png)](ProjectMarkdown/app/sequence/02-getApplication-ddd.drawio.png)

[![图 15-126　FullPower · getApplication 顺序图](ProjectMarkdown/app/sequence/02-getApplication-fullpower.drawio.png)](ProjectMarkdown/app/sequence/02-getApplication-fullpower.drawio.png)

#### 15.7.3 新增接入应用 `createApplication`

[![图 15-127　结构化 · createApplication 顺序图](ProjectMarkdown/app/sequence/03-createApplication-structured.drawio.png)](ProjectMarkdown/app/sequence/03-createApplication-structured.drawio.png)

[![图 15-128　DDD · createApplication 顺序图](ProjectMarkdown/app/sequence/03-createApplication-ddd.drawio.png)](ProjectMarkdown/app/sequence/03-createApplication-ddd.drawio.png)

[![图 15-129　FullPower · createApplication 顺序图](ProjectMarkdown/app/sequence/03-createApplication-fullpower.drawio.png)](ProjectMarkdown/app/sequence/03-createApplication-fullpower.drawio.png)

#### 15.7.4 修改应用名称 `updateApplication`

[![图 15-130　结构化 · updateApplication 顺序图](ProjectMarkdown/app/sequence/04-updateApplication-structured.drawio.png)](ProjectMarkdown/app/sequence/04-updateApplication-structured.drawio.png)

[![图 15-131　DDD · updateApplication 顺序图](ProjectMarkdown/app/sequence/04-updateApplication-ddd.drawio.png)](ProjectMarkdown/app/sequence/04-updateApplication-ddd.drawio.png)

[![图 15-132　FullPower · updateApplication 顺序图](ProjectMarkdown/app/sequence/04-updateApplication-fullpower.drawio.png)](ProjectMarkdown/app/sequence/04-updateApplication-fullpower.drawio.png)

#### 15.7.5 启停接入应用 `changeApplicationStatus`

[![图 15-133　结构化 · changeApplicationStatus 顺序图](ProjectMarkdown/app/sequence/05-changeApplicationStatus-structured.drawio.png)](ProjectMarkdown/app/sequence/05-changeApplicationStatus-structured.drawio.png)

[![图 15-134　DDD · changeApplicationStatus 顺序图](ProjectMarkdown/app/sequence/05-changeApplicationStatus-ddd.drawio.png)](ProjectMarkdown/app/sequence/05-changeApplicationStatus-ddd.drawio.png)

[![图 15-135　FullPower · changeApplicationStatus 顺序图](ProjectMarkdown/app/sequence/05-changeApplicationStatus-fullpower.drawio.png)](ProjectMarkdown/app/sequence/05-changeApplicationStatus-fullpower.drawio.png)

#### 15.7.6 删除接入应用 `deleteApplication`

[![图 15-136　结构化 · deleteApplication 顺序图](ProjectMarkdown/app/sequence/06-deleteApplication-structured.drawio.png)](ProjectMarkdown/app/sequence/06-deleteApplication-structured.drawio.png)

[![图 15-137　DDD · deleteApplication 顺序图](ProjectMarkdown/app/sequence/06-deleteApplication-ddd.drawio.png)](ProjectMarkdown/app/sequence/06-deleteApplication-ddd.drawio.png)

[![图 15-138　FullPower · deleteApplication 顺序图](ProjectMarkdown/app/sequence/06-deleteApplication-fullpower.drawio.png)](ProjectMarkdown/app/sequence/06-deleteApplication-fullpower.drawio.png)

### 15.8 登录、鉴权与身份目录

#### 15.8.1 登录指定应用 `login`

[![图 15-139　结构化 · login 顺序图](ProjectMarkdown/auth/sequence/01-login-structured.drawio.png)](ProjectMarkdown/auth/sequence/01-login-structured.drawio.png)

[![图 15-140　DDD · login 顺序图](ProjectMarkdown/auth/sequence/01-login-ddd.drawio.png)](ProjectMarkdown/auth/sequence/01-login-ddd.drawio.png)

[![图 15-141　FullPower · login 顺序图](ProjectMarkdown/auth/sequence/01-login-fullpower.drawio.png)](ProjectMarkdown/auth/sequence/01-login-fullpower.drawio.png)

#### 15.8.2 校验登录会话 `authenticate`

[![图 15-142　结构化 · authenticate 顺序图](ProjectMarkdown/auth/sequence/02-authenticate-structured.drawio.png)](ProjectMarkdown/auth/sequence/02-authenticate-structured.drawio.png)

[![图 15-143　DDD · authenticate 顺序图](ProjectMarkdown/auth/sequence/02-authenticate-ddd.drawio.png)](ProjectMarkdown/auth/sequence/02-authenticate-ddd.drawio.png)

[![图 15-144　FullPower · authenticate 顺序图](ProjectMarkdown/auth/sequence/02-authenticate-fullpower.drawio.png)](ProjectMarkdown/auth/sequence/02-authenticate-fullpower.drawio.png)

#### 15.8.3 退出当前会话 `logout`

[![图 15-145　结构化 · logout 顺序图](ProjectMarkdown/auth/sequence/03-logout-structured.drawio.png)](ProjectMarkdown/auth/sequence/03-logout-structured.drawio.png)

[![图 15-146　DDD · logout 顺序图](ProjectMarkdown/auth/sequence/03-logout-ddd.drawio.png)](ProjectMarkdown/auth/sequence/03-logout-ddd.drawio.png)

[![图 15-147　FullPower · logout 顺序图](ProjectMarkdown/auth/sequence/03-logout-fullpower.drawio.png)](ProjectMarkdown/auth/sequence/03-logout-fullpower.drawio.png)

#### 15.8.4 查看本人身份和有效权限 `getIdentityCurrentUser`

[![图 15-148　结构化 · getIdentityCurrentUser 顺序图](ProjectMarkdown/auth/sequence/04-getIdentityCurrentUser-structured.drawio.png)](ProjectMarkdown/auth/sequence/04-getIdentityCurrentUser-structured.drawio.png)

[![图 15-149　DDD · getIdentityCurrentUser 顺序图](ProjectMarkdown/auth/sequence/04-getIdentityCurrentUser-ddd.drawio.png)](ProjectMarkdown/auth/sequence/04-getIdentityCurrentUser-ddd.drawio.png)

[![图 15-150　FullPower · getIdentityCurrentUser 顺序图](ProjectMarkdown/auth/sequence/04-getIdentityCurrentUser-fullpower.drawio.png)](ProjectMarkdown/auth/sequence/04-getIdentityCurrentUser-fullpower.drawio.png)

#### 15.8.5 检查菜单或按钮权限 `checkIdentityPermission`

[![图 15-151　结构化 · checkIdentityPermission 顺序图](ProjectMarkdown/auth/sequence/05-checkIdentityPermission-structured.drawio.png)](ProjectMarkdown/auth/sequence/05-checkIdentityPermission-structured.drawio.png)

[![图 15-152　DDD · checkIdentityPermission 顺序图](ProjectMarkdown/auth/sequence/05-checkIdentityPermission-ddd.drawio.png)](ProjectMarkdown/auth/sequence/05-checkIdentityPermission-ddd.drawio.png)

[![图 15-153　FullPower · checkIdentityPermission 顺序图](ProjectMarkdown/auth/sequence/05-checkIdentityPermission-fullpower.drawio.png)](ProjectMarkdown/auth/sequence/05-checkIdentityPermission-fullpower.drawio.png)

#### 15.8.6 列出可调用的 API `listApiAuthorities`

[![图 15-154　结构化 · listApiAuthorities 顺序图](ProjectMarkdown/auth/sequence/06-listApiAuthorities-structured.drawio.png)](ProjectMarkdown/auth/sequence/06-listApiAuthorities-structured.drawio.png)

[![图 15-155　DDD · listApiAuthorities 顺序图](ProjectMarkdown/auth/sequence/06-listApiAuthorities-ddd.drawio.png)](ProjectMarkdown/auth/sequence/06-listApiAuthorities-ddd.drawio.png)

[![图 15-156　FullPower · listApiAuthorities 顺序图](ProjectMarkdown/auth/sequence/06-listApiAuthorities-fullpower.drawio.png)](ProjectMarkdown/auth/sequence/06-listApiAuthorities-fullpower.drawio.png)

#### 15.8.7 检查单个 API 权限 `getApiAuthority`

[![图 15-157　结构化 · getApiAuthority 顺序图](ProjectMarkdown/auth/sequence/07-getApiAuthority-structured.drawio.png)](ProjectMarkdown/auth/sequence/07-getApiAuthority-structured.drawio.png)

[![图 15-158　DDD · getApiAuthority 顺序图](ProjectMarkdown/auth/sequence/07-getApiAuthority-ddd.drawio.png)](ProjectMarkdown/auth/sequence/07-getApiAuthority-ddd.drawio.png)

[![图 15-159　FullPower · getApiAuthority 顺序图](ProjectMarkdown/auth/sequence/07-getApiAuthority-fullpower.drawio.png)](ProjectMarkdown/auth/sequence/07-getApiAuthority-fullpower.drawio.png)

#### 15.8.8 逐级查询部门 `listIdentityDepartments`

[![图 15-160　结构化 · listIdentityDepartments 顺序图](ProjectMarkdown/auth/sequence/08-listIdentityDepartments-structured.drawio.png)](ProjectMarkdown/auth/sequence/08-listIdentityDepartments-structured.drawio.png)

[![图 15-161　DDD · listIdentityDepartments 顺序图](ProjectMarkdown/auth/sequence/08-listIdentityDepartments-ddd.drawio.png)](ProjectMarkdown/auth/sequence/08-listIdentityDepartments-ddd.drawio.png)

[![图 15-162　FullPower · listIdentityDepartments 顺序图](ProjectMarkdown/auth/sequence/08-listIdentityDepartments-fullpower.drawio.png)](ProjectMarkdown/auth/sequence/08-listIdentityDepartments-fullpower.drawio.png)

#### 15.8.9 查询部门直属用户 `listIdentityDepartmentUsers`

[![图 15-163　结构化 · listIdentityDepartmentUsers 顺序图](ProjectMarkdown/auth/sequence/09-listIdentityDepartmentUsers-structured.drawio.png)](ProjectMarkdown/auth/sequence/09-listIdentityDepartmentUsers-structured.drawio.png)

[![图 15-164　DDD · listIdentityDepartmentUsers 顺序图](ProjectMarkdown/auth/sequence/09-listIdentityDepartmentUsers-ddd.drawio.png)](ProjectMarkdown/auth/sequence/09-listIdentityDepartmentUsers-ddd.drawio.png)

[![图 15-165　FullPower · listIdentityDepartmentUsers 顺序图](ProjectMarkdown/auth/sequence/09-listIdentityDepartmentUsers-fullpower.drawio.png)](ProjectMarkdown/auth/sequence/09-listIdentityDepartmentUsers-fullpower.drawio.png)

#### 15.8.10 按 ID 查询用户身份 `lookupIdentityUser`

[![图 15-166　结构化 · lookupIdentityUser 顺序图](ProjectMarkdown/auth/sequence/10-lookupIdentityUser-structured.drawio.png)](ProjectMarkdown/auth/sequence/10-lookupIdentityUser-structured.drawio.png)

[![图 15-167　DDD · lookupIdentityUser 顺序图](ProjectMarkdown/auth/sequence/10-lookupIdentityUser-ddd.drawio.png)](ProjectMarkdown/auth/sequence/10-lookupIdentityUser-ddd.drawio.png)

[![图 15-168　FullPower · lookupIdentityUser 顺序图](ProjectMarkdown/auth/sequence/10-lookupIdentityUser-fullpower.drawio.png)](ProjectMarkdown/auth/sequence/10-lookupIdentityUser-fullpower.drawio.png)

### 15.9 操作日志

#### 15.9.1 写入本应用的操作日志 `writeAuditLog`

[![图 15-169　结构化 · writeAuditLog 顺序图](ProjectMarkdown/audit/sequence/01-writeAuditLog-structured.drawio.png)](ProjectMarkdown/audit/sequence/01-writeAuditLog-structured.drawio.png)

[![图 15-170　DDD · writeAuditLog 顺序图](ProjectMarkdown/audit/sequence/01-writeAuditLog-ddd.drawio.png)](ProjectMarkdown/audit/sequence/01-writeAuditLog-ddd.drawio.png)

[![图 15-171　FullPower · writeAuditLog 顺序图](ProjectMarkdown/audit/sequence/01-writeAuditLog-fullpower.drawio.png)](ProjectMarkdown/audit/sequence/01-writeAuditLog-fullpower.drawio.png)

#### 15.9.2 查询本应用的操作日志 `listAuditLogs`

[![图 15-172　结构化 · listAuditLogs 顺序图](ProjectMarkdown/audit/sequence/02-listAuditLogs-structured.drawio.png)](ProjectMarkdown/audit/sequence/02-listAuditLogs-structured.drawio.png)

[![图 15-173　DDD · listAuditLogs 顺序图](ProjectMarkdown/audit/sequence/02-listAuditLogs-ddd.drawio.png)](ProjectMarkdown/audit/sequence/02-listAuditLogs-ddd.drawio.png)

[![图 15-174　FullPower · listAuditLogs 顺序图](ProjectMarkdown/audit/sequence/02-listAuditLogs-fullpower.drawio.png)](ProjectMarkdown/audit/sequence/02-listAuditLogs-fullpower.drawio.png)
