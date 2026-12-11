# RBAC2 FullPower 用例覆盖

独立 `fullpower` Profile 覆盖 50 个用例，共用 HTTP API、用例契约、MySQL 表和技术组件。三条高频鉴权接口由 WebFlux 接收并通过 R2DBC 读取。

| 用例 | 业务 | 模块 | 共享契约 | FullPower 入口 | 状态 |
| --- | --- | --- | --- | --- | --- |
| UC-01 | 统一登录 | `auth` | `SessionUseCase.login` | FullPowerSessionService.login | 通过 HTTP 验收 |
| UC-02 | 退出当前会话 | `auth` | `SessionUseCase.logout` | FullPowerSessionService.logout | 通过 HTTP 验收 |
| UC-03 | 查询当前身份与应用权限 | `auth` | `PermissionCheckUseCase.current` | FullPowerPermissionCheckService.current / FullPowerReactivePermissionCheckService.current | 通过 WebFlux / R2DBC 验收 |
| UC-04 | 检查前端权限 | `auth` | `PermissionCheckUseCase.checkPermission` | FullPowerPermissionCheckService.checkPermission / FullPowerReactivePermissionCheckService.permission | 通过 WebFlux / R2DBC 验收 |
| UC-05 | 检查业务 API 权限 | `auth` | `PermissionCheckUseCase.checkApi` | FullPowerPermissionCheckService.checkApi / FullPowerReactivePermissionCheckService.api | 通过 WebFlux / R2DBC 验收 |
| UC-06 | 获取 JWT 验签公钥 | `auth` | `SigningKeys.publicKeys` | SigningKeyController.publicKeys | 共用入口，通过 HTTP 验收 |
| UC-07 | 查询统一身份部门 | `user` | `IdentityDirectoryUseCase.departments` | FullPowerIdentityDirectoryService.departments | 通过 HTTP 验收 |
| UC-08 | 查询部门内用户 | `user` | `IdentityDirectoryUseCase.departmentUsers` | FullPowerIdentityDirectoryService.departmentUsers | 通过 HTTP 验收 |
| UC-09 | 查询统一身份用户详情 | `user` | `IdentityDirectoryUseCase.user` | FullPowerIdentityDirectoryService.user | 通过 HTTP 验收 |
| UC-10 | 查看部门结构 | `department` | `DepartmentUseCase.listTree` | FullPowerDepartmentService.listTree | 通过 HTTP 验收 |
| UC-11 | 新增或修改部门 | `department` | `DepartmentUseCase.create / update` | FullPowerDepartmentService.create / update | 通过 HTTP 验收 |
| UC-12 | 查询用户 | `user` | `UserUseCase.list` | FullPowerUserService.list | 通过 HTTP 验收 |
| UC-13 | 查看用户详情 | `user` | `UserUseCase.get` | FullPowerUserService.get | 通过 HTTP 验收 |
| UC-14 | 新增用户 | `user` | `UserUseCase.create` | FullPowerUserService.create | 通过 HTTP 验收 |
| UC-15 | 修改、启停或调动用户 | `user` | `UserUseCase.update` | FullPowerUserService.update | 通过 HTTP 验收 |
| UC-16 | 删除用户 | `lifecycle` | `ResourceLifecycleUseCase.deleteUser` | FullPowerResourceLifecycleService.deleteUser | 通过 HTTP 验收 |
| UC-17 | 查询应用 | `app` | `ApplicationUseCase.list` | FullPowerApplicationService.list | 通过 HTTP 验收 |
| UC-18 | 新增、修改或启停应用 | `app` | `ApplicationUseCase.create / rename` | FullPowerApplicationService.create / rename | 通过 HTTP 验收 |
| UC-19 | 删除应用 | `lifecycle` | `ResourceLifecycleUseCase.deleteApplication` | FullPowerResourceLifecycleService.deleteApplication | 通过 HTTP 验收 |
| UC-20 | 查看应用权限树 | `app` | `ApplicationUseCase.permissionTree` | FullPowerApplicationService.permissionTree | 通过 HTTP 验收 |
| UC-21 | 新增、修改或启停权限 | `app` | `ApplicationUseCase.createPermission / getPermission / updatePermission` | FullPowerApplicationService.createPermission / getPermission / updatePermission | 通过 HTTP 验收 |
| UC-22 | 删除权限 | `lifecycle` | `ResourceLifecycleUseCase.deletePermission` | FullPowerResourceLifecycleService.deletePermission | 通过 HTTP 验收 |
| UC-23 | 查询应用 API 清单 | `api` | `ApiUseCase.list` | FullPowerApiService.list | 通过 HTTP 验收 |
| UC-24 | 登记或修改 API | `api` | `ApiUseCase.create / update` | FullPowerApiService.create / update | 通过 HTTP 验收 |
| UC-25 | 删除 API 登记 | `api` | `ApiUseCase.delete` | FullPowerApiService.delete | 通过 HTTP 验收 |
| UC-26 | 查询角色及有效权限 | `role` | `RoleUseCase.list / get` | FullPowerRoleService.list / get | 通过 HTTP 验收 |
| UC-27 | 新增业务角色 | `role` | `RoleUseCase.create` | FullPowerRoleService.create | 通过 HTTP 验收 |
| UC-28 | 修改角色权限与继承关系 | `role` | `RoleUseCase.update` | FullPowerRoleService.update | 通过 HTTP 验收 |
| UC-29 | 启用或停用角色 | `lifecycle` | `ResourceLifecycleUseCase.changeRoleStatus` | FullPowerResourceLifecycleService.changeRoleStatus | 通过 HTTP 验收 |
| UC-30 | 删除业务角色 | `role` | `RoleUseCase.delete` | FullPowerRoleService.delete | 通过 HTTP 验收 |
| UC-31 | 查看用户授权详情 | `permission` | `AuthorizationQueryUseCase.user` | FullPowerAuthorizationQueryService.user | 通过 HTTP 验收 |
| UC-32 | 为单个用户分配或撤销角色 | `user` | `UserAuthorizationUseCase.replace` | FullPowerUserAuthorizationService.replace | 通过 HTTP 验收 |
| UC-33 | 批量分配或撤销角色 | `user` | `UserAuthorizationUseCase.batch` | FullPowerUserAuthorizationService.batch | 通过 HTTP 验收 |
| UC-34 | 查看本人权限 | `auth` | `PermissionCheckUseCase.mine` | FullPowerPermissionCheckService.mine | 通过 HTTP 验收 |
| UC-35 | 预览本人应用访问权限 | `auth` | `PermissionCheckUseCase.applicationAccess` | FullPowerPermissionCheckService.applicationAccess | 通过 HTTP 验收 |
| UC-36 | 查看角色配置权限目录 | `permission` | `PermissionCatalogUseCase.catalog` | FullPowerPermissionCatalogService.catalog | 通过 HTTP 验收 |
| UC-37 | 查询可申请权限 | `request` | `PermissionRequestUseCase.requestable` | FullPowerPermissionRequestService.requestable | 通过 HTTP 验收 |
| UC-38 | 提交权限申请 | `request` | `PermissionRequestUseCase.submit` | FullPowerPermissionRequestService.submit | 通过 HTTP 验收 |
| UC-39 | 查询权限申请 | `request` | `PermissionRequestUseCase.list / get` | FullPowerPermissionRequestService.list / get | 通过 HTTP 验收 |
| UC-40 | 撤回权限申请 | `request` | `PermissionRequestUseCase.withdraw` | FullPowerPermissionRequestService.withdraw | 通过 HTTP 验收 |
| UC-41 | 审核权限申请并分配角色 | `request` | `PermissionRequestUseCase.review` | FullPowerPermissionRequestService.review | 通过 HTTP 验收 |
| UC-42 | 提交角色创建申请 | `request` | `RoleCreationRequestUseCase.submit` | FullPowerRoleCreationRequestService.submit | 通过 HTTP 验收 |
| UC-43 | 查询角色创建申请 | `request` | `RoleCreationRequestUseCase.list / get` | FullPowerRoleCreationRequestService.list / get | 通过 HTTP 验收 |
| UC-44 | 审核角色创建申请 | `request` | `RoleCreationRequestUseCase.review` | FullPowerRoleCreationRequestService.review | 通过 HTTP 验收 |
| UC-45 | 查询约束规则 | `constraint` | `ConstraintUseCase.list / get` | FullPowerConstraintService.list / get | 通过 HTTP 验收 |
| UC-46 | 新增约束规则 | `constraint` | `ConstraintUseCase.save` | FullPowerConstraintService.save | 通过 HTTP 验收 |
| UC-47 | 修改约束规则 | `constraint` | `ConstraintUseCase.save` | FullPowerConstraintService.save | 通过 HTTP 验收 |
| UC-48 | 启用或停用约束规则 | `constraint` | `ConstraintUseCase.changeStatus` | FullPowerConstraintService.changeStatus | 通过 HTTP 验收 |
| UC-49 | 删除约束规则 | `constraint` | `ConstraintUseCase.delete` | FullPowerConstraintService.delete | 通过 HTTP 验收 |
| UC-50 | 查询操作记录 | `audit` | `OperationLogQueryUseCase.list` | FullPowerOperationLogService.list | 通过 HTTP 验收 |

