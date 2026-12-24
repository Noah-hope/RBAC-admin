# RBAC2 权限管理系统

RBAC2 为权限中心和课程项目管理系统提供统一登录与接口鉴权。管理员可以管理用户和部门，配置菜单、按钮与 API 的对应关系，通过角色继承分配权限，并用基数、互斥和共现规则限制授权。

[核心文档](#核心文档) · [演示入口与账号](#演示入口与账号) · [三套架构如何实现同一用例](#三套架构如何实现同一用例) · [项目目录](#项目目录) · [构建与测试](#构建与测试)

## 核心文档

| 文档 | 从哪里开始看 |
| --- | --- |
| [软件需求规格说明书](docs/01-requirements/需求规格说明书.md) | 按需求编号查看业务规则、权限限制和验收条件。业务流程见[用例文档](docs/01-requirements/RBAC2用例文档.md)。 |
| [后端设计说明书](docs/backend-design.md) | [领域模型与状态机](docs/backend-design.md#8-领域模型与状态机图) · [三套架构对比](docs/backend-design.md#9-同一用例的三套架构对比) · [七大设计原则](docs/backend-design.md#10-七大面向对象设计原则) · [GRASP 职责分配](docs/backend-design.md#13-grasp-职责分配原则) |
| [数据库设计说明书](docs/database-design.md) | 查看用户、角色、权限与约束的表结构、关联关系和完整性约束。 |
| [软件测试用例设计与执行记录](docs/test/backend-test-cases.md) | 从[需求追踪矩阵](docs/test/backend-test-cases.md#1-需求追踪矩阵)按编号查找[业务单元测试](docs/test/backend-test-cases.md#4-业务单元测试)、[接口黑盒测试](docs/test/backend-test-cases.md#5-接口黑盒测试)、[前端测试](docs/test/backend-test-cases.md#6-前端测试)和[集成测试记录](docs/test/backend-test-cases.md#7-集成测试与实测记录)。 |

**按模块查源码和图**　[项目解读指南](docs/ProjectMarkdown/README.md)按 9 个业务模块整理了 58 个用例方法。各模块的 README 说明业务规则，领域类图放在模块根目录，顺序图放在 `sequence/`。同名的 `.drawio` 可切换实现，`.drawio.png` 可直接预览对应页。

[界面原型](docs/02-ui-design/RBAC2界面原型.html) · [双工程 OpenAPI](docs/03-api/RBAC2-双工程.openapi.yaml) · [WebFlux 函数式设计](docs/ProjectMarkdown/auth/WebFlux函数式设计与FullPower实现.md) · [Docker Swarm 部署指南](deploy/README.md)

## 演示入口与账号

权限中心的四个入口使用同一套 Vue 前端，共用账号、角色和授权数据。切换端口可以对照不同后端的处理结果。在任意入口修改角色，其他入口也会受到影响。

| 系统 | 浏览器访问地址 | 请求交给谁处理 |
| --- | --- | --- |
| 权限中心 · 结构化 | [http://120.46.76.13:8088](http://120.46.76.13:8088/) | Structured MVC |
| 权限中心 · DDD | [http://120.46.76.13:8089](http://120.46.76.13:8089/) | DDD MVC |
| 权限中心 · 满血模型 | [http://120.46.76.13:8090](http://120.46.76.13:8090/) | FullPower MVC |
| 权限中心 · 组合入口 | [http://120.46.76.13:8091](http://120.46.76.13:8091/) | 四项身份与鉴权查询走 WebFlux，登录、授权等其余请求走 FullPower MVC |
| 课程项目管理系统 | [http://123.249.124.218:8089](http://123.249.124.218:8089/) | 课程后端处理课程业务，调用 RBAC2 完成身份认证与鉴权 |

| 演示身份 | 登录入口 | 账号 | 演示密码 |
| --- | --- | --- | --- |
| 权限中心管理员 | 权限中心任一入口 | `admin` | `admin123` |
| 管理员兼教师（董事长） | 权限中心任一入口或课程系统 → 教师端 | `SG000001` | `teacher123` |
| 教师 | 课程系统 → 教师端 | `SG000011`、`SG000019` | `teacher123` |
| 学生 | 课程系统 → 学生端 | `SG000191` | `student123` |

按[初始角色表](deploy/README.md#L313-L323)，`admin` 和 `SG000001` 共用管理员角色。课程系统按工号或学号匹配师生名单，演示课程管理请从教师端使用 `SG000001` 登录。以上密码仅供本次演示，自行部署时以初始化生成的密码为准。

## 三套架构如何实现同一用例

下图出自课程示例工程 [course-project-mgt 后端设计方案](https://gitee.com/mingqcn/course-project-mgt/blob/master/docs/backend-design.md)。图中的三条业务路径共用上层的 HTTP 接口和底层的持久化设施，区别在于谁组织业务流程、谁执行规则、谁发起数据读写。

[![课程项目管理系统的三套 Service 实现与共享基础设施](docs/design/architecture/course-project-mgt.png)](docs/design/architecture/course-project-mgt.png)

RBAC2 的 MVC 工程沿用这一分层。以[修改角色](docs/backend-design.md#93-修改角色)为例，[`RoleController`](rbac2-MVC/src/main/java/com/rbac2/unified/api/role/RoleController.java#L88-L98) 将请求转换成命令，调用 [`RoleUseCase.updateRole`](rbac2-MVC/src/main/java/com/rbac2/unified/service/port/role/RoleUseCase.java#L23)。启动时由 `app.backend-strategy` 选择具体实现。

| 设计 | 业务职责如何分配 | 修改角色时的源码入口 |
| --- | --- | --- |
| 结构化 Structured | Service 按操作顺序执行规则，直接读写 JPA 实体和关联表。 | [`StructuredRoleService.save`](rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/role/StructuredRoleService.java#L121-L149) 检查名称和继承关系，更新父角色及直接权限。 |
| 领域驱动 DDD | 应用服务加载业务所需的数据，领域对象判断规则，应用服务通过仓储保存。 | [`DddRoleApplicationService`](rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L86-L90) 加载角色，再由 [`configureAndSave`](rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/role/DddRoleApplicationService.java#L128-L148) 准备角色图和权限目录，交给角色校验。 |
| 满血模型 FullPower | 应用服务管理事务，目录服务加载并装配对象，领域对象通过仓储和网关主动取得数据、执行规则并保存。 | [`FullPowerRoleApplicationService`](rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/role/FullPowerRoleApplicationService.java#L45-L52) 调用 [`Role.update`](rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Role.java#L96-L125)，由角色自己查重、读取权限目录并发起保存。 |

**WebFlux 的分工**　[独立的 WebFlux 工程](rbac2-WebFlux/README.md)沿用满血模型，通过 [`AuthRoutes`](rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/AuthRoutes.java) 分发当前身份查询、单项权限判断、可调用接口列表和单个接口鉴权四种请求。可从[单个接口鉴权](rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L38)跟踪响应式调用过程。

## 项目目录

```text
rbac-admin/
├── docs/                        # 需求、设计、测试和模块解读
│   ├── 01-requirements/         # 需求规格说明书、通俗版需求和用例
│   ├── 02-ui-design/            # 可在浏览器打开的界面原型
│   ├── 03-api/                  # MVC 与 WebFlux 共用的 OpenAPI 定义
│   ├── 04-design/               # 总体架构与数据库设计源图
│   ├── design/                  # 后端设计说明书使用的配图
│   ├── ProjectMarkdown/         # 按业务模块查规则、领域类图与顺序图
│   └── test/                    # 需求追踪矩阵、测试设计和实测结果
├── frontend/                    # Vue 3 权限中心前端
│   ├── src/                     # views 页面、api 请求、router 路由、stores 状态
│   └── e2e/                     # Playwright 页面与交互测试
├── rbac2-MVC/                   # 管理业务、统一登录、身份查询和鉴权
├── rbac2-WebFlux/               # 四个高频身份与鉴权查询
├── tests/                       # 跨工程测试与需求追踪检查
│   ├── integration/             # 集群集成测试、测试数据和核对脚本
│   └── check_traceability.py    # 核对需求、测试编号与源码引用
└── deploy/                      # Swarm 服务编排、Nginx 分流和初始化脚本
```

### MVC 后端

从 [`com.rbac2.unified`](rbac2-MVC/src/main/java/com/rbac2/unified/) 进入，沿 `api → service/port → 具体实现` 查找同一个业务方法。

```text
rbac2-MVC/src/main/java/com/rbac2/unified/
├── api/                         # 定义 Controller、请求 DTO、响应 VO 和 ApiMapper
├── service/
│   ├── port/                    # 定义 UseCase 接口、Command、Query 和 Result
│   ├── structured/              # 结构化实现，按用例编排校验和数据库操作
│   ├── ddd/
│   │   ├── application/         # 应用服务加载聚合、协调用例并保存
│   │   └── domain/              # 领域模型、约束策略、仓储和网关接口
│   └── fullpower/
│       ├── application/         # 应用服务与 Catalog，负责用例入口和对象装配
│       └── domain/              # 领域对象、协作依赖、仓储和网关接口
└── infrastructure/
    ├── persistence/             # JPA 实体、数据仓储、适配器和网关实现
    ├── security/                # 会话认证、权限拦截和令牌处理
    ├── cache/                   # Redis 缓存
    ├── logging/                 # 日志记录
    └── config/                  # Spring 组件装配与配置
```

[数据库迁移脚本](rbac2-MVC/src/main/resources/db/migration/) · [MVC 测试源码](rbac2-MVC/src/test/java/com/rbac2/unified/) · [前端测试源码](frontend/e2e/)

### WebFlux 后端

```text
rbac2-WebFlux/src/main/java/com/rbac2/webflux/
├── api/auth/                    # 函数式路由、会话过滤器和请求处理器
├── service/
│   ├── port/                    # 定义响应式用例接口及返回结果
│   └── fullpower/
│       ├── application/auth/    # 组织会话与鉴权的响应式调用
│       └── domain/              # 封装会话、角色和权限的业务判断
└── infrastructure/              # R2DBC 数据访问、缓存、安全与组件装配
```

[WebFlux 主源码](rbac2-WebFlux/src/main/java/com/rbac2/webflux/) · [WebFlux 测试源码](rbac2-WebFlux/src/test/java/)

## 构建与测试

使用 JDK 21 和 Maven，在仓库根目录执行后端测试。

```shell
mvn -f rbac2-MVC/pom.xml clean verify
mvn -f rbac2-WebFlux/pom.xml clean verify
```

本地启动与配置见 [MVC](rbac2-MVC/README.md)、[WebFlux](rbac2-WebFlux/README.md) 和[前端](frontend/README.md)。集群联调另见[集成测试复测指南](docs/test/backend-test-cases.md#9-集成测试复测指南)。
