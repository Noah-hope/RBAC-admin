# RBAC2 七节点 Docker Swarm 部署与课程系统联调

适用于课程验收，使用老师 `course-project-mgt` 的单体版（参考提交 `64ef8e8`）。以 [env.example](env.example) 配置镜像和端口。所有示例在 Linux Bash 执行。只部署 RBAC2 时可略过课程镜像、课程 Stack 和师生联调。

每台服务器为 2 核 2 GB。Manager 管理集群，六台 Worker 共运行 **10 个单副本服务**。Nginx 随各自的前端镜像部署。表中的内存上限按同一行的服务顺序列出。

| 节点 | 私网地址示例 | Worker 标签 | 服务 | 容器内存上限 |
| --- | --- | --- | --- | --- |
| Course-Manager | `10.0.0.10` | 无 | 调度、发布、联调检查 | — |
| Course-Node1 | `10.0.0.11` | `rbac2=data` | MySQL 8.4、Redis | 896、224 MiB |
| Course-Node2 | `10.0.0.12` | `rbac2=structured` | MVC Structured | 832 MiB |
| Course-Node3 | `10.0.0.13` | `rbac2=ddd` | MVC DDD | 832 MiB |
| Course-Node4 | `10.0.0.14` | `rbac2=webflux` | WebFlux、MongoDB | 544、608 MiB |
| Course-Node5 | `10.0.0.15` | `rbac2=fullpower` | MVC FullPower、权限前端 | 832、128 MiB |
| Course-Node6 | `10.0.0.16` | `rbac2=course` | 课程单体后端、课程前端 | 896、128 MiB |

此方案面向课程联调，各服务没有热备。所有任务均要求 `node.role == worker`。已有集群可保持 Manager 为 Active，不改变其他项目的标签、服务、网络或密钥。与 Lab5 共用主机时，先核对其运行状态。本方案按 Lab5 已停止时的可用资源规划。恢复 Lab5 前应重新检查内存。

## 1. 确认部署范围

| 发布顺序 | 文件 | 作用 |
| --- | --- | --- |
| 1 | [stack-infra.yml](stack-infra.yml) | `infra` 管理三个有状态服务和首次建库脚本 |
| 2 | [stack.yml](stack.yml) 与 [stack-bootstrap.yml](stack-bootstrap.yml) 叠加 | 新环境仅启动 `rbac2_mvc-fullpower`，创建管理员 |
| 3 | [stack.yml](stack.yml) | 启动全部 5 个权限服务，撤下初始化开关及凭据挂载 |
| 4 | [stack-course.yml](stack-course.yml) | `course-project` 启动老师的单体后端和前端 |

本方案保留老师的 `javaee-proxy` 网络、配置文件与镜像分离、健康检查、日志轮转和 Java 服务滚动更新。三个数据服务另用 `rbac2-data` 网络，各自绑定数据节点目录。两个应用共用 MySQL 实例，库和账号分开。Redis 的 DB 0 供 RBAC2 使用，DB 1 供课程系统使用，逻辑库共用密码。MongoDB 只存 RBAC2 操作日志。没有启用 Prometheus。

课程 Stack 已经替代老师原来的 `deploy/stack.yml`，同一环境只发布一份。沿用旧集群时，先用 `docker stack ls`、`docker service ls` 和 `docker node ls` 核对已有服务、端口、节点状态及数据。下面按全新环境写，旧版 RBAC1 数据目录不能直接挂到 RBAC2。

### 1.1 访问入口

| 浏览器地址示例 | 登录、退出、管理和审计 | 四个高频查询 |
| --- | --- | --- |
| `http://10.0.0.15:8088` | MVC Structured | MVC Structured |
| `http://10.0.0.15:8089` | MVC DDD | MVC DDD |
| `http://10.0.0.15:8090` | MVC FullPower | MVC FullPower |
| `http://10.0.0.15:8091` | MVC FullPower | WebFlux |
| `http://10.0.0.16:8089` | 课程后端处理课程业务，统一身份使用 MVC FullPower | WebFlux |