## 模块职责

| 模块 | Application Service 与 Catalog | Domain Model、Port 与 Adapter |
| --- | --- | --- |
| `auth` | `FullPowerSessionService` 处理会话用例，`LoginCatalogService` 装配登录账号，`AccessCatalogService` 装配授权快照。MVC 和响应式应用服务分别管理读取和结果映射。 | `LoginAccount` 验证凭据与应用准入，`SessionAccess` 处理会话主体和应用受众。 `AccountAccess` 通过应用和 API 端口定位授权目标，`ApplicationPrivileges` 统一计算登录权、权限、角色码和 API 授权。JPA 与 R2DBC 适配器分别读取受保护的快照。 |
| `app` | `FullPowerApplicationService` 处理应用和权限事务，`ApplicationCatalogService` 重建并装配应用。 | `ManagedApplication` 维护固定登录许可、菜单关系、权限有效状态与接口归属，并在写事务内校验约束。`JpaApplicationRepository` 复用应用、权限、接口与角色授权映射。 |
| `constraint` | `FullPowerConstraintService` 负责事务、分页映射及审计。 `ConstraintCatalogService` 装配规则和协作端口。 | `AuthorizationRule` 负责成员校验、规则类型限制、依赖图、占用人数和组冲突。 `AuthorizationRuleRepository` 保存配置，`ConstraintAuthorizationGateway` 提供授权读取。JPA 适配器复用现有规则表、成员表与授权图。 |
| `department` | `FullPowerDepartmentService` 负责部门事务和审计。 `DepartmentCatalogService` 为部门管理和审计配置目录。 | `DepartmentDirectory` 负责组织树、管理范围、创建和移动。 `DepartmentRepository` 由 `JpaDepartmentRepository` 实现，复用部门表。 |
| `api` | `FullPowerApiService` 负责 API 登记事务和审计。 `ApiCatalogService` 按应用装配登记对象，分页时直接使用读取端口。 | `RegisteredApi` 负责登记、部分修改、解除权限关联并移除登记。 `ApiRegistry` 由 `JpaApiRegistry` 实现，复用 API 登记表和权限关联表。 |
| `permission` | `FullPowerPermissionCatalogService` 读取角色配置目录，`FullPowerAuthorizationQueryService` 读取管理范围内的授权详情。 | `JpaPermissionCatalogReader` 读取目录。`JpaAuthorizationAccountRepository` 查询并校验用户资料与直接授权，角色图计算继承来源。 |
| `audit` | `FullPowerOperationLogService` 查询按管理范围可见的操作记录，并通过共享写入端口处理失败审计。 | 操作记录查询复用部门目录和 `OperationLogReader`。共享 `JpaOperationLogWriter` 保存日志及对象，业务事务提交后投递审计事件。 |
| `role` | `FullPowerRoleService` 处理查询和写入，`RoleConfigurationWriter` 供直接配置和批准新建角色复用。 | `RoleHierarchy` 检查循环及后代的菜单依赖。`JpaRoleRepository` 保存配置差异并维护签名。 |
| `user` | `FullPowerUserService` 管理用户资料事务，`UserManagementCatalogService` 装配用户管理模型，`FullPowerIdentityDirectoryService` 查询对外身份目录。`FullPowerUserAuthorizationService` 处理单人和批量授权事务。 | `UserManagement` 检查部门范围和任免权限，封装账户启停、会话撤销与审计。`IdentityDirectory` 校验目标应用目录权限，返回允许公开的部门和用户资料。`UserRoleAssignments` 检查授权范围和角色类型。JPA 适配器负责资料保护、持久化和角色差异写入。 |
| `request` | `FullPowerPermissionRequestService` 和 `FullPowerRoleCreationRequestService` 处理提交、查询和审核。 | `PermissionRequestPolicy` 判定最小权限和申请条件。`JpaPermissionRequestRepository`、`JpaRoleRequestRepository` 保存审核结果和配置快照。 |
| `lifecycle` | `FullPowerResourceLifecycleService` 处理资源删除、角色启停与审计。 | `ResourceRemoval` 校验业务引用，`JpaResourceRemovalRepository` 清理目录并撤销已删除用户的会话。 |

