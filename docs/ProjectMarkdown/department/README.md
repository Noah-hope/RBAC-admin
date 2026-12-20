# department 模块的三套实现

[领域模型类图 · DDD 与 FullPower](department-domain.drawio)　·　[5 个用例的顺序图](sequence/)　·　[需求原文](../../01-requirements/需求文档.md#部门组织)　·　[用例原文](../../01-requirements/RBAC2用例文档.md#L38)　·　[共享用例测试](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/department/DepartmentUseCaseContract.java)

三套实现共用 [DepartmentController](../../../rbac2-MVC/src/main/java/com/rbac2/unified/api/department/DepartmentController.java) 和 [DepartmentUseCase](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/port/department/DepartmentUseCase.java)。MVC 通过 `app.backend-strategy` 选择实现。对照时可以先看三个问题，**谁获取上下级关系、谁判断能否移动、谁保存部门？**

## 先看一次部门移动

打开 [04 updateDepartment](sequence/04-updateDepartment.drawio)，点击右上角的实现名称或底部页签。假设原来的上下级关系是「大学 → 学院 → 系 → 教研室」，现在要把学院移到教研室下面。沿新上级向上查，会经过「教研室 → 系 → 学院」。再次遇到待移动的学院，说明移动会形成环，三套实现都会拒绝这次修改。

| 实现 | 谁获取上下级关系 | 谁判断能否移动 | 校验通过后谁保存 |
| --- | --- | --- | --- |
| Structured | Service 从新上级开始，逐级调用 `requireDepartment()` | [requireValidMove()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L79) 在回溯中比较部门 ID | Service 修改 `DepartmentEntity`，调用 JPA 仓储保存 |
| Ddd | [parentChanged()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java#L43) 判断上级有变，应用服务才调用 [loadTree()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L69) | `Department.moveUnder()` 调用 [DepartmentTree.ensureCanMove()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/DepartmentTree.java#L75)，由 `covers()` 在内存中回溯 | 应用服务调用 `departmentRepository.save(department)` |
| FullPower | [Catalog.load()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/DepartmentCatalogService.java#L27) 装配目标部门，[Department.update()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L71) 判断上级变化后自行加载部门树 | 部门内部调用 `moveUnder()`，再交给 [DepartmentTree.ensureCanMove()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/DepartmentTree.java#L64) | 部门调用自身的 `save()`，把改名和上级变更一起写回 |

如果只改名称，三套实现都跳过移动校验。Ddd 和 FullPower 也会跳过整棵部门树的加载。可对照 [上级变化判断](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/ddd/domain/model/DepartmentTest.java#L65) 和 [仅改名时的仓储调用](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/fullpower/application/department/DepartmentCatalogServiceTest.java#L32)。

## 对照领域模型

打开 [department-domain.drawio](department-domain.drawio)，从中间的应用服务沿着实线找仓储和 Gateway。右侧 `Department` 的 `parent` 自关联对应 `parentId`，只有根部门没有上级。

- **Structured** 的 [StructuredDepartmentService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L22) 直接使用 `DepartmentJpaRepository` 和 `UserJpaRepository`，负责判断业务规则和操作实体。这套实现没有独立的部门聚合，5 份顺序图都保留了它的调用过程。
- **Ddd** 的 [应用服务](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L22) 持有领域仓储和 `DepartmentUsageGateway`。它把部门树、是否有直属用户等信息交给 [Department](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java)，再按领域判断的结果保存或删除。
- **FullPower** 的 [应用服务](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L18) 只注入 [DepartmentCatalogService](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/DepartmentCatalogService.java#L17)。Catalog 通过 `attach()` 把 [DepartmentDependencies](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/collaboration/DepartmentDependencies.java) 装配到部门上。此后 [Department](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java) 可以自己读取关联数据、执行校验并发起写入。

两套领域仓储分别由 [Ddd 适配器](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/ddd/JpaDepartmentRepositoryAdapter.java) 和 [FullPower 适配器](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/adapter/fullpower/JpaDepartmentRepositoryAdapter.java) 实现。两者共用 [JpaDepartmentUsageGateway](../../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/persistence/gateway/shared/JpaDepartmentUsageGateway.java)，只查询是否有直属用户。

## 5 个用例逐项对照

第一列打开同一用例的三页顺序图，中间三列跳到各自的 Service 方法，最后一列跳到三套实现共用的测试。

| 顺序图 | Structured | Ddd | FullPower | 相关测试 |
| --- | --- | --- | --- | --- |
| [01 listDepartments](sequence/01-listDepartments.drawio)<br>查询全部部门 | [读取实体并平铺返回](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L28) | [读取领域对象并平铺返回](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L29) | [Catalog 查询并逐项转换](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L24) | [完整部门树](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/department/DepartmentUseCaseContract.java#L65) |
| [02 createDepartment](sequence/02-createDepartment.drawio)<br>新增部门 | [查上级，设置实体属性并保存](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L34) | [工厂通过部门树校验上级](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L36) | [新部门在保存前查上级](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L31) | [上级不存在](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/department/DepartmentUseCaseContract.java#L114) |
| [03 getDepartment](sequence/03-getDepartment.drawio)<br>查询详情 | [按 ID 加载实体](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L46) | [按 ID 加载聚合](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L43) | [Catalog 加载、装配并转换](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L37) | [部门不存在](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/department/DepartmentUseCaseContract.java#L111) |
| [04 updateDepartment](sequence/04-updateDepartment.drawio)<br>改名与调整上级 | [Service 逐级回溯](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L52) | [应用服务按需构建部门树](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L50) | [部门自行加载树并保存](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L44) | [禁止成环](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/department/DepartmentUseCaseContract.java#L73) |
| [05 deleteDepartment](sequence/05-deleteDepartment.drawio)<br>删除部门 | [Service 分步检查并删除](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/structured/department/StructuredDepartmentService.java#L64) | [部门判断，应用服务删除](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/application/department/DddDepartmentApplicationService.java#L62) | [部门获取数据并删除自身](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/application/department/FullPowerDepartmentApplicationService.java#L52) | [禁止删除的三种情况](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/department/DepartmentUseCaseContract.java#L87) |

### 再看两处容易混淆的区别

1. **新增时怎样确认上级存在？** Structured 直接按 ID 查询上级。Ddd 先加载完整部门树，再由 [Department.create()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/ddd/domain/model/Department.java#L24) 在树中核对。FullPower 的 [create()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L34) 先拒绝空上级，装配依赖后由 [save()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L80) 仅在新增时按 ID 查上级。[领域测试](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/fullpower/domain/model/DepartmentTest.java#L96) 验证上级不存在时不会写入。
2. **删除时先查什么？** Structured 依次判断根部门、下级部门和所属用户，前一项不通过就停止。Ddd 和 FullPower 先准备部门树并查询 `hasUsers()`，再由 `requireDeletable()` 判断能否删除。前者由应用服务准备数据，后者由 [Department.delete()](../../../rbac2-MVC/src/main/java/com/rbac2/unified/service/fullpower/domain/model/Department.java#L89) 自己准备。即使只剩停用账号，部门也[不能删除](../../../rbac2-MVC/src/test/java/com/rbac2/unified/service/port/department/DepartmentUseCaseContract.java#L87)。

## 图的范围与维护

顺序图从 Service 入口开始，省略 HTTP 处理、仓储内部 SQL 和部分字段访问。编号实线是同步调用，红色虚线从抛出异常的对象直接返回调用者，该路径到此结束。图中的“部门树结构异常”概括了构造部门树时的标识、根节点及连通性检查。`«MetaClass»` 表示静态方法所属的类，`saved: Department` 表示仓储返回的部门对象。

类图只列出本模块用到的成员。操作省略参数，重载合并展示，静态方法带下划线。完整签名以 Java 源码为准。

在仓库根目录运行 `python -B docs/ProjectMarkdown/department/source/build.py`，可校验源码引用、图形布局与文档链接，重新生成 6 个 Draw.io 文件。脚本仅依赖 Python 3 标准库。修改图时请同步更新 [类图定义](source/domain.py) 或 [Structured](source/structured.txt)、[Ddd](source/ddd.txt)、[FullPower](source/fullpower.txt) 的调用记录。重新生成会覆盖 Draw.io 中的手工修改。
