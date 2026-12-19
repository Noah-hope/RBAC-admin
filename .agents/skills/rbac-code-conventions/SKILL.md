---
name: rbac-code-conventions
description: 编写或审查 RBAC2 双工程 Java 后端、共享用例契约、测试与迁移时使用。覆盖 Structured、DDD、FullPower、Lombok、映射及日志。不用于纯文档、UML 或原型。
---

# RBAC2 后端代码规范

## 范围

先核对用户最新要求和仓库内的 docs/01-requirements/需求文档.md、docs/03-api/RBAC2-双工程.openapi.yaml。按操作 servers 区分工程。模型和表结构参考 docs/design 下的 RBAC2-领域模型审查-GPT.drawio 和 数据库相关设计图-GPT.drawio。

- rbac2-MVC 以 com.rbac2.unified 为根包，采用 Spring MVC 和 Spring Data JPA。覆盖完整契约，三套实现直接实现共享 UseCase。
- 高频工程仅使用 FullPower、WebFlux 和 Spring Data R2DBC 实现高频组，避免阻塞。两工程独立构建部署，共用业务数据库和 Redis，重叠操作的鉴权和响应一致。
- 原 rbac2 仅供参考。新增需求优先扩展所属业务模块，删除和启停回到对应资源，不另建生命周期模块。

## WebFlux 高频工程

- `rbac2-WebFlux` 独立构建，根包 `com.rbac2.webflux`。只实现双工程 OpenAPI 中标有 8081 的四个 GET 用例。MVC 管理共享库迁移、初始账号、登录、退出和授权写入。高频工程不依赖 MVC 工件或服务。
- 用 `RouterFunction` 注册路由，`WebFilter` 验证会话后把可信身份写入 Reactor Context，`CurrentIdentityGateway` 在订阅时读取。四条路由都要认证，免管理端操作鉴权。Handler 负责边界校验、调用 UseCase 和返回 no-store，AuthVoMapper 映射结果，WebExceptionHandler 同时覆盖过滤器和路由异常。
- 响应式端口允许依赖 Reactor Core。单个结果用 Mono，逐项数据用 Flux。接口列表对外一次返回 `Mono<List<String>>`，空列表也是可缓存的成功结果。简单路径标识直接传入，不传 Result、原始令牌或客户端指定的身份。
- Reactor 和 Stream 的多步调用每行一个操作，简单委托可保留一行。用业务名称区分直接角色、有效权限、按角色分组的关联等数据。优先使用含义明确的方法引用。Lambda 嵌套超过两层时，优先按职责提取同类私有方法，避免为缩短链条增加新的协作层。层级遍历可保留清晰的循环。
- 拆分方法时保留订阅时机、查询顺序、空结果和错误的处理位置、取消传播及 Reactor Context。不要把同一连接的顺序读取改成并发组合。缓存加载器只在未命中时订阅原查询。
- FullPower 应用服务管理响应式只读事务并委托 Catalog。Catalog 加载入口对象、装配 Dependencies、映射 Result。用户和会话通过各自的协作者查询关联对象。角色层级、权限目录、接口判断保留为纯集合计算。按每个直接角色计算继承和菜单依赖，再合并去重。
- R2DBC 只读接口命名为 XxxR2dbcRepository，领域仓储实现为 R2dbcXxxRepositoryAdapter，跨聚合目录使用 R2dbcPermissionCatalogGateway。事务内同一连接的查询顺序组合，独立的异步读取可用 zip。全量直接关联验签后才按应用、启停状态过滤。会话 DATETIME 按 UTC 还原。
- 请求链禁止 block、主动 subscribe、普通 ThreadLocal、JDBC、JPA、同步 Redis 和包装阻塞 I/O。Spring Cache 通过支持异步读取和存储的 RedisCache.retrieve 加载，ReactiveStringRedisTemplate 读取版本。跨 CompletableFuture 边界传递订阅上下文。每次先查库认证，再按 MVC 的用户、应用、版本、方法名和 JSON 参数构键。沿用加密值格式和五分钟有效期，避免缓存认证成功状态。
- 单元测试用 StepVerifier，HTTP 用 WebTestClient。区分 H2 R2DBC、缓存替身与真实 MySQL、Redis 联调。双工程对比应覆盖独立冷读、交叉命中、管理写入切换版本和退出后拒绝，避免只比较同一条缓存。测试不得清空现有业务库。

