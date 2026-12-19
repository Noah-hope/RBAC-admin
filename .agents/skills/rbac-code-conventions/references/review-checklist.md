# 代码审查清单

## API

- [ ] MVC Controller 对请求体使用 `@Valid`。WebFlux 函数式 Handler 按同一 OpenAPI 在边界校验路径标识。
- [ ] DTO 校验字段格式、范围、枚举和跨字段关系。
- [ ] 应用层、领域层没有重复做请求格式校验。
- [ ] 输入以 `DTO` 结尾，输出以 `VO` 结尾，未泄漏实体或领域对象。
- [ ] 错误码和中文提示与 `RBAC2-双工程.openapi.yaml` 一致。
- [ ] 按 ID 的接口覆盖不存在 ID。

## Java

- [ ] 没有 `var`。
- [ ] 类、接口、record、枚举和关键方法有中文 Javadoc。
- [ ] 每个注解独占一行。
- [ ] 普通类优先用 Lombok 构造器和访问器，record 使用原生访问器，聚合不暴露无约束的 setter。
- [ ] 同名同类型字段用 CloneFactory，生成方法包含实际赋值。
- [ ] CloneFactory 没有用于 record 或 final 字段。

## 业务与事务

- [ ] 事务边界在 Service / 应用服务。
- [ ] 按有效权限授权，不按角色名、类型或 ID 放行。
- [ ] DDD 业务规则在聚合根或领域服务，应用服务只编排。
- [ ] 没有不必要的 `flush()`。
- [ ] 数据库约束错误在仓储适配器或 Service 处翻译。

## 三套 Service 实现隔离

- [ ] Structured、DDD、FullPower 各自直接实现 UseCase，Service 层跨实现只共用 `service.port` 的接口与数据契约。契约不依赖实现和框架。
- [ ] 三套实现不相互引用、继承、注入或调用实现类。业务辅助类、领域模型和策略只在各自实现内复用。
- [ ] 没有 `service.common` 或 `service.shared` 共享实现，没有把共用业务逻辑放入端口、数据结构或基础设施。

## DDD 与 FullPower 边界

- [ ] 领域仓储接口只出现领域对象、JDK 类型、`Optional`、`DomainPage`。WebFlux 端口可使用 `Mono` 和 `Flux`。
- [ ] 应用层不引用 JPA、Spring Data、持久化对象和 `infrastructure`。
- [ ] 领域层不引用 Spring、JPA、CloneFactory。
- [ ] 状态和类型值在领域层枚举或领域对象常量中定义。
- [ ] 架构测试通过。

- [ ] DDD 与 FullPower 的核心领域对象、聚合边界、业务属性和关联相互对应。相同用例的业务结果和错误语义一致。
- [ ] DDD 应用服务直接编排加载、装配、调用领域行为和保存。可用类内私有方法组织步骤，没有仅为减少重复代码而抽取的辅助类。
- [ ] DDD 结果映射器只转换已加载的数据和已计算的结果，不访问仓储或承担用例编排。
- [ ] FullPower 管理端的独立创建用例由 ApplicationService 控制事务并转发到同名的 CatalogService.createXxx。Catalog 准备关联数据、调用领域工厂并装配 Dependencies，领域对象负责初始状态、核心规则和保存。登录产生会话仍由 User.login 组织。
- [ ] FullPower 的 ApplicationService 不直接持有或传递 Dependencies，不直接访问领域 Repository 或 Gateway。Catalog 通过统一的 load(...) 加载同一聚合并装配依赖，修改、启停、删除由实例完成。领域对象可查询关联数据，不再以静态方法加载自身。
- [ ] 抽取按数据职责决定。禁止只为减少行数、重复代码、依赖数量或统一写法而抽取。按外部 ID 筛选本聚合、子角色与下属按钮查询仍归仓储。
- [ ] MVC 的四个 UsageGateway 分属 service.port.department、app、role、permission，JPA 实现在 infrastructure.persistence.gateway.shared。DDD 应用服务查事实并发起删除，FullPower 由装配后的领域对象通过 Dependencies 查询并删除。两套都由领域对象判断。测试覆盖占用和解除、同 ID 的 UR 与 RP 隔离、停用规则及同类层级限制。
- [ ] DDD 和 FullPower 的 PermissionCatalogGateway 及 JPA 实现分别使用本套仓储和领域类型，Bean 名独立。完整目录保留停用项，由 PermissionCatalog 判断有效性。局部查询和授权详情映射按原范围读取。验证状态保存后按最终状态校验及失败回滚。
- [ ] 沿实际调用链核对依赖方向。Gateway 不决定删除、授权或约束结果，不编排写入，不返回用例 Result。架构测试以实际类型、装配和行为为准。
- [ ] MVC 先认证再做操作鉴权。逐个核对 Controller 上的 @ApiPermission 与契约 operationId。除登录、退出、四个高频鉴权接口及两个本人查询外均应检查，包含身份目录查询。只有登录免认证。
- [ ] 用 MockMvc 验证每次请求只检查本次操作一次，拒绝后不调用业务方法，目标不存在仍返回 FORBIDDEN。详情权限不能代替写权限，只有写权限也能执行对应操作。
- [ ] 三套 Service、Catalog 和领域对象中不重复执行 API 操作鉴权。业务测试保留登录资格、部门范围、应用归属、初始状态、无效关联、重复标识及约束违规回滚等适用场景。
- [ ] UR、RP 按授权最终状态校验，单应用会话和用户管理范围符合要求。
- [ ] BCrypt、AES、HMAC 和双工程缓存失效符合需求。

## WebFlux 高频工程

- [ ] 多步响应式链按操作分行。深层 Lambda 按业务步骤拆分，方法和集合名称能说明数据含义。
- [ ] 重构保留延迟执行、重复订阅、空结果与错误顺序。取消后不启动后续查询，同一事务连接按顺序读取。
- [ ] 仅暴露四条 GET 路由。认证过滤器在查询缓存前检查真实会话，通过 Reactor Context 传递用户和应用。
- [ ] 目录负责入口对象装配，领域模型计算有效权限。停用父角色截断路径，分属不同直接角色的菜单和按钮不能拼接。
- [ ] 用户资料和两组完整直接关系先验签。按应用过滤后才判断访问资格。
- [ ] R2DBC 查询无阻塞等待。Spring Cache 走异步 retrieve，加载器保留订阅上下文。用户、应用、授权版本、值格式和 TTL 与 MVC 兼容。
- [ ] 区分 H2、缓存替身和真实联调结果。核对四个接口的独立冷读、缓存共用、授权变更和会话失效。

## 日志

- [ ] 日志统一由 `LayerLoggingAspect` 输出，业务类没有 Logger 和 `log.*`。
- [ ] `application.yml` 将三个业务包设为 DEBUG，根日志为 INFO。
- [ ] `logback-spring.xml` 只配置 appender 和格式。
- [ ] 日志不含参数、令牌、Authorization 头和密码。

## 测试

- [ ] 新行为先见证 RED 再实现。
- [ ] `@DisplayName` 使用中文并附已有验收编号。
- [ ] URL 常量集中在类顶部。
- [ ] 每个业务错误码有契约测试。
- [ ] 受影响实现回归通过。
