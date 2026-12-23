# WebFlux 中的 FullPower 与函数式设计

在 RBAC2 的高频鉴权工程中，**FullPower 划分业务职责，函数式设计组织计算规则，WebFlux 和 Reactor 负责把这些计算接入异步请求流程**。

以检查接口调用资格为例。`User` 负责取得当前应用的接口，`Api` 负责判断自身的访问条件。`User` 把本次授权绑定到一个判断函数上，再交给 `filter` 逐项筛选。数据库可以分批返回接口，判断规则始终相同。

## 目录

1. [满血模型的职责划分](#满血模型的职责划分)
2. [纯函数与副作用](#纯函数与副作用)
3. [不可变数据](#不可变数据)
4. [高阶函数与闭包](#高阶函数与闭包)
5. [函数组合](#函数组合)
6. [柯里化与部分应用](#柯里化与部分应用)
7. [响应式数据流](#响应式数据流)
8. [惰性求值与订阅](#惰性求值与订阅)
9. [测试验证](#测试验证)

## 满血模型的职责划分

WebFlux 工程在 `com.rbac2.webflux` 包下定义 [PermissionCheckUseCase](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/port/auth/PermissionCheckUseCase.java#L8)。四个高频查询都由 [FullPowerPermissionCheckApplicationService](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L15) 实现。MVC 工程有一个[同名的应用服务](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L16)，它使用另一套同步接口。

[FullPowerPermissionCheckApplicationService.java · 第 12–16 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L12-L16)

```java
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FullPowerPermissionCheckApplicationService implements PermissionCheckUseCase {
  private final PermissionCheckCatalogService catalog;
```

应用服务声明只读事务，将取得当前用户及其授权的工作交给 `PermissionCheckCatalogService`。四个查询按所需的结果分成两组。

| 查询 | 应用服务方法 | 计算结果 |
| --- | --- | --- |
| `GET /auth/me` | [getIdentityCurrentUser](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L20) | 将用户、角色和权限编码组合为身份信息 |
| `GET /auth/permissions/{permission}` | [checkIdentityPermission](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L26) | 检查有效权限中是否包含指定的菜单或按钮编码 |
| `GET /auth/api-permissions` | [listApiAuthorities](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L32) | 收集可调用的接口标识，去重并排序 |
| `GET /auth/api-permissions/{operationId}` | [getApiAuthority](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L38) | 判断可调用的接口中是否存在指定标识 |

前两项取得用户的授权结果即可完成。后两项还要结合接口与权限的关联。以 `GET /auth/api-permissions/listUsers` 为例，下面列出通过会话认证且未命中授权缓存时的主要调用。

| 顺序 | 调用方 → 接收方 | 数据与职责 |
| --- | --- | --- |
| 1 | [Handler](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/PermissionCheckHandler.java#L44) → 应用服务 | 从路径取得 `listUsers`，调用 `getApiAuthority` |
| 2 | 应用服务 → [Catalog](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/PermissionCheckCatalogService.java#L44) | 请求当前用户可调用的接口标识流 |
| 3 | Catalog → [用户仓储](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/PermissionCheckCatalogService.java#L37) → Catalog | 按可信身份加载 `User`，Catalog 通过 `attach` 装配 [协作者](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/collaboration/UserDependencies.java#L8) |
| 4 | [User](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L45) → 角色仓储、权限目录网关 | 主动读取角色层级和当前应用的权限配置，算出授权结果 `Grants` |
| 5 | [User](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L66) → [API 仓储](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/persistence/adapter/R2dbcApiRepositoryAdapter.java#L23) | 按应用取得 `Api` 对象，仓储负责通过 R2DBC 读取记录、还原对象 |
| 6 | 筛选函数 → [Api.allows](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/Api.java#L9) | 判断当前接口能否访问，通过后取出接口标识 |
| 7 | 标识流 → [应用服务](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L38) → [Handler](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/PermissionCheckHandler.java#L47) | `any` 判断目标标识是否出现，Handler 将布尔结果和原始标识组合为响应 |

Catalog 和 User 的分工可以从下面两行看出。Catalog 先取得装配好的用户及其授权，再调用用户自己的 `allowedOperations` 方法。领域对象通过仓储接口发起查询，具体 SQL 留在持久化层。

[PermissionCheckCatalogService.java · 第 44–47 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/PermissionCheckCatalogService.java#L44-L47)

```java
  public Flux<String> allowedOperations() {
    return currentAuthorization()
        .flatMapMany(auth -> auth.user().allowedOperations(auth.grants()));
  }
```

## 纯函数与副作用

纯函数有两个特征。给定相同的输入，计算结果相同。执行计算时，调用方能观察到的外部状态保持不变。因此可以用计算结果替换这次调用，而不改变后续行为，这一性质称为**引用透明性**。

### 接口访问规则

[Api.java · 第 7–12 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/Api.java#L7-L12)

```java
public record Api(Long applicationId, String operationId, Set<Long> permissionIds) {
  /** 同应用的任一关联权限生效即可访问。 */
  public boolean allows(Long appId, Set<Long> effectivePermissions) {
    return applicationId.equals(appId) && !Collections.disjoint(permissionIds, effectivePermissions);
  }
}
```

`allows` 的输入包括当前 `Api` 对象的应用 ID、关联权限集合，以及参数传入的应用 ID 和用户有效权限集合。`Collections.disjoint` 判断两个集合是否没有共同元素，取反后就表示至少命中一项权限。只有应用相同且交集非空时，接口才允许调用。

[HighFrequencyTest.prepareSession](../../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L66) 和 [contract.sql](../../../rbac2-WebFlux/src/test/resources/contract.sql#L14) 提供了一组可以直接代入的数据。用户 1 在应用 1 中的有效权限为 `{1, 2, 3}`。其中权限 3 是 `users:view`，权限 5 是 `users:edit`。

| 当前接口 | 接口关联权限 | 与用户有效权限的交集 | `allows` 返回值 |
| --- | --- | --- | --- |
| `listUsers` | `{3, 5}` | `{3}` | `true` |
| `editUser` | `{5}` | 空集 | `false` |

用户缺少编辑权限 5，仍然能够查询用户列表，因为查看权限 3 已满足 `listUsers` 的访问条件。固定这些输入后，无论调用多少次，结果都相同。计算过程中既没有读取数据库和时钟，也没有修改任一集合。

### 值转换与外部访问

[AuthApiMapper.java · 第 26–28 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/AuthApiMapper.java#L26-L28)

```java
  public static ApiAuthorityCheckVO toVO(String operationId, boolean allowed) {
    return new ApiAuthorityCheckVO(operationId, allowed);
  }
```

`toVO` 只用接口标识和布尔值构造响应对象。即使每次都会创建新对象，相同输入仍得到字段相等的 [记录值](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/vo/ApiAuthorityCheckVO.java#L4)。纯函数关注结果的值以及计算对外部状态的影响。

同一条请求链中也包含依赖外部状态的操作。[会话校验](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/SessionCatalogService.java#L31) 读取当前时间，[接口仓储](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/persistence/adapter/R2dbcApiRepositoryAdapter.java#L23) 读取数据库，[缓存加载器](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/cache/AuthorizationCache.java#L65) 可能写入查询结果。把这些操作与 `Api.allows` 分开后，权限规则可以直接用几组集合验证，无需启动服务或准备会话。

## 不可变数据

鉴权需要在多个步骤中重复使用同一份权限集合。如果某一步原地删除元素，后续判断就可能随着处理顺序变化。当前实现用新集合保存计算结果，并限制外部修改。

[User.java · 第 54–63 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L54-L63)

```java
  private Grants calculateGrants(RoleHierarchy roles, PermissionCatalog catalog) {
    BusinessApplication app = catalog.getApplication();
    Set<Long> directRoleIds = isActive() && app.isActive() ? roleIds : Set.of();
    Set<Long> effectivePermissionIds = roles.effectivePermissions(directRoleIds, catalog);
    List<String> permissionCodes = effectivePermissionIds.stream()
        .sorted()
        .map(catalog::codeOf)
        .toList();
    return new Grants(app.id(), roles.roleNames(directRoleIds), permissionCodes, effectivePermissionIds);
  }
```

`User.calculateGrants` 先得到有效权限 ID，再从这些 ID 生成权限编码列表。查询菜单或按钮时使用编码，判断 API 时使用 ID。两种表示都来自同一份授权计算。

| 源码 | 数据如何受到保护 |
| --- | --- |
| [RoleHierarchy 构造器](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/RoleHierarchy.java#L17) | `toUnmodifiableMap` 按角色 ID 建立只读索引 |
| [effectivePermissions](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/RoleHierarchy.java#L46) | `toUnmodifiableSet` 收集各角色的有效权限并去重 |
| [restore](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/persistence/adapter/R2dbcApiRepositoryAdapter.java#L30) | `Set.copyOf` 根据分组结果生成不可修改的权限集合 |
| [User.Grants](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L74) | `record` 固定各字段的引用。角色名和权限编码由 `Stream.toList()` 收集为不可修改的列表 |

`record` 本身不会让嵌套集合自动变成只读集合，集合内容的保护来自构造数据时使用的操作。[effectiveRoles](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/RoleHierarchy.java#L23) 在方法内部仍然用队列遍历继承关系，用集合记录访问过的角色，最后返回 `Set.copyOf(active)`。调用方看不到这些临时变量的变化。

## 高阶函数与闭包

Java 可以通过函数式接口把一段行为保存在变量里、传给方法，或者作为结果返回。接收函数或返回函数的函数称为**高阶函数**。

### 方法引用作为参数

[AuthRoutes.java · 第 26–33 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/AuthRoutes.java#L26-L33)

```java
  RouterFunction<ServerResponse> authRouter(PermissionCheckHandler handler) {
    return RouterFunctions.route()
        .GET(ME, handler::getIdentityCurrentUser)
        .GET(PERMISSION, handler::checkIdentityPermission)
        .GET(APIS, handler::listApiAuthorities)
        .GET(API, handler::getApiAuthority)
        .build();
  }
```

注册路由时，`handler::getApiAuthority` 把某个 Handler 实例的处理方法交给 `GET`。请求匹配后，框架才用本次请求调用这个方法。路由负责选择行为，Handler 负责处理请求。

### 闭包保留调用时的数据

[PermissionCheckHandler.java · 第 44–49 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/PermissionCheckHandler.java#L44-L49)

```java
  public Mono<ServerResponse> getApiAuthority(ServerRequest request) {
    String operationId = identifier(request, "operationId", 128, "接口");
    return useCase.getApiAuthority(operationId)
        .map(allowed -> AuthApiMapper.toVO(operationId, allowed))
        .flatMap(this::ok);
  }
```

`map` 接收一个转换函数。这个 Lambda 只有一个形参 `allowed`，函数体却使用了两个值。

- `allowed` 由用例的 `Mono<Boolean>` 发出。
- `operationId` 来自外层方法的局部变量，创建 Lambda 时就已经确定。

函数和它捕获的外部变量共同构成**闭包**。即使鉴权稍后才完成，转换函数仍然能把 `true` 与最初请求的 `listUsers` 放进同一个响应对象。

## 函数组合

函数组合把前一步的结果作为下一步的输入。RBAC2 中，角色继承、权限收集和菜单依赖检查各自有独立的函数，组合顺序决定了最终授权范围。

### 从直接角色计算有效权限

[RoleHierarchy.java · 第 46–53 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/RoleHierarchy.java#L46-L53)

```java
  public Set<Long> effectivePermissions(Set<Long> directRoleIds, PermissionCatalog catalog) {
    return directRoleIds.stream()
        .map(roleId -> effectiveRoles(Set.of(roleId)))
        .map(this::permissionsOf)
        .map(catalog::filterActivePermissions)
        .flatMap(Collection::stream)
        .collect(Collectors.toUnmodifiableSet());
  }
```

这里使用 Java Stream 处理已加载到内存的角色和权限。沿用应用 1 的测试数据，用户直接持有角色 1，角色 1 继承角色 2。角色 2 拥有权限 1、2、3、4。

| 操作 | 输入如何变成输出 | 本例的中间结果 |
| --- | --- | --- |
| `map(roleId -> effectiveRoles(Set.of(roleId)))` | 将每个直接角色展开为自己的有效角色集合 | 角色 1 展开为 `{1, 2}` |
| `map(this::permissionsOf)` | 将每组角色转换为该组拥有的权限 ID 集合 | `{1, 2, 3, 4}` |
| `map(catalog::filterActivePermissions)` | 在组内检查应用、启用状态和菜单依赖 | 权限 4 属于其他应用。权限 3 所需的菜单 2 在组内，保留 `{1, 2, 3}` |
| `flatMap(Collection::stream)` | 把已经校验过的各组权限展开为单个权限 ID | 后续操作逐个接收权限 ID |
| `collect(Collectors.toUnmodifiableSet())` | 合并并去重 | 最终得到 `{1, 2, 3}` |

### 过滤和合并的先后顺序

[PermissionCatalog.java · 第 29–34 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/PermissionCatalog.java#L29-L34)

```java
  public Set<Long> filterActivePermissions(Set<Long> ids) {
    return ids.stream()
        .filter(this::isActive)
        .filter(id -> satisfiesMenuRequirement(id, ids))
        .collect(Collectors.toUnmodifiableSet());
  }
```

第一个 `filter` 检查[所属应用和启用状态](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/Permission.java#L8)。第二个 `filter` 捕获当前组的 `ids`，要求有上级菜单的按钮在本组内找到[对应的启用菜单](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/PermissionCatalog.java#L37)。因此，完成菜单检查之前必须保留每个直接角色的继承范围。

[menuDependency](../../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L98) 使用另一组测试数据验证这个顺序。角色 1 有菜单 21，角色 2 有依赖菜单 21 的按钮 22，角色 3 同时继承角色 1 和角色 2。

[AccessBusinessTest.java · 第 107–108 行](../../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L107-L108)

```java
    assertThat(roles.effectivePermissions(Set.of(3L), catalog)).containsExactlyInAnyOrder(21L, 22L);
    assertThat(roles.effectivePermissions(Set.of(1L, 2L), catalog)).containsExactly(21L);
```

直接分配角色 3 时，菜单和按钮都在角色 3 的继承范围内，最终得到 `{21, 22}`。分别分配角色 1、2 时，角色 2 单独检查会因缺少菜单而失去按钮，最终只剩 `{21}`。如果把 `flatMap` 提到菜单检查之前，两种分配方式就会产生相同的结果，导致跨角色拼接授权。

## 柯里化与部分应用

判断用户能否访问某个接口，需要两份输入。一份是本次查询已经算好的授权快照 `Grants`，另一份是仓储逐个发出的 `Api`。同一次查询中，授权快照固定，待判断的接口不断变化。

### 将两个输入分两次传入

**柯里化**把一个接收多个参数的函数转换成一系列每次只接收一个参数的函数。这里的访问判断可以写成 `(Grants, Api) → boolean`，柯里化后写成 `Grants → (Api → boolean)`。

[User.java · 第 17–19 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L17-L19)

```java
  /** 先绑定本次查询的授权快照，再逐个判断接口是否可访问。 */
  private static final Function<Grants, Predicate<Api>> CAN_ACCESS =
      grants -> api -> api.allows(grants.applicationId(), grants.permissionIds());
```

从外到内读 `Function<Grants, Predicate<Api>>`。外层函数接收 `Grants`，返回一个 `Predicate<Api>`。内层函数接收 `Api`，调用它的 `allows` 方法，返回布尔值。两层 Lambda 分别对应这两次传参。

### 固定授权快照，得到筛选函数

[User.java · 第 66–71 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L66-L71)

```java
  public Flux<String> allowedOperations(Grants grants) {
    return dependencies.apis().findByApplicationId(grants.applicationId())
        .filter(CAN_ACCESS.apply(grants))
        .map(Api::operationId)
        .distinct();
  }
```

`CAN_ACCESS.apply(grants)` 固定了第一个参数。这一步称为**部分应用**，也叫偏应用。它的结果是一个供 `filter` 使用的判断函数。

| 执行时机 | 已经提供的输入 | 结果 |
| --- | --- | --- |
| 组装筛选操作 | 当前应用 1、有效权限 `{1, 2, 3}` | 得到 `Predicate<Api>`，此时还没有判断任何接口 |
| `listUsers` 到达 | 同一授权快照和关联权限为 `{3, 5}` 的接口 | 判断函数返回 `true`，`map` 取得标识 `listUsers` |
| `editUser` 到达 | 同一授权快照和关联权限为 `{5}` 的接口 | 判断函数返回 `false`，该接口不会传给 `map` |

这里按清单查询说明各项数据的处理方式，仓储无需保证接口到达的顺序。`distinct` 对通过筛选的接口标识去重。

这段代码中，**柯里化**描述函数的参数结构，**部分应用**描述固定第一个参数的动作，**闭包**解释得到的判断函数怎样保留 `grants`。静态字段 `CAN_ACCESS` 保存通用规则，每次应用该规则时才会绑定本次查询的授权快照。

## 响应式数据流

Reactor 用 `Mono<T>` 表示至多发出一个值的结果，用 `Flux<T>` 表示可以逐项发出多个值的数据流。两者都可以正常结束或通过错误信号结束。函数式设计在这里体现为把转换、查询和判断交给不同的操作符，让它们在数据到达时依次执行。

### 用 map 和 flatMap 连接取数与计算

[User.java · 第 45–51 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/domain/model/User.java#L45-L51)

```java
  public Mono<Grants> grants(String applicationCode) {
    return dependencies.roles().findAll()
        .collectList()
        .map(RoleHierarchy::new)
        .flatMap(roles -> dependencies.permissions().load(applicationCode)
            .map(catalog -> calculateGrants(roles, catalog)));
  }
```

| 操作 | 输出类型 | 选择这个操作的原因 |
| --- | --- | --- |
| `findAll()` | `Flux<Role>` | [角色仓储](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/persistence/adapter/R2dbcRoleRepositoryAdapter.java#L26) 依次读取继承边、权限关联和角色，逐个还原领域对象 |
| `collectList()` | `Mono<List<Role>>` | 构造完整层级需要等角色流结束 |
| `map(RoleHierarchy::new)` | `Mono<RoleHierarchy>` | 构造器直接把一个角色列表转换为一个层级对象 |
| 内层 `map` | `Mono<Grants>` | 权限目录到达时，`calculateGrants` 用它和闭包捕获的 `roles` 算出授权结果 |
| 外层 `flatMap` | `Mono<Grants>` | [加载权限目录](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/persistence/gateway/R2dbcPermissionCatalogGateway.java#L22) 并完成转换的函数已经返回 `Mono<Grants>`，需要将它接入当前查询 |

`map` 适合直接返回一个值的转换函数。如果在外层也使用 `map`，转换函数返回的 `Mono<Grants>` 会被当成普通值，得到 `Mono<Mono<Grants>>`。这里用 `flatMap` 接续内部查询，调用方可以直接处理最终的 `Grants`。

从一份授权结果转到多个接口标识时，[Catalog](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/PermissionCheckCatalogService.java#L44) 使用 `flatMapMany`，把 `Mono<CurrentAuthorization>` 接到 `Flux<String>`。前面处理角色的 `Stream.flatMap` 则是在内存中展开多组集合。

### 同一条筛选规则，两种结果

[FullPowerPermissionCheckApplicationService.java · 第 30–40 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerPermissionCheckApplicationService.java#L30-L40)

```java
  /** 一次返回有序列表，无授权时返回空列表。 */
  @Override
  public Mono<List<String>> listApiAuthorities() {
    return catalog.allowedOperations().collectSortedList();
  }

  /** 只要存在同名且可访问的接口即通过。 */
  @Override
  public Mono<Boolean> getApiAuthority(String operationId) {
    return catalog.allowedOperations().any(operationId::equals);
  }
```

`collectSortedList` 等流正常结束后排序，一次发出完整列表。`any` 逐个匹配目标标识，第一次匹配就可以结束。没有任何可调用接口时，清单查询发出空列表，单项查询发出 `false`。两者都有结果值。

这两个用例共享筛选逻辑，各自处理独立的请求。[MVC FullPower 的单项查询](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/auth/PermissionCheckCatalogService.java#L77) 按应用 ID 和接口标识直接找出目标接口。WebFlux 的 [API 仓储](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/persistence/adapter/R2dbcApiRepositoryAdapter.java#L23) 会先汇总本应用的接口权限关联，再读取接口。因此 `any` 可以提前结束流中的匹配，不能据此推断数据库只读取了一条记录。

## 惰性求值与订阅

构造响应式查询时，程序可以先描述需要执行的工作，等订阅时再执行。项目利用这个特性，将每次都要完成的会话认证和仅在缓存未命中时执行的授权查询分开。

### 会话认证与身份传递

[SessionAuthenticationFilter.java · 第 34–37 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/api/auth/SessionAuthenticationFilter.java#L34-L37)

```java
    return Mono.defer(() -> sessions.authenticate(requireToken(request)))
        .map(session -> new CurrentIdentity(session.userId(), session.applicationCode()))
        .flatMap(identity -> chain.filter(exchange)
            .contextWrite(context -> context.put(CurrentIdentity.class, identity)));
```

`Mono.defer` 把令牌提取与 [会话认证](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/service/fullpower/application/auth/FullPowerSessionApplicationService.java#L19) 推迟到订阅时执行。认证成功后，`map` 将结果转换成可信身份，`contextWrite` 把它写入本次订阅的 Reactor Context。[身份网关](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/security/ReactiveIdentityGateway.java#L15) 通过 `deferContextual` 读取身份，后续处理即便切换线程也不依赖线程变量。

推迟执行并不会让查询变成纯函数。会话可能在两次订阅之间过期，相同令牌的认证结果也可能随之改变。

### 独立查询的组合与缓存加载

[AuthorizationCache.read](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/cache/AuthorizationCache.java#L38) 先取得原查询的 `Mono`，再根据身份、应用、授权版本、方法名和实参构造缓存键。全局版本与用户版本相互独立，可以用 `Mono.zip` 在两项结果都就绪后生成键。

[AuthorizationCache.java · 第 51–56 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/cache/AuthorizationCache.java#L51-L56)

```java
  private Mono<String> cacheKey(CurrentIdentity identity, String suffix) {
    Mono<String> globalVersion = version("all");
    Mono<String> userVersion = version("user:" + identity.userId());
    return Mono.zip(globalVersion, userVersion, (global, user) ->
        identity.userId() + ":" + identity.applicationCode() + ":" + global + ":" + user + ":" + suffix);
  }
```

同一数据库事务连接上的角色和权限查询采用顺序组合。这里的两个版本号分别来自 Redis，彼此无需等待对方的值。

[AuthorizationCache.java · 第 65–74 行](../../../rbac2-WebFlux/src/main/java/com/rbac2/webflux/infrastructure/cache/AuthorizationCache.java#L65-L74)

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

`loadOnMiss` 把执行查询的行为封装成一个 `Supplier`，交由 Spring Cache 决定是否调用。

- **命中缓存**时，直接解码缓存结果，跳过授权重算。会话认证已经完成。
- **未命中**时，加载器调用 `toFuture()` 触发原查询的内部订阅。`contextWrite(context)` 将身份传入这次订阅，`Mono.fromFuture` 把缓存返回的异步结果接回请求链。

会话已注销时，请求在认证阶段就会收到 HTTP 401。会话有效但指定接口不可调用时，查询正常完成，返回 HTTP 200 和 `allowed=false`。这两种情况分别对应错误信号和正常的布尔值。

## 测试验证

[HighFrequencyTest.apiDecision](../../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L149) 同时检查接口清单和单项结果。用户持有 `listUsers` 关联的权限 3，可以调用该接口。用户未持有 `editUser` 所需的权限 5，`readCourse` 属于其他应用，`missing` 没有登记。后三者均不出现在清单中。

[HighFrequencyTest.java · 第 147–157 行](../../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L147-L157)

```java
  @Test
  @DisplayName("BE-R2-03 命中任一关联权限即可调用，列表排除其他应用")
  void apiDecision() {
    get("/auth/api-permissions").expectStatus().isOk().expectBody()
        .jsonPath("$.operationIds.length()").isEqualTo(1)
        .jsonPath("$.operationIds[0]").isEqualTo("listUsers");
    allowed("/auth/api-permissions/listUsers", true);
    allowed("/auth/api-permissions/editUser", false);
    allowed("/auth/api-permissions/readCourse", false);
    allowed("/auth/api-permissions/missing", false);
  }
```

| 验证内容 | 测试源码 | 预期结果 |
| --- | --- | --- |
| 函数组合顺序 | [menuDependency](../../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L98) | 同一直接角色可继承菜单和按钮，两个独立的直接角色不能拼接授权 |
| 接口规则与结果聚合 | [apiDecision](../../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/AccessBusinessTest.java#L113) | `StepVerifier` 验证清单排序、单项允许与拒绝，以及无关联权限和未登记接口的处理 |
| 会话认证先于缓存 | [revokedSession](../../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L115) | 成功查询后注销会话，再次查询返回 401 |
| 授权版本变化 | [reactiveCache](../../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L171) | 同版本复用已缓存的值，切换版本后按新权限重新计算 |

`AccessBusinessTest` 用仓储替身验证业务规则。[HighFrequencyTest](../../../rbac2-WebFlux/src/test/java/com/rbac2/webflux/HighFrequencyTest.java#L44) 使用 WebTestClient、H2 R2DBC、内存缓存和 Redis 替身验证请求流程。两组测试都不依赖线上集群。使用 JDK 21 和 Maven，在仓库根目录运行以下命令即可复现。

```shell
mvn -f rbac2-WebFlux/pom.xml "-Dtest=AccessBusinessTest,HighFrequencyTest" test
```

相关需求见 [CHK-01 至 CHK-04](../../01-requirements/需求规格说明书.md#L266)，对应测试见 [BE-R2-02 与 BE-R2-03](../../test/backend-test-cases.md#L144)。