## 三套 Service 实现隔离

- `service.structured`、`service.ddd`、`service.fullpower` 相互独立。Service 层跨实现只共用 `service.port` 中的接口和数据契约，包括 UseCase、协作端口、Command、Query、Result、record、enum 和错误契约。
- 三套实现不得相互引用、继承、注入或调用对方的实现类。各自实现业务规则、领域模型、约束策略和辅助方法。禁止建立 `service.common`、`service.shared` 共享实现，也不得将实现逻辑移入端口默认方法、公共数据结构或基础设施以绕过隔离。
- 同一套实现内部允许复用。`StructuredGrants`、`StructuredConstraints`、`DepartmentScope` 和 `structured.common.StructuredPages` 仅供 Structured 使用。DDD 和 FullPower 各自按领域职责实现对应能力。
- 隔离范围是 Service 层。API 层和基础设施层仍按现有架构共享，DDD 与 FullPower 分别定义自己的领域仓储接口和适配器。

## 分层

- api.<业务> 负责 HTTP、Bean Validation 和 DTO 到用例输入、Result 到 VO 的转换。外部格式、范围、去重、跨字段关系在边界校验一次。禁止向前端暴露实体或领域对象。
- Controller 负责绑定与校验 HTTP 参数、调用本模块 XxxVoMapper 和 UseCase。组装输入、调用用例和转换响应分步写，简单标量可直接传给用例。
- 参照课程工程 GradeVoMapper，将 XxxVoMapper 与 Controller 放在同一业务包。无依赖映射使用带 Lombok 私有无参构造器的 final 类和静态方法。用 toCommand 转换 DTO，用具名查询方法组装 Query，用 toVO 转换 Result。DTO 和 VO 不定义 toCommand() 或 from()，Controller 不手写 Command、Query 或 VO 构造逻辑。
- 分页、有效权限、错误响应的公共映射放在 api.shared。多态请求和响应按具体类型显式映射，保留 JSON 字段、校验及日志脱敏。测试覆盖各分支、嵌套字段和分页信息。
- 权限标识和接口标识在登记、修改、路径鉴权和访问预览时共用 api.shared.request.IdentifierPatterns 的校验规则。允许英文字母、数字、点、下划线、冒号、连字符，排除单独的点和双点。权限标识最长 96 字符，接口标识最长 128 字符。同步维护 OpenAPI 和边界测试。
- RequestMethod 等跨模块契约类型放在 service.port.common，公共契约不依赖具体业务包。
- 请求 DTO 统一使用 DTO 后缀，包括多态请求接口内的具体 record，如 ConstraintDTO.CardinalityDTO。重命名时同步更新 Jackson 子类型映射及测试，保持 OpenAPI 的 kind 取值不变。
- 用户、角色、应用、权限和约束启停共用 OpenAPI StatusChange，对应 api.shared.dto.StatusChangeDTO。各 Controller 调用本模块的 UseCase。仅当请求语义、字段和校验规则一致时跨模块复用 DTO。
- service.port.<业务> 定义 UseCase，复杂写入、查询条件和返回值分别放在 command、query、result 子包。简单 ID、布尔值可直接使用。契约只依赖 JDK 和其他契约，业务 ID 使用 Long，分页从 1 开始，限制按 OpenAPI 执行。
- MVC 的共享 Controller 通过 `service.port` 调用 UseCase，不依赖具体实现。三套实现对同一用例遵循相同业务规则、返回结构和错误语义。
- Structured 采用事务脚本。Service 组织业务步骤、控制事务，直接使用共享 JPA Repository 和 Entity，可在本实现内提取辅助类。
- DDD 采用直接编排风格。应用服务控制事务，直接通过本套领域仓储加载对象、装配协作对象、调用领域行为并保存结果。聚合和领域服务负责业务规则。
- DDD 应用服务可以用类内私有方法组织步骤。即使多个用例有相似代码，也不要单纯为了减少代码量抽取辅助类，或把加载、校验和保存的编排移到 Catalog、Checker、Query 等类中。
- 有独立职责的映射和策略可以单独定义。结果映射器只转换已加载的数据和已计算的结果，不访问仓储或决定授权。规则类型转换与领域校验策略各自独立扩展。
- FullPower 的 ApplicationService 实现 UseCase，控制事务、调用 CatalogService 或已装配的领域对象并返回结果。不直接持有、构造或传递 Dependencies，不直接注入领域 Repository 或 Gateway。集合、详情、身份目录及实时鉴权查询由对应 CatalogService 准备数据。
- FullPower 的领域对象通过 Dependencies 获取所需端口。加载、保存、删除聚合及查询同类对象关系仍走 Repository，如 RoleRepository.hasChildren 和 PermissionRepository.hasButtons。需要操作关联聚合时可保留其仓储。仅供 CatalogService 定位应用或映射查询结果的仓储由目录直接注入。
- 按数据归属划分 Repository 和 Gateway。仓储负责本聚合的恢复、保存、删除和查询，包括按外部 ID 筛选本聚合。角色的子角色、菜单下的按钮留在对应仓储。跨表、参数带其他聚合 ID、调用点多都不能单独作为抽取依据。禁止单纯为减少行数、重复代码或依赖数量，或为统一两套实现的外观而抽取。
- MVC 的 DDD 和 FullPower 共用四个中立引用端口。DepartmentUsageGateway、ApplicationUsageGateway、RoleUsageGateway、PermissionUsageGateway 分别放在 service.port 的 department、app、role、permission 包。infrastructure.persistence.gateway.shared 下的 JpaXxxUsageGateway 只查询引用事实。角色查 UR，权限查 RP，停用规则仍计入引用。
- DDD 应用服务直接查询引用和本聚合关系，将事实交给聚合判断，再调用仓储删除。FullPower 由 CatalogService 加载并装配对象，领域对象通过 Dependencies 查询引用、判断并发起删除。Gateway 不决定能否删除或授权，不执行约束策略、编排写入或返回用例 Result。
- 完整权限目录需要同时读取权限配置和应用状态。DDD 和 FullPower 在各自的 domain.gateway 定义 PermissionCatalogGateway，在 infrastructure.persistence.gateway.ddd 和 infrastructure.persistence.gateway.fullpower 分别实现 JpaPermissionCatalogGateway，显式区分 Bean 名。loadAll() 使用本套仓储和 PermissionCatalog.forApplications(...)，两套领域类型相互隔离，不进入 service.port。
- 完整目录保留停用项，由 PermissionCatalog 判断有效性和菜单依赖。DDD 应用服务直接调用目录端口。需按变更后状态校验时，在同一事务内先保存再读取目录。单应用查询、指定权限查询及授权详情映射可按已有数据构造目录。
- FullPower 的 CatalogService 负责加载用例的初始领域对象并通过 attach(dependencies) 装配协作者。按 ID 加载同一聚合时，详情、修改、启停和删除统一复用 load(...)。详情查询返回 Result，写入调用实例方法 update、changeStatus、delete。所属应用等业务定位参数保留，加载方法不接收鉴权标识。领域对象通过已装配的 Dependencies 获取关联数据、执行业务规则并保存或删除自身，避免用静态方法传入 ID 和 Dependencies 再加载自己。
- 管理端创建独立聚合根时，ApplicationService 调用同模块与用例同名的 XxxCatalogService.createXxx(...)，再由 catalog.toResult(...) 映射保存结果。Catalog 准备关联数据，调用静态工厂 create 或 register，装配协作者并调用对象的保存或配置方法。约束通过 RuleMapping 选择工厂。保留静态工厂和 restore，避免另设一个接收全部用例参数和 Dependencies 的静态创建重载。
- 独立的创建用例与业务行为产生的对象分开处理。例如创建账号由 UserCatalogService.createUser 组织。用户登录时，User.login 创建并保存会话，SessionCatalogService 为新签发和重新加载的会话装配同一套 LoginSessionDependencies。
- DDD 与 FullPower 按同一套概念领域模型分别实现。核心领域对象、聚合边界、业务属性和关联保持对应，调整时同步审查两套设计。方法签名、可见性、依赖装配和保存职责可不同。Catalog Service 和 Dependencies 不计入核心领域模型数量。
- service.port.common 放跨业务模块共享的数据契约和协作端口，包括当前身份、密码处理和缓存失效端口。模块专属的输出端口与该模块的 UseCase 同包，即使三套实现都使用它。infrastructure 提供技术实现。
- MVC 的 API 操作鉴权统一在请求入口完成。Controller 方法使用 api.shared.security.ApiPermission 声明 OpenAPI 的 operationId。ApiPermissionWebConfiguration 依次注册 SessionAuthentication 和 ApiPermissionInterceptor。先认证会话并确认所属应用，再调用 PermissionCheckUseCase.getApiAuthority(operationId) 一次，拒绝时在绑定业务参数、读取目标和写入前返回 FORBIDDEN。鉴权标识取自方法注解，不能从请求输入取得。
- 登录、退出、四个高频鉴权查询、getMyAuthorization 和 previewMyAccess 免操作鉴权，仅登录免会话认证。身份目录的三个查询仍需操作鉴权。新增或更改路由时同步核对注解、OpenAPI 和 MVC 覆盖测试。写入无需另授详情权限。
- 三套 Service、Catalog 和领域对象不重复检查 API 操作权限，Dependencies 不传递操作鉴权端口。保留 PermissionCheckUseCase 的四个对外方法与各自的有效授权计算。登录资格、用户部门管理范围、资源所属应用、约束和数据一致性仍由各套业务实现检查。非 MVC 入口须自行落实访问控制。
- service.port.auth.TokenService 负责单应用 JWT 签发、验签和摘要计算。签发时传入用户 ID、应用编码和会话到期时间。令牌摘要统一用 32 字节的 byte[]，缓存键编码由基础设施处理。
- service.port.error 保留 BusinessException 和 ErrorCode。异常通过静态工厂创建，构造方法私有。仅约束违规携带内部记录 BusinessException.ConstraintViolation 的只读列表，其余业务错误的 violations 为空列表。
- ErrorCode 仅定义错误码。API 层按 OpenAPI 映射 HTTP 状态并生成 Problem 响应。HMAC 验签和 AES 加解密的技术异常在基础设施层按需定义，API 层统一返回 INTERNAL_ERROR（500），避免暴露内部细节。
- DTO、集合元素及 Controller 参数的校验注解提供中文提示，说明字段和限制。400 的 detail 返回首条安全的校验提示，参数缺失和类型错误标明参数名。禁止回显提交值、解析器消息和内部异常信息。
- ApiExceptionHandler 统一返回 ProblemVO。405、415 使用 INVALID_INPUT，保留实际 HTTP 状态码及 Allow、Accept 等协议响应头。未知异常和 MVC 5xx 记录异常类型与调用栈，排除敏感异常消息。测试覆盖响应结构、错误提示、协议头和日志脱敏。
- 仓储按聚合读写，只保存变化的关联，不使用 DTO、VO、用例契约、JPA 实体或 Spring Data Page 作为仓储端口参数或返回值。领域层不依赖 Spring、JPA、CloneFactory 和基础设施。应用层不引用具体适配器。
- MVC 工程的领域仓储接口在各自的 domain.repository 下命名为 XxxRepository。共享 Spring Data JPA 接口放在 infrastructure.persistence.repository 下，命名为 XxxJpaRepository。两套仓储实现分别放在 infrastructure.persistence.adapter.ddd 和 infrastructure.persistence.adapter.fullpower 下，命名为 JpaXxxRepositoryAdapter。适配器通过 import 引入仓储接口，字段声明使用简单类名。
- 事务边界在 Service 或应用服务。数据库唯一、外键和检查约束兜底，迁移只追加。保存时就地翻译可识别的约束错误，按需 saveAndFlush，避免额外 flush。其他错误交给统一边界。