两个 `8089` 使用不同的 Worker IP。权限前端在一个 Nginx 容器中提供四个入口。前三个入口各自处理全部权限请求，第四个入口与课程系统共用组合路由。四个入口共享账号、授权、会话和日志，在任一入口修改业务数据都会影响其他入口。

### 1.2 HTTP 来源限制

[http-access.conf](http-access.conf) 由两个前端共同使用。发布前在 Manager 上将示例网段替换为本集群私网和 `javaee-proxy` 的实际子网。在 `deny all;` 上方按需增加单个验收出口地址，例如 `allow 192.0.2.10/32;`。云安全组也只向这些来源开放对应端口。保留回环地址、Manager 和课程系统所在的网段，以便健康检查和统一身份调用。不要在 Git 中记录真实客户端地址。

```bash
docker network inspect javaee-proxy --format '{{json .IPAM.Config}}'
```

## 2. 准备七台服务器

七台 Linux 服务器安装并启动 Docker Engine，使用互通的私网 IP、同一 CPU 架构。Manager 需要 Bash、OpenSSL 和 Python 3。Node4 检查 [MongoDB CPU 要求](https://www.mongodb.com/docs/manual/administration/production-notes/)，x86_64 主机需支持 AVX。按 [Docker Swarm 网络要求](https://docs.docker.com/engine/swarm/swarm-tutorial/) 配置防火墙。

| 流量 | 允许范围 |
| --- | --- |
| TCP 2377 | 六台 Worker 到 Manager 私网地址 |
| TCP/UDP 7946、UDP 4789 | 七台服务器私网互通 |
| TCP 8088–8091 | 仅 Course-Node5，允许 Manager 冒烟检查、验收客户端或 TLS 反向代理访问 |
| TCP 8089 | 仅 Course-Node6，允许同一批来源访问 |

前端使用 `mode: host`，仅任务所在的 Worker 监听发布端口。不要向公网开放集群端口、数据库和后端端口。HTTP 不加密密码和会话。验收时只放行所需来源，使用完毕后及时关闭公网规则。

**在 Manager 上创建集群。** 将示例地址换成 Manager 私网 IP，已有集群跳过初始化。

```bash
docker swarm init --advertise-addr 10.0.0.10
docker swarm join-token worker
```

在六台 Worker 分别执行上一条输出的 `docker swarm join` 命令。回到 Manager，按 `docker node ls` 返回的节点名或 ID 替换示例名称。确保每个标签值只对应一台 Active Worker。已有同名 Overlay 网络时先核对用途，避免重复创建。

```bash
docker node ls
docker node update --label-add rbac2=data Course-Node1
docker node update --label-add rbac2=structured Course-Node2
docker node update --label-add rbac2=ddd Course-Node3
docker node update --label-add rbac2=webflux Course-Node4
docker node update --label-add rbac2=fullpower Course-Node5
docker node update --label-add rbac2=course Course-Node6
docker network create --driver overlay javaee-proxy
docker network create --driver overlay rbac2-data
```

按节点准备持久化目录。首次初始化要求目录为空，重启及升级保留原目录。迁移前先备份并恢复对应数据库，避免空目录触发重新初始化。

```bash
# 只在 Course-Node1 执行
sudo mkdir -p /srv/rbac2/{mysql,redis}
# 只在 Course-Node4 执行
sudo mkdir -p /srv/rbac2/mongo
```

## 3. 构建和分发镜像

本次部署在开发机编译 JAR 和前端静态资源，只把构建所需的文件传到 Manager。Docker 镜像在 Manager 构建，再通过 SSH 分发给 Worker。也可使用所有节点都能访问的私有镜像仓库。两种方式下，`.env` 中的镜像名都必须与实际标签一致。

### 3.1 准备构建目录

构建机准备 JDK 21、Maven 3.9+、Node.js 24.15+、npm 和 Docker。按老师工程的要求准备 `cn.edu.xmu:clonefactory:0.0.2`，课程后端构建需要它。将两个仓库并排放置，以下从 `rbac-admin` 根目录执行。

```bash
cp deploy/env.example deploy/.env
# 编辑 deploy/.env，填写镜像标签。直接分发时可用 localhost/rbac2/mvc:版本 等本机标签
# RBAC_HOST 和 COURSE_HOST 分别填Node5、Node6 的私网 IP，不带协议和端口
set -a
source deploy/.env
set +a
```

镜像每次发布使用新版本。构建机和服务器 CPU 架构不同时，为目标架构构建镜像。编译和构建镜像分开执行时，在 Docker 主机保持相同的目录结构。只传 Dockerfile、所需的 JAR、`dist/` 和 `nginx/`，不传 Git 目录、账号文件、SQL 名单或私钥。

```bash
set -e
mvn -f rbac2-MVC/pom.xml clean verify
mvn -f rbac2-WebFlux/pom.xml clean verify
(cd frontend && npm ci && npm run build)

docker build -t "$MVC_IMAGE" rbac2-MVC
docker build -t "$WEBFLUX_IMAGE" rbac2-WebFlux
find frontend/dist -type d -exec chmod 755 {} +
find frontend/dist -type f -exec chmod 644 {} +
docker build -t "$FRONTEND_IMAGE" frontend
```

三套 MVC 共用同一个 `MVC_IMAGE`，由 Stack 分别指定 `APP_BACKEND_STRATEGY`。WebFlux 使用独立镜像。两个后端镜像使用 Java 21，以非 root 用户运行，只复制打包后的可执行 JAR。若使用镜像代理，可用 `--build-arg JAVA_IMAGE=...` 指向包含 BusyBox wget 和 grep 的同版 Alpine JRE。权限前端镜像使用已有 [Dockerfile](../frontend/Dockerfile)。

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
  find dist -type d -exec chmod 755 {} +
  find dist -type f -exec chmod 644 {} +
  docker build -t "$COURSE_FRONTEND_IMAGE" .
)
```

[course.conf](course.conf) 通过 Swarm Config 挂到课程 Nginx。`/api/login` 转发至课程后端 `/login`，`/auth/*` 保留完整路径转到 `rbac2-gateway:80`。课程后端也通过这个内网地址访问统一身份服务。

[权限 Nginx 模板](rbac.conf.template) 在 Swarm 中覆盖镜像自带模板，按容器监听端口分流。只有容器的 `80` 端口将 `/auth/me`、`/auth/permissions/{permission}`、`/auth/api-permissions` 和 `/auth/api-permissions/{operationId}` 转给 WebFlux。该端口默认发布为 `8091`。更改宿主机端口时，调整 `.env` 中对应的 `*_PORT` 和防火墙规则，保持 RBAC 的四个发布端口互不相同。

### 3.2 分发到目标 Worker

**通过 SSH 直接分发**。在 Manager 上准备好全部八个镜像并加载 `.env`。确认目标主机的 SSH 指纹及 Docker 操作权限。下面以各节点名称为 SSH 别名。每次更新只需要分发发生变更的镜像。

```bash
set -eo pipefail
send_images() {
  local worker="$1" image
  shift
  docker image save "$@" | ssh "$worker" docker image load --quiet
  for image in "$@"; do
    test "$(docker image inspect "$image" --format '{{.Id}}')" = \
      "$(ssh "$worker" docker image inspect "$image" --format '{{.Id}}')"
  done
}
send_images Course-Node1 "$MYSQL_IMAGE" "$REDIS_IMAGE"
send_images Course-Node2 "$MVC_IMAGE"
send_images Course-Node3 "$MVC_IMAGE"
send_images Course-Node4 "$MONGO_IMAGE" "$WEBFLUX_IMAGE"
send_images Course-Node5 "$MVC_IMAGE" "$FRONTEND_IMAGE"
send_images Course-Node6 "$COURSE_BACKEND_IMAGE" "$COURSE_FRONTEND_IMAGE"
```

以下发布命令默认采用 `--resolve-image never`。更换 Worker 或清理镜像后，重新分发该节点所需的镜像。不要在集群中复用同一标签覆盖已有版本。

**使用私有仓库**时，将 `.env` 的镜像地址改为实际仓库地址。构建机登录后推送五个应用镜像。确认三个数据镜像也可拉取。在 Manager 登录同一仓库，发布时将 `--resolve-image never` 换成 `--with-registry-auth`。

```bash
docker login registry.example.com
for image in "$MVC_IMAGE" "$WEBFLUX_IMAGE" "$FRONTEND_IMAGE" "$COURSE_BACKEND_IMAGE" "$COURSE_FRONTEND_IMAGE"; do
  docker push "$image"
done
```

## 4. 在 Manager 准备配置和密钥

将本仓库的 `deploy/` 目录及编辑好的 `deploy/.env` 放到 Manager，例如 `/opt/rbac2/deploy/`。`.env` 已被 Git 忽略，单独复制。使用相同的 Docker 管理账号操作。每次打开新终端都要重新导出变量，[Swarm Stack](https://docs.docker.com/engine/swarm/stack-deploy/) 使用当前 Shell 环境。

```bash
cd /opt/rbac2/deploy
set -a
source ./.env
set +a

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

三套 MVC 与 WebFlux 使用 Spring `configtree:/run/secrets/` 读取同一份数据库密码、Redis URL 和 AES、MAC、JWT 密钥。仅 MVC 挂载 MongoDB 业务账号连接串。课程后端只挂载自己的数据库密码和共享 Redis 密码。

## 5. 首次发布

以下命令在 Manager 的 `deploy/` 下执行。保持 Stack 名为 `infra`、`rbac2`、`course-project`。等待每一步收敛并确认日志后再往下执行。`docker stack config` 只检查配置，不能保证镜像可拉取或数据库可连接。

### 5.1 启动数据服务

```bash
docker stack deploy --detach=false --resolve-image never -c stack-infra.yml infra
docker stack services infra
docker stack ps infra --no-trunc
```

确认三个服务均为 `1/1`，MySQL 和 Redis 在 Node1，MongoDB 在 Node4。首次使用空目录时 MySQL 创建 `rbac` 和 `rbac_app`，[init-course.sh](init-course.sh) 另外创建 `course_project` 和 `course_app`。[init-mongo.js](init-mongo.js) 在 `rbac` 库创建日志账号、日志集合、计数器和索引。已有数据目录不会重跑初始化文件。

### 5.2 新环境首次启动 MVC

默认由 MVC 启动时通过 Flyway 执行 [V1](../rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql)。如需手动建表，在以下命令执行前将 [init-rbac.sql](init-rbac.sql) 导入空的 `rbac` 库。脚本已写入 V1 迁移记录，保持 Flyway 启用即可。已有旧版迁移记录的库不能直接切换到合并后的 V1。

```bash
docker stack deploy --detach=false --resolve-image never \
  -c stack.yml -c stack-bootstrap.yml rbac2
docker stack services rbac2
docker service logs --tail 80 rbac2_mvc-fullpower
```

此时只有 `rbac2_mvc-fullpower` 为 `1/1`，另两套 MVC、WebFlux 和权限前端均为 `0/0`。两种建表方式都需要这一步，FullPower MVC 仅在用户表为空时创建 `admin`。在 **Course-Node1** 上确认下面的结果为 `1`。若启动失败，先排查日志，保留数据目录。

```bash
MYSQL_CID=$(docker ps -q --filter label=com.docker.swarm.service.name=infra_rbac2-mysql)
docker exec "$MYSQL_CID" sh -c 'MYSQL_PWD=$(cat /run/secrets/rbac2_db) mysql -u rbac_app -N rbac -e "SELECT COUNT(*) FROM sys_user"'
```

### 5.3 启动完整权限系统

首次导入师生名单时，可暂时将两个前端的副本数设为零。先启动后端完成迁移，按第 6.1 节导入并核对，再按正常发布命令启用两个前端，执行访问检查。以下两个文件只用于首次导入，分别叠加在对应 Stack 的主文件后。

```bash
printf '%s\n' 'version: "3.9"' 'services:' '  frontend:' '    deploy:' '      replicas: 0' > rbac-backends.yml
printf '%s\n' 'version: "3.9"' 'services:' '  course-mgt-frontend:' '    deploy:' '      replicas: 0' > backend-only.yml
# 在下文第 5.3 节和第 5.4 节对应的发布步骤分别使用
# docker stack deploy --detach=false --resolve-image never -c stack.yml -c rbac-backends.yml rbac2
# docker stack deploy --detach=false --resolve-image never -c stack-course.yml -c backend-only.yml course-project
```

回到 Manager。已有兼容的 RBAC2 数据且管理员已存在时，从这一步发布权限系统。若由旧版单 MVC Stack 迁移，先阅读第 7 节。

```bash
docker stack deploy --detach=false --resolve-image never -c stack.yml rbac2
docker stack services rbac2
docker stack ps rbac2
docker service inspect rbac2_mvc-fullpower --format '{{json .Spec.TaskTemplate.ContainerSpec.Secrets}}'
python3 smoke.py
```

按文首节点表核对 Node2 至 Node5 上的 5 个服务，确认均为 `1/1`，FullPower MVC 不再挂载 `rbac2_admin_phone` 和 `rbac2_admin_password`。检查脚本从 Manager 访问 `RBAC_HOST`，输入一次 `admin` 密码后依次验证四个入口的登录、四个高频查询、退出和旧令牌失效。脚本会核对权限 Nginx 返回的 `X-RBAC-Backend`，不打印令牌。匿名 `GET /auth/me` 返回 401 是正常结果，两个 Java 镜像也用这一行为探测 HTTP 服务。前端 `/healthz` 仅确认 Nginx 可用。

对比实现时，响应头能确认请求转发目标。四个后端共用 Redis，查询可能命中同一份缓存。若要比较各自的鉴权计算，在隔离测试环境中让每套实现分别对相同授权数据执行冷缓存查询，记录命中情况。

### 5.4 发布老师的课程单体

有现成课程库时保留原数据。首次使用老师提供的整库 SQL 时，先在隔离环境核对备份和版本，再在 Node1 把 SQL 导入空的 `course_project` 库。首次启动课程后端会执行 Flyway，必须在此之前完成导入。下例沿用第 5.2 节的 `MYSQL_CID`，从老师工程的 `deploy/` 目录执行。已有表时检查会阻止执行含删表语句的整库 SQL。原始 SQL 和两库备份均含敏感信息，须限制访问，不要放入镜像或上传到公开仓库。

```bash
tables=$(docker exec "$MYSQL_CID" sh -c 'MYSQL_PWD=$(cat /run/secrets/rbac2_course_db) mysql -u course_app -N course_project -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()"')
if [ "$tables" = 0 ]; then
  docker exec -i "$MYSQL_CID" sh -c 'MYSQL_PWD=$(cat /run/secrets/rbac2_course_db) mysql --default-character-set=utf8mb4 -u course_app course_project' \
    < coursemgt-2026_11_19_08_54_02-dump.sql
fi
```

确认课程库已就绪，回到 Manager 的权限工程 `deploy/` 目录发布课程服务。

```bash
docker stack deploy --detach=false --resolve-image never -c stack-course.yml course-project
docker stack services course-project
docker service logs --tail 80 course-project_course-mgt-backend
curl -fsS "http://$COURSE_HOST:$COURSE_HTTP_PORT/healthz"
```

访问课程节点的 `http://10.0.0.16:8089`，按实际 IP 和端口替换。确认课程后端完成迁移后，按第 6 节对接师生账号。首次使用老师的整库 SQL 时，核对 `course_project.flyway_schema_history` 的 V14 迁移已经成功。

## 6. 准备联调账号与现场验收

### 6.1 从课程库导入师生

权限中心的 V1 预置两个应用。权限中心有 35 项权限和 57 条 API，课程应用 `course-project-management` 有 47 项权限和 88 条 API（77 条课程路由及 11 条统一身份与日志路由）。先完成第 5.2 节的管理员初始化。仅在 RBAC 库只有初始管理员、管理员角色和根部门，且没有约束时，运行 [init-course-users.py](init-course-users.py)。导入前备份两库，导入期间暂停业务写入。

在 Manager 进入 `deploy/`。管理账号需能通过 SSH 在 Node1 执行 Docker 命令。脚本使用 Manager 上原有的 `rbac2_aes` 和 `rbac2_mac`，在 MySQL 容器内读取数据库密码。无需对外开放数据库端口。使用 Python 3.10 或更高版本。将老师提供的 `市政公司员工信息表.xlsx` 放在仓库和镜像之外的私有目录，按实际位置设置路径和 SSH 地址。

```bash
umask 077
python3 -m venv "$HOME/.config/rbac2/import-env"
PY="$HOME/.config/rbac2/import-env/bin/python"
"$PY" -m pip install bcrypt cryptography openpyxl
DATA_NODE=ops@Course-Node1
EMPLOYEES="$HOME/.config/rbac2/市政公司员工信息表.xlsx"
"$PY" init-course-users.py --data-node "$DATA_NODE" --employees "$EMPLOYEES"
"$PY" init-course-users.py --data-node "$DATA_NODE" --employees "$EMPLOYEES" --apply \
  --output "$HOME/.config/rbac2/course-accounts.jsonl"
```

第一次只读核对。脚本按工号 `SG000001` 和职称“董事长”匹配在职教师，无需输入工号。若找不到匹配记录或初始管理员授权已变更，脚本会停止导入。使用老师提供的整库快照时，跳过模拟教师 `T1001` 和模拟学生 `20260001`，导入 10000 名师生，加上已有的 `admin` 共 10001 个账号。

| 初始角色 | 授予对象 | 直接权限 |
| --- | --- | --- |
| 管理员 | `admin` 和 `SG000001`，共 2 人 | 复用 MVC 创建的角色，保留权限中心 35 项权限，追加课程管理系统 47 项权限 |
| 教师 | 在职教师 190 人，含董事长 | 课程系统 10 项权限，涵盖开课、教学班、名单、分组、里程碑、评阅、口试和成绩 |
| 学生 | 有效学生 9810 人 | 课程系统 7 项权限，涵盖本人课程、成绩、组队、提交和预约 |

两个账号共用同一个管理员角色，修改该角色会同时影响两人。董事长兼任教师，可通过教师入口登录课程系统。课程系统登录还会按工号或学号检查本地名单，脚本不会为 `admin` 创建教师或学生记录。教师和学生可写入课程日志。教学组长的班级、分组规则和里程碑操作由课程系统按具体课程的任职关系校验。

员工表的“用户名”对应课程库工号或学号。预检逐人核对姓名和师生身份，总公司员工为教师，分公司员工为学生。用户名重复、两份名单不一致、部门或电话缺失时停止导入。根部门下按“分公司”列创建总公司和 9 家分公司，每家公司下按“部门”列创建 11 个部门，含根共 121 个节点。同名部门按所属公司区分。

`admin` 保留根部门和初始化时的手机号。其余用户归属员工表对应的部门，手机号取自“电话号码”列。董事长归属“总公司 → 公司领导”，按部门范围可管理该部门的 10 人。根部门的 `admin` 可管理全组织。

首次导入为师生生成独立随机密码并用 BCrypt 保存摘要。姓名和电话按部署密钥加密，资料签名包含实际部门编号和电话密文。部门、用户、角色、授权关系、签名和课程身份绑定在同一个事务内写入。检查失败时两库一并回滚。

前端新增学期使用 `MTR` 和 `MTRC`，后端同时检查权限码与操作码 `TC`。多个路由共用同一鉴权码时，主路由登记短码，其他路由关联相同的后端权限。目录查询使用权限码 `UL`，接口标识使用 MVC 实际检查的 `listIdentityDepartments`、`listIdentityDepartmentUsers`、`lookupIdentityUser`。

导入会将两张名单的 `user_id` 更新为 RBAC 用户 ID，保留工号、学号、课程库主键、选课及任职关系。JSONL 每行包含账号、初始密码、新 ID、来源表、原主键、原身份 ID 和角色。**该文件含明文初始密码**，存放在仓库外，限制访问并加密保管，按本人分发。若执行中断，先核对两库提交状态，勿分发未成功批次的文件。脚本拒绝覆盖文件和重复初始化。仅限本机测试时，可用 `--local-port` 替换 `--data-node`，从 `MYSQL_PWD` 读取本机 MySQL root 密码。

### 6.2 验收

在 Manager 执行 [smoke.py](smoke.py) 的课程检查，使用董事长工号 `SG000001` 和该账号的 RBAC2 密码。会产生正常的登录、会话注销、课程身份绑定和日志记录。

```bash
python3 smoke.py --course
docker node ls
docker stack ls
docker service ls
docker stack ps infra
docker stack ps rbac2
docker stack ps course-project
```

| 验收动作 | 预期结果 |
| --- | --- |
| 查看节点、Stack 和任务 | 1 台 Manager 为 Ready，6 台 Worker 均为 Ready/Active。`infra`、`rbac2`、`course-project` 分别有 3、5、2 个服务，共 10 个，均为 `1/1` |
| 执行 `python3 smoke.py` | 四个入口均登录成功，接口列表与单项鉴权一致，退出后原令牌返回 401。三个纯 MVC 入口始终指向各自的 MVC，组合入口的四个查询指向 WebFlux |
| 执行 `python3 smoke.py --course` | 课程登录成功，身份与工号一致，四个查询指向 WebFlux，退出指向 MVC FullPower，旧令牌返回 401 |
| 使用教师入口访问学期管理，撤销角色的新增权限后重新访问 | 菜单与按钮按授权显示，原会话重新查询 `TC` 应返回 `allowed=false`，恢复后再验证 |
| 检查 Node5、Node6 的前端和 Node1、Node4 的数据服务 | 两个前端分别在对应 Worker 上，授权缓存生效，`rbac.operation_logs` 中有操作记录 |

在 Node1 和 Node4 分别用以下只读命令查看缓存键和日志条数，避免现场展示个人信息。

```bash
# 在 Node1 执行
REDIS_CID=$(docker ps -q --filter label=com.docker.swarm.service.name=infra_rbac2-redis)
docker exec "$REDIS_CID" sh -c 'REDISCLI_AUTH=$(cat /run/secrets/rbac2_redis_password) redis-cli --scan --pattern "rbac:auth:*"' | head
# 在 Node4 执行
MONGO_CID=$(docker ps -q --filter label=com.docker.swarm.service.name=infra_rbac2-mongo)
docker exec "$MONGO_CID" mongosh rbac --quiet --eval \
  'db.auth("rbac_log",require("fs").readFileSync("/run/secrets/rbac2_mongo_password","utf8")); db.operation_logs.countDocuments({})'
```

**课程审计联调**　课程单体的 `UnifiedAuditClient` 通过组合入口调用 MVC 的 `/auth/audit-logs`。V1 已在课程应用中登记 `writeAuditLog`（POST）和 `listAuditLogs`（GET），导入角色后用 `SG000001` 触发写入并查询本应用的日志。该项需单独验收，登录检查不覆盖日志读写。

## 7. 迁移、更新和排错

### 7.1 从已有环境迁移

1. 在维护窗口暂停写入，备份 MySQL、MongoDB、Redis 和配套密钥。核对第 5.2 节的迁移版本。旧版 RBAC1 数据不能直接挂载到 RBAC2。
2. 核对六台 Worker 的节点分工。MySQL 和 Redis 的目录保留在 Node1。若 MongoDB 原来与 MySQL 同机，先停写并把 MongoDB 数据恢复到 Node4，再切换服务约束。只更改标签不会移动数据。
3. 按第 2 节配置标签和防火墙，确认旧入口没有占用所需端口。按第 3 节将镜像分发到对应节点，补齐 `.env` 的两个 Worker 地址和各入口端口。三套 MVC 在 Stack 中分别指定策略。
4. 顺序更新三个 Stack。已有管理员时跳过首次初始化，已有师生绑定时跳过批量导入。核对 `docker stack services`，常规发布会保留旧版本中多出的服务，单独确认其调用方后再处理。

### 7.2 更新和回退

三套 MVC 同时运行，切换浏览器访问端口即可选择实现。以下命令用于发布新版本并检查三个服务实际使用的策略。

```bash
set -a
source ./.env
set +a
docker stack deploy --detach=false --resolve-image never -c stack.yml rbac2
for strategy in structured ddd fullpower; do
  echo "rbac2_mvc-$strategy"
  docker service inspect "rbac2_mvc-$strategy" \
    --format '{{range .Spec.TaskTemplate.ContainerSpec.Env}}{{println .}}{{end}}' | grep '^APP_BACKEND_STRATEGY='
done
python3 smoke.py
```

更新镜像时先备份数据库和配套密钥，构建并分发新版本，修改 `.env` 后仅重发对应 Stack。保留 Manager 上实际的 `http-access.conf` 和 `.env`，不要用仓库中的示例网段或镜像地址覆盖。更新 `rbac.conf.template`、`course.conf` 或 `http-access.conf` 时，在对应 YAML 同步更换 Swarm Config 名及引用，例如 `rbac_nginx_v2` 改成 `rbac_nginx_v3`。两套前端的访问规则独立保存在各自的 Stack 中，更新来源时同时改动两个 Stack 中的 `http_access_v1` 版本和引用。前端独占主机端口，更新时短暂中断。数据服务先停后启，保持单副本。Java 服务也先停后启，更新失败时由 Swarm 回滚。请在维护窗口发布，更新期间对应入口可能暂时不可用。

手动回退时先核对上个稳定版本和数据库兼容性，恢复上一个镜像标签后重新发布。首次正式发布的上一版包含管理员初始化配置和零副本服务，不应回退到该版本。服务回滚不会撤销 Flyway 迁移。不要通过清空数据目录解决启动失败。

### 7.3 常见问题

| 现象 | 排查步骤 |
| --- | --- |
| Pending 或 Rejected | `docker service ps --no-trunc 服务名`，核对标签、Active 状态、挂载目录、镜像权限和可用内存 |
| 数据库或缓存连接失败 | `docker stack ps infra`，检查数据节点健康状态、`rbac2-data` 网络及原始 Secret 与持久化目录是否匹配 |
| 首页正常但静态资源返回 404 | 检查容器内 `/usr/share/nginx/html/assets`，Nginx 用户需要遍历目录并读取文件的权限。按第 3.1 节修正后重建前端镜像 |
| 内网正常，公网失败 | 分别检查云安全组、请求来源 IP、`http-access.conf` 及 Nginx 日志。HTTP 403 可能来自入口或应用，须结合日志区分 |
| 访问入口超时 | 核对 `RBAC_HOST`、`COURSE_HOST`、发布端口和 Worker 防火墙，确认未使用 Manager 地址 |
| 权限前端 502 或分流错误 | 根据 `X-RBAC-Backend` 查看对应服务日志，例如 `docker service logs --tail 100 rbac2_mvc-ddd` 或 `docker service logs --tail 100 rbac2_webflux`。核对 Stack 名、`javaee-proxy` 网络和模板版本 |
| 课程登录失败 | 404 先查本地工号或学号，401 检查密码或会话，403 检查目标应用、登录按钮及目录授权 |
| 课程浏览器请求跨域 | 检查构建时 `VITE_IDENTITY_BASE_URL=/` 和运行时挂载的 `course.conf`，只重启容器无法修改已编译的 Vite 配置 |
