# 对象存储平台（MinIO 底座）

> 面向内部业务的应用级对象存储控制面：预签名直传、配额与审计、回收站与对账，数据面不经过平台。

## 📋 目录

- [项目简介](#项目简介)
- [界面预览](#界面预览)
- [技术栈](#技术栈)
- [项目结构](#项目结构)
- [环境要求](#环境要求)
- [快速开始](#快速开始)
- [配置说明](#配置说明)
- [部署指南](#部署指南)
- [常见问题](#常见问题)

## 项目简介

业务方通过平台申请应用（租户），拿到 appKey/appSecret 后由服务端签名调用 OpenAPI；文件读写使用平台签发的预签名 URL 直连 MinIO，平台只承担控制面（建单、配额、状态机、审计），因此 1GiB 级上传不占平台带宽。

### 核心功能

- √ Maven 多模块骨架、UTF-8 与日志基线、10 张表建表脚本与初始管理员（M0）
- √ 双链路安全：OpenAPI HMAC 签名 + 管理端会话/CSRF（M2）
- √ 应用管理：密钥生成/重置、配额初始化、类型白名单（M3）
- √ 普通上传：预签名 PUT、秒传、配额预占与转正（M4）
- √ 分片上传：partSize 策略、断点续传、服务端 ListParts 核对（M5）
- √ 文件域：下载 URL、软删与 7 天恢复、物理回收（M6）
- √ 审计、每日对账与人工处置、配额看板（M7）
- √ Java SDK（Java 8 字节码）（M8）
- √ 浏览器直传示例与桶 CORS/ILM 脚本（M9；示例与脚本已交付，本地浏览器普通与 1GiB 续传已通过本地 CORS 代理，业务域名与桶级 CORS 待运维）
- √ 管理端 6 页（M10；登录、6 页、应用 CRUD、文件详情、会话 abort、对账四类处置均已通过浏览器与真实数据验收）
- √ 端到端验收（M11；203 全量、1GiB SDK/浏览器、越权、配额并发、秒传真实对象、同片重传、下载 URL 批量/过期/匿名、ShedLock 双实例、部署/SDK 文档已在本地收口；严格抓包与公网/CORS 待补，见 `docs/m11-acceptance.md` §7）

## 界面预览

管理端 6 页，下图为已确认的应用管理页；其余页面见 `docs/mockups/` 效果图。

### 管理后台

| 应用管理 |
| ---- |
| <img src="assets/admin-app-list.png" width="900" alt="管理后台应用管理页：筛选条件、应用列表与新建应用入口" /> |

## 技术栈

| 分类 | 技术 | 版本 |
| --- | --- | --- |
| 运行环境 | JDK | 17（SDK 产物 Java 8 字节码） |
| 构建 | Maven | 3.9.8 |
| 后端框架 | Spring Boot | 3.3.5 |
| 持久层 | MyBatis-Plus | 3.5.7 |
| 数据库 | MySQL | 8.0（本地 8.0.37） |
| 缓存 | Redis | 7（本地开发 6.2.6，兼容） |
| 会话共享 | Spring Session Data Redis | Boot 3.3.5 管理版本 |
| 对象存储 | MinIO | RELEASE.2025-02-07T23-21-09Z（本地） |
| MinIO 客户端 | minio-java | 8.5.17 |
| 分布式锁 | Redisson / ShedLock | 3.34.1 / 5.16.0 |
| 接口文档 | Knife4j（OpenAPI3） | 4.5.0 |
| 管理端前端 | Vue 3 / Vite / Element Plus | 3.5.22 / 7.1.12 / 2.14.9 |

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
├── assets/                        # README 界面预览截图（admin-app-list.png）
├── scripts/
│   └── minio/                     # 桶初始化：CORS / ILM / 私有与公开桶策略
├── docs/
│   ├── db/                        # 人工执行的建表与初始化脚本 001~005
│   ├── mockups/                   # 管理端 6 页静态效果图（style.css + mockup.js）
│   ├── images/                    # 文档配图
│   ├── deployment.md              # 部署手册（DB/MinIO/CORS/双实例/反代/备份）
│   ├── sdk-integration.md         # Java SDK 对接文档
│   ├── m11-acceptance.md          # M11 验收记录（全量回归、坑点矩阵、待补项）
│   ├── ui-baseline-admin.md       # 管理端 UI 基线
│   ├── development-plan.md        # 开发计划
│   ├── detailed-design.md         # 详细设计
│   └── 对象存储平台（MinIO 底座）概要设计.md
├── logs/                          # 运行日志输出（git 忽略）
└── .vscode/                       # settings.json、launch.json（UTF-8 与调试）
```

## 环境要求

- JDK 17+（当前使用 17.0.11）；Maven 3.9+（当前使用 3.9.8）
- MySQL 8.0+（当前 8.0.37）、Redis 6.2+（当前 6.2.6，生产按设计使用 Redis 7）、MinIO（S3 API 可达）
- Node.js 20.19+ 或 22.13+，pnpm 9+（当前 Node 22.22.2、pnpm 9.15.9；未装 pnpm 时前端命令用 `npx pnpm@9.15.9` 替代，不改全局环境）
- Docker + Docker Compose（仅用于本地起中间件与集成测试，可选）

## 快速开始

### 后端

```bash
# 1. 导入建表与初始化脚本（一次）；PowerShell 不支持 <，改用 cmd /c "mysql -u root -p < docs\db\001_schema.sql"
mysql -u root -p --default-character-set=utf8mb4 < docs/db/001_schema.sql
mysql -u root -p --default-character-set=utf8mb4 < docs/db/002_init_admin.sql
mysql -u root -p --default-character-set=utf8mb4 < docs/db/003_audit_action_comment.sql
mysql -u root -p --default-character-set=utf8mb4 < docs/db/004_object_key_index.sql
mysql -u root -p --default-character-set=utf8mb4 < docs/db/005_visibility.sql

# 2. 改配置：os-platform-parent/os-platform-server/src/main/resources/application.yml（数据库、Redis、MinIO 连接，见「配置说明」）

# 3. 准备私有桶与公开桶，否则预签名 PUT 报 NoSuchBucket
mc alias set local http://127.0.0.1:9000 <AccessKey> <SecretKey>
mc mb --ignore-existing local/os-platform
mc anonymous set none local/os-platform
mc mb --ignore-existing local/os-platform-public
mc anonymous set download local/os-platform-public

# 4. 进入后端聚合根打包，产物在 os-platform-server/target/
cd os-platform-parent
mvn -DskipTests package

# 5. 启动后端（默认 8080），日志落仓库根 logs/
java -jar os-platform-server/target/os-platform-server-1.0.0-SNAPSHOT.jar

# 6. 健康检查返回状态 UP 即启动成功；在线接口文档 http://localhost:8080/doc.html（OpenAPI 与管理端分两个分组）
curl http://localhost:8080/actuator/health
```

`--default-character-set=utf8mb4` 不能省略：Windows 下 mysql 客户端默认按 GBK 解析脚本，中文表/字段注释会写入乱码。已执行过 001~004 的存量库升级时只需执行 `005_visibility.sql`。初始管理员 `admin / OsAdmin@2026`，上线前用 `PasswordTool` 重新生成哈希替换 `docs/db/002_init_admin.sql` 中的值：`mvn -f os-platform-parent/pom.xml -pl os-platform-server exec:java -Dexec.args="新密码"`。

### 浏览器直传示例

示例服务端（`os-platform-example`，端口 8082）持有 appKey/appSecret，页面只调用示例服务端与 MinIO 预签名地址，浏览器不接触密钥。首次运行前先把 parent 与 SDK 装进本地仓库。

```bash
# 1. 安装 parent 与 SDK 到本地仓库（示例不在后端反应堆内，仅首次需要）
mvn -f os-platform-parent/pom.xml install
mvn -f os-platform-client/pom.xml install

# 2. 初始化桶（运维执行一次）：私有桶无匿名访问、CORS 暴露 ETag、ILM 清理未完成分片
MC_ALIAS=local BUCKET=os-platform \
  ALLOWED_ORIGINS=http://localhost:8082,https://app.example.com \
  bash scripts/minio/init-bucket.sh

# 3. 设置 appKey/appSecret 等环境变量（未配置时应用启动失败）；cmd 用 set，PowerShell 用 $env:VAR='value'
export OS_EXAMPLE_PLATFORM_ENDPOINT=http://127.0.0.1:8080
export OS_EXAMPLE_APP_KEY=<appKey>
export OS_EXAMPLE_APP_SECRET=<appSecret>

# 4. 启动示例服务端，浏览器打开 http://localhost:8082/
mvn -f os-platform-example/pom.xml spring-boot:run
```

`scripts/minio/init-bucket.sh` 会覆盖桶上既有 ILM 规则，执行前确认。当前 MinIO `RELEASE.2025-02-07T23-21-09Z` 的 `PutBucketCors` 返回 NotImplemented，CORS 步骤会失败，本地验收用临时 CORS 代理（不进入生产）；生产需升级 MinIO 或用数据面反代注入 CORS/ETag。业务前端域名未提供前 CORS 只包含示例页。

### 管理后台

```bash
cd os-platform-admin

# 1. 安装依赖（按 pnpm-lock.yaml 锁定版本）
pnpm install

# 2. 启动开发服务器，浏览器访问 http://localhost:8848，/admin/v1 代理到 8080
pnpm dev

# 3. 编译生产包到 dist/，由 Nginx 托管
pnpm build
```

认证为 HttpSession Cookie + CSRF（`XSRF-TOKEN` Cookie → `X-XSRF-TOKEN` 头），写请求自动携带 `Idempotency-Key` 与 `Content-Digest`。nvm-windows 下 `nvm use` 换 Node 版本后需在该版本下重新执行 `npm i -g pnpm@9.15.9`。

### 运行测试

```bash
# 打包默认跳过测试，显式覆盖参数才会执行
mvn -f os-platform-parent/pom.xml test -Dmaven.test.skip=false
```

## 配置说明

全部配置支持环境变量覆盖，默认值面向本地开发：

| 配置项 | 说明 | 默认值 |
| --- | --- | --- |
| `OS_DB_URL` | MySQL JDBC 地址 | `jdbc:mysql://127.0.0.1:3306/os_platform?...` |
| `OS_DB_USERNAME` / `OS_DB_PASSWORD` | 数据库账号 | `root` / `123456` |
| `OS_REDIS_HOST` / `OS_REDIS_PORT` / `OS_REDIS_PASSWORD` / `OS_REDIS_DATABASE` | Redis 连接 | `127.0.0.1` / `6379` / 空 / `0` |
| `OS_MINIO_INTERNAL_ENDPOINT` | 平台服务端调用 MinIO 的地址（内网） | `http://127.0.0.1:9000` |
| `OS_MINIO_PUBLIC_ENDPOINT` | 预签名 URL 的签发地址（必须等于实际访问地址） | `http://127.0.0.1:9000` |
| `OS_MINIO_ACCESS_KEY` / `OS_MINIO_SECRET_KEY` | MinIO 凭证 | `osadmin` / `osadmin123` |
| `OS_MINIO_BUCKET` | 私有桶名 | `os-platform` |
| `OS_MINIO_PUBLIC_BUCKET` / `OS_MINIO_PUBLIC_URL` | 公开桶名与公开直链前缀 | `os-platform-public` / `http://127.0.0.1:9000/os-platform-public` |
| `OS_MINIO_REGION` | MinIO 区域（显式配置后预签名不访问服务端） | `us-east-1` |
| `OS_MINIO_SSE_ENABLED` | 是否启用 SSE-S3（需 KMS/KES） | `false` |
| `OS_MASTER_KEY` | Base64 32 字节 AES-GCM 主密钥（appSecret 加密） | 内置开发值，M3 前必须替换 |
| `OS_PRESIGN_PUT_TTL_SECONDS` | 普通上传 URL 有效期 | `600` |
| `OS_PRESIGN_PART_TTL_SECONDS` | 分片上传 URL 有效期 | `3600` |
| `OS_PRESIGN_GET_TTL_SECONDS` | 下载 URL 默认有效期 | `300` |
| `OS_UPLOAD_SESSION_IDLE_HOURS` | 上传会话空闲超时 | `24` |
| `OS_RECYCLE_RETENTION_DAYS` | 回收站保留天数 | `7` |
| `OS_AUDIT_RETENTION_DAYS` | 审计保留天数 | `180` |
| `OS_MULTIPART_THRESHOLD_DEFAULT` | 默认分片阈值（字节） | `8388608` |

`internal-endpoint` 与 `public-endpoint` 必须分别对应内网地址与业务实际访问地址，混用会导致 `SignatureDoesNotMatch`。在线接口文档 `http://localhost:8080/doc.html`；生产设置 `knife4j.production=true` 关闭。

## 部署指南

```bash
# 1. 打包
mvn -f os-platform-parent/pom.xml clean package

# 2. 启动，产物为 os-platform-server/target/os-platform-server-1.0.0-SNAPSHOT.jar
java -Dfile.encoding=UTF-8 -jar os-platform-parent/os-platform-server/target/os-platform-server-1.0.0-SNAPSHOT.jar
```

- 日志：`logs/os-platform.log`，按天 + 100MB 滚动，保留 30 天、总量上限 5GB。
- 健康检查：`/actuator/health`，仅暴露该端点。
- 生产关闭在线文档（`knife4j.production=true`），MinIO Console 9001 不得对外暴露。
- 上线前需用 `PasswordTool` 替换初始管理员密码哈希、`OS_MASTER_KEY` 换成独立生成的密钥。

完整的数据库、MinIO 桶/CORS/ILM、双实例、反向代理、备份与已知限制见 [docs/deployment.md](docs/deployment.md)；业务侧接入见 [docs/sdk-integration.md](docs/sdk-integration.md)。

### 实施前环境核查结论

对应详细设计 §11.2 的 8 项核查，2026-11-30 实测：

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