## Java 与 Lombok

- 普通类优先用 Lombok 的 @RequiredArgsConstructor 和 @Getter，确需可写或框架要求时选用 @Setter、@NoArgsConstructor、@AllArgsConstructor。依赖使用 final 字段和构造器注入。避免无意义的手写构造器、getter、setter。
- 不给聚合开放绕过业务规则的 setter，集合按需返回只读视图。纯数据契约优先 record，使用其生成的构造器和访问器。避免自动输出密码、令牌和个人信息。
- 禁止 var。类、接口、record、枚举、公开方法及关键私有方法写中文 Javadoc。状态和类型集中定义，避免魔法字符串。
- 映射优先 CloneFactory.copy，只有省略与 null 同义时才用 copyNotNull。派生字段、多来源及类型变化显式映射。

## 业务边界

- 登录 systems 只含一个应用编码，校验账号密码、账号和应用状态、登录按钮权限后签发单应用令牌。退出仅注销当前会话。调用人来自可信会话，管理端要求权限中心会话。
- SessionAuthentication 和 SessionController.logout 共用 BearerToken.require 从 Authorization 头提取令牌并去除首尾空白。缺失或空白令牌返回 401。
- 按有效权限授权，不依赖角色名称、ID 或类型。用户管理覆盖本人部门及下级，调动检查调入和调出范围并保留角色。新增和修改用户时手机号必填，不能全为空白，最长 24 个字符。
- 角色继承防环，停用角色不提供权限。有所属菜单的按钮要求同一角色直接或继承拥有菜单，菜单停用使按钮失效。API 只关联同应用权限，任一关联有效权限即可访问。
- UR 表示用户与角色，RP 表示角色与权限。基数、互斥、共现按可扩展策略实现，新增策略不修改核心校验流程。按整批最终结果检查受影响的授权，违规整体回滚并提示规则。
- 密码用 BCrypt，姓名和电话用 AES，用户信息、用户角色和角色权限关系用 HMAC 防篡改。密钥不提交。高频读取通过 Spring Cache 和 Redis，撤权和注销立即生效。
- 基础设施统一负责认证技术和 AOP 日志。关键操作写入 MongoDB，不提供日志查询。禁止记录原始请求、凭据和敏感个人信息。

