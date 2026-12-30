# AGENTS.md（项目开发说明）

> **必须先读 `docs/RULES.md`，并在首次回复中写明已读的版本号（如"已读 RULES v1.1"）。**
> 本文件只补充 `yu-fridgechef` 项目的信息，不得放宽 `docs/RULES.md` 的红线。
> 只写稳定内容；任务进度放在批次任务卡里，不写在这里。

## 1. 项目简介

**基于 Spring AI 的智能冰箱库存与配餐系统（`yu-fridgechef`）**，面向家庭及高校宿舍多成员用户群体，采用前后端分离架构（**先后端，后前端**），提供家庭/宿舍多成员空间与饮食忌口画像管理、标准食材字典、基于 Spring AI Structured Output 的小票文本/口语描述结构化入库、保质期倒计时看板与多级临期分级预警、基于 Spring AI 动态配餐决策与 Tool Calling 的库存自动扣减及缺料采购清单生成，以及食材消耗趋势、临期浪费率与高频菜谱偏好的 ECharts 数据可视化统计。

## 2. 技术栈

- **后端**（先于前端完成全部业务批次与单元测试）：
  - Java 21 + Spring Boot `4.1.1`（`spring-boot-starter-webmvc`、`spring-boot-starter-validation`）
  - AI 框架：Spring AI `2.0.3`（`spring-ai-bom`，接入 OpenAI 兼容大模型接口，核心使用 `ChatClient`、Structured Output 与 Tool Calling）
  - 持久层：PostgreSQL（数据库名 `yu_fridgechef_db`）+ MyBatis-Plus `3.5.18`（`mybatis-plus-spring-boot4-starter` + `mybatis-plus-jsqlparser`，**禁止换用 Boot 3 starter**）
  - 缓存与邮件：Redis（`spring-boot-starter-data-redis` + `commons-pool2`）、Mail（`spring-boot-starter-mail`）
  - 工具库：Hutool `5.8.48`（`hutool-all`，提供 BCrypt、JWT 等）、Lombok
- **前端**（后端核心与全量接口稳定后统一进入设计与开发）：
  - Node `^22.18.0 || >=24.12.0`
  - Vue `^3.5.42` + TypeScript `~6.0.0` + Vite `^8.2.2`
  - 状态与路由：Pinia `^4.0.3` + Vue Router `^5.3.1`
  - UI、请求与可视化：`element-plus`、`@element-plus/icons-vue`、`axios`、`echarts`
  - 代码检查与格式化：Oxlint + ESLint 10 + Prettier 3

## 3. 目录结构

```text
yu-fridgechef/
├── docs/                                # 规则与设计文档（RULES.md、AGENTS.md、功能架构与开发任务书.md 等）
├── backend/                             # Spring Boot 后端工程（基础包 com.yudi.backend）
│   ├── sql/                             # 数据库初始化与增量变更脚本（init.sql 及 YYYYMMDD-序号-描述.sql）
│   └── src/main/java/com/yudi/backend/
│       ├── common/                      # BaseResponse、ErrorCode、PageResult、UserContext
│       ├── exception/                   # BusinessException、ThrowUtils、GlobalExceptionHandler
│       ├── config/                      # MybatisPlusConfig、WebMvcConfig、SpringAiConfig 等配置类
│       ├── ai/                          # Spring AI 提示词模板、结构化输出 DTO、Tool Calling 工具注册
│       ├── controller/                  # HTTP 接口层（用户端 / 空间协同 / 管理员端）
│       ├── service/ & service/impl/     # 业务逻辑层（含临期扫描定时任务）
│       ├── mapper/                      # MyBatis-Plus Mapper
│       ├── entity/                      # 数据库实体
│       ├── dto/ & vo/                   # 请求与响应对象
│       ├── handler/                     # JWT 鉴权拦截器、空间权限拦截器、TypeHandler 等
│       └── util/                        # JWT、邀请码、保质期计算、单位换算等工具类
└── frontend/                            # Vue 3 + Vite 前端工程
    └── src/
        ├── api/                         # 后端接口封装（统一 Axios 拦截器）
        ├── components/                  # 公共与业务组件（保质期徽章、AI 入库弹窗、菜谱卡片等）
        ├── composables/                 # 组合式函数
        ├── router/                      # 路由定义（含登录与角色守卫）
        ├── stores/                      # Pinia 状态管理（用户态、当前活跃空间态）
        ├── styles/                      # 全局样式与设计令牌
        └── views/                       # 冰箱看板、AI 入库、配餐决策、采购清单、统计分析、空间与后台视图
```

