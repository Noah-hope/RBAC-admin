# RBAC2 权限管理前端

Vue 3、TypeScript、Element Plus、Pinia 和 Vite。页面按 [RBAC2 界面原型](../docs/02-ui-design/RBAC2界面原型.html) 实现，字段、操作和返回值以 [双工程 OpenAPI](../docs/03-api/RBAC2-双工程.openapi.yaml) 为准。

## 本地运行

先按 [MVC 说明](../rbac2-MVC/README.md) 准备数据库、密钥和首个管理员。使用 Node.js 22.19 或兼容版本，在仓库根目录执行以下命令。

```powershell
cd frontend
npm ci
npm run dev
```

访问 [本地前端](http://127.0.0.1:5173)。默认所有请求发往 MVC，单独启动 MVC 就能操作全部页面。

要联调 [WebFlux](../rbac2-WebFlux/README.md)，先确认两个后端共用 MySQL、Redis 和密钥。将 [环境变量示例](.env.example) 复制为 `.env.local`，启用第二个地址并重启 Vite。

```dotenv
RBAC_API_TARGET=http://127.0.0.1:8080
RBAC_WEBFLUX_TARGET=http://127.0.0.1:8081
```

| 请求                                                                                                         | 开发代理                                    |
| ------------------------------------------------------------------------------------------------------------ | ------------------------------------------- |
| 登录、退出、身份目录和 `/api/v1/*`                                                                           | MVC                                         |
| `/auth/me`、`/auth/permissions/{permission}`、`/auth/api-permissions`、`/auth/api-permissions/{operationId}` | 配置了 WebFlux 时发往 WebFlux，否则发往 MVC |

管理界面用 `/auth/me` 获取身份和当前应用的权限标识。其余三个高频接口供接入系统按需查询。登录目标固定为 `permission-center`，令牌只存于当前标签页的 `sessionStorage`。响应为 401 时清理失效会话，403 时保留登录状态。

## 页面与权限

| 页面       | 菜单权限           | 主要操作                                                            |
| ---------- | ------------------ | ------------------------------------------------------------------- |
| 应用与权限 | `application:view` | 管理应用、菜单、按钮和 API，支持从权限或接口两端修改关联            |
| 角色管理   | `role:view`        | 配置多个父角色和直接权限，查看权限来源及关联接口                    |
| 用户与部门 | `user:view`        | 维护部门树，在本部门及下级部门管理用户，新增和修改均须填写手机号    |
| 用户授权   | `assignment:view`  | 查看授权详情，替换个人直接角色，跨页批量分配或撤销                  |
| 约束管理   | `constraint:view`  | 配置 UR 和 RP 的基数、互斥、共现规则，查看基数占用情况              |
| 我的权限   | 已登录             | 查看本人的有效权限、全部来源路径，按应用编码预览登录和 API 访问资格 |

- 操作按钮按有效权限显示，具体操作与数据范围由后端校验。用户授权页的用户列表和角色选择分别使用 `user:view`、`role:view`。仅有授权查看权限时可输入用户 ID 查看授权。
- 新增用户时须填写初始密码。编辑用户时，密码框中的 `••••••••` 仅作占位，留空或清空后保存会保留原密码。填写密码后，页面将其与其他资料一起提交。
- 新增、编辑或启用约束遇到冲突时，页面逐条列出规则、原因、涉及的用户数或角色数及可见名单，范围外的用户只计入总数。分配用户角色或配置角色权限时，错误提示只说明规则和原因。
- 角色和约束配置中的权限选择需要 `application:view`，角色选择需要 `role:view`。角色编辑只提交直接配置，保留直接和继承均生效的情况。
- 新应用需按实际业务配置独立按钮 `application:login` 并授权。权限编辑中添加新接口会先登记接口，再保存权限。若保存失败，已登记的接口可从清单复用。
- 操作日志由后端写入 MongoDB。当前契约没有日志查询、申请或审批接口。

## 验证与构建

在 `frontend` 目录执行以下命令。

```powershell
npm test
npm run test:e2e
npm run build
```

单元测试覆盖 HTTP、会话、角色继承和三类约束。Playwright 使用本机 Chrome，在 HTTP 边界模拟契约响应，验证菜单、页面操作和请求内容。生产构建输出在 `dist/`。

[Dockerfile](Dockerfile) 使用构建后的 `dist/` 和 [Nginx 模板](nginx/default.conf.template)。运行容器时通过 `RBAC_API_UPSTREAM` 指定 MVC 地址，默认 `rbac2-mvc:8080`。可选的 `RBAC_WEBFLUX_UPSTREAM` 指定高频查询地址，例如 `rbac2-webflux:8081`。两个地址均使用主机名加端口，省略协议。未配置高频地址时沿用 MVC 地址。
