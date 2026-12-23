# RBAC2 项目解读指南

这份指南按 `rbac2-MVC` 的业务模块组织。先看 [共享基础能力](共享基础能力.md)，了解请求如何经过认证、鉴权和 Controller 到达 UseCase。再选一个模块，按需求、用例、Structured、Ddd、FullPower 的顺序读。

## 模块导航

每个模块有一份解读、一份领域模型类图，每个用例有一份顺序图。下表最后一列可以直接打开一个有代表性的顺序图。

| 模块 | 用例数 | 阅读时关注的问题 | 顺序图示例 |
| --- | ---: | --- | --- |
| [user · 用户管理](user/README.md) | 11 | 编辑用户时谁检查部门范围，谁生成密码摘要？ | [updateUser](user/sequence/04-updateUser.drawio) |
| [department · 部门组织](department/README.md) | 5 | 调整上级怎样避免形成环？ | [updateDepartment](department/sequence/04-updateDepartment.drawio) |
| [role · 角色与角色继承](role/README.md) | 7 | 同一权限从两条路径获得时展示几次？ | [getRoleAuthorization](role/sequence/06-getRoleAuthorization.drawio) |
| [constraint · 授权约束](constraint/README.md) | 6 | 为什么持有人总数可以大于可见名单的人数？ | [getConstraint](constraint/sequence/03-getConstraint.drawio) |
| [permission · 菜单与按钮权限](permission/README.md) | 6 | 所属菜单变化后，谁重新检查角色授权？ | [updatePermission](permission/sequence/04-updatePermission.drawio) |
| [api · 应用 API](api/README.md) | 5 | 如何判断两个接口重复？ | [createApi](api/sequence/03-createApi.drawio) |
| [app · 接入应用](app/README.md) | 6 | 再次提交相同状态还会检查约束吗？ | [changeApplicationStatus](app/sequence/05-changeApplicationStatus.drawio) |
| [auth · 登录、鉴权与身份目录](auth/README.md) | 10 | 登录、校验会话、检查接口权限分别做什么？ | [login](auth/sequence/01-login.drawio) |
| [audit · 操作日志](audit/README.md) | 2 | 操作人改名或删除后，历史记录显示什么？ | [listAuditLogs](audit/sequence/02-listAuditLogs.drawio) |

共 58 个用例方法，57 个有 HTTP 路由。`auth.authenticate()` 由 [会话拦截器](../../rbac2-MVC/src/main/java/com/rbac2/unified/infrastructure/security/SessionAuthentication.java) 调用。`auth` 的 10 个方法分属会话、权限检查和身份目录三组服务。

## 怎么横向对照

用 Draw.io 打开同一份顺序图，通过右上角的实现名称或底部页签切换三套实现。顺序图从 MVC 的 Service 入口开始，展示主要调用和关键分支。类图对照 Ddd 与 FullPower，Structured 直接操作持久化实体。`auth` 按三组服务分别读图。

| 阅读顺序 | 先找哪个方法 | 接着看什么 |
| --- | --- | --- |
| Structured | UseCase 对应的 Service 方法 | 检查条件、JPA 查询、辅助类和写入顺序。复杂授权还要看 `StructuredGrants` 和 `StructuredConstraints`。 |
| Ddd | ApplicationService 的同名方法 | 谁加载数据，哪个领域对象做判断，谁在事务内保存。 |
| FullPower | ApplicationService 的同名方法 | 跟进 Catalog 和 `attach()`，找出谁通过 Dependencies 查询、校验和写入。 |

### 用一次编辑用户串起来

1. 在 [user](user/README.md#编辑用户时的密码字段) 看编辑表单怎样提交密码。只调动部门时，前端省略 `password`，后端保留原密码摘要。
2. 对比 [三套调用顺序](user/sequence/04-updateUser.drawio)。调出和调入部门都要在管理范围内。Structured 在 Service 检查两端。Ddd 把部门树交给目标用户。FullPower 由管理者找到目标用户，目标用户调动并保存自己。
3. 再看同一张图里填写密码时的分支。Structured 在 Service 更新实体，Ddd 由应用服务把摘要交给用户聚合，FullPower 由目标用户调用自己的密码处理服务。
4. 继续看 [department](department/README.md)。调动后保留直接角色，下一次管理操作按新部门计算范围。
5. 在 [UserCases](../../rbac2-MVC/src/test/java/com/rbac2/unified/UserCases.java) 对照 `moveUser()`、`keepUserPassword()` 和 `updateUserPassword()`，再看 [departmentScope()](../../rbac2-MVC/src/test/java/com/rbac2/unified/SecurityCases.java) 怎样验证越界操作被拒绝。

### 怎样核对一个结论

- 先查 [需求说明（通俗版）](../01-requirements/需求说明（通俗版）.md)、[用例文档](../01-requirements/RBAC2用例文档.md) 和 [后端测试用例设计](../test/backend-test-cases.md)。各模块开头摘录需求原文，方法下的需求是该用例的简述。
- 用 [OpenAPI](../03-api/RBAC2-双工程.openapi.yaml) 核对请求路径。方法的输入、输出采用 MVC 共享 UseCase 的 Java 类型，HTTP 边界由 Controller 与 Mapper 转换。
- 跟着每个方法的“查看实现”核对源码。看 [MVC 测试基类](../../rbac2-MVC/src/test/java/com/rbac2/unified/MvcContract.java) 了解如何构造请求。用例清单中的测试链接打开对应测试文件，按链接上的方法名查找场景。三个测试类 [StructuredTest](../../rbac2-MVC/src/test/java/com/rbac2/unified/StructuredTest.java)、[DddTest](../../rbac2-MVC/src/test/java/com/rbac2/unified/DddTest.java)、[FullPowerTest](../../rbac2-MVC/src/test/java/com/rbac2/unified/FullPowerTest.java) 复用同一组场景。
