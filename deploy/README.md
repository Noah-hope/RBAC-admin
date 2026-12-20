# RBAC2 三节点 Docker Swarm 部署与课程系统联调

适用于课程验收，使用老师 `course-project-mgt` 的单体版（参考提交 `64ef8e8`）。以 [env.example](env.example) 配置镜像和端口。所有示例在 Linux Bash 执行。只部署 RBAC2 时可略过课程镜像、课程 Stack 和师生联调。

| 节点示例 | 调度条件 | 服务 | 对外入口 |
| --- | --- | --- | --- |
| Course-Manager | `node.role == manager` | 两个 Nginx 前端、Swarm 管理 | 权限 `8088`，课程 `8089` |
| Course-Node1 | `rbac2=data` | MySQL 8.4、Redis、MongoDB | 无 |
| Course-Node2 | `rbac2=app` | MVC、WebFlux、课程单体后端 | 无 |

三台机器建议各从 2 核 4 GB 起步。数据节点预留磁盘空间，应用节点滚动更新时需能同时容纳新旧实例。单管理节点、单数据节点不具备高可用能力。节点故障后先恢复原数据和密钥，不能把数据标签直接移到空目录所在的机器。

## 1. 确认部署范围

| 发布顺序 | 文件 | 作用 |
| --- | --- | --- |
| 1 | [stack-infra.yml](stack-infra.yml) | `infra` 管理三个有状态服务和首次建库脚本 |
| 2 | [stack.yml](stack.yml) 与 [stack-bootstrap.yml](stack-bootstrap.yml) 叠加 | 首次空库启动 `rbac2_mvc`，创建管理员 |
| 3 | [stack.yml](stack.yml) | 正常运行 MVC、WebFlux 和权限前端，撤下初始化开关及凭据挂载 |
| 4 | [stack-course.yml](stack-course.yml) | `course-project` 启动老师的单体后端和前端 |

本方案保留老师的 `javaee-proxy` 网络、配置文件与镜像分离、健康检查、日志轮转和 Java 服务滚动更新。三个数据服务另用 `rbac2-data` 网络，各自绑定数据节点目录。两个应用共用 MySQL 实例，库和账号分开。Redis 的 DB 0 供 RBAC2 使用，DB 1 供课程系统使用，逻辑库共用密码。MongoDB 只存 RBAC2 操作日志。没有启用 Prometheus。

课程 Stack 已经替代老师原来的 `deploy/stack.yml`，同一环境只发布一份。沿用旧集群时，先用 `docker stack ls`、`docker service ls` 和 `docker node ls` 核对已有服务、端口、节点状态及数据。下面按全新环境写，旧版 RBAC1 数据目录不能直接挂到 RBAC2。

## 2. 准备三台服务器

