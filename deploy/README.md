# Docker Swarm 部署与后端切换

使用 `stack.yml` 部署 MySQL、两个 RBAC1 后端服务和管理前端。两个后端使用同一个 `rbac1-unified` 镜像，分别启用 `structured` 和 `ddd` Profile。两者共用 `rbac1` 数据库、JWT 密钥和 `sys_session` 会话表。

## 服务与节点分工

| 服务名 | 调度约束（节点） | 端口与网络 | 宿主机挂载目录 |
| --- | --- | --- | --- |
| `rbac_mysql` | `rbac.role=database`（`Course-Node1`） | 内部 `3306`（`rbac-net`） | `/root/rbac/mysql/data` → `/var/lib/mysql` |
| `rbac_structured` | `rbac.role=structured`（`Course-Node2`） | 内部 `8080`（`rbac-net`） | `/root/rbac/logs/structured` → `/app/logs` |
| `rbac_ddd` | `rbac.role=ddd`（`Course-Node3`） | 内部 `8080`（`rbac-net`） | `/root/rbac/logs/ddd` → `/app/logs` |
| `rbac_frontend` | `rbac.role=frontend`（`Course-Node4`） | 公网 `8088 -> 80`（`rbac-net`） | — |

## 发布与更新 Stack

在具备 Maven、Java 21 和 Docker 的构建机上，从仓库根目录打包并发布镜像。课程的 CloneFactory 仍需提前安装到 Maven 本地仓库。

```bash
mvn -f rbac1-unified/pom.xml clean verify
docker build -t swr.cn-north-4.myhuaweicloud.com/javaee-adgn/rbac1-unified:1.0.0 rbac1-unified
docker push swr.cn-north-4.myhuaweicloud.com/javaee-adgn/rbac1-unified:1.0.0
```

在管理节点 `Course-Manager` 的 `/root/rbac` 目录执行以下命令。节点标签、挂载目录和 `rbac-net` 沿用上表及原有环境。两个日志目录需允许容器用户 `10001:10001` 写入。

首次使用空库部署时，先将 `ddd` 和 `frontend` 的副本数设为 0。结构化后端完成迁移并创建总管理员后，将它们恢复为 1 并重新部署。

```bash
docker stack config -c deploy/stack.yml > /dev/null
docker stack deploy --with-registry-auth -c deploy/stack.yml rbac
```

## 数据库与密钥

- MySQL 镜像在空数据目录初始化 `rbac1` 库和 `rbac1_app` 用户。MySQL 与两个后端读取同一份应用数据库密码 Secret，MySQL 另有独立的 root 密码 Secret。
- 两个 Profile 通过 `RBAC1_DB_URL` 和 `RBAC1_DB_USERNAME` 连接 MySQL。启动时 Flyway 执行镜像内的 V1、V2 迁移，Hibernate 校验表结构。升级已有环境时使用原 MySQL 数据目录和 `flyway_schema_history`。[迁移脚本](../rbac1-unified/src/main/resources/db/migration)
- Stack 引用现有 Swarm Secret `rbac_db_password_v1`、`rbac_mysql_root_password_v1`、`rbac_admin_password_v1`、`rbac_jwt_private_v1` 和 `rbac_jwt_public_v1`。首次部署需创建这些 Secret。[Stack 配置](stack.yml)
- 已接入的课程应用、角色码和账号关联随原数据保留。新库按课程接入说明配置应用和角色码。[课程系统统一身份接入](../rbac1-unified/README.md#课程系统统一身份接入)

## 结构化与面向对象（DDD）后端一键切换

在 `Course-Manager` 执行切换脚本（已在 `/root/rbac/switch.sh` 建立快捷软链接）：

```bash
# 查看当前生效后端与服务副本状态
/root/rbac/deploy/switch-backend.sh status

# 切换到面向对象（DDD）后端
/root/rbac/deploy/switch-backend.sh ddd

# 切回结构化后端
/root/rbac/deploy/switch-backend.sh structured
```

两种 Profile 都常驻运行并共享会话。切换脚本更新前端网关上游 `RBAC_API_UPSTREAM`，现有登录仍可继续使用。需要同步切换课程系统的内部鉴权地址 `APP_IDENTITY_BASE_URL` 时，在命令末尾追加 `--with-course`。[Logback 日志查看指南](../docs/04-development/Logback日志查看指南.md)
