# RBAC2 权限管理系统后端设计说明书

权限中心回答两个不同的问题。用户能否登录某个应用，取决于该应用的登录权限。登录后能否执行一项操作，还要看会话所属应用、角色继承路径和目标接口关联的权限。课程管理系统维护课程与项目数据，权限中心负责身份和授权判断。

本文以[需求规格说明书](01-requirements/需求规格说明书.md)、[双工程 OpenAPI](03-api/RBAC2-双工程.openapi.yaml)、[数据库设计说明书](database-design.md)和后端源码为依据。第 9 章用[同一条鉴权请求](#92-同一鉴权请求的四套类图与源码)比较四套查询实现，再用[同一次角色修改](#93-修改角色的三套顺序图)比较三套 MVC 的写入流程。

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
| [9. 同一用例的四套设计对比](#9-同一用例的四套设计对比) | [比较矩阵](#91-四套-service-的职责分工) · [鉴权类图](#92-同一鉴权请求的四套类图与源码) · [角色顺序图](#93-修改角色的三套顺序图) · [登录](#94-登录与会话签发) · [函数式设计](#95-webflux-的函数式设计) |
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
| 权限检查 | [`auth`](ProjectMarkdown/auth/README.md) | [`PermissionCheckUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/PermissionCheckUseCase.java) | 4 | [`getApiAuthority`](#92-同一鉴权请求的四套类图与源码) | [图稿](ProjectMarkdown/auth/sequence/07-getApiAuthority.drawio) |
| 登录与会话 | [`auth`](ProjectMarkdown/auth/README.md) | [`SessionUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/SessionUseCase.java) | 3 | [`login`](#94-登录与会话签发) | [图稿](ProjectMarkdown/auth/sequence/01-login.drawio) |
| 身份目录 | [`auth`](ProjectMarkdown/auth/README.md) | [`IdentityDirectoryUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/IdentityDirectoryUseCase.java) | 3 | [`listIdentityDepartmentUsers`](#43-身份目录与直属用户查询) | [图稿](ProjectMarkdown/auth/sequence/09-listIdentityDepartmentUsers.drawio) |
| 部门组织 | [`department`](ProjectMarkdown/department/README.md) | [`DepartmentUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java) | 5 | [`deleteDepartment`](#121-部门组织与删除条件) | [图稿](ProjectMarkdown/department/sequence/05-deleteDepartment.drawio) |
| 用户与授权 | [`user`](ProjectMarkdown/user/README.md) | [`UserUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java) | 11 | [`batchAssignRoles`](#122-用户管理与批量授权) | [图稿](ProjectMarkdown/user/sequence/08-batchAssignRoles.drawio) |
| 角色与继承 | [`role`](ProjectMarkdown/role/README.md) | [`RoleUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/role/RoleUseCase.java) | 7 | [`updateRole`](#93-修改角色的三套顺序图) | [图稿](ProjectMarkdown/role/sequence/04-updateRole.drawio) |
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

以课程应用为例，初始化脚本把[权限 73](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L342)与[接口 65](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L363)关联起来。两者由[接口权限表初始记录](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql#L455)配对。接口标识是 `CE`，请求为 `PATCH /courses/{courseId}`。[第 9.2 节](#92-同一鉴权请求的四套类图与源码)使用单元测试自建的 `editCourse` 数据，两组编号各自独立。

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

以修改角色为例，先写入候选关系是为了用更新后的完整继承图复核所有受影响的角色。只要后续检查抛出业务异常，角色资料、父角色和直接权限就一起回滚。[三版顺序图](#93-修改角色的三套顺序图)标出了谁负责发起保存与复核。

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

## 9. 同一用例的四套设计对比

### 9.1 四套 Service 的职责分工

结构化、DDD 和满血模型的差别，首先在于谁准备数据、谁判断规则、谁决定保存。WebFlux 延续满血模型的分工，同时改变了查询的表达和执行方式。

| 比较项 | 结构化 MVC | DDD MVC | 满血模型 MVC | 函数式响应式 WebFlux |
| --- | --- | --- | --- | --- |
| 业务入口 | Service 实现用例 | 应用服务实现用例 | 应用服务实现用例 | Handler 调用响应式应用服务 |
| 谁准备数据 | Service 和辅助类读取 JPA 实体 | 应用服务从仓储取得聚合和规则所需的对象 | Catalog 加载并装配对象，部分取数由对象发起 | Catalog 装配用户，用户组合仓储返回的数据流 |
| 谁作判断 | Service 或规则辅助类 | 聚合和领域策略 | 持有协作者的聚合与领域策略 | 领域对象中的判定函数 |
| 谁发起写入 | Service 增删记录、更新实体 | 应用服务调用仓储 | 聚合可主动调用仓储，外层用例控制事务 | 四个公开用例均为查询 |
| 主要阅读成本 | 一个方法要同时跟踪业务条件与表关系 | 需要对照应用服务和聚合的输入 | 需要跟踪 Catalog 装配的协作者以及对象内部调用 | 需要区分同步计算、异步读取及订阅时机 |

四套实现共同覆盖[四项鉴权查询](#32-按入口和路径分流)。本章先比较同一个读请求，再比较三个 MVC 实现怎样处理同一个角色变更。

### 9.2 同一鉴权请求的四套类图与源码

[`GET /auth/api-permissions/{operationId}`](03-api/RBAC2-双工程.openapi.yaml#L254) · [`PermissionCheckUseCase.getApiAuthority`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/PermissionCheckUseCase.java#L19)

CHK-03、CHK-04、QUA-02　[业务规则](ProjectMarkdown/auth/README.md#L214) · [三版顺序图](ProjectMarkdown/auth/sequence/07-getApiAuthority.drawio)

[DDD 完整类图](design/domain/auth-check-ddd.drawio.png) · [满血模型完整类图](design/domain/auth-check-fullpower.drawio.png) · [Draw.io 源文件，第 3、4 页](ProjectMarkdown/auth/auth-domain.drawio)

沿用 [`AccessBusinessTest.apiDecision` 的测试数据](../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L112-L146)，用户 8 在课程应用的有效权限为 `21`（查看）和 `22`（编辑），没有 `23`（删除）。假设会话有效、查询未命中缓存，四套实现都收到 `GET /auth/api-permissions/editCourse`。`editCourse` 关联权限 22 和 23，命中其中的 22，因此返回 HTTP 200、`operationId=editCourse`、`allowed=true`。

| `operationId` | 接口关联的权限编号 | 与用户有效权限的交集 | 预期结果 |
| --- | --- | --- | --- |
| `editCourse` | 22、23 | 22 | 允许 |
| `listCourses` | 21、22 | 21、22 | 允许，清单中只出现一次 |
| `deleteCourse` | 23 | 空 | 拒绝 |
| `exportCourses` | 无 | 空 | 拒绝 |
| `unknown` | 应用内没有该接口 | 无候选接口 | 拒绝 |

后三个请求的标识格式均合法，查询本身成功，结果为 `allowed=false`。同一会话调用 `listApiAuthorities` 应得到有序清单 `["editCourse", "listCourses"]`。若令牌已失效，请求在会话认证阶段就返回 401。若 MVC 管理接口的拦截器得到 `false`，则拒绝执行受保护的操作并返回 403。

| 设计与 Service 入口 | 谁取得数据 | 谁决定能否调用 |
| --- | --- | --- |
| 结构化<br>[`StructuredPermissionCheckService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredPermissionCheckService.java#L62) | 用当前用户、应用编号和目标标识调用 [`canAccessApi`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L86)。先查接口，再查关联表，得到候选权限 22、23。 | [`hasAny`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L95) 按直接角色分别查找有效祖先和权限，校验菜单依赖，找到 22 即返回 `true`。 |
| DDD<br>[`DddPermissionCheckApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L84) | 应用服务按应用编号和标识查 `Api`，查不到直接返回 `false`。查到后加载角色层级和目标应用的权限目录。 | [`User.effectivePermissions`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L115) 得出 21、22。[`Api.allows`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Api.java#L124) 核对应用和集合交集，返回 `true`。 |
| 满血模型（MVC）<br>[`FullPowerPermissionCheckApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L40) | 应用服务将查询交给 [Catalog](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/PermissionCheckCatalogService.java#L77)，由它取得用户、应用、接口、角色和权限。 | [`User.effectivePermissions`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L119) 与 [`Api.allows`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Api.java#L134) 负责计算和判断。该查询的取数顺序与 DDD 相同，编排位置移到了 Catalog。 |
| 函数式响应式（WebFlux）<br>[`FullPowerPermissionCheckApplicationService`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L38) | [Catalog](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/PermissionCheckCatalogService.java#L44) 取得身份、装配用户。[`User.grants`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L45) 读取角色与权限，[用户对象](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L66)再读取本应用的接口流。 | [`Api.allows`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/Api.java#L9) 筛选可调用接口。Service 对标识流执行 `any(operationId::equals)`，遇到 `editCourse` 就发出 `true`。 |

#### 结构化 MVC 先从接口查出候选权限

[![图 9-1　结构化鉴权类图](design/classes/structured.png)](design/classes/structured.png)

*图 9-1　结构化鉴权类图。Service 确认用户和应用，StructuredGrants 读取关联记录*　[矢量图](design/classes/structured.svg)

Service 先确定查询主体。`StructuredGrants` 集中处理关联表查询、角色展开和菜单判断，接口未登记时由 `orElse(false)` 结束查询。

[`StructuredPermissionCheckService.java` 第 62–64 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredPermissionCheckService.java#L62-L64)

```java
  public boolean getApiAuthority(String operationId) {
    return grants.canAccessApi(currentUser(), currentApplication().getId(), operationId);
  }
```

[`StructuredGrants.java` 第 86–92 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L86-L92)

```java
  public boolean canAccessApi(UserEntity user, Long applicationId, String operationId) {
    return apiRepository.findByApplicationIdAndOperationId(applicationId, operationId).map(api -> {
      List<Long> ids = apiPermissionRepository.findByApiIdIn(List.of(api.getId())).stream()
          .map(ApiPermissionEntity::getPermissionId).toList();
      return !ids.isEmpty() && hasAny(user, applicationId, permissionRepository.findAllById(ids));
    }).orElse(false);
  }
```

#### DDD MVC 由应用服务准备判断所需的对象

[![图 9-2　DDD 鉴权类图](design/classes/ddd.png)](design/classes/ddd.png)

*图 9-2　DDD 鉴权类图。应用服务向仓储取数，User 和 Api 完成两步判断*　[矢量图](design/classes/ddd.svg)

应用服务准备领域对象和输入，用户计算自己的有效权限，目标接口判断自己是否允许访问。缺少目标 API 时，无须再读角色和权限目录。

[`DddPermissionCheckApplicationService.java` 第 84–94 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L84-L94)

```java
  public boolean getApiAuthority(String operationId) {
    User user = currentUser();
    BusinessApplication app = currentApplication();
    Api api = apis.findByApplicationIdAndOperationId(app.getId(), operationId).orElse(null);
    if (api == null) {
      return false;
    }
    RoleHierarchy hierarchy = new RoleHierarchy(roles.findAll());
    Set<Long> effective = user.effectivePermissions(app, hierarchy, applicationPermissions(app));
    return api.allows(app.getId(), effective);
  }
```

#### 满血模型 MVC 由目录服务组织查询

[![图 9-3　满血模型鉴权类图](design/classes/fullpower.png)](design/classes/fullpower.png)

*图 9-3　满血模型鉴权类图。应用服务只依赖目录服务，接口权限计算仍由领域对象完成*　[矢量图](design/classes/fullpower.svg)

应用服务将接口标识传给目录服务。[`PermissionCheckCatalogService` 的查询过程](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/PermissionCheckCatalogService.java#L77-L87)与 DDD 应用服务相近，`Api` 只需应用编号和权限集合即可判断。在这个用例中，目标接口可按应用和标识直接定位，查询步骤集中在目录服务里。

[`FullPowerPermissionCheckApplicationService.java` 第 40–42 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L40-L42)

```java
  public boolean getApiAuthority(String operationId) {
    return catalog.getApiAuthority(operationId);
  }
```

加载用户、查找接口、计算权限和判断交集的顺序与 DDD 相同。这几步现在由 [`PermissionCheckCatalogService.getApiAuthority`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/PermissionCheckCatalogService.java#L77) 组织。[修改角色](#93-修改角色的三套顺序图)和[批量授权](#122-用户管理与批量授权)能更清楚地展示领域对象主动取数和保存的过程。

#### WebFlux 由用户产生可调用的接口流

[![图 9-4　WebFlux 鉴权类图](design/classes/webflux.png)](design/classes/webflux.png)

*图 9-4　WebFlux 鉴权类图。目录服务装配用户，应用服务从接口标识流中查找目标*　[矢量图](design/classes/webflux.svg)

列表和单项查询从同一个 `Flux<String>` 取得可访问标识。清单需要收集并排序，单项查询只需确认其中是否有匹配项。

[`FullPowerPermissionCheckApplicationService.java` 第 32–40 行](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L32-L40)

```java
  public Mono<List<String>> listApiAuthorities() {
    return catalog.allowedOperations().collectSortedList();
  }

  /** 只要存在同名且可访问的接口即通过。 */
  @Override
  public Mono<Boolean> getApiAuthority(String operationId) {
    return catalog.allowedOperations().any(operationId::equals);
  }
```

这里的提前结束发生在接口流的消费阶段。[R2DBC 适配器](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/persistence/adapter/R2dbcApiRepositoryAdapter.java#L23-L28)先收集应用的接口与权限关联，再读取应用的接口记录。`any` 找到匹配项后可停止继续匹配，前面的关联读取已经发生。比较查询成本时，需要同时考虑应用接口总数、关联数量和目标出现的位置。

**验证**　[WebFlux 业务单元](../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L112-L146)、[MVC 契约](../rbac2-MVC/src/test/java/com/rbac2/unified/SessionCases.java#L61-L69)、[WebFlux 接口](../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L147-L157) · [IT-02](test/backend-test-cases.md#it-02)、[IT-15](test/backend-test-cases.md#it-15)

本节的 `editCourse` 数据出自 WebFlux 业务单元测试。MVC 和 WebFlux 的接口测试都使用 `listUsers` 与 `missing` 核对允许和拒绝。四套实现按同一业务规则对照，各项测试独立准备数据。共用令牌、共用数据的实际请求记录见 [IT-02](test/backend-test-cases.md#it-02)。

### 9.3 修改角色的三套顺序图

[`PUT /api/v1/roles/{roleId}`](03-api/RBAC2-双工程.openapi.yaml#L1252) · [`RoleUseCase.updateRole`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/role/RoleUseCase.java#L23)

ROL-02～ROL-05、ROL-07、CST-09　[业务规则](ProjectMarkdown/role/README.md#L121) · [三版顺序图](ProjectMarkdown/role/sequence/04-updateRole.drawio)

[DDD 完整类图](design/domain/role-ddd.drawio.png) · [满血模型完整类图](design/domain/role-fullpower.drawio.png) · [Draw.io 源文件，第 1、2 页](ProjectMarkdown/role/role-domain.drawio)

角色“课程编辑”直接拥有编辑按钮，所属菜单只从父角色“课程查看”继承。将父角色列表清空并保留按钮时，系统应拒绝修改。若在同一请求中把该菜单补为直接权限，且其他约束均满足，则允许移除原父角色。

三张图均采用允许修改的第二种输入。原角色只有一个父角色和一个直接按钮。此次移除该父角色，保留按钮并直接授予菜单。图中保留与职责变化有关的调用，省略重复读取、部分校验和结果映射。完整分支见本节开头的三版顺序图。

#### 结构化 MVC 由 Service 计算关联差集

[![图 9-5　结构化修改角色顺序图](design/sequence/structured.png)](design/sequence/structured.png)

*图 9-5　结构化修改角色顺序图。第 8、9 步分别删除旧继承关系和新增直接权限*　[矢量图](design/sequence/structured.svg)

[`StructuredRoleService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L90)　[`save`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L123-L149) 检查名称、父角色和权限，比较新旧集合。自继承直接拒绝，间接环由 [递归遍历](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L376-L386)识别。按差集更新继承与授权，更新直接权限集合的校验值。[`validateRoleChange`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/constraint/StructuredConstraints.java#L64) 复核配置、RP 与 UR。

[`StructuredRoleService.java` 第 89–92 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L89-L92)

```java
  @Transactional
  public RoleResult updateRole(Long id, ConfigureRoleCommand command) {
    return save(require(id), command);
  }
```

#### DDD MVC 由应用服务持有完整用例流程

[![图 9-6　DDD 修改角色顺序图](design/sequence/ddd.png)](design/sequence/ddd.png)

*图 9-6　DDD 修改角色顺序图。角色检查候选配置，应用服务发起保存并复核授权*　[矢量图](design/sequence/ddd.svg)

[`DddRoleApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L86)　应用服务修改基本资料，[`configureAndSave`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L131) 组织查重、构造继承图和权限目录。`Role` 校验并替换父角色及直接权限。[应用服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L143)保存角色，再按新关系加载校验数据，由约束服务检查整体结果。

[`DddRoleApplicationService.java` 第 85–90 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L85-L90)

```java
  @Transactional
  public RoleResult updateRole(Long id, ConfigureRoleCommand command) {
    Role role = requireRole(id);
    role.updateBasicInfo(command.name(), command.description());
    return configureAndSave(role, command);
  }
```

#### 满血模型 MVC 由角色发起保存与复核

[![图 9-7　满血模型修改角色顺序图](design/sequence/fullpower.png)](design/sequence/fullpower.png)

*图 9-7　满血模型修改角色顺序图。第 5 步由角色接手，后续读取、保存和复核均由角色发起*　[矢量图](design/sequence/fullpower.svg)

[`FullPowerRoleApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/FullPowerRoleApplicationService.java#L48)　Catalog 加载角色，[`Role.update`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Role.java#L96-L110) 修改自身资料、读取同名角色、取得继承图及权限目录。[`Role.saveAndValidate`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Role.java#L122) 保存角色并复核。仅在存在启用的 UR 规则时加载全体用户。

[`FullPowerRoleApplicationService.java` 第 47–52 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/FullPowerRoleApplicationService.java#L47-L52)

```java
  @Transactional
  public RoleResult updateRole(Long id, ConfigureRoleCommand command) {
    Role role = catalog.load(id);
    return catalog.toResult(role.update(command.name(), command.description(),
        Set.copyOf(command.parentRoleIds()), Set.copyOf(command.permissionIds())));
  }
```

满血模型把保存与复核放在 [`Role.saveAndValidate`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Role.java#L122) 中。先保存候选关系，取得当前规则和更新后的角色图。只有启用了 UR 规则才需要加载全部用户。

[`Role.java` 第 122–129 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Role.java#L122-L129)

```java
  private Role saveAndValidate(PermissionCatalog catalog) {
    Role saved = dependencies.roles().save(this).attach(dependencies);
    List<AuthorizationRule> rules = dependencies.rules().findAll();
    boolean checkUsers = rules.stream().anyMatch(rule -> rule.appliesTo(TargetType.UR));
    List<User> users = checkUsers ? dependencies.users().findAll() : List.of();
    dependencies.constraints().requireValid(rules, users, dependencies.roles().findAll(), catalog);
    return saved;
  }
```

[继承检查](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/RoleHierarchy.java#L62)禁止选择自己或自己的后代作为父角色。另一项检查针对所有受影响角色的菜单归属，即使正在修改的是父角色，也可能因为子角色失去菜单而回滚。UR 检查关注用户新获得或失去的角色，RP 检查关注每个角色的有效权限和直接授权名额。

**验证**　[继承环](../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L44)、[菜单来源](../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L128-L158) · [IT-10](test/backend-test-cases.md#it-10)、[IT-12](test/backend-test-cases.md#it-12)

### 9.4 登录与会话签发

[`POST /auth/login`](03-api/RBAC2-双工程.openapi.yaml#L48) · [`SessionUseCase.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/SessionUseCase.java#L11)

AUT-01～AUT-03　[业务规则](ProjectMarkdown/auth/README.md#L64) · [三版顺序图](ProjectMarkdown/auth/sequence/01-login.drawio)

[DDD 完整类图](design/domain/auth-session-ddd.drawio.png) · [满血模型完整类图](design/domain/auth-session-fullpower.drawio.png) · [Draw.io 源文件，第 1、2 页](ProjectMarkdown/auth/auth-domain.drawio)

教师使用正确的账号密码登录课程应用。教师拥有课程应用的 `application:login`，没有权限中心的同名权限。登录课程应用应成功，改为登录权限中心则返回 403。

| 设计与 Service 入口 | 取数与判定 | 写入与返回 |
| --- | --- | --- |
| 结构化<br>[`StructuredSessionService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/auth/StructuredSessionService.java#L46) | Service 按用户名读取用户，核验资料完整性和密码，再查目标应用。[`StructuredGrants.hasPermission`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredGrants.java#L79) 判断该应用的登录权限。 | Service 计算到期时间，签发令牌，构造 `SessionEntity` 并保存，返回 Bearer 令牌和有效秒数。 |
| DDD<br>[`DddSessionApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddSessionApplicationService.java#L48) | 应用服务加载用户、应用、角色层级和权限目录，把密码校验器、令牌服务与到期时间传给 [`User.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L148)。 | `User` 核验密码、判断登录资格并创建 `LoginSession`，应用服务调用 `sessions.save(session)`。 |
| 满血模型<br>[`FullPowerSessionApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerSessionApplicationService.java#L30) | 应用服务计算到期时间。[`SessionCatalogService.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/SessionCatalogService.java#L33) 加载并装配用户，准备目标应用、角色层级与权限目录。 | [`User.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L152) 借助已装配的协作者校验密码、签发令牌并保存会话。应用服务只提取本次签发结果。 |

用户名不存在或密码错误时返回 401。即使目标应用已停用，错误密码仍按认证失败处理。DDD 与满血模型都会预先加载目标应用，[决定错误优先级的是登录方法内的检查顺序](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L148-L157)。两个工程后续校验同一会话，WebFlux 的 [`SessionCatalogService.authenticate`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/SessionCatalogService.java#L24) 只验证已有令牌。

[![图 9-8　满血模型的登录与会话](design/classes/session-fullpower.png)](design/classes/session-fullpower.png)

*图 9-8　满血模型的登录与会话。目录服务为登录装配用户，用户签发并保存本次会话*　[矢量图](design/classes/session-fullpower.svg)

**验证**　[按应用判断登录资格](../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L61)、[已有会话](../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L100) · [IT-03](test/backend-test-cases.md#it-03)、[IT-05](test/backend-test-cases.md#it-05)

### 9.5 WebFlux 的函数式设计

在图 9-4 的查询链里，读取权限是一次外部访问，判断集合是否相交则只需要已经取得的数据。把这两步分开，就可以单独验证判断函数，也可以让接口清单与单项查询共用筛选逻辑。

#### 纯函数与确定性

在应用编号、接口关联和有效权限集合固定时，`Api.allows` 始终返回相同的布尔值。它只读取参数与自身数据，不访问仓储，也不改写输入集合。

[`Api.java` 第 9–11 行](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/Api.java#L9-L11)

```java
  public boolean allows(Long appId, Set<Long> effectivePermissions) {
    return applicationId.equals(appId) && !Collections.disjoint(permissionIds, effectivePermissions);
  }
```

#### 函数组合与异步读取

[Handler](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/PermissionCheckHandler.java#L44)负责读入标识和构造响应。[Catalog](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/PermissionCheckCatalogService.java#L24-L46)通过 `flatMap` 衔接依赖前一步结果的异步查询，通过 `flatMapMany` 将一次授权结果展开成接口标识流。下面的 `map` 把已取得的数据转为角色层级和授权快照，实际取数由仓储完成。

[`User.java` 第 45–51 行](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L45-L51)

```java
  public Mono<Grants> grants(String applicationCode) {
    return dependencies.roles().findAll()
        .collectList()
        .map(RoleHierarchy::new)
        .flatMap(roles -> dependencies.permissions().load(applicationCode)
            .map(catalog -> calculateGrants(roles, catalog)));
  }
```

#### 柯里化与高阶函数

`CAN_ACCESS` 把“给定授权快照和一个接口，判断能否访问”写成两次调用。先传入本次查询的 `Grants`，得到一个 `Predicate<Api>`。随后 `filter` 逐个传入 `Api`。同一次筛选复用已经绑定的快照，无须为每个接口重复查询角色。

[`User.java` 第 18–19 行](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L18-L19)

```java
  private static final Function<Grants, Predicate<Api>> CAN_ACCESS =
      grants -> api -> api.allows(grants.applicationId(), grants.permissionIds());
```

[`User.java` 第 66–71 行](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L66-L71)

```java
  public Flux<String> allowedOperations(Grants grants) {
    return dependencies.apis().findByApplicationId(grants.applicationId())
        .filter(CAN_ACCESS.apply(grants))
        .map(Api::operationId)
        .distinct();
  }
```

`filter` 接收判定函数，`map` 将接口投影为标识，`distinct` 去重。角色查询、会话读取、依赖装配和缓存访问仍涉及外部状态。纯函数的范围限于给定数据上的计算。完整调用顺序见 [WebFlux 函数式设计与 FullPower 实现](ProjectMarkdown/auth/WebFlux函数式设计与FullPower实现.md)。

## 10. 七大面向对象设计原则

以下七个例子分别说明一条设计原则。每个例子都给出对应的代码和判断依据。

### 10.1 单一职责原则 SRP

[`MutualExclusionPolicy`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/MutualExclusionPolicy.java#L18-L41) 专门处理互斥规则。配置时检查互斥组是否含至少两个不同成员、是否误填数量上限。执行时逐个检查持有人的有效集合，找出同一组中同时生效的成员。

[`MutualExclusionPolicy.java` 第 33–40 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/MutualExclusionPolicy.java#L33-L40)

```java
    for (Map.Entry<Long, Set<Long>> entry : effective.entrySet()) {
      List<Long> matches = entry.getValue().stream().filter(group::contains).toList();
      if (matches.size() > 1) {
        holders.add(entry.getKey());
        conflicting.addAll(matches);
      }
    }
    return holders.isEmpty() ? List.of() : List.of(new RuleConflict(holders, conflicting, null, null));
```

决定这个类何时需要修改的是**互斥的判定规则**。上游负责展开角色并准备有效集合，下游负责按管理范围整理可见名单。即使调整名单的展示范围，任一持有人在同一互斥组中最多命中一项的判断仍然成立。[互斥单元测试](../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L90-L109)还特意改变了直接集合与有效集合，验证判定依据是后者。

### 10.2 开闭原则 OCP

[`AuthorizationConstraints`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L23-L25) 构造时按类型标识建立策略索引，检查授权时只调用 [`ConstraintPolicy`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/ConstraintPolicy.java#L9-L18) 约定的行为。

[`AuthorizationConstraints.java` 第 170–176 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L170-L176)

```java
  private ConstraintPolicy policy(AuthorizationRule rule) {
    ConstraintPolicy policy = policies.get(rule.getKind());
    if (policy == null) {
      throw BusinessException.invalidInput("未注册的约束类型");
    }
    return policy;
  }
```

[校验循环](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L48-L57)先选择适用规则，再通过 [`policy(rule)`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L170-L176) 查找策略并调用 `evaluate`。[扩展测试](../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java#L72-L85)注入标识为 `TEST_ONLY` 的模拟策略，对 UR 返回预定冲突，对 RP 返回空集合。原有循环无需添加识别该标识的条件分支。

扩展验证只覆盖校验过程，规则输入与注册范围见[第 12.8 节](#128-新增约束类型的影响范围)。

### 10.3 里氏替换原则 LSP

[`UserUseCase.batchAssignRoles`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/user/UserUseCase.java#L41) 的三种实现须遵守同一份行为契约。[调用方](../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/UserController.java#L163-L171)对同样的用户、角色和动作只发出一次用例调用。替换实现后，已经直接持有角色的用户仍可参加批次，返回值只包含直接角色实际发生变化的用户。

[`UserCases.java` 第 235–240 行](../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java#L235-L240)

```java
    String path = API + "user-role-assignments";
    var grant = Map.of("userIds", List.of(a, b), "roleIds", List.of(add), "action", "GRANT");
    var changed = c.call(c.token, "POST", path, grant, 200).required("changedUserIds");
    assertThat(changed).hasSize(1);
    assertThat(changed.get(0).asLong()).isEqualTo(b);
    assertThat(c.call(c.token, "POST", path, grant, 200).required("changedUserIds")).isEmpty();
```

这段断言对应[批量授权](#122-用户管理与批量授权)。`a`、`b` 中只有 `b` 缺少目标角色，重复提交后应返回空集合。[结构化](../rbac2-MVC/src/test/java/com/rbac2/unified/StructuredTest.java#L6-L9)、[DDD](../rbac2-MVC/src/test/java/com/rbac2/unified/DddTest.java#L6-L9)、[满血模型](../rbac2-MVC/src/test/java/com/rbac2/unified/FullPowerTest.java#L6-L9)分别装配自己的实现并复用同一组 `UserCases`。因此可以用同一套输入和断言检查这项行为契约。

### 10.4 接口隔离原则 ISP

删除部门需要核实是否还有直属用户，其中包括停用账号。[部门对象](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L102-L106)通过一个只有一项操作的端口取得答案。

[`DepartmentUsageGateway.java` 第 4–8 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUsageGateway.java#L4-L8)

```java
public interface DepartmentUsageGateway {

  /** 检查是否有直接归属该部门的用户，包括停用账号。 */
  boolean hasUsers(Long departmentId);
}
```

[适配器](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/gateway/shared/JpaDepartmentUsageGateway.java#L11-L17)直接调用 `existsByDepartmentId`。调用方只接收布尔值，无需取得用户资料，也不必依赖用户搜索、调动和授权等操作。接口的范围由这一次删除检查决定。

### 10.5 依赖倒置原则 DIP

[领域层的 `UserRepository`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/repository/UserRepository.java#L10-L30) 用 `User save(User value)` 描述保存用户所需的能力。[`UserDependencies`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/UserDependencies.java#L13-L21) 把这个接口交给领域对象。

[`User.java` 第 318–320 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/User.java#L318-L320)

```java
  public User save() {
    return dependencies.users().save(this).attach(dependencies);
  }
```

[`JpaUserRepositoryAdapter.java` 第 22–27 行](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/JpaUserRepositoryAdapter.java#L22-L27)

```java
@Repository("fullpowerUserRepository")
@RequiredArgsConstructor
public class JpaUserRepositoryAdapter implements UserRepository {
  private final UserJpaRepository user;
  private final UserRoleJpaRepository userRole;
  private final ProtectedData protection;
```

领域层定义保存的输入和返回对象。基础设施中的 [JPA 适配器](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/JpaUserRepositoryAdapter.java#L90-L113)实现该契约，负责用户行、直接角色关联和完整性校验值的同步。领域对象与适配器都依赖领域层定义的接口，用户授权逻辑无须引用 JPA 实体。

### 10.6 迪米特法则 LoD

`FullPowerApiApplicationService.listApis` 只与目录服务 `ApiCatalogService` 通信，传入应用编号和查询条件。

[`FullPowerApiApplicationService.java` 第 22–28 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/FullPowerApiApplicationService.java#L22-L28)

```java
  private final ApiCatalogService catalog;

  /** 按方法、关联权限及关键词筛选接口。 */
  @Override
  public PageResult<ApiResult> listApis(Long applicationId, ListApisQuery query) {
    return catalog.listApis(applicationId, query);
  }
```

[Catalog](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/api/ApiCatalogService.java#L48-L62) 先让应用仓储确认应用存在，再从 API 仓储取得该应用的接口，交给 [`Api.matchesQuery`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Api.java#L53) 检查请求方法、权限和关键字。应用服务无须逐层取得仓储、访问接口内部字段或了解分页过程。目录内部调整取数顺序时，调用方仍只发送一次 `listApis` 请求。

### 10.7 合成复用原则 CRP

`BusinessApplication` 持有 [`BusinessApplicationDependencies`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/BusinessApplication.java#L19-L26)，其中包含[约束服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/BusinessApplicationDependencies.java#L12-L19)。应用负责改变自身状态，校验算法由已有的 `AuthorizationConstraints` 提供。

[`BusinessApplication.java` 第 71–76 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/BusinessApplication.java#L71-L76)

```java
    this.status = status;
    BusinessApplication saved = save();
    PermissionCatalog catalog = dependencies.permissionCatalogGateway().loadAll();
    dependencies.constraints().requireValidRolePermissions(
        dependencies.rules().findAll(), dependencies.roles().findAll(), catalog);
    return saved;
```

[`requireValidRolePermissions`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L106-L111) 选取 RP 规则并检查角色权限配置。应用只需提供规则、角色及更新后的权限目录，就能使用与[权限启停](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Permission.java#L213-L217)相同的算法。复用关系通过持有协作者和委托调用建立，应用类保留自己的生命周期和业务含义。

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
| [修改角色](#93-修改角色的三套顺序图)时移除唯一能提供菜单的父角色，仍保留该菜单的按钮 | [菜单归属校验](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/PermissionCatalog.java#L43-L49)发现角色的配置不完整。即使没有启用的 UR 或 RP 规则，这项检查仍成立。 | `CONFLICT`。父角色和直接权限维持原值。 |
| [创建规则](#126-新增角色人数上限)时，角色已有两人持有，拟将人数上限设为 1 | [约束服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationConstraints.java#L163-L168)发现已有授权违反拟启用的基数规则。 | `CONSTRAINT_VIOLATION`。返回具体违规项，撤销新规则，保留两人的分配。 |

### 12.8 新增约束类型的影响范围

系统已经实现的规则类型是基数、互斥和共现。[策略扩展测试](../rbac2-MVC/src/test/java/com/rbac2/unified/StrategyExtensionTest.java#L33-L85)向三种实现分别注入测试策略，检验原校验流程能否分派到新策略。这个测试覆盖服务内部的扩展能力。

外部请求还要经过 [输入类型](../rbac2-MVC/src/main/java/com/rbac2/unified/api/constraint/dto/ConstraintDTO.java#L16-L21) 和 [规则映射](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/RuleMapping.java#L11-L24)。在满血模型中，[Spring 配置](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/config/FullPowerConstraintConfiguration.java#L10-L18)负责注册策略。因此，测试里的 `TEST_ONLY` 可以参与一次校验，实际管理接口仍只接受既有规则类型。

## 13. GRASP 职责分配原则

GRASP（General Responsibility Assignment Software Patterns）用于判断一项职责应交给哪个对象。以下九节各选一个业务场景，沿调用过程分析对象掌握的信息、承担的判断和依赖的协作者。每节末尾给出验证该行为的测试，并简列两处同类实现。

### 13.1 信息专家 Information Expert

**判断课程列表接口能否访问。** 在 DDD 的鉴权测试中，课程列表接口 `listCourses` 关联“查询”和“管理”两项权限。用户失去“管理”权限后，系统需要判断能否继续把这个接口列入可调用清单。

[`User.allowedOperations`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L135-L145) 先计算用户在目标应用中的有效权限，再把应用编号和权限集合传给每个候选接口。

[`Api.java` 第 124–126 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Api.java#L124-L126)

```java
  public boolean allows(Long appId, Set<Long> effectivePermissions) {
    return belongsTo(appId) && !Collections.disjoint(permissionIds, effectivePermissions);
  }
```

`Api` 保存着[所属应用编号和关联权限集合](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Api.java#L17-L23)。`belongsTo` 核对应用，`!Collections.disjoint` 判断两组权限是否有交集。用户只保留“查询”时，交集仍有一项，接口继续可用。

**`User` 提供本次访问的有效权限，`Api` 根据自己的配置决定是否放行。** 这项判断集中在 `allows` 中，[单项鉴权](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L84-L94)和清单查询就能共用同一条放行规则。

**验证**　[`LoginBusinessTest.lastGrant`](../rbac2-MVC/src/test/java/com/rbac2/unified/LoginBusinessTest.java#L127-L143) 分别保留两项、只保留“查询”、只保留“管理”，三次都能访问。撤去最后一项后，清单为空，单项判断也返回 `false`。

**类似实现**

- [`LoginSession.isExpired`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/LoginSession.java#L43-L46) 用会话保存的到期时刻与当前时间比较，判断会话是否过期。
- [`User.matchesQuery`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L49-L63) 根据自身的状态、直接角色、账号和姓名判断是否符合查询条件。

### 13.2 创建者 Creator

**创建共现规则的成员。** “持有 A 时必须同时持有 B 和 C”是一条有方向的规则。满血模型的 [`CooccurrenceMapping`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/constraint/RuleMapping.java#L93-L96) 将依赖项 A 和前置项集合 `{B, C}` 交给 `AuthorizationRule.requires`。

[`AuthorizationRule.java` 第 84–89 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationRule.java#L84-L89)

```java
  public static AuthorizationRule requires(String name, TargetType target, Long dependent, Set<Long> required) {
    Set<Member> members = new HashSet<>();
    members.add(new Member(dependent, MemberKind.DEPENDENT));
    required.forEach(id -> members.add(new Member(id, MemberKind.REQUIRED)));
    return create(name, COOCCURRENCE, target, null, members);
  }
```

**创建成员的职责归属规则对象。** `AuthorizationRule` [定义成员用途并持有成员集合](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationRule.java#L33-L64)。它掌握每个编号在这条规则中的含义，因此将 A 标为 `DEPENDENT`，将 B、C 分别标为 `REQUIRED`。调用方只需给出依赖方向，无须逐个构造成员或指定枚举值。

创建完成后，[共现策略](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/CooccurrencePolicy.java#L43-L58)按用途取出这两组信息。只有 A 生效时才检查前置项，单独持有 B 不会反过来要求持有 A。

**验证**　[`ConstraintBusinessTest.cooccurrence`](../rbac2-MVC/src/test/java/com/rbac2/unified/ConstraintBusinessTest.java#L112-L136) 用 `requires` 创建规则。有效集合为 `{B}` 时通过，`{A, B}` 时报告缺少 C，`{A, B, C}` 时通过。

**类似实现**

- [`AuthorizationRule.mutex`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/AuthorizationRule.java#L77-L81) 创建互斥组时，把每个编号封装成用途相同的组成员。
- [`User.login`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L147-L157) 在资格检查通过后取得令牌，连同用户编号、目标应用编号和到期时刻一起交给 `LoginSession.create` 创建会话。

### 13.3 控制器 Controller

**同时修改部门名称和上级。** 管理员将甲部门改名，并把它移到丙部门下。若丙原本就在甲的下级，移动会形成环，改名也应一并取消。

[`DepartmentController`](../rbac2-MVC/src/main/java/com/rbac2/unified/api/department/DepartmentController.java#L62-L74) 接收 HTTP 请求，转换成一条修改命令。在 DDD 实现中，`DddDepartmentApplicationService` 接收这条命令，组织整个用例。

[`DddDepartmentApplicationService.java` 第 49–57 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L49-L57)

```java
  @Transactional
  public DepartmentResult updateDepartment(Long departmentId, ConfigureDepartmentCommand command) {
    Department department = requireDepartment(departmentId);
    if (department.parentChanged(command.parentId())) {
      department.moveUnder(command.parentId(), loadTree());
    }
    department.rename(command.name());
    return toResult(departmentRepository.save(department));
  }
```

**用例控制器安排执行顺序，领域对象判断迁移是否合法。** 应用服务先取得甲部门。上级未变化时，直接改名并保存。上级变化时，先加载部门树，调用 [`Department.moveUnder`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java#L55-L64)。部门对象随即调用 [`DepartmentTree.ensureCanMove`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/DepartmentTree.java#L80-L95) 检查新上级。如果新上级位于甲的子树中，检查立即抛出异常。此时还没有修改上级关系，也没有执行改名和保存。

HTTP 入口只发出一次修改请求。加载部门树和写入仓储的时机都由同一个应用服务掌握，部门对象只需在迁移前确认新的上级合法。

**验证**　[`OrganizationBusinessTest.rejectedMoveKeepsNameAndParent`](../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L74-L95) 同时提交新名称和非法上级，检查原名称、上级均保持不变，并验证仓储的 `save` 从未被调用。

**类似实现**

- [`DddUserApplicationService.updateUser`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L101-L114) 协调部门调动、账号查重、资料修改和保存。
- [`DddApiApplicationService.updateApi`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/api/DddApiApplicationService.java#L62-L86) 取得目标接口，准备同应用的候选接口和权限目录，交给 `Api` 校验后保存。

### 13.4 低耦合 Low Coupling

**停用“课程”菜单后，哪些按钮还能用？** 子角色从父角色继承“课程”菜单，自身有两个按钮。“编辑”属于该菜单，“导出”没有上级菜单。停用“课程”后，“编辑”的配置仍为启用，但只有“导出”可以继续使用。

这个判断需要两类信息。角色继承图记录父子角色及其权限，权限目录记录应用状态和菜单归属。DDD 实现让两个对象通过权限编号集合协作。

[`RoleHierarchy.java` 第 84–88 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/RoleHierarchy.java#L84-L88)

```java
  /** 按直接角色分别检查菜单归属，避免跨角色拼接按钮和菜单。 */
  public Set<Long> effectivePermissions(Set<Long> direct, PermissionCatalog catalog) {
    return direct.stream().flatMap(id -> catalog.filterActivePermissions(
        permissionsOf(effectiveRoles(Set.of(id)))).stream()).collect(Collectors.toUnmodifiableSet());
  }
```

`RoleHierarchy` 从每个直接角色分别出发，沿[启用的继承路径](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/RoleHierarchy.java#L71-L82)收集权限编号。`PermissionCatalog` [检查所属应用、权限状态和上级菜单](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/PermissionCatalog.java#L52-L67)，返回其中能生效的编号。先分组检查再合并，可以防止一个直接角色的菜单被用来激活另一个无关角色的按钮。

**角色图通过 `filterActivePermissions` 取得筛选结果，传入和返回的都是权限编号集合。** 在这次计算中，角色图无须读取按钮的上级菜单编号，也不直接查询权限表或应用表。即使两处调用加载的数据范围不同，也能复用这段计算。

| 调用场景 | 权限目录从哪里来 | 调用位置 |
| --- | --- | --- |
| 检查一个接口能否调用 | [鉴权服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L84-L98)只装入当前应用及其权限 | [用户对象](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L114-L122)传入直接角色和本应用目录 |
| 修改角色后校验授权 | [角色应用服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L135-L149)通过[目录网关](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/gateway/ddd/JpaPermissionCatalogGateway.java#L13-L21)加载全部权限和应用 | [约束校验器](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/AuthorizationConstraints.java#L80-L90)逐个角色传入同一份完整目录 |

**验证**　[`RoleBusinessTest.inheritedMenu`](../rbac2-MVC/src/test/java/com/rbac2/unified/RoleBusinessTest.java#L127-L141) 直接用内存中的角色和权限目录计算。停用菜单前，菜单、编辑、导出三项都生效。停用后只剩导出，编辑按钮自身仍为启用。重新启用菜单后，三项全部恢复。

**类似实现**

- [`User.transferTo`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/User.java#L77-L83) 只向部门树询问调出、调入是否都在管理范围内，无须自己遍历上下级。
- WebFlux 的 [`LoginSession.authenticate`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/LoginSession.java#L26-L49) 通过两个仓储接口获取用户和应用，读取数据行、还原用户资料的工作留给 [R2DBC 适配器](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/persistence/adapter/R2dbcUserRepositoryAdapter.java#L20-L35)。

### 13.5 高内聚 High Cohesion

**查询用户时确定可见部门。** 根部门下设甲、乙，甲下设丙，丙下设丁。甲的管理员可以查本部门和下级的用户，却不能查乙。查询范围还取决于请求是否指定部门，以及是否包含下级。

DDD 的 [`listUsers`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/user/DddUserApplicationService.java#L68-L80) 加载部门树，先用 `userQueryScope` 得到部门编号集合，再按这些编号查询用户。

[`DepartmentTree.java` 第 70–78 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/DepartmentTree.java#L70-L78)

```java
  public Set<Long> userQueryScope(Long managerDepartmentId, Long requestedDepartmentId, boolean includeChildren) {
    if (requestedDepartmentId == null) {
      return subtreeOf(managerDepartmentId);
    }
    if (!covers(managerDepartmentId, requestedDepartmentId)) {
      throw BusinessException.forbidden("超出用户管理范围");
    }
    return includeChildren ? subtreeOf(requestedDepartmentId) : Set.of(requestedDepartmentId);
  }
```

**向上判断归属、向下收集子树、确定查询范围，三项工作共用一份组织关系。** `DepartmentTree` 在构造时建立[部门与直属下级的索引](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/DepartmentTree.java#L15-L38)。[`covers`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/DepartmentTree.java#L97-L107) 从目标部门向上查找管理者所在部门，[`subtreeOf`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/DepartmentTree.java#L55-L67) 从给定部门向下收集整支子树。两项运算在 `userQueryScope` 中组合，范围校验和范围展开始终使用同一份部门关系。

部门树只返回部门编号。用户名、状态和角色的筛选，以及分页，都留在用户查询流程中。

**验证**　[`OrganizationBusinessTest.userQueryScope`](../rbac2-MVC/src/test/java/com/rbac2/unified/OrganizationBusinessTest.java#L138-L147) 区分了容易混淆的两次查询。同样传入 `includeChildren=false`，不指定部门时得到甲、丙、丁，指定甲时只得到甲。另一组输入指定乙，系统拒绝越界查询。

**类似实现**

- WebFlux 的 [`RoleHierarchy`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/RoleHierarchy.java#L22-L53) 围绕同一张继承图展开有效角色，角色名称清单和权限计算都复用这项运算。
- 满血模型的 [`PermissionCatalog`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/PermissionCatalog.java#L42-L67) 使用同一份权限目录检查按钮归属，并在计算有效权限时核对菜单状态。

### 13.6 多态 Polymorphism

**一次授权同时触发两条规则。** 用户已有角色甲，管理员准备增授乙。第 21 号规则将角色乙的人数上限设为 0，第 22 号规则规定甲、乙互斥。两条规则面对同一份拟授权结果，却需要执行不同的算法。

DDD 的 `AuthorizationConstraints` 在构造时[按类型登记策略](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/AuthorizationConstraints.java#L19-L25)。校验时，[`policy(rule)`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/AuthorizationConstraints.java#L171-L177) 取得当前规则对应的策略对象，调用统一的 [`ConstraintPolicy.evaluate`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/ConstraintPolicy.java#L16-L18)。

[`AuthorizationConstraints.java` 第 48–59 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/AuthorizationConstraints.java#L48-L59)

```java
    for (AuthorizationRule rule : rules) {
      if (!rule.appliesTo(type)) {
        continue;
      }
      for (RuleConflict conflict : policy(rule).evaluate(rule, effective, direct)) {
        ConstraintMember dependent = conflict.dependentId() == null ? null : member.apply(conflict.dependentId());
        List<ConstraintMember> members = conflict.memberIds().stream().sorted().map(member).toList();
        List<Holder> holders = visibleHolders == null ? null : visibleHolders.apply(conflict.holderIds());
        violations.add(new ConstraintViolation(rule.getId(), rule.getName(), type, rule.getKind(),
            conflict.holderIds().size(), conflict.maxCount(), dependent, members, holders));
      }
    }
```

**校验器决定检查哪些规则，策略对象决定怎样判断违规。** 这次授权中，第 52 行的调用执行两次。

| 规则 | 实际执行的方法 | 判定结果 |
| --- | --- | --- |
| 21　乙无名额 | [`CardinalityPolicy.evaluate`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/CardinalityPolicy.java#L29-L45) | 按拟授权结果统计乙的有效持有人，共有 1 人，超过上限 0 |
| 22　甲乙互斥 | [`MutualExclusionPolicy.evaluate`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/MutualExclusionPolicy.java#L27-L41) | 同一用户的有效角色命中互斥组中的两个成员 |

两种算法都返回 `RuleConflict` 列表。校验器汇总各条规则返回的冲突，[检查完毕后统一拒绝授权](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/AuthorizationConstraints.java#L156-L168)。因此第一条规则触发后，第二条违规仍能一并报告。

**验证**　[`AuthorizationBusinessTest.multipleViolations`](../rbac2-MVC/src/test/java/com/rbac2/unified/AuthorizationBusinessTest.java#L110-L121) 在同一次授权校验中断言违规列表恰好包含“21 · 乙无名额”和“22 · 甲乙互斥”，不限定返回顺序。

**类似实现**

- [`CooccurrencePolicy.evaluate`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/CooccurrencePolicy.java#L43-L58) 实现同一接口，在依赖项生效时找出缺少的前置项。
- [`DddConstraintApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/constraint/DddConstraintApplicationService.java#L142-L156) 调用 [`RuleMapping.create` 和 `read`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/constraint/RuleMapping.java#L11-L24)，由各类映射对象完成规则参数与领域配置之间的双向转换。

### 13.7 纯虚构 Pure Fabrication

**把两条继承路径整理成一项授权明细。** 甲分别通过乙、丙继承丁，只有丁直接配置了查看权限。查询甲的授权时，查看权限应当只出现一次，来源中却要保留“甲 → 乙 → 丁”和“甲 → 丙 → 丁”两条路径。

满血模型的 [`RoleHierarchy`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/RoleHierarchy.java#L126-L159) 按权限编号汇总路径。返回查询结果还需要角色名称、应用名称和关联接口。为此，应用层引入了 `PermissionGrantResultMapper`，先[按权限编号整理接口](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/PermissionGrantResultMapper.java#L25-L34)，再逐项组装授权明细。

[`PermissionGrantResultMapper.java` 第 35–43 行](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/PermissionGrantResultMapper.java#L35-L43)

```java
    return grants.stream()
        .sorted(Comparator.comparing(EffectivePermission::permissionId))
        .map(item -> {
          Permission p = permissions.require(item.permissionId());
          List<Source> sources = item.rolePaths().stream()
              .map(path -> new Source(path.getLast(), hierarchy.require(path.getLast()).getName(), path)).toList();
          return new PermissionGrantResult(p.getId(), p.getApplicationId(), apps.get(p.getApplicationId()).getName(),
              p.getName(), p.getCode(), item.effective(), sources, links.getOrDefault(p.getId(), List.of()));
        }).toList();
```

**映射器专门承担跨对象的结果转换。** `PermissionGrantResultMapper` 在授权业务中没有对应的实体。它把分散在角色、权限、应用和接口中的信息组合成查询结果。外层 `map` 为每项权限产生一个结果，内层 `map` 为每条路径产生一个来源。两条路径的 `getLast()` 都指向丁，`Source` 仍保留各自的完整路径。

若让角色继承图组装结果，它还要了解应用名称和接口的返回格式。独立的映射器让[角色授权查询](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/RoleCatalogService.java#L79-L83)和[用户授权查询](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/user/UserCatalogService.java#L97-L101)共用一份转换逻辑，角色图仍专注于计算路径和有效性。

**验证**　[`RoleCases.diamond`](../rbac2-MVC/src/test/java/com/rbac2/unified/RoleCases.java#L45-L65) 确认用户授权结果只有一项权限、两条来源，角色授权查询也保留两条来源。停用乙后，用户仍保留经过丙的路径。

**类似实现**

- [`PageApiMapper`](../rbac2-MVC/src/main/java/com/rbac2/unified/api/shared/PageApiMapper.java#L9-L17) 统一转换分页结果，保留页码、每页数量和总数，逐项调用业务模块提供的映射函数。
- [`ProblemApiMapper`](../rbac2-MVC/src/main/java/com/rbac2/unified/api/shared/ProblemApiMapper.java#L21-L39) 将错误说明、违规原因和可见持有人整理成统一的错误响应。

### 13.8 间接性 Indirection

**在执行“我的权限”查询前鉴权。** MVC 的 [`UserController`](../rbac2-MVC/src/main/java/com/rbac2/unified/api/user/UserController.java#L188-L197) 用 `@ApiPermission("getMyAuthorization")` 标记查询方法。`getMyAuthorization` 是操作标识，在这个场景中对应的权限码是 `permission:viewOwn`。

按照 [MVC 的拦截器配置](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/ApiPermissionWebConfiguration.java#L13-L17)，请求先经过会话认证，再由 `ApiPermissionInterceptor` 检查操作权限。

[`ApiPermissionInterceptor.java` 第 18–26 行](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/ApiPermissionInterceptor.java#L18-L26)

```java
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (handler instanceof HandlerMethod method) {
      ApiPermission permission = method.getMethodAnnotation(ApiPermission.class);
      if (permission != null && !permissionCheck.getApiAuthority(permission.value())) {
        throw BusinessException.forbidden("无权执行该操作");
      }
    }
    return true;
  }
```

**拦截器把 Spring 的方法信息转换为鉴权用例需要的操作标识。** 它从 `HandlerMethod` 取出注解，将注解值传给 `getApiAuthority`。[鉴权用例](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/auth/DddPermissionCheckApplicationService.java#L82-L94)按当前应用和操作标识查找接口，并判断用户是否有权调用。返回 `false` 时，拦截器在业务方法执行前拒绝请求。

这样，控制器只声明当前操作，鉴权用例只接收操作标识。两者通过拦截器协作，控制器无需逐个编写鉴权分支，鉴权用例也无需解析 Spring 注解。

**验证**　[`BoundaryCases.leastPrivilege`](../rbac2-MVC/src/test/java/com/rbac2/unified/BoundaryCases.java#L167-L207) 用同一会话三次访问 `GET /api/v1/me/permissions`。仅有登录权限时返回 403，授予本人查询权限后返回 200，收回该权限后再次返回 403。

**类似实现**

- MVC 的 [`SessionAuthentication`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/SessionAuthentication.java#L26-L42) 提取请求令牌，交给会话用例认证，再把身份放入当前请求。
- WebFlux 的 [`SessionAuthenticationFilter`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/SessionAuthenticationFilter.java#L24-L38) 把认证后的身份写入 Reactor Context，下游通过 [`ReactiveIdentityGateway`](../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/security/ReactiveIdentityGateway.java#L10-L20) 读取身份。

### 13.9 防止变化 Protected Variations

**切换 MVC 实现时保持登记应用的入口不变。** 客户端始终向 `POST /api/v1/applications` 提交应用编码和名称。三套实现都要拒绝重复编码，但谁负责查重、如何创建对象、由谁保存，随启动时选择的实现而变化。

[`ApplicationController`](../rbac2-MVC/src/main/java/com/rbac2/unified/api/app/ApplicationController.java#L19-L24) 持有 [`ApplicationUseCase`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/app/ApplicationUseCase.java#L8-L15)。该接口将登记操作约定为接收 `CreateApplicationCommand`，返回 `ApplicationResult`。

[`ApplicationController.java` 第 35–45 行](../rbac2-MVC/src/main/java/com/rbac2/unified/api/app/ApplicationController.java#L35-L45)

```java
  @ApiPermission("createApplication")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApplicationVO createApplication(
      @Valid
      @RequestBody
      CreateApplicationDTO input) {
    CreateApplicationCommand command = ApplicationApiMapper.toCommand(input);
    ApplicationResult result = applications.createApplication(command);
    return ApplicationApiMapper.toVO(result);
  }
```

**`ApplicationUseCase` 隔离了三套实现的差异，使 HTTP 入口保持稳定。** Spring 在启动时根据 `app.backend-strategy` 选择实现。控制器第 43 行始终调用 `applications.createApplication(command)`。

| 启动配置 | 同一条命令交给谁 | 查重、创建和保存的分工 |
| --- | --- | --- |
| [`structured`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/app/StructuredApplicationService.java#L23-L25) | [`StructuredApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/app/StructuredApplicationService.java#L44-L53) | 服务查重，创建并填写 JPA 实体，直接保存 |
| [`ddd`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/app/DddBusinessApplicationService.java#L24-L28) | [`DddBusinessApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/app/DddBusinessApplicationService.java#L53-L59) | 应用服务查重，调用 `BusinessApplication.register` 创建领域对象，再交给仓储保存 |
| [`fullpower`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/FullPowerBusinessApplicationService.java#L17-L21) | [`FullPowerBusinessApplicationService`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/FullPowerBusinessApplicationService.java#L35-L40) | [目录服务](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/app/BusinessApplicationCatalogService.java#L33-L36)创建对象、装配协作者，[`BusinessApplication.save`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/BusinessApplication.java#L79-L85) 自行查重并保存 |

这三条路径都返回相同类型的用例结果。控制器只做一次请求转换和一次响应转换，无须识别具体服务、领域对象或 JPA 实体。只要登记命令、结果和重复编码的处理约定保持一致，内部调整就不会传到 HTTP 入口。

**验证**　[结构化](../rbac2-MVC/src/test/java/com/rbac2/unified/StructuredTest.java#L6-L9)、[DDD](../rbac2-MVC/src/test/java/com/rbac2/unified/DddTest.java#L6-L9) 和[满血模型](../rbac2-MVC/src/test/java/com/rbac2/unified/FullPowerTest.java#L6-L9)分别指定启动配置，共用 [`ApplicationCases.applicationLifecycle`](../rbac2-MVC/src/test/java/com/rbac2/unified/ApplicationCases.java#L12-L36)。同一组请求检查登记后的编码和名称，并验证已有应用无论启用还是停用，重复登记同一编码都返回 409。

**类似实现**

- [`DepartmentUseCase.updateDepartment`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java#L19-L20) 固定部门编号、修改命令和返回结果，[部门入口](../rbac2-MVC/src/main/java/com/rbac2/unified/api/department/DepartmentController.java#L62-L74)无需了解各实现如何检查迁移。
- [`TokenService.issueToken`](../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/auth/TokenService.java#L6-L24) 约定签发参数和返回值，JWT 库的声明构造与签名调用集中在 [`JwtTokenAdapter`](../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/JwtTokenAdapter.java#L38-L50)。