## 4. 启动与构建命令

> 统一使用 PowerShell 5.1 语法，不使用 `&&` 或 `||`。

- **后端编译**（工作目录：`backend`）：
  ```powershell
  .\mvnw.cmd -q test-compile
  ```
- **后端测试**（工作目录：`backend`）：
  ```powershell
  .\mvnw.cmd test
  ```
- **后端启动**（工作目录：`backend`）：
  ```powershell
  .\mvnw.cmd spring-boot:run
  ```
- **前端安装依赖**（工作目录：`frontend`）：
  ```powershell
  npm install
  ```
- **前端开发启动**（工作目录：`frontend`）：
  ```powershell
  npm run dev
  ```
- **前端类型检查、代码检查与构建**（工作目录：`frontend`）：
  ```powershell
  npm run type-check
  npm run lint
  npm run build-only
  ```

## 5. 端口

- **后端服务**：`8085`
- **前端开发服务**：`5175`（`vite.config.ts` 开启 `strictPort: true`，`/api` 代理转发至 `http://localhost:8085`）
- **PostgreSQL**：`5432`（数据库名：`yu_fridgechef_db`）
- **Redis**：`6379`

## 6. 配置文件分工

后端 `backend/src/main/resources/` 仅保留以下两份配置（不额外增加其他 profile 或 `.example` 文件）：

- **`application.yml`**（纯非敏感配置，可提交 Git）：
  - 服务端口（`server.port: 8085`）、应用名（`yu-fridgechef-backend`）、默认激活 `local` profile
  - PostgreSQL 驱动名与连接时区（`Asia/Shanghai`）、Jackson 时区与日期格式
  - MyBatis-Plus 通用配置（驼峰映射、主键策略、Mapper XML 路径）
  - CORS 允许来源（`http://localhost:5175`、`http://127.0.0.1:5175`）
  - 非敏感业务参数（验证码 TTL/冷却、默认临期分级天数、临期扫描 Cron 表达式、AI 请求超时与重试参数等）
- **`application-local.yml`**（敏感与环境配置，已在 `.gitignore` 中忽略；**已授权 Coding Agent 初始化创建并从同级参考项目拷贝复用 PostgreSQL、Redis、Mail 等通用配置**，对齐数据库名 `yu_fridgechef_db`，禁止在回复/日志/汇报中输出任何真实值，禁止提交 Git）：
  - `spring.datasource`（PostgreSQL `yu_fridgechef_db` URL、用户名、密码）
  - `spring.data.redis`（Redis 连接与 Lettuce 连接池配置）
  - `spring.mail`（SMTP 主机、端口、发件账号、授权码及超时/TLS 属性）
  - `spring.ai.openai`（大模型 `base-url`、`api-key`、`chat.options.model` 等完整配置段）
  - `app.jwt`（JWT 签名密钥 `secret`）

## 7. 业务规则入口

- 全量功能架构与开发任务书：`docs/功能架构与开发任务书.md`
- 通用数据库设计规范：`docs/Database Design Principles.md`
- 项目背景与课题说明：`docs/Project Background.txt`
- 通用开发规则与安全红线：`docs/RULES.md`

## 8. 项目特有约定