## 目录结构

```text
service/fullpower/
├── application/
│   ├── api/          ApiCatalogService, FullPowerApiService
│   ├── app/          ApplicationCatalogService, FullPowerApplicationService
│   ├── audit/        FullPowerOperationLogService
│   ├── auth/         LoginCatalogService, FullPowerSessionService, AccessCatalogService,
│   │                 FullPowerPermissionCheckService, FullPowerReactivePermissionCheckService, ReactiveAccessReader
│   ├── constraint/   ConstraintCatalogService, FullPowerConstraintService, AuthorizationConstraintChecks
│   ├── department/   DepartmentCatalogService, FullPowerDepartmentService
│   ├── lifecycle/    FullPowerResourceLifecycleService
│   ├── permission/   FullPowerPermissionCatalogService, FullPowerAuthorizationQueryService,
│   │                 PermissionCatalogReader
│   ├── request/      FullPowerPermissionRequestService, FullPowerRoleCreationRequestService,
│   │                 FullPowerPermissionRequestSettlement
│   ├── role/         FullPowerRoleService, RoleConfigurationWriter, RoleViews
│   └── user/         UserManagementCatalogService, FullPowerUserService,
│                     FullPowerIdentityDirectoryService, FullPowerUserAuthorizationService
└── domain/
    ├── api/          RegisteredApi, ApiRegistry
    ├── app/          ManagedApplication, ApplicationRepository
    ├── auth/         LoginAccount, LoginAccountRepository, LoginApplicationGateway,
    │                 LoginIdentityGateway, SessionAccess, SessionRepository, AccountAccess,
    │                 ApplicationPrivileges, AccessDirectory
    ├── constraint/   AuthorizationRule, AuthorizationRuleRepository,
    │                 ConstraintAuthorizationGateway, AuthorizationChanges
    ├── department/   DepartmentDirectory, DepartmentRepository
    ├── lifecycle/    ResourceRemoval, ResourceRemovalRepository
    ├── request/      权限申请和角色创建申请策略、状态及持久化端口
    ├── role/         RoleHierarchy, RoleRepository
    └── user/         UserRoleAssignments, UserRoleRepository, AuthorizationAccountRepository,
                      UserManagement, ManagedUserRepository, IdentityDirectory, IdentityDirectoryRepository

infrastructure/fullpower/
├── api/              JpaApiRegistry
├── app/              JpaApplicationRepository
├── auth/             FullPowerLoginIdentityAdapter, JpaLoginAccountRepository,
│                     JpaLoginApplicationGateway, JpaSessionRepository, JpaAccessDirectory, R2dbcAccessDirectory
├── constraint/       JpaAuthorizationRuleRepository, JpaConstraintAuthorizationGateway
├── department/       JpaDepartmentRepository
├── lifecycle/        JpaResourceRemovalRepository
├── permission/       JpaPermissionCatalogReader
├── request/          JpaPermissionRequestRepository, JpaRoleRequestRepository, JpaPendingPermissionRequests
├── role/             JpaRoleRepository
└── user/             JpaUserRoleRepository, JpaAuthorizationAccountRepository,
                      JpaManagedUserRepository, JpaIdentityDirectoryRepository
```

## 验证结果

- Maven `clean verify` 共 502 项测试全部通过，含 12 项架构检查、2 项 MySQL 8.4.8 迁移测试和 2 项真实端口冒烟测试。
- 独立 `fullpower` Profile 复用 `FullPowerRbacApiTest`、`FullPowerBusinessAcceptanceTest` 和应用、用户管理验收。业务场景覆盖身份目录、角色和授权、三类约束、两类审批、生命周期及审计。
- 架构测试检查共享用例只有抽象操作、领域层依赖方向和 FullPower 实现独立性。领域层可复用共享安全和审计网关。
- 真实 HTTP 冒烟验证同一端口上的 MVC 登录、WebFlux 与 R2DBC 鉴权，以及退出后的会话失效。
- 打包产物以独立 `fullpower` Profile 连接 MySQL 8.4.8，完成 Flyway 初始化、管理员登录、三条 R2DBC 查询、应用登记和会话撤销。
