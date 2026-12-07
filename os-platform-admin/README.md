# os-platform-admin 管理端前端

对象存储平台管理端，基于 vue-pure-admin 精简版（pure-admin-thin 6.2.0）二开。

## 技术栈

| 分类 | 技术 | 版本 |
| --- | --- | --- |
| 框架 | Vue 3 | 3.5.x |
| 构建 | Vite | 7.1.x |
| 语言 | TypeScript | 5.9.x |
| UI | Element Plus | 2.14.9 |
| 路由 / 状态 | Vue Router 4 / Pinia 3 | 4.6.x / 3.0.x |
| 请求 | Axios 1.12.x（`src/utils/http` 二次封装） | 1.12.x |
| 样式 | Tailwind CSS 4 + SCSS | 4.1.x |

## 启动

依赖用 pnpm 9.15.9 安装，与 `pnpm-lock.yaml` 的生成版本保持一致：

```bash
cd os-platform-admin
pnpm install
pnpm dev
```

未全局安装 pnpm 时，把 `pnpm` 换成 `npx pnpm@9.15.9` 即可（如 `npx pnpm@9.15.9 install`）。nvm-windows 的 pnpm 装在当前 Node 版本目录，`nvm use` 换版本后需在该版本下重新执行 `npm i -g pnpm@9.15.9`（Node 16 及以下用 `pnpm@8`、Node 14 用 `pnpm@7`）。

开发地址 `http://localhost:8848`；Vite 将 `/admin/v1` 代理到 `http://127.0.0.1:8080`。

## 构建与校验

```bash
pnpm typecheck
pnpm build     # 产物在 dist/
```

## 认证与请求约定

- 会话：后端 HttpSession + Spring Session Redis，前端 `withCredentials` 携带 Cookie。
- CSRF：请求层先取 `GET /admin/v1/auth/csrf`，浏览器保存 `XSRF-TOKEN` Cookie，后续写请求回传 `X-XSRF-TOKEN`。
- 幂等头：`POST/PUT/PATCH` 自动生成 `Idempotency-Key`，并按请求体计算 `Content-Digest: sha-256=:<base64>:`；`/auth/*` 登录登出除外。
- 401（HTTP 401 或业务码 40100）自动回登录页。
- `Content-Digest` 依赖 `crypto.subtle`，仅 HTTPS 或 localhost 可用。

## 页面

| 路由 | 页面 | 状态 |
| --- | --- | --- |
| `/apps` | 应用管理 | 已实现（M10-2） |
| `/files` | 文件浏览 | 已实现（M10-3） |
| `/sessions` | 上传会话 | 已实现（M10-4） |
| `/audits` | 审计日志 | 已实现（M10-5） |
| `/reconcile` | 对账报告 | 已实现（M10-6） |
| `/quota` | 配额看板 | 已实现（M10-7） |

6 页均通过 typecheck、ESLint、Prettier 与生产构建；登录、6 页加载、应用创建/编辑/启停/重置密钥、文件详情、会话 abort、对账四类处置均已通过浏览器与真实数据联调。

UI 基线见仓库根 `docs/ui-baseline-admin.md`；页面内容以 `docs/mockups/` 已确认效果图为准。

## 安全边界

- 前端不持有 appSecret；管理端只使用会话与 CSRF。
- 不在页面中写接口地址、Token、baseURL；统一走 `src/api/*` 与 `src/utils/http`。
- 生产部署由 nginx 同源反代 `/admin/v1`，并启用 HTTPS。