- **研发顺序与代码质量门禁（`/ponytail`）**：
  - 严格执行**先后端、后前端**的前后端分离开发顺序，按批次验收通过后再推进下一批次。
  - 所有 Coding Agent 在完成编码或重构任务交付前，**必须执行 `/ponytail` 代码质量优化与自检**（消除冗余抽象、无用代码、过度设计与潜在并发/空指针缺陷，保持最小清晰改动）。
- **SQL 目录与建表规范**：
  - 数据库脚本统一放在 `backend/sql/`，全量初始化脚本为 `backend/sql/init.sql`，增量脚本按 `YYYYMMDD-序号-描述.sql` 命名。
  - 不使用数据库外键约束与触发器；引用完整性、空间权限校验与关联清理统一由 Service 层在事务内完成。
- **删除策略与库存审计**：
  - **库存流水（`inventory_log`）、烹饪记录（`cooking_record`）**：作为统计分析与浪费率核算依据，**只增不删**。
  - **库存批次（`inventory_item`）**：消耗完毕或报损后置为终态（`CONSUMED` / `DISCARDED`），保留历史用于统计；仅误录且无关联流水时允许物理删除。
  - **标准食材字典（`ingredient_dict`）**：已被引用的字典项采用停用（`enabled = false`），不物理删除。
  - **采购清单项、空间收藏菜谱**：允许物理删除。
- **时间与时区**：
  - JVM、数据库连接、Jackson 统一固定为 `Asia/Shanghai`；数据库时间戳统一使用 `TIMESTAMPTZ`（Java 对应 `OffsetDateTime`），保质期/生产日期使用 `DATE`（Java 对应 `LocalDate`）；`created_at` / `updated_at` 由 `MybatisPlusConfig` 自动填充。
- **统一响应与异常体系**：
  - **单一出口**：业务代码只返回 `BaseResponse.success(...)`，禁止在 Controller / Service 中手工返回 `BaseResponse.error(...)`。
  - **单一异常类**：全项目只使用 `BusinessException`，禁止按业务模块新建 `XxxException` 子类；新增错误只在 `ErrorCode` 枚举中追加（按 HTTP 语义分段 `400/401/403/404/409/500`）。
  - **统一抛出入口**：条件守卫统一使用 `ThrowUtils.throwIf(...)` 的既有 3 个重载，禁止新增 `throwIfNot` / `throwIfNull` / `throwIfBlank` 等变体，禁止手写 `if (...) { throw new BusinessException(...); }`。
  - **日志与脱敏**：业务异常由 `GlobalExceptionHandler` 记 `WARN` 且不打堆栈；未预期异常记 `ERROR` 并打堆栈，对外统一返回通用提示，禁止把 `e.getMessage()`、SQL 或第三方 API Key 拼入对外文案。
  - **编程错误**：枚举 `default`、非法内部状态直接抛 `IllegalStateException`，不伪装成业务参数错误。
- **Spring AI 调用安全与兜底**：
  - 所有大模型调用（Structured Output 入库解析、动态配餐推荐、Tool Calling 执行）统一收口在 `ai/` 包中，设置明确超时时间；外部模型超时、限流或返回不可解析 JSON 时记录详细 `log.error` 并翻译为脱敏的 `BusinessException(ErrorCode.SERVICE_UNAVAILABLE, ...)`。
  - Tool Calling 工具方法执行库存扣减时，必须在数据库事务内做二次权限校验（校验 `spaceId` 归属）与库存乐观锁/余量校验，防止大模型幻觉导致跨空间越权或负库存。
- **邮件发送与测试防退信约定**：
  - 本地测试与联调阶段，对不存在或保留测试域名邮箱（如 `.local` / `.test` / `.example` / `@example.com` 等）或开启 `app.mail.dry-run=true` 时，禁止向真实 SMTP 投递，改为输出结构化日志（脱敏记录收件人、主题与关键内容），避免触发发信邮箱退信风控。
  - 定时任务批量发信（如每日临期汇总邮件）必须做**单收件人/单空间异常隔离**，单个无效邮箱退信或发送失败仅记 `WARN/ERROR` 日志，严禁阻断其余空间预警落库与发信流程。