三台 Linux 服务器安装并启动 Docker Engine，使用互通的私网 IP、同一 CPU 架构。Manager 需要 Bash、OpenSSL 和 Python 3。数据节点检查 [MongoDB CPU 要求](https://www.mongodb.com/docs/manual/administration/production-notes/)，x86_64 主机需支持 AVX。按 [Docker Swarm 网络要求](https://docs.docker.com/engine/swarm/swarm-tutorial/) 配置防火墙。

| 流量 | 允许范围 |
| --- | --- |
| TCP 2377 | 两个 Worker 到 Manager 私网地址 |
| TCP/UDP 7946、UDP 4789 | 三台服务器私网互通 |
| TCP 8088、8089 | 仅 Manager，限制到验收来源或 TLS 反向代理 |

前端使用 `mode: host`，只有管理节点监听这两个端口。不要向公网开放集群端口、数据库和后端端口。示例 HTTP 用于内网测试，公网访问请在入口配置 HTTPS。

**在 Manager 上创建集群。** 将示例地址换成 Manager 私网 IP，已有集群跳过初始化。

```bash
docker swarm init --advertise-addr 10.0.0.10
docker swarm join-token worker
```

在两台 Worker 分别执行上一条输出的 `docker swarm join` 命令。回到 Manager，按 `docker node ls` 的真实节点名或 ID 设置标签。确保 Manager 为 Active，每个标签只有一台 Worker。已存在的同名 Overlay 网络确认用途后复用。

```bash
docker node ls
docker node update --label-add rbac2=data Course-Node1
docker node update --label-add rbac2=app Course-Node2
docker network create --driver overlay javaee-proxy
docker network create --driver overlay rbac2-data
```

**只在数据节点**准备持久化目录。首次初始化要求三个目录为空，重启及升级保留原目录。

```bash
sudo mkdir -p /srv/rbac2/{mysql,redis,mongo}
```

## 3. 构建、推送镜像

构建机准备 JDK 21、Maven 3.9+、Node.js 24.15+、npm 和 Docker。按老师工程的要求准备 `cn.edu.xmu:clonefactory:0.0.2`，课程后端构建需要它。将两个仓库并排放置，以下从 `rbac-admin` 根目录执行。

```bash
cp deploy/env.example deploy/.env
# 编辑 deploy/.env，替换全部 registry.example.com 地址、命名空间与版本号
set -a
source deploy/.env
set +a
docker login registry.example.com
```

登录地址同样替换为实际仓库，例如华为云 SWR 的区域域名。镜像标签每次发布使用新版本。构建机和服务器 CPU 架构不同时，为目标架构构建镜像。

```bash
set -e
mvn -f rbac2-MVC/pom.xml clean verify
mvn -f rbac2-WebFlux/pom.xml clean verify
(cd frontend && npm ci && npm run build)

docker build -t "$MVC_IMAGE" rbac2-MVC
docker build -t "$WEBFLUX_IMAGE" rbac2-WebFlux
docker build -t "$FRONTEND_IMAGE" frontend
for image in "$MVC_IMAGE" "$WEBFLUX_IMAGE" "$FRONTEND_IMAGE"; do
  docker push "$image"
done
```

两个后端镜像使用 Java 21，以非 root 用户运行，只复制打包后的可执行 JAR。若使用镜像代理，可用 `--build-arg JAVA_IMAGE=...` 指向包含 BusyBox wget 和 grep 的同版 Alpine JRE。权限前端镜像使用已有 [Dockerfile](../frontend/Dockerfile)。

**课程单体镜像**按老师的 Dockerfile 构建。课程前端在构建时将身份地址设为 `/`，浏览器请求同源 `/auth/*`。不要把容器服务名写进浏览器配置。

```bash
(
  cd ../course-project-mgt/backend
  mvn clean package -Dmaven.test.skip=true
  docker build -t "$COURSE_BACKEND_IMAGE" .
)
(
  cd ../course-project-mgt/web
  npm ci
  VITE_API_BASE_URL=/api VITE_IDENTITY_BASE_URL=/ VITE_MOCK_ENABLED=false npm run build
  docker build -t "$COURSE_FRONTEND_IMAGE" .
)
docker push "$COURSE_BACKEND_IMAGE"
docker push "$COURSE_FRONTEND_IMAGE"
```

[course.conf](course.conf) 通过 Swarm Config 挂到课程 Nginx。`/api/login` 转发至课程后端 `/login`，`/auth/*` 保留完整路径转到 `rbac2-gateway`。课程后端运行时也通过该地址访问统一身份服务。权限前端的 [Nginx 模板](../frontend/nginx/default.conf.template) 把 `/auth/me`、单权限检查、API 权限列表及单项 API 检查交给 WebFlux，其余认证、目录和管理请求交给 MVC。

## 4. 在 Manager 准备配置和密钥

将本仓库的 `deploy/` 目录及编辑好的 `deploy/.env` 放到 Manager，例如 `/opt/rbac2/deploy/`。`.env` 已被 Git 忽略，单独复制。使用相同的 Docker 管理账号操作。每次打开新终端都要重新导出变量，[Swarm Stack](https://docs.docker.com/engine/swarm/stack-deploy/) 使用当前 Shell 环境。

```bash
cd /opt/rbac2/deploy
set -a
source ./.env
set +a
docker login registry.example.com

docker stack config -c stack-infra.yml >/dev/null
docker stack config -c stack.yml -c stack-bootstrap.yml >/dev/null
docker stack config -c stack.yml >/dev/null
docker stack config -c stack-course.yml >/dev/null
```

首次部署运行一次 [create-secrets.sh](create-secrets.sh)。按提示输入初始 `admin` 手机号和密码，使用独立的强密码。脚本在 Manager 生成数据库密码、Redis 凭据和三组独立的 32 字节 Base64 密钥，再导入 [Swarm Secrets](https://docs.docker.com/engine/swarm/secrets/)。

```bash
bash create-secrets.sh
docker secret ls
```

`$HOME/.config/rbac2/secrets/` 存有明文原件，包括初始账号信息。仅限管理账号读取，立即加密备份到集群之外，禁止放入仓库或镜像。脚本可继续同一批次中断的导入。恢复环境先还原原件，切勿为已有数据生成新密钥。丢失 AES 或 MAC 密钥会导致旧数据无法正确解密或验签。

MVC 与 WebFlux 使用 Spring `configtree:/run/secrets/` 读取同一份数据库密码、Redis URL 和 AES、MAC、JWT 密钥。仅 MVC 挂载 MongoDB 业务账号连接串。课程后端只挂载自己的数据库密码和共享 Redis 密码。

## 5. 首次发布

以下命令在 Manager 的 `deploy/` 下执行。保持 Stack 名为 `infra`、`rbac2`、`course-project`。等待每一步收敛并确认日志后再往下执行。`docker stack config` 只检查配置，不能保证镜像可拉取或数据库可连接。

### 5.1 启动数据服务

```bash
docker stack deploy --detach=false --with-registry-auth -c stack-infra.yml infra
docker stack services infra
docker stack ps infra --no-trunc
```

三个服务都应为 `1/1`，位于数据节点。首次使用空目录时 MySQL 创建 `rbac` 和 `rbac_app`，[init-course.sh](init-course.sh) 另外创建 `course_project` 和 `course_app`。[init-mongo.js](init-mongo.js) 创建 `rbac` 库的日志账号。已有数据目录不会重跑初始化文件。

### 5.2 仅空库首次启动 MVC

```bash
docker stack deploy --detach=false --with-registry-auth \
  -c stack.yml -c stack-bootstrap.yml rbac2
docker stack services rbac2
docker service logs --tail 80 rbac2_mvc
```

此时 MVC 为 `1/1`，前端和 WebFlux 都为 `0/0`。MVC 通过 Flyway 创建业务表和权限目录，仅当用户表为空时创建 `admin`。在**数据节点**确认下面的结果为 `1`。若启动失败，先排查日志，保留数据目录。

```bash
MYSQL_CID=$(docker ps -q --filter label=com.docker.swarm.service.name=infra_rbac2-mysql)
docker exec "$MYSQL_CID" sh -c 'MYSQL_PWD=$(cat /run/secrets/rbac2_db) mysql -u rbac_app -N rbac -e "SELECT COUNT(*) FROM sys_user"'
```

### 5.3 启动完整权限系统

回到 Manager。已有 RBAC2 数据且管理员已存在时，从这一步发布权限系统。

```bash
docker stack deploy --detach=false --with-registry-auth -c stack.yml rbac2
docker stack services rbac2
docker service inspect rbac2_mvc --format '{{json .Spec.TaskTemplate.ContainerSpec.Secrets}}'
python3 smoke.py
```

确认三个服务均为 `1/1`，MVC 不再挂载 `rbac2_admin_phone` 和 `rbac2_admin_password`。在 `http://管理节点地址:8088` 登录权限中心。脚本使用 `admin` 密码测试真实登录、四个高频接口、退出和旧令牌失效，不打印令牌。匿名 `GET /auth/me` 返回 401 是正常结果，两个 Java 镜像也用这一行为探测 HTTP 服务。前端 `/healthz` 仅确认 Nginx 可用。

### 5.4 发布老师的课程单体

```bash
docker stack deploy --detach=false --with-registry-auth -c stack-course.yml course-project
docker stack services course-project
docker service logs --tail 80 course-project_course-mgt-backend
curl -fsS "http://127.0.0.1:$COURSE_HTTP_PORT/healthz"
```

访问 `http://管理节点地址:8089`。课程后端首次启动会对空库执行自己的 Flyway 迁移。若要使用老师提供的全量 SQL，先在隔离环境核对版本和导入内容，选择在**首次启动课程后端之前**导入到空的 `course_project` 库。该文件包含建表语句和 Flyway 历史，不能直接覆盖已有库。部署文件不导入个人信息或演示账号。

## 6. 准备联调账号与现场验收

课程登录会先检查本地教师或学生名单，再向 RBAC2 登录。权限中心的 `admin` 不会自动成为课程教师。

1. 在权限中心创建并启用应用 `course-project-management`。创建独立按钮 `application:login`，授予测试教师角色。创建测试用户，用户名与课程系统的工号完全一致，分配该角色。
2. 使用老师的名单，或在全新演示库中添加一位测试教师。下例假设用户名为 `T1001`，先查到该用户的 RBAC2 ID，再仅向空的课程教师表写入对应记录。在数据节点执行，沿用第 5.2 节的 `MYSQL_CID`。已有同名教师时跳过插入，核对原有绑定。
3. 配置业务权限时，前端标识参照课程工程 `web/src/constants/menu-permissions.ts`，后端操作标识参照 `AuthorityCodes.java`。例如学期菜单 `MTR`、下属新增按钮 `MTRC`、绑定到该按钮的接口 `TC`（`POST /terms`）。同时授予菜单和按钮。按需为目录操作登记并授权 `listIdentityDepartments`、`listIdentityDepartmentUsers`、`lookupIdentityUser`。

```bash
docker exec -i "$MYSQL_CID" sh -c 'MYSQL_PWD=$(cat /run/secrets/rbac2_mysql_root) mysql -uroot course_project' <<'SQL'
INSERT INTO teacher (user_id, employee_no, name, creator, created_at, modifier, modi_at)
SELECT CAST(id AS CHAR), username, 'Demo Teacher', 'demo', NOW(6), 'demo', NOW(6)
FROM rbac.sys_user WHERE username = 'T1001';
SELECT employee_no, user_id FROM teacher WHERE employee_no = 'T1001';
SQL
```

在 Manager 执行 [smoke.py](smoke.py) 的课程检查，输入教师工号和 RBAC2 密码。会产生正常的登录、会话注销、课程身份绑定和日志记录，请使用测试账号。

```bash
python3 smoke.py --course
docker node ls
docker stack ls
docker service ls
docker stack ps rbac2
```

| 验收动作 | 预期结果 |
| --- | --- |
| 查看节点、Stack 和任务 | 1 Manager、2 Worker 均为 Ready，三个 Stack 共 8 个服务，按表中节点运行 |
| 运行两次检查脚本，分别使用权限和课程入口 | 登录成功，身份与工号一致，列表和单项授权一致，退出后原令牌返回 401 |
| 使用教师入口访问学期管理，撤销角色的新增权限后重新访问 | 菜单与按钮按授权显示，原会话重新查询 `TC` 应返回 `allowed=false`，恢复后再验证 |
| 查看应用节点的两个后端日志及数据节点上的 Redis、MongoDB | 两端都能处理请求，授权缓存生效，`rbac.operation_logs` 中有操作记录 |

在数据节点可用以下只读命令查看缓存键和日志条数，避免现场展示个人信息。

```bash
REDIS_CID=$(docker ps -q --filter label=com.docker.swarm.service.name=infra_rbac2-redis)
docker exec "$REDIS_CID" sh -c 'REDISCLI_AUTH=$(cat /run/secrets/rbac2_redis_password) redis-cli --scan --pattern "rbac:auth:*"' | head
MONGO_CID=$(docker ps -q --filter label=com.docker.swarm.service.name=infra_rbac2-mongo)
docker exec "$MONGO_CID" mongosh rbac --quiet --eval \
  'db.auth("rbac_log",require("fs").readFileSync("/run/secrets/rbac2_mongo_password","utf8")); db.operation_logs.countDocuments({})'
```

**已知接口差异**　老师单体的 `UnifiedAuditClient` 调用 `/auth/audit-logs`。当前 [RBAC2 需求](../docs/01-requirements/需求说明（通俗版）.md) 只要求将操作日志写入 MongoDB，没有对外审计接口。课程审计页面和依赖该接口的写入操作可能报错。独立验证这些操作，不能仅凭登录成功认定所有业务已联通。

## 7. 切换实现、更新和排错

修改 `.env` 的 `RBAC_STRATEGY` 为 `structured`、`ddd` 或 `fullpower`，重新加载并发布。MVC 默认按本方案使用 `fullpower`，WebFlux 始终使用 FullPower。切换 MVC 不改变四个高频接口的 Nginx 路由。

```bash
set -a
source ./.env
set +a
docker stack deploy --detach=false --with-registry-auth -c stack.yml rbac2
docker service inspect rbac2_mvc --format '{{json .Spec.TaskTemplate.ContainerSpec.Env}}'
python3 smoke.py
```

更新镜像时先备份数据库和配套密钥，构建并推送新版本，修改 `.env` 后仅重发对应 Stack。更新 `course.conf` 等 Swarm Config 内容时，在对应 YAML 同步更换配置名及引用，例如 `course_nginx_v1` 改成 `course_nginx_v2`。前端独占主机端口，更新时短暂中断。数据服务先停后启，保持单副本。Java 服务先启动新实例，更新失败时由 Swarm 回滚。

手动回退可在核对上个稳定版本和数据库兼容性后恢复上一个镜像标签并重新发布。也可用 `docker service rollback rbac2_mvc` 回退上一次服务规格，但首次正式发布的上一版带初始化配置，不应回退到该版本。服务回滚不会撤销 Flyway 迁移。不要通过清空数据目录解决启动失败。

| 现象 | 排查步骤 |
| --- | --- |
| Pending 或 Rejected | `docker service ps --no-trunc 服务名`，核对标签、Active 状态、挂载目录、镜像权限和可用内存 |
| 数据库或缓存连接失败 | `docker stack ps infra`，检查数据节点健康状态、`rbac2-data` 网络及原始 Secret 与持久化目录是否匹配 |
| 权限前端 502 | 查看 `docker service logs --tail 100 rbac2_mvc` 和 `docker service logs --tail 100 rbac2_webflux`，核对 Stack 名和网络 |
| 课程登录失败 | 404 先查本地工号或学号，401 检查密码或会话，403 检查目标应用、登录按钮及目录授权 |
| 课程浏览器请求跨域 | 检查构建时 `VITE_IDENTITY_BASE_URL=/` 和运行时挂载的 `course.conf`，只重启容器无法修改已编译的 Vite 配置 |
