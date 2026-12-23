# RBAC2 权限管理系统

[需求说明（通俗版）](docs/01-requirements/需求说明（通俗版）.md) · [用例清单](docs/01-requirements/RBAC2用例文档.md) · [双工程 OpenAPI](docs/03-api/RBAC2-双工程.openapi.yaml) · [设计图](docs/04-design/) · [数据库设计](docs/database-design.md) · [七节点 Docker Swarm 部署](deploy/README.md)

## 工程目录

| 工程 | 默认端口 | 职责 |
| --- | --- | --- |
| [rbac2-MVC](rbac2-MVC/README.md) | 8080 | 权限管理、登录和退出、统一身份查询与鉴权。可切换 Structured、DDD、FullPower 三套实现。 |
| [rbac2-WebFlux](rbac2-WebFlux/README.md) | 8081 | 使用 FullPower 和 R2DBC 提供四个高频身份查询与鉴权接口。 |
| [frontend](frontend/README.md) | 5173 | Vue 权限管理前端，默认连接 MVC，可将四个高频查询转发到 WebFlux。 |

两个后端独立构建，共用 MySQL 和 Redis。MVC 负责数据库迁移和 MongoDB 操作日志。首次部署空库时显式开启管理员初始化。连接参数、密钥配置和启动命令见各工程 README。

## Docker Swarm 部署

[七节点部署指南](deploy/README.md)采用 1 台 Manager 和 6 台 Worker，共 10 个单副本服务。Node1 运行 MySQL 和 Redis，Node2 至 Node5 分别运行 Structured、DDD、WebFlux 和 FullPower。MongoDB 与 WebFlux 同在 Node4。Node5 的权限前端通过 `8088`、`8089`、`8090`、`8091` 分别提供 Structured、DDD、FullPower 和 FullPower + WebFlux 入口。Node6 运行课程前后端，入口为 `8089`。

## 构建与测试

使用 Java 21 和 Maven，在仓库根目录分别执行以下命令。

```shell
mvn -f rbac2-MVC/pom.xml clean verify
mvn -f rbac2-WebFlux/pom.xml clean verify
```

两个工程的自动化测试正在逐功能重建。当前覆盖情况见[后端测试用例设计](docs/test/backend-test-cases.md)中的需求追踪矩阵。

## 旧版演示系统

以下入口和账号对应历史演示环境，本地 RBAC2 的管理员由 MVC 初始化。

- [权限管理系统](http://113.44.137.160:8088/)
- [课程管理系统](http://120.46.76.13:8089/)

| 账号 | 密码 | 角色 | 登录入口 |
| --- | --- | --- | --- |
| `admin` | `admin123+` | 权限系统总管理员 | 权限管理系统 |
| `SG000001` | `teacher123+` | 课程管理员 | 课程管理系统教师入口 |
| `SG000011` | `teacher123+` | 教学组长 | 课程管理系统教师入口 |
| `SG000019` | `teacher123+` | 任课教师 | 课程管理系统教师入口 |
| `SG000191` | `student123+` | 学生 | 课程管理系统学生入口 |
