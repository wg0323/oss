# 对象存储平台（MinIO 底座）

> 面向内部业务的应用级对象存储控制面：预签名直传、配额与审计、回收站与对账，数据面不经过平台。

![管理端 · 应用管理](assets/应用管理.png)

## 📋 目录

- [项目简介](#项目简介)
- [技术栈](#技术栈)
- [项目结构](#项目结构)
- [环境要求](#环境要求)
- [快速开始](#快速开始)
- [配置说明](#配置说明)
- [部署指南](#部署指南)
- [API 文档](#api-文档)
- [常见问题](#常见问题)
- [附录 A：实施前环境核查结论](#附录-a实施前环境核查结论)

## 项目简介

业务方通过平台申请应用（租户），拿到 appKey/appSecret 后由服务端签名调用 OpenAPI；文件读写使用平台签发的预签名 URL 直连 MinIO，平台只承担控制面（建单、配额、状态机、审计），因此 1GiB 级上传不占平台带宽。

### 核心功能

- [x] Maven 多模块骨架、UTF-8 与日志基线、10 张表建表脚本与初始管理员（M0）
- [x] 管理端 6 页静态效果图（docs/mockups，浏览器直接打开，已确认）
- [x] 双链路安全：OpenAPI HMAC 签名 + 管理端会话/CSRF（M2）
- [x] 应用管理：密钥生成/重置、配额初始化、类型白名单（M3）
- [x] 普通上传：预签名 PUT、秒传、配额预占与转正（M4）
- [x] 分片上传：partSize 策略、断点续传、服务端 ListParts 核对（M5）
- [x] 文件域：下载 URL、软删与 7 天恢复、物理回收（M6）
- [x] 审计、每日对账与人工处置、配额看板（M7）
- [x] Java SDK（Java 8 字节码）（M8）
- [x] 浏览器直传示例与桶 CORS/ILM 脚本（M9：示例与脚本已交付；M11 本地浏览器普通/1GiB 续传已通过（本地 CORS 代理）；业务域名与桶级 CORS 待运维）
- [x] 管理端 6 页（M10：登录、6 页、应用创建/编辑/启停/重置密钥、文件详情、会话 abort、对账四类处置均已通过浏览器与真实数据验收）
- [x] 端到端验收（M11 本地收口：203 全量；1GiB SDK/浏览器；越权；配额并发；秒传真实对象；同片重传；下载 URL 批量/过期/匿名；ShedLock/双实例；部署/SDK 文档。环境/长时阻塞：#6/#11、严格抓包、公网/CORS，见 docs/m11-acceptance.md §7）

## 技术栈

| 分类 | 技术 | 版本 |
| --- | --- | --- |
| 运行环境 | JDK | 17（SDK 产物 Java 8 字节码） |
| 构建 | Maven | 3.9.8 |
| 后端框架 | Spring Boot | 3.3.5 |
| 持久层 | MyBatis-Plus | 3.5.7 |
| 数据库 | MySQL | 8.0（本地 8.0.37） |
| 缓存 | Redis | 7（本地开发 6.2.6，兼容） |
| 会话共享 | Spring Session Data Redis | Boot 管理版本 |
| 对象存储 | MinIO | RELEASE.2025-02-07T23-21-09Z（本地） |
| MinIO 客户端 | minio-java | 8.5.17 |
| 分布式锁 | Redisson / ShedLock | 3.34.1 / 5.16.0 |
| 接口文档 | Knife4j（OpenAPI3） | 4.5.0 |
| 管理端前端 | Vue 3 / Vite / Element Plus | 3.5 / 7.1 / 2.14.9 |

## 项目结构

```text
oss/
├── os-platform-parent/            # 后端 Maven 聚合根（仓库根不放 pom）
│   ├── pom.xml                    # parent：统一依赖版本
│   ├── os-platform-common/        # 公共模块：响应体、异常、常量、工具
│   ├── os-platform-framework/     # 框架模块：安全、持久化、缓存、消息与 Web 全局配置
│   └── os-platform-server/        # 服务模块：启动类与业务代码
│       └── src/main/
│           ├── java/com/osplatform/platform/
│           └── resources/         # application.yml、logback-spring.xml
├── os-platform-client/            # Java SDK（maven.compiler.release=8）
├── os-platform-example/           # 浏览器直传示例服务端（端口 8082）
├── os-platform-admin/             # 管理端前端（Vue 3 + Element Plus，端口 8848）
├── assets/                        # README 截图等 UI 资源
├── scripts/
│   └── minio/                     # 桶初始化：CORS / ILM / 私有策略
├── docs/
│   ├── db/                        # 人工执行的建表与初始化脚本
│   ├── mockups/                   # 管理端 6 页静态效果图（style.css + mockup.js）
│   ├── m11-acceptance.md           # M11 验收记录（全量回归、坑点矩阵、待补项）
│   ├── deployment.md               # 部署手册（DB/MinIO/CORS/双实例/反代/备份）
│   ├── sdk-integration.md          # Java SDK 对接文档
│   ├── 对象存储平台（MinIO 底座）概要设计.md
│   ├── detailed-design.md
│   └── development-plan.md
├── logs/                          # 运行日志输出（git 忽略）
└── .vscode/                       # settings.json、launch.json（UTF-8 与调试）
```

## 环境要求

- JDK 17（当前使用 17.0.11）
- Maven 3.9+（当前使用 3.9.8）
- MySQL 8.0+、Redis 6.2+（生产按设计使用 Redis 7）、MinIO（S3 API 可达）
- Docker + Docker Compose（仅用于本地起中间件与集成测试，可选）

## 快速开始

### 1. 准备中间件

本机需自备 MySQL 8.0+、Redis 6.2+、MinIO（S3 API 可达），按「配置说明」设置 `OS_*` 环境变量指向实际实例：

- MySQL：建库 `os_platform`，按「导入数据库脚本」执行 001~005
- Redis：默认 `127.0.0.1:6379`
- MinIO：默认 `127.0.0.1:9000`，需预先创建私有桶与公开桶，否则预签名 PUT 会报 `NoSuchBucket`

```bash
mc alias set local http://127.0.0.1:9000 <AccessKey> <SecretKey>
mc mb --ignore-existing local/os-platform
mc anonymous set none local/os-platform
mc mb --ignore-existing local/os-platform-public
mc anonymous set download local/os-platform-public
```

`os-platform` 为私有桶（`OS_MINIO_BUCKET`），`os-platform-public` 承载 `visibility=public` 对象（`OS_MINIO_PUBLIC_BUCKET`），整桶匿名只读。完整桶策略、CORS 与 ILM 见 `docs/deployment.md` 第 4 章与 `scripts/minio/init-bucket.sh`。

### 2. 导入数据库脚本（人工执行，顺序固定）

```bash
mysql -u root -p --default-character-set=utf8mb4 < docs\db\001_schema.sql
mysql -u root -p --default-character-set=utf8mb4 < docs\db\002_init_admin.sql
mysql -u root -p --default-character-set=utf8mb4 < docs\db\003_audit_action_comment.sql
mysql -u root -p --default-character-set=utf8mb4 < docs\db\004_object_key_index.sql
mysql -u root -p --default-character-set=utf8mb4 < docs\db\005_visibility.sql
```

PowerShell 不支持 `<` 输入重定向，改用：`cmd /c "mysql -u root -p --default-character-set=utf8mb4 < docs\db\001_schema.sql"`。

已执行过 001~004 的存量库升级时，只需再执行 `005_visibility.sql`（新增 `os_file.visibility` 列与 `os_object` 的 `uk_bucket_key` 唯一键，开启公开直链能力）。

`--default-character-set=utf8mb4` 不能省略：Windows 下 mysql 客户端默认按 GBK 解析脚本，中文表/字段注释会写入乱码。

初始管理员 `admin / OsAdmin@2026`，上线前必须用 `PasswordTool` 重新生成哈希替换 `docs\db\002_init_admin.sql` 中的值：

```bash
mvn -f os-platform-parent/pom.xml -pl os-platform-server exec:java -Dexec.args="新密码"
```

### 3. 启动后端

```bash
mvn -f os-platform-parent/pom.xml -pl os-platform-server spring-boot:run
```

启动后健康检查：`http://localhost:8080/actuator/health`；日志统一落仓库根 `logs/`。

### 4. 运行测试

```bash
mvn -f os-platform-parent/pom.xml test -Dmaven.test.skip=false
```

打包默认跳过测试（`maven.test.skip=true`），需要验证时必须显式覆盖该参数。

## 浏览器直传示例（M9）

示例服务端（`os-platform-example`，端口 8082）持有 appKey/appSecret，页面只调用示例服务端与 MinIO 预签名地址，浏览器不接触密钥。

### 1. 初始化桶（运维执行一次）

先安装 MinIO Client 并配置别名，再传入示例页与业务前端的来源：

```bash
mc alias set local http://127.0.0.1:9000 <AccessKey> <SecretKey>
MC_ALIAS=local BUCKET=os-platform \
  ALLOWED_ORIGINS=http://localhost:8082,https://app.example.com \
  bash scripts/minio/init-bucket.sh
```

脚本做三件事：私有桶（无匿名访问）、CORS（`PUT,GET,HEAD`，`ExposeHeaders: ETag`）、ILM `AbortIncompleteMultipartUpload`（默认 1 天）。`mc ilm rule import` 会覆盖桶上既有 ILM 规则，执行前确认。

`mc cors set` 只接受 XML，脚本按来源生成 XML；当前 MinIO RELEASE.2025-02-07T23-21-09Z 的 `PutBucketCors` 返回 NotImplemented，CORS 步骤会失败，浏览器验收使用本地临时 CORS 代理（不进入生产）。生产需升级 MinIO 或使用数据面反代注入 CORS/ETag。

业务前端域名未提供前，CORS 只包含示例页；M11 已用 `http://localhost:8082` 完成浏览器普通与 1GiB 中断续传验收，正式业务域名仍需运维补充。

### 2. 启动示例服务端

```bash
export OS_EXAMPLE_PLATFORM_ENDPOINT=http://127.0.0.1:8080
export OS_EXAMPLE_APP_KEY=<appKey>
export OS_EXAMPLE_APP_SECRET=<appSecret>
mvn -f os-platform-example/pom.xml spring-boot:run
```

Windows cmd 用 `set VAR=value`，PowerShell 用 `$env:VAR='value'`；appKey/appSecret 未配置时应用启动失败。打开 `http://localhost:8082/`。示例不在后端反应堆内，首次运行前先把 parent 与 SDK 装进本地仓库：`mvn -f os-platform-parent/pom.xml install`、`mvn -f os-platform-client/pom.xml install`。

### 3. 页面操作

- 选择文件后自动生成 bizKey 并写入 `localStorage`；刷新后选择同一文件可续传，页面只补 `missing` 分片。
- sha256 可选：应用开启秒传且填写已知 SHA-256 时命中秒传；浏览器不做整文件哈希。
- 分片并发 4，进度按已传字节聚合；读取 PUT 响应头 ETag 需要桶 CORS `ExposeHeaders: ETag`。
- 完成后 fileId 可复制到「下载」区域签发 300 秒下载 URL。

### 4. 安全边界

- 页面不持有 appSecret，不直接调用平台 OpenAPI；控制面签名只在示例服务端完成。
- 数据面直连 MinIO 预签名 URL，平台只承担建单、配额与状态机。
- 该模块仅用于演示，生产接入需由业务后端实现同样的服务端签名与鉴权。

## 管理端前端（M10）

`os-platform-admin/` 基于 pure-admin-thin 6.2.0（Vue 3 + Vite 7 + Element Plus 2.14.9 + TS + Pinia + Axios）。

```bash
cd os-platform-admin
pnpm install
pnpm dev      # http://localhost:8848，/admin/v1 代理到 8080
pnpm build    # 产物 dist/
```

未全局安装 pnpm 时，把 `pnpm` 换成 `npx pnpm@9.15.9` 即可（如 `npx pnpm@9.15.9 install`），不改全局环境。nvm-windows 的 pnpm 装在当前 Node 版本目录，`nvm use` 换版本后需在该版本下重新执行 `npm i -g pnpm@9.15.9`。

- 认证：HttpSession Cookie + CSRF（`XSRF-TOKEN` Cookie → `X-XSRF-TOKEN` 头）；写请求自动携带 `Idempotency-Key` 与 `Content-Digest`。
- 页面：应用管理、文件浏览、上传会话、审计日志、对账报告、配额看板；6 页已实现；登录、6 页加载、应用 CRUD、文件详情、会话 abort、对账四类处置均已通过浏览器与真实数据验收。
- UI 基线：`docs/ui-baseline-admin.md`；页面内容以 `docs/mockups/` 已确认效果图为准。

## 配置说明

全部配置支持环境变量覆盖，默认值面向本地开发：

| 配置项 | 说明 | 默认值 |
| --- | --- | --- |
| `OS_DB_URL` | MySQL JDBC 地址 | `jdbc:mysql://127.0.0.1:3306/os_platform?...` |
| `OS_DB_USERNAME` / `OS_DB_PASSWORD` | 数据库账号 | `root` / `os_dev_pass` |
| `OS_REDIS_HOST` / `OS_REDIS_PORT` / `OS_REDIS_PASSWORD` / `OS_REDIS_DATABASE` | Redis 连接 | `127.0.0.1` / `6379` / 空 / `0` |
| `OS_MINIO_INTERNAL_ENDPOINT` | 平台服务端调用 MinIO 的地址（内网） | `http://127.0.0.1:9000` |
| `OS_MINIO_PUBLIC_ENDPOINT` | 预签名 URL 的签发地址（必须等于实际访问地址） | `http://127.0.0.1:9000` |
| `OS_MINIO_ACCESS_KEY` / `OS_MINIO_SECRET_KEY` | MinIO 凭证 | `osadmin` / `osadmin123` |
| `OS_MINIO_BUCKET` | 单桶名 | `os-platform` |
| `OS_MINIO_REGION` | MinIO 区域（显式配置后预签名不访问服务端） | `us-east-1` |
| `OS_MINIO_SSE_ENABLED` | 是否启用 SSE-S3（需 KMS/KES） | `false` |
| `OS_MASTER_KEY` | Base64 32 字节 AES-GCM 主密钥（appSecret 加密） | 空，M3 前必须配置 |
| `OS_PRESIGN_PUT_TTL_SECONDS` | 普通上传 URL 有效期 | `600` |
| `OS_PRESIGN_PART_TTL_SECONDS` | 分片上传 URL 有效期 | `3600` |
| `OS_PRESIGN_GET_TTL_SECONDS` | 下载 URL 默认有效期 | `300` |
| `OS_UPLOAD_SESSION_IDLE_HOURS` | 上传会话空闲超时 | `24` |
| `OS_RECYCLE_RETENTION_DAYS` | 回收站保留天数 | `7` |
| `OS_AUDIT_RETENTION_DAYS` | 审计保留天数 | `180` |

`internal-endpoint` 与 `public-endpoint` 必须分别对应内网地址与业务实际访问地址，混用会导致 `SignatureDoesNotMatch`。

## 部署指南

```bash
mvn -f os-platform-parent/pom.xml clean package
java -Dfile.encoding=UTF-8 -jar os-platform-parent/os-platform-server/target/os-platform-server-1.0.0-SNAPSHOT.jar
```

- 日志：`logs/os-platform.log`，按天 + 100MB 滚动，保留 30 天、总量上限 5GB。
- 健康检查：`/actuator/health`，仅暴露该端点。
- 生产环境设置 `knife4j.production=true` 关闭在线文档；MinIO Console 端口不得对外暴露。

完整的数据库、MinIO 桶/CORS/ILM、双实例、反向代理、备份与已知限制见 [docs/deployment.md](docs/deployment.md)；业务侧接入见 [docs/sdk-integration.md](docs/sdk-integration.md)。

## API 文档

Knife4j 在线文档：`http://localhost:8080/doc.html`（OpenAPI 与管理端分两个分组）。

## 常见问题

**Q: PowerShell 执行 `mysql ... < file` 报「运算符 '<' 保留」？**
A: PowerShell 不支持输入重定向，改用 `cmd /c "mysql -u root -p < docs\db\001_schema.sql"`。

**Q: 启动报 MySQL/Redis/MinIO 连接被拒绝？**
A: 确认对应端口已监听，并按「配置说明」用 `OS_*` 环境变量指向实际实例。

**Q: 本地 Redis 是 6.2.6，与设计的 7 不一致？**
A: 平台使用的命令（SETNX/Lua/过期）在 6.2 与 7 上行为一致，本地开发可用 6.2.6；生产按设计部署 7。

**Q: `mvn test` 没有执行任何测试？**
A: 打包默认跳过测试，运行测试需 `mvn test -Dmaven.test.skip=false`。

**Q: 在 IDE 后台任务或某些终端里构建，报大量 getter/setter「找不到符号」？**
A: 该终端可能用的是 JDK 23+（javac 默认不再隐式启用注解处理），Lombok 全部失效；改用项目基线 JDK 17 的终端执行 `mvn`，或只用 JDK 17 的 `java.exe` 启动产物。

**Q: 启动报 `Access denied for user 'root'`？**
A: 默认密码取自 `application.yml` 中 `OS_DB_PASSWORD` 的缺省值，与实际 MySQL 不一致时用环境变量覆盖。

## 附录 A：实施前环境核查结论

对应详细设计 §11.2 的 8 项核查，2026-11-30 实测结论：

| # | 核查项 | 结论 | 阻塞标注 |
| --- | --- | --- | --- |
| 1 | MinIO 版本与磁盘形态 | 本地容器 `RELEASE.2025-02-07T23-21-09Z`，单节点单盘（Docker Desktop）；生产形态待运维确认 | 不阻塞开发；影响容量规划 |
| 2 | KMS/KES 可用性（SSE-S3） | 本地无 KES，`OS_MINIO_SSE_ENABLED=false`；生产待运维确认 | 不阻塞；开启 SSE 前需确认 |
| 3 | 平台专用凭证权限边界 | 本地使用 MinIO root 账号（仅开发）；生产需运维创建仅含 S3 读写/分片的专用用户 | 阻塞生产部署 |
| 4 | 单机剩余容量与桶共用磁盘 | 本地 D 盘剩余约 220 GiB（2026-11-30 统计）；生产容量与桶共用磁盘待运维确认 | 不阻塞开发 |
| 5 | public endpoint 公网可达（TLS） | 本地 internal=public=`http://127.0.0.1:9000`；公网地址待运维提供，M2 实测 | 阻塞公网验收（M11-4） |
| 6 | 公网域名、证书、带宽、反代限流与请求体上限 | 待运维提供并评审（请求体 ≥4200m、`proxy_request_buffering off`、不重写 Host） | 阻塞公网验收（M11-4） |
| 7 | MinIO Console 端口隔离 | 本地 9001 暴露；生产需确认 9001 不对公网开放 | 阻塞公网验收（M11-4） |
| 8 | 业务前端域名清单（CORS） | 待业务方提供，M9 配置桶 CORS 前关闭 | 阻塞 M9 浏览器验证 |

本地已具备：JDK 17.0.11、Maven 3.9.8、Docker 27.1.1、MySQL 8.0.37、Redis 6.2.6、MinIO 2025-02-07 版本；Node.js 22.22.2 已安装，pnpm 9.15.9 已全局安装（nvm-windows 22.22.2 版本目录下，切换 Node 版本需在该版本重装）。未安装 pnpm 时前端脚本可用 `npx pnpm@9.15.9` 替代。