## CloneFactory 细节

- 依赖课程提供的 `cn.edu.xmu:clonefactory`，首次使用前在课程代码 `clonefactory` 目录执行 `mvn install -Dmaven.test.skip=true`。
- 在 `maven-compiler-plugin` 的 `annotationProcessorPaths` 中同时声明 Lombok 和 CloneFactory。
- 目标类用 `@CopyFrom`、`@CopyNotNullFrom`；来源类用 `@CopyTo`。DDD 中注解只写在基础设施层的持久化对象或接口层的 VO 上，领域对象不依赖 CloneFactory。
- 同名但类型不同的字段用字段级 `@CopyFrom.Exclude` 排除，再显式转换。
- **CloneFactory 不能处理 `final` 字段和 record**：生成的方法只返回 `target`，不复制任何字段。对 record、不可变对象逐字段显式赋值。
- 修改注解后执行 `mvn clean test`，并检查 `target/generated-sources/annotations/cn/edu/xmu/clonefactory/util/CloneFactory.java` 确认生成了实际赋值。

## 测试

- 新行为先写测试并确认因行为缺失失败，最小实现后回归。复用验收用例，按改动范围运行对应实现测试，公共行为覆盖受影响的实现。
- JUnit 用中文 @DisplayName，已有验收编号时附上。领域测试不启动 Spring，HTTP 测试按工程使用 MockMvc 或 WebTestClient。覆盖错误码及按 ID 操作的资源不存在场景，响应遵循 OpenAPI。迁移在目标数据库验证。

## 代码格式硬约束

- **注解独占一行**：类、字段、方法、参数、record 组件上的每个注解单独占一行，不写成 `@NotNull @Positive Long id` 或 `@Id private Long id`。泛型类型参数上的类型注解（如 `List<@NotNull Long>`）除外，它们属于类型的一部分。
- **真实换行**：写入源码必须使用实际换行符，禁止字面量 `\n`。
- **禁止单行压缩类**：类声明、注解、字段、构造器和方法按常规格式分行。
- **写入后自检**：批量生成后检查字面量 `\n` 和单行压缩，执行 `mvn test-compile`，有问题先修复。

## 完成后自检

需要逐项审查时读取 `references/review-checklist.md`。
