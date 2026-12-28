# 斯塔克工具数据库工具箱 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在斯塔克工具中交付“数据库连接配置管理 + 数据库备份恢复 + 数据库迁移比对”三块能力：连接配置一次维护、两个工具共用；连接密码沿用 voyage 方案并做小幅改进——浏览器用 RSA-OAEP 直接加密密码上行，附带一次性挑战值防重放；服务端使用 AES-256-GCM 加密落库，单列保存 `Base64(IV+密文)`；备份导入保持不覆盖；迁移比对工具中结构迁移与结构+数据迁移按用户显式操作对已存在目标表先 `DROP` 再重建，并保留失败残留对象的显式清理。

**Architecture:** 新增独立领域包 `com.stack.db`，内部分为 `connection`（连接配置与方言）、`secret`（密码上行解密与落库加密）、`backup`（导出/导入与日志）、`migrate`（比对与安全迁移）。后端通过 `CurrentUserContext.requireUserId()` 绑定连接归属，复用现有 `HttpSession` 会话、CSRF 与 `Result<T>` 响应体系；JDBC 连接使用短生命周期直连，不引入持久连接池。前端新增“数据库工具箱”菜单分组和两个页面，连接维护抽为共享组件，界面遵循 Stack 新规范。

**Tech Stack:** Java 21、Spring Boot 3.4.4、Spring Security 6、MyBatis Plus、Flyway、MySQL 8.4、JDBC（MySQL Connector/J、PostgreSQL JDBC、openGauss JDBC）、Vue 3、TypeScript、Pinia、Element Plus、Axios。

**Spec:** 本计划依据 2026-12-25 对话中“回到数据库备份清理与数据库迁移比对两个工具，结合配置连接管理重新梳理”的要求，参考 `app-voyage` 的数据库备份实现（`docs/数据库备份PRD.md`、`DbBackupController`、`ExportPanel`/`ImportPanel`/`LogTable`）与 `app-aicode` 的迁移比对实现（`DataMigration.vue`、`DataMigrationController`、`DatabaseDialect`）整理；实施前以本文件作为待人工审查规格。

## Global Constraints

- 所有说明和代码注释使用简体中文，代码标识符保持英文。
- 坚持最小改动；本计划不修改现有认证、工具页面与部署结构，只新增数据库工具箱所需文件并接入路由、菜单与安全配置。
- 数据库工具箱全部能力要求登录，访客访问页面跳转登录，访问接口返回 401；不得把工具接口加入 `permitAll`。
- 连接归属只使用服务端会话得到的不可变 `user_id`，禁止接收前端传入的 `empNo`、`userId` 作为权限依据；跨用户访问统一返回“资源不存在或无权限”。
- 所有 Controller 路径以 `/api` 开头，所有 JSON 接口返回 `Result<T>`；流式导出与 multipart 导入除外，但错误分支仍返回 `Result`。
- 数据库结构变更只能通过 Flyway 迁移；禁止 `TRUNCATE`、无 `WHERE` 的 `UPDATE`/`DELETE`。`DROP TABLE` 仅允许两类受限场景：① 用户在迁移比对工具中显式发起结构迁移或结构+数据迁移，经二次确认后删除并重建目标表；② 用户显式清理 Stack 任务自己创建且已登记为失败残留的对象。禁止自动、批量或针对任意已有表执行。
- 连接密码不得出现在响应、日志、异常消息、URL、Local Storage 或 Session Storage；列表和详情不返回明文、密文、完整连接串。
- 连接密码传输与落库是两层不同保护：传输层为一次性挑战 + RSA-OAEP(SHA-256) 直接加密密码（voyage 同款，增加挑战值防重放），落库层为 AES-256-GCM 加密，单列保存 `Base64(IV+密文)`（voyage 同款）。
- 数据库凭据 AES 密钥与 RSA 密钥对固定配置在后端 YAML 中，支持环境变量覆盖；不得写入前端、文档、测试断言或日志。
- 纯 HTTP 无法抵御主动中间人。应用层加密只解决被动抓包下的明文暴露与请求重放，不把纯 HTTP 宣称为安全传输边界；该风险沿用认证计划中已确认的部署责任。
- 备份导出、导入、比对、迁移均不得把整库或整表数据一次性读入 JVM 内存；服务端不长期保存备份文件，导出文件由浏览器直接接收。
- 导入与迁移默认只允许目标对象不存在时创建；目标表或目标数据已存在、主键或唯一键冲突时直接失败，不自动覆盖、不清空、不删表。
- 所有外部输入（别名、主机、端口、库名、表名、文件名、上传文件、比对范围）必须做白名单或长度校验；表名、库名只能来自服务端元数据读取结果或严格标识符校验。
- 涉及数据库工具的实现阶段，前端页面开发必须使用 `ui-ux-pro-max` 技能；本计划只做规格，不直接实现。
- **前置门槛（已完成）**：`AGENTS.md` 的 4.3 节（持久层与数据库）已补充受控 `DROP TABLE` 例外，覆盖“显式确认的结构迁移/结构+数据迁移删除并重建目标表”与“显式清理 Stack 任务创建的 `ORPHAN` 残留对象”两类场景。第 7 节（安全要求）不含 `DROP TABLE` 条款，无需修改。
- **高权限操作约束**：残留检查与显式清理属于高权限操作，必须在登录态下执行（访客调用返回 401），并按 `user_id` 严格隔离：只能查看和清理当前登录用户自己创建的 `ORPHAN` 对象、只能使用归属自己的连接；禁止跨用户、禁止匿名、禁止通过请求体传入 `userId`/`empNo` 绕过。`/api/db/cleanup/**` 不得加入 `permitAll`，写操作必须校验 CSRF，清理必须留下审计日志。
- 修改完成后必须执行与风险匹配的验证：后端 Maven 测试与打包、前端 Vitest、`vue-tsc` 与 Vite 构建。

## Review Focus

- **连接归属**：伪造请求体中的 `connectionId`、`empNo` 或 `userId`，不能读取、测试、导出、导入或迁移他人连接；所有 SQL 条件必须带 `user_id`。
- **密码两层保护**：抓包只能看到 RSA-OAEP 密文与挑战值；数据库表中只能看到 `Base64(IV+密文)` 形式的 AES-256-GCM 密文，不能还原明文；响应和日志无密码、密文与完整连接串。
- **挑战值用途与绑定**：数据库凭据挑战值必须绑定当前 `user_id`，与登录类挑战值用途隔离，一次性消费，过期、跨用途、跨用户均失败。
- **公钥接口访问边界**：`/api/db/secret/transit-key` 与 `/api/db/secret/challenge` 均要求登录，不得加入 `permitAll`（连接管理本身要求登录，无匿名获取数据库凭据公钥的场景）。
- **危险操作边界**：对照 `app-aicode` 的 `truncateTable`、`dropTable` 行为，Stack 不提供独立的清空表/删除表按钮，也不做 `TRUNCATE`；`DROP` 只出现在两处：结构迁移/结构+数据迁移经用户二次确认后删除并重建目标表，以及显式清理 Stack 任务创建的 `ORPHAN` 残留对象。两处都必须校验归属、留审计日志，不能对任意已有表执行。
- **高权限隔离**：残留清理接口未登录必须返回 401；A 用户即使拿到 B 用户的 `artifactId`、`connectionId` 或正确表名，也必须被拒绝；跨用户拒绝不得泄露对方对象是否存在（统一返回“资源不存在或无权限”）。
- **覆盖风险**：结构迁移/结构+数据迁移会删除并重建已存在的目标表，确认弹窗必须明确列出将被删除的表名并要求用户输入 `DROP` 确认；未确认不得执行。备份导入仍保持目标已存在即失败；数据迁移主键/唯一键冲突必须失败并给出明确原因，不得部分覆盖后仍报成功。
- **流式与内存**：大表导出、导入、完整比对使用游标/分批读取，JVM 堆占用不随表大小线性增长；前端不缓存完整导出内容。
- **比对正确性**：无主键表、复合主键表、不同引擎、视图/存储过程等对象必须有明确支持或跳过结论，不能静默给出“一致”。
- **导入文件边界**：首版只接收 `.sql` 文件（扩展名、文本可读性与大小校验），不要求必须是本工具导出的格式头；文件内出现 `DROP`、`TRUNCATE`、无 `WHERE` 的 `DELETE`/`UPDATE` 等危险语句时整文件拒绝。
- **GaussDB 驱动**：GaussDB/openGauss JDBC 驱动是 Java 依赖（Maven 坐标或本地 JAR），由用户自行加入 `pom.xml` 维护；实现时假设依赖已就位，不因驱动下载问题缩减支持引擎。

---

## 范围边界

本计划交付：

1. **共享数据库连接配置管理**：连接列表、新建、编辑、删除（逻辑删除）、测试连接、读取数据库列表与表列表；支持 MySQL、TDSQL、PostgreSQL、GaussDB 四个方言，其中 MySQL/TDSQL 归为 MySQL 兼容族，PostgreSQL/GaussDB 归为 PostgreSQL 兼容族。
2. **数据库备份恢复工具**：左侧导出、右侧导入；支持整库或部分表导出、视图/存储过程/触发器/函数作为独立 SQL 文件导出、导出前估算或精确统计行数与数据大小；导入支持新库全新导入与现成库导入表；导出/导入操作日志。
3. **数据库迁移比对工具**：源库/目标库选择、表清单、表结构比对、行数比对、完整数据比对、保存比对任务与结果、迁移执行（结构迁移与结构+数据迁移对已存在目标表先 `DROP` 再重建，需显式确认；仅数据迁移只允许空表）、失败残留对象的显式清理。
4. **前端页面与菜单**：`/db-tools/backup`、`/db-tools/migrate`，共享连接管理组件，登录后可见。

本计划不交付：

- 不实现 `TRUNCATE`、独立清空表按钮、强制覆盖数据、自动修复差异；`DROP` 仅用于“显式确认的结构迁移/结构+数据迁移删除并重建目标表”与“显式清理 Stack 任务创建的残留对象”两类场景。
- 不实现定时备份、备份文件服务端归档、异地存储、备份加密压缩包。
- 不实现跨引擎结构自动转换与数据转换；跨引擎只做只读比对，迁移直接拒绝。
- 不实现连接共享、团队授权、审批流；连接只属于创建它的登录用户。
- 不实现数据库工具箱的访客可用能力。

## 关键设计决策

### 1. 连接配置表只建一套

两个工具共用 `db_connection_config` 表，不各自维护连接。字段建议：

- `id VARCHAR(32)` 雪花主键
- `user_id VARCHAR(32) NOT NULL` 当前登录用户 ID
- `alias VARCHAR(64) NOT NULL` 连接别名
- `dialect VARCHAR(16) NOT NULL`：`MYSQL`、`TDSQL`、`POSTGRESQL`、`GAUSSDB`
- `host VARCHAR(255) NOT NULL`
- `port INT NOT NULL`
- `db_name VARCHAR(128)` 可选默认库
- `user_name VARCHAR(128) NOT NULL`
- `password_enc VARCHAR(512) NOT NULL` 落库密文，格式与 voyage 一致：`Base64(随机 12 字节 IV + AES-256-GCM 密文含 128 位标签)`
- `status VARCHAR(16) NOT NULL`：`ACTIVE`、`DELETED`
- `create_time`、`update_time`
- 唯一约束：`UNIQUE(user_id, alias)`。逻辑删除时把 `alias` 改写为带后缀的已删除别名（例如截断后追加 `#del#<id>`，长度不超过 64），使同一用户删除后可重新创建同名连接。

日志与任务表只保存连接快照（别名、引擎、主机、端口、库名），不保存密码、密文与 IV。

### 2. 密码传输与落库

- 传输：新增数据库凭据用途枚举（建议 `DbSecretPurpose`：`CREATE_CONNECTION`、`UPDATE_CONNECTION`、`TEST_CONNECTION`；导入流程只接收已保存的 `connectionId`，不设未使用的 `IMPORT_CONNECTION`），复用现有挑战值表 `auth_challenge`。为数据库用途增加 `user_id` 绑定（迁移中为 `auth_challenge` 增加可空 `user_id` 列，认证用途保持为空，并同步更新 `AuthChallengeEntity` 与 `AuthChallengeMapper.consume` 的可选 `user_id` 条件：`userId == null` 时匹配 `user_id IS NULL`，非空时匹配 `user_id = #{userId}`）。挑战值一次性消费、120 秒有效、用途与用户双重匹配；这是相对 voyage 唯一的一处传输改进，用于防止抓到的 RSA 密文被重放。
- 上行加密：与 voyage 相同，前端用后端下发的 RSA 公钥对密码明文做 RSA-OAEP(SHA-256, MGF1-SHA-256) 加密，后端用数据库凭据 RSA 私钥解密；数据库凭据 RSA 密钥对独立配置在 `stack.db-tools.transit.*`，不与认证密钥复用。
- 落库：与 voyage 相同，AES-256-GCM，随机 12 字节 IV，128 位认证标签，单列保存 `Base64(IV+密文)`；不做密钥版本，不做自动轮换。
- 落库密钥：`stack.db-tools.secret-key` 配置在后端 YAML（支持环境变量覆盖），对配置字符串做 SHA-256 派生为 32 字节 AES 密钥（相对 voyage“截断/补齐 32 字节”的小改进，避免短口令被补零）；不提供硬编码默认密钥，缺失时启动失败。
- 编辑：与 voyage 相同，密码留空表示保留原密文；填写新密码时重新生成 IV 并加密。
- 解密只发生在服务端建立连接的单次请求内存中，连接关闭后不缓存明文。

### 3. 连接使用方式

- 每次操作按 `connectionId` 在服务端加载并校验归属，再解密密码建立 JDBC 连接；不使用全局连接池，不缓存解密后的密码。
- 连接超时、查询超时、单次导入文件大小、单用户并发任务数均通过配置限制；默认值在计划实现时写入 YAML 并允许环境变量覆盖。
- 数据库名、表名在拼入 SQL 前必须经过标识符白名单校验（仅允许字母、数字、下划线、`$` 等安全字符并做引号转义），值参数一律使用 PreparedStatement。

### 4. 备份恢复

- 导出：使用 `StreamingResponseBody`，按表流式输出建表语句与分批 `INSERT`；不把整库读入内存。MySQL 使用游标读取（`useCursorFetch`/`fetchSize`），PostgreSQL 关闭自动提交后设置 `fetchSize` 分批读取。支持 `includeIndexes`（默认 `true`）开关；部分表导出沿用 voyage 的“一表一文件”方式分别导出。流创建阶段异常与输出流写出中断（含客户端断开）均必须落 `FAILED` 日志，避免日志永久停留在 `RUNNING`（修正 voyage 中 `exportExtra` 漏包异常处理的缺陷）。
- 文件命名：`DATABASE_<db>_<timestamp>.sql`、`TABLE_<db>_<table>_<timestamp>.sql`、`VIEW_<db>_<name>_<timestamp>.sql` 等，文件头写入格式标识、版本、引擎、导出时间与对象清单。
- 导出前统计：支持估算（元数据统计）与精确（`COUNT(*)`）两种模式；大表精确统计需提示耗时并支持取消或超时。附加对象支持先拉取清单（`GET /api/db/backup/extra-objects`）再按类型独立导出。
- 导入：`multipart/form-data` 流式接收，边读边解析边执行；首版只接收 `.sql` 文件，支持单文件或多文件（`files`，例如多张 `TABLE_*.sql` 一起导入）并按文件名规则展示待导入表标签；提供导入前分析接口 `POST /api/db/backup/analyze` 统计各表 `INSERT` 条数与文件字节数；导入前做文件格式校验、引擎一致性校验（本工具导出文件按文件头判断，外部 dump 按目标连接方言校验）、目标库/表存在性预检与冲突预检；目标已存在直接失败；主键/唯一键冲突直接失败。
- 导入文件安全：`.sql` 文件内出现 `DROP`、`TRUNCATE`、无 `WHERE` 的 `DELETE`/`UPDATE` 等危险语句时整文件拒绝并落失败日志，不执行任何语句。
- 日志表 `db_backup_transfer_log`：`id`、`user_id`、`connection_id`、`connection_alias`、`dialect`、`db_name`、`action`（`EXPORT`/`IMPORT`）、`scope`（`DATABASE`/`TABLES`/`EXTRA`）、`stat_type`（`ESTIMATE`/`EXACT`，仅导出）、`file_name`、`object_summary`、`row_count`、`byte_size`、`status`（`RUNNING`/`SUCCESS`/`FAILED`）、`duration_ms`、`error_message`、`create_time`、`update_time`。失败也落日志，错误信息不得包含密码、SQL 数据或完整文件内容。日志长期保留，暂不自动清理。

### 5. 迁移比对

- 表结构比对：比较表是否存在、列名/类型/长度/可空/默认值/注释、主键、索引、唯一约束；输出差异列表，不输出整表数据。
- 行数比对：逐表 `COUNT(*)`，大表需超时控制与分批提示。
- 完整数据比对：按主键（或非空唯一键）排序分批读取，对每行做规范化后计算哈希（如 SHA-256）并按主键对齐比较；只输出差异摘要与有限样本（默认样本上限可配置），不输出整表数据。无主键且无非空唯一键的表明确标记为“不支持完整数据比对”，不得用不稳定顺序静默比较；暂不提供“整行哈希全表比对”作为兜底。
- 跨引擎：结构比对可做只读比较并标注方言差异；迁移仅允许同引擎族执行，跨引擎迁移直接拒绝并给出原因。
- 任务与结果表：`db_compare_task`（任务头：源/目标连接快照、比对类型、范围、状态、时间、操作者）与 `db_compare_result`（逐表结果：表名、是否存在、结构差异摘要、行数源/目标、数据差异摘要、状态、跳过原因）。
- 安全迁移：`db_migration_log` 记录结构迁移、数据迁移或两者组合的任务边界与结果（含被删除重建的表名清单）；结构迁移与结构+数据迁移在用户二次确认后，对已存在的目标表先 `DROP` 再重建，目标表不存在时直接创建；仅数据迁移只允许目标表存在且为空表时执行；主键/唯一键冲突直接失败；不生成 `TRUNCATE` 语句。
- 失败残留：接受“半成品”状态，不自动回滚删除。迁移与导入创建的对象登记到 `db_created_object`，任务失败时标记为 `ORPHAN`；用户可显式执行清理（`DROP TABLE`），规则见下节。

### 6. 失败残留与显式清理

- 新增登记表 `db_created_object`：`id`、`user_id`、`connection_id`、`task_type`（`IMPORT`/`MIGRATION`）、`task_id`、`db_name`、`table_name`、`status`（`STAGING`/`ACTIVE`/`ORPHAN`/`DROPPED`）、`create_time`、`update_time`。只登记 Stack 任务自己创建的表，不登记目标库原有对象。
- 结构+数据迁移：用户确认后，对已存在的目标表执行 `DROP`，再按源结构建表并分批写入数据；成功后登记状态为 `ACTIVE`；中途失败时目标表保留为半成品并登记为 `ORPHAN`，不自动删除。
- 仅结构迁移：用户确认后，对已存在的目标表执行 `DROP`，再按源结构建表；多语句建表（索引、注释）中途失败时，把已创建的表登记为 `ORPHAN`。目标表原本不存在时直接创建。
- 备份导入过程中由本次任务创建的表同样登记；导入失败时这些表标记为 `ORPHAN`。导入前已存在的表永远不登记、不可通过清理入口删除。
- 残留的检查与清理统一在数据库迁移比对工具中进行：该工具的“失败残留对象”页签按连接列出当前用户的 `ORPHAN` 记录，并实时检查每张表在目标库中是否仍然存在（`exists = true/false`），用户据此做保底清理。备份恢复页不提供清理入口，导入失败时只提示“存在失败残留对象，请前往数据库迁移比对工具查看并清理”。
- 显式清理接口只接受 `artifactId` + 用户输入的确认表名，服务端校验：对象归属当前 `user_id`、状态为 `ORPHAN`、连接与库名匹配、表确实存在、确认表名与登记表名完全一致；每次只删一个对象，不支持批量、不支持任意表名输入。
- 高权限约束：残留列表与清理接口均要求有效登录会话（`CurrentUserContext.requireUserId()`），会话失效/过期返回 401；`db_created_object.user_id` 在创建时取自会话，不信任前端；清理前再次校验连接归属当前用户且状态为 `ACTIVE`，跨用户对象统一返回“资源不存在或无权限”，不区分“不存在”和“无权访问”。
- 审计：每次清理尝试（成功、拒绝、对象已不存在）记录操作者 `user_id`、对象 ID、连接、库名、表名、结果与时间；审计记录只允许本人查看，且不记录连接密码等敏感信息。
- 清理成功后状态改为 `DROPPED` 并写迁移日志（`action = CLEANUP_DROP`）；`ACTIVE`、`STAGING` 状态的对象不允许清理。
- `TRUNCATE` 不提供；对已存在的空表做仅数据迁移时，失败留下的部分数据不在清理入口范围内（该表不是 Stack 创建的），由用户自行处理。
- 上述两类受限 `DROP` 的规范依据：`AGENTS.md` 4.3 节已补充对应受控例外条款（见该节 `DROP TABLE` 条目）；第 7 节无相关条款，不需要改动。

## 文件结构

### 后端迁移脚本

- `java-stack-server/src/main/resources/db/migration/V4__db_connection_config.sql`：连接配置表、`auth_challenge.user_id` 扩展与唯一约束。
- `java-stack-server/src/main/resources/db/migration/V5__db_backup_transfer_log.sql`：备份导出/导入日志表。
- `java-stack-server/src/main/resources/db/migration/V6__db_compare_task.sql`：比对任务表与比对结果表。
- `java-stack-server/src/main/resources/db/migration/V7__db_migration_log.sql`：安全迁移日志表。
- `java-stack-server/src/main/resources/db/migration/V8__db_created_object.sql`：Stack 创建对象登记表（失败残留与显式清理依据）。

### 后端领域包 `com.stack.db`

- `connection/entity/DbConnectionConfigEntity.java`：连接配置实体。
- `connection/mapper/DbConnectionConfigMapper.java`：连接配置数据访问（全部方法带 `user_id` 条件）。
- `connection/dto/`：连接请求/响应、连接测试、库与表清单 DTO（Record）。
- `connection/service/DbConnectionService.java`：连接 CRUD、归属校验、测试连接、库/表元数据读取。
- `connection/controller/DbConnectionController.java`：`/api/db/connections/**`。
- `dialect/DatabaseDialect.java`：方言接口（连接 URL 构造、测试 SQL、列/索引元数据查询、分页/游标读取、标识符引号、引擎族判断）。
- `dialect/MySqlDialect.java`、`dialect/TdsqlDialect.java`、`dialect/PostgreSqlDialect.java`、`dialect/GaussDbDialect.java`：四个方言实现。
- `dialect/DatabaseDialectRegistry.java`：按枚举获取方言。
- `dialect/JdbcConnectionFactory.java`：按连接配置与方言创建短生命周期连接并设置超时。
- `secret/DbSecretPurpose.java`：数据库凭据挑战用途枚举。
- `secret/DbSecretCipher.java`：AES-256-GCM 落库加解密，`Base64(IV+密文)` 单字符串格式。
- `secret/DbSecretKeyProvider.java`：从后端 YAML 读取 `stack.db-tools.secret-key` 并经 SHA-256 派生 32 字节 AES 密钥。
- `secret/DbTransitKeyProvider.java`：读取数据库凭据 RSA 公钥、私钥（与认证密钥分离）。
- `secret/DbPasswordTransitService.java`：消费挑战值后用 RSA-OAEP 私钥解密上行密码。
- `backup/entity/DbBackupTransferLogEntity.java`、`backup/mapper/DbBackupTransferLogMapper.java`。
- `backup/service/DbBackupExportService.java`、`backup/service/DbBackupImportService.java`、`backup/service/DbBackupLogService.java`。
- `backup/controller/DbBackupController.java`：`/api/db/backup/**`。
- `backup/dto/`：导出请求、导入结果、大小估算、日志分页 DTO。
- `migrate/entity/DbCompareTaskEntity.java`、`DbCompareResultEntity.java`、`DbMigrationLogEntity.java` 及对应 Mapper。
- `migrate/service/DbCompareService.java`、`migrate/service/DbMigrationService.java`、`migrate/service/DbCompareResultService.java`。
- `migrate/service/DbCleanupService.java`：失败残留对象的登记、查询与显式 `DROP` 清理。
- `migrate/controller/DbMigrateController.java`：`/api/db/migrate/**`。
- `migrate/controller/DbCleanupController.java`：`/api/db/cleanup/**`。
- `migrate/dto/`：比对请求、比对结果、迁移请求、任务查询 DTO。
- `config/DbToolsProperties.java`：`stack.db-tools.*` 配置绑定（密钥、限制、样本数、超时）。
- `config/SecurityConfig.java`（核对，原则上无需新增白名单）：现有 `.anyRequest().authenticated()` 已默认覆盖 `/api/db/**`，包括 `/api/db/secret/transit-key` 与 `/api/db/secret/challenge`；不得将任何 `/api/db/**` 接口加入 `permitAll`。

### 前端

- `web-stack-vue/src/types/db.ts`：连接、方言、库表、导出/导入、比对与迁移的共享类型。
- `web-stack-vue/src/api/dbConnection.ts`、`src/api/dbBackup.ts`、`src/api/dbMigration.ts`：集中接口函数。
- `web-stack-vue/src/utils/request.ts`（修改）：现有拦截器仅处理 `{ code: 200 }` JSON 响应且只有 `get`/`post`、默认 `timeout: 15000`。需补齐 `http.put` / `http.delete`，并为导出流式下载提供带 `X-XSRF-TOKEN` 的独立 `downloadStream` / `fetch` 封装（不走 `payload.code` 拦截；非 2xx 时尝试解析后端 `Result.message`；401 时复用 `unauthorizedHandler`）；长耗时导出/导入/比对接口允许按请求覆盖 `timeout`。
- `web-stack-vue/src/utils/dbCrypto.ts`：数据库凭据挑战获取与 RSA-OAEP 密码加密（与 voyage 前端一致的 node-forge 用法）。
- `web-stack-vue/src/components/db/ConnectionManager.vue`、`ConnectionFormDialog.vue`：共享连接列表、新建/编辑/删除、测试连接。
- `web-stack-vue/src/components/backup/ExportPanel.vue`、`ImportPanel.vue`、`TransferLogTable.vue`：备份恢复双面板与日志。
- `web-stack-vue/src/components/migration/ComparePanel.vue`、`CompareResultTable.vue`、`MigrationExecutePanel.vue`：比对与安全迁移面板。
- `web-stack-vue/src/components/db/CleanupArtifactPanel.vue`：失败残留对象列表与显式清理确认。
- `web-stack-vue/src/components/db/FeatureInfoDialog.vue`：两个页面共用的感叹号功能说明弹窗（读库/比对/迁移/导出/导入关键逻辑）。
- `web-stack-vue/src/views/DbBackup.vue`：`/db-tools/backup`。
- `web-stack-vue/src/views/DataMigration.vue`：`/db-tools/migrate`。
- 修改 `web-stack-vue/src/router/index.ts`、`web-stack-vue/src/components/Layout/Sidebar.vue`：新增“数据库工具箱”菜单分组与两个路由，路由 `meta.requiresAuth = true`。

### 配置、文档与测试

- `java-stack-server/src/main/resources/application.yml`：新增 `stack.db-tools.*`（`secret-key` 字符串、数据库凭据 RSA 密钥对、连接/查询超时、导入文件大小上限、并发上限、差异样本上限）；密钥值不写入本计划与文档。
- `java-stack-server/src/test/java/com/stack/db/**`：各任务对应单元测试与控制器测试。
- `web-stack-vue/src/utils/dbCrypto.spec.ts`、`src/api/dbConnection.spec.ts` 等前端测试。
- `docs/security/db-tools-threat-model.md`：数据库凭据传输/落库威胁边界、纯 HTTP 风险、导入文件信任边界。

## Task 1: 数据库连接模型与迁移脚本

**Files:**
- Create: `java-stack-server/src/main/resources/db/migration/V4__db_connection_config.sql`
- Create: `java-stack-server/src/main/resources/db/migration/V5__db_backup_transfer_log.sql`
- Create: `java-stack-server/src/main/resources/db/migration/V6__db_compare_task.sql`
- Create: `java-stack-server/src/main/resources/db/migration/V7__db_migration_log.sql`
- Create: `java-stack-server/src/main/resources/db/migration/V8__db_created_object.sql`
- Create: `java-stack-server/src/main/java/com/stack/db/connection/entity/DbConnectionConfigEntity.java`
- Create: `java-stack-server/src/main/java/com/stack/db/connection/mapper/DbConnectionConfigMapper.java`
- Create: `java-stack-server/src/main/java/com/stack/db/backup/entity/DbBackupTransferLogEntity.java`、`backup/mapper/DbBackupTransferLogMapper.java`
- Create: `java-stack-server/src/main/java/com/stack/db/migrate/entity/DbCompareTaskEntity.java`、`DbCompareResultEntity.java`、`DbMigrationLogEntity.java` 及对应 Mapper
- Create: `java-stack-server/src/main/java/com/stack/db/migrate/entity/DbCreatedObjectEntity.java` 及对应 Mapper
- Test: `java-stack-server/src/test/java/com/stack/db/connection/DbConnectionSchemaTest.java`

**Interfaces:**
- Produces: `DbConnectionConfigEntity` 字段 `id、userId、alias、dialect、host、port、dbName、userName、passwordEnc、status、createTime、updateTime`；`passwordEnc` 为 `Base64(IV+密文)` 单字符串。
- Produces: `DbConnectionConfigMapper` 继承 MyBatis Plus `BaseMapper`，不提供无 `user_id` 条件的业务查询封装。
- Produces: `auth_challenge.user_id` 可空列，供数据库凭据挑战值绑定用户；认证用途挑战值保持为空。

- [ ] **Step 1: 编写迁移与实体约束测试**

  测试断言：`db_connection_config` 主键 `VARCHAR(32)`、`UNIQUE(user_id, alias)`、引擎/状态字段存在、审计字段默认值与自动更新时间，且不存在 `password_iv`、`password_key_version` 列；日志与任务表均以 `user_id` 归属且不含密码/密文列；`auth_challenge.user_id` 可空。

- [ ] **Step 2: 编写 Flyway 脚本**

  使用 MySQL 8.4 语法，`ENGINE=InnoDB`、`utf8mb4`，表和字段带 `COMMENT`。所有索引名显式命名，脚本可重复校验（Flyway 只执行一次）。不在迁移脚本中插入任何测试连接或示例密码。

- [ ] **Step 3: 运行后端测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=DbConnectionSchemaTest`

  Expected: 迁移与实体测试通过；`stack_db` Flyway 可迁移到 V8。

## Task 2: 数据库密码传输与落库加密

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/db/secret/DbSecretPurpose.java`
- Create: `java-stack-server/src/main/java/com/stack/db/secret/DbSecretCipher.java`
- Create: `java-stack-server/src/main/java/com/stack/db/secret/DbSecretKeyProvider.java`
- Create: `java-stack-server/src/main/java/com/stack/db/secret/DbTransitKeyProvider.java`
- Create: `java-stack-server/src/main/java/com/stack/db/secret/DbPasswordTransitService.java`
- Create: `java-stack-server/src/main/java/com/stack/config/DbToolsProperties.java`
- Modify: `java-stack-server/src/main/java/com/stack/auth/challenge/AuthChallengeService.java`（增加通用字符串用途签发/消费重载，原 `AuthPurpose` 方法委托保留）
- Modify: `java-stack-server/src/main/java/com/stack/auth/entity/AuthChallengeEntity.java`（新增可空 `userId` 字段）
- Modify: `java-stack-server/src/main/java/com/stack/auth/mapper/AuthChallengeMapper.java`（消费条件增加可选 `user_id` 匹配：`userId == null` 匹配 `user_id IS NULL`，非空匹配 `user_id = #{userId}`）
- Modify: `java-stack-server/src/main/resources/application.yml`
- Test: `java-stack-server/src/test/java/com/stack/db/secret/DbSecretCipherTest.java`、`DbPasswordTransitServiceTest.java`、`AuthChallengeServiceTest.java`

**Interfaces:**
- Produces: `DbSecretPurpose` 枚举：`CREATE_CONNECTION`、`UPDATE_CONNECTION`、`TEST_CONNECTION`。
- Produces: `AuthChallengeService.issue(String purpose, String userId)` 与 `consume(String token, String purpose, String userId)`；数据库用途要求 `userId` 非空，认证用途保持现有两参调用行为。
- Produces: `DbSecretCipher.encrypt(String plaintext)` 返回 `Base64(IV+密文)` 字符串；`decrypt(String encoded)` 返回明文，格式与 voyage 的 `AesGcmCrypto` 一致。
- Produces: `DbPasswordTransitService.decrypt(String passwordCipherBase64, String challengeToken, DbSecretPurpose purpose, String userId)`，内部先消费挑战值，再用 RSA-OAEP 私钥解密密码，返回数据库密码明文。
- Produces: 前端所需接口 `GET /api/db/secret/transit-key`（返回数据库凭据 RSA 公钥）与 `POST /api/db/secret/challenge`（登录后签发指定用途挑战值）。

- [ ] **Step 1: 编写失败的加密测试**

  覆盖：每次加密生成不同 IV；同一明文两次密文不同；篡改密文、IV 或标签解密失败；密文格式非法时解密失败；配置密钥缺失时启动失败；解密结果不进入日志。

- [ ] **Step 2: 编写失败的挑战值测试**

  覆盖：数据库用途必须绑定用户；跨用户消费失败；跨用途（如用 `LOGIN` 挑战提交 `CREATE_CONNECTION`）失败；重复消费失败；过期失败；认证用途原有测试保持通过。

- [ ] **Step 3: 实现落库加密、密钥提供者与上行解密**

  `DbSecretCipher` 沿用 voyage 的 `AES/GCM/NoPadding`、12 字节随机 IV、128 位标签与 `Base64(IV+密文)` 单字符串格式；密钥由 `stack.db-tools.secret-key` 字符串经 SHA-256 派生 32 字节。`DbPasswordTransitService` 使用 `RSA/ECB/OAEPPadding` + OAEPParameterSpec(SHA-256, MGF1-SHA-256) 解密，与 voyage 的 `RsaTransitCrypto` 参数对齐。密钥缺失时启动失败并输出不含密钥值的错误；数据库凭据 RSA 密钥对与认证 `stack.auth.transit.*` 分离。

- [ ] **Step 4: 运行加密与挑战值测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=DbSecretCipherTest,DbPasswordTransitServiceTest,AuthChallengeServiceTest`

  Expected: 测试全部通过；日志输出中不包含测试明文密码。

## Task 3: 数据库方言与 JDBC 连接工厂

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/db/dialect/DatabaseDialect.java`、`DialectFamily.java`
- Create: `.../dialect/MySqlDialect.java`、`TdsqlDialect.java`、`PostgreSqlDialect.java`、`GaussDbDialect.java`、`DatabaseDialectRegistry.java`
- Create: `.../dialect/JdbcConnectionFactory.java`
- Modify: 无。PostgreSQL、GaussDB/openGauss JDBC 驱动依赖由用户自行加入 `pom.xml`；本计划不调整依赖版本，实现时假设驱动已就位。
- Test: `java-stack-server/src/test/java/com/stack/db/dialect/DatabaseDialectTest.java`

**Interfaces:**
- Produces: `DatabaseDialect` 至少包含：`DialectFamily family()`、`String buildJdbcUrl(String host, int port, String database)`、`String quoteIdentifier(String identifier)`、`boolean isSameEngineFamily(DatabaseDialect other)`、`List<String> listDatabases(Connection)`、`List<String> listTables(Connection, String database)`、`List<ColumnMeta> listColumns(...)`、`List<IndexMeta> listIndexes(...)`、`String testSql()`。
- Produces: `JdbcConnectionFactory.open(DbConnectionConfigEntity config, String plainPassword)`，设置连接超时与只读/自动提交策略，调用方负责 try-with-resources 关闭。
- Produces: 引擎族判断：`MYSQL`/`TDSQL` 同族，`POSTGRESQL`/`GAUSSDB` 同族，跨族不同。

- [ ] **Step 1: 确认驱动依赖就位**

  确认 `pom.xml` 中 MySQL、PostgreSQL、GaussDB/openGauss JDBC 驱动依赖已由用户加入且可解析；缺失时向用户说明所需 Maven 坐标，不自行更改依赖版本、不缩减支持引擎。

- [ ] **Step 2: 编写方言单元测试**

  覆盖 URL 构造、标识符校验与引号转义（拒绝分号、空格、引号注入）、引擎族判断、非法端口与空主机校验；使用 H2 或 mock 的 JDBC 元数据测试元数据映射，不依赖真实外部数据库。

- [ ] **Step 3: 实现方言与连接工厂**

  标识符校验采用白名单正则并在拼接前二次校验；库名与表名只允许来自服务端元数据结果或通过校验的输入。连接工厂不得打印 URL 中的凭据，不在日志输出密码。

- [ ] **Step 4: 运行方言测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=DatabaseDialectTest`

  Expected: 测试通过；跨族判断与非法标识符拒绝符合预期。

## Task 4: 连接配置 CRUD、归属校验、测试连接与元数据接口

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/db/connection/dto/`（连接请求/响应、测试结果、库/表清单 DTO）
- Create: `.../connection/service/DbConnectionService.java`
- Create: `.../connection/controller/DbConnectionController.java`
- Create: `.../secret/DbSecretController.java`（公钥与挑战值接口）
- Modify: `java-stack-server/src/main/java/com/stack/config/SecurityConfig.java`（仅在需要补充拦截规则或测试验证时修改，不添加 `/api/db/**` 白名单）
- Test: `java-stack-server/src/test/java/com/stack/db/connection/DbConnectionServiceTest.java`、`DbConnectionControllerTest.java`

**Interfaces:**
- Produces: `GET /api/db/connections`（当前用户连接列表，不含密码/密文）。
- Produces: `POST /api/db/connections`（创建，密码经 RSA-OAEP 加密并附带挑战值）。
- Produces: `PUT /api/db/connections/{id}`（编辑；`password` 为空表示保留原密文）。
- Produces: `DELETE /api/db/connections/{id}`（逻辑删除 `status = DELETED`）。
- Produces: `POST /api/db/connections/{id}/test`（使用已存配置测试连接；如需测试未保存配置，另设 `POST /api/db/connections/test` 接收 RSA 密文密码与挑战值）。
- Produces: `GET /api/db/connections/{id}/databases`、`GET /api/db/connections/{id}/tables?dbName=...`。
- Produces: `DbConnectionService.requireOwned(String connectionId, String userId)`，返回实体或抛出统一业务异常。

- [ ] **Step 1: 编写失败的服务与控制器测试**

  覆盖：A 用户无法读取/编辑/删除/测试 B 用户连接；列表响应 JSON 不含 `password`、`passwordEnc`；创建与改密必须携带有效挑战值与 RSA 密文密码；编辑留空密码保留旧密文；逻辑删除后不可再使用；未登录访问 `/api/db/**`（含 `/api/db/secret/transit-key` 与 `/api/db/secret/challenge`）返回 401；`X-Emp-No` 与请求体 `userId` 均不影响归属。

- [ ] **Step 2: 实现服务与接口**

  业务错误码分段建议：`42xxx` 连接与凭据、`43xxx` 备份、`44xxx` 迁移；连接不存在与无权限统一返回同一错误，避免枚举他人资源。输入使用 Bean Validation 校验别名、主机、端口、库名长度。

- [ ] **Step 3: 核对安全配置与前端加密接口**

  确认 `/api/db/**` 全部走认证（包括 `/api/db/secret/transit-key` 与 `/api/db/secret/challenge`），不新增 `permitAll`。CSRF 规则沿用现有 SPA Cookie 处理。

- [ ] **Step 4: 运行连接配置测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=DbConnectionServiceTest,DbConnectionControllerTest`

  Expected: 测试通过；响应与日志脱敏断言通过。

## Task 5: 数据库备份导出

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/db/backup/dto/`（导出请求、大小估算、日志分页 DTO）
- Create: `.../backup/service/DbBackupLogService.java`、`DbBackupExportService.java`
- Create: `.../backup/controller/DbBackupController.java`
- Test: `java-stack-server/src/test/java/com/stack/db/backup/DbBackupExportServiceTest.java`

**Interfaces:**
- Produces: `POST /api/db/backup/size`：入参 `{connectionId, dbName, tables?, mode: ESTIMATE|EXACT}`，返回逐表行数与数据大小估算/精确结果。
- Produces: `GET /api/db/backup/extra-objects?connectionId=&dbName=`：返回指定库下的视图/存储过程/触发器/函数清单。
- Produces: `POST /api/db/backup/export`：入参 `{connectionId, dbName, wholeDb, tables?, includeStructure: true, includeData: true, includeIndexes: true}`，返回 `application/sql` 流式下载；`wholeDb=false` 时“一表一文件”由前端按所选表逐个调用本接口实现（一表一请求一文件），后端单次请求只返回一个 `.sql` 流，不打包多文件。
- Produces: `POST /api/db/backup/export-extra`：入参 `{connectionId, dbName, objectTypes: [VIEW, PROCEDURE, TRIGGER, FUNCTION]}`，返回对应独立 SQL 文件流。
- Produces: `GET /api/db/backup/logs?page=&size=&action=`：仅返回当前用户日志，按时间倒序（`action` 可选 `EXPORT`/`IMPORT`）。
- Produces: `DbBackupExportService.export(ExportRequest request, String userId, OutputStream out)`，在写出前创建 `RUNNING` 日志，无论流创建阶段失败还是写出阶段失败/中断，都更新为 `FAILED` 并记录脱敏原因与耗时。

- [ ] **Step 1: 编写失败的导出测试**

  覆盖：整库导出文件头包含格式标识、引擎与对象清单；分批读取在模拟大表时每次只取配置批次大小；导出内容包含建表与插入语句且不包含连接密码；导出失败时日志状态为 `FAILED` 且错误信息脱敏；仅能导出当前用户连接；文件名符合 `DATABASE_`/`TABLE_`/`VIEW_` 等规则。

- [ ] **Step 2: 实现流式导出与日志**

  使用 `StreamingResponseBody`，游标读取、分批写 `INSERT`；MySQL 连接参数开启游标读取，PostgreSQL 关闭自动提交并设置 `fetchSize`。导出过程不得把整表加载进 List；输出流关闭或客户端断开时也要落失败/中断日志（按可实现性记录 `FAILED` 并标注中断原因）。

- [ ] **Step 3: 实现大小估算与精确统计**

  估算优先读取数据库元数据统计值，不可用时退回精确 `COUNT(*)`；精确模式需查询超时控制，超时返回明确错误而非长时间挂起。

- [ ] **Step 4: 运行导出测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=DbBackupExportServiceTest`

  Expected: 测试通过；日志中无密码、无数据行内容。

## Task 6: 数据库备份导入

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/db/backup/dto/ImportResult.java`
- Create: `.../backup/service/DbBackupImportService.java`
- Modify: `.../backup/controller/DbBackupController.java`
- Test: `java-stack-server/src/test/java/com/stack/db/backup/DbBackupImportServiceTest.java`

**Interfaces:**
- Produces: `POST /api/db/backup/analyze`（`multipart/form-data`）：字段 `files`，返回各文件识别出的表名、`INSERT` 条数与字节大小汇总，供导入前核对。
- Produces: `POST /api/db/backup/import`（`multipart/form-data`）：字段 `connectionId`、`mode`（`NEW_DATABASE`/`EXISTING_DATABASE`）、`targetDbName`、`files`（支持单文件或多文件 `.sql`）；返回 `ImportResult`（已导入文件清单、执行对象数、行数、耗时、警告）。
- Produces: `DbBackupImportService.importScript(ImportRequest request, InputStream in, String userId)`，流式解析并执行，任何冲突抛出带明确原因的业务异常并落 `FAILED` 日志。
- Produces: 导入过程中创建的每张表写入 `db_created_object`（`task_type = IMPORT`），任务失败时标记为 `ORPHAN`，供显式清理使用。

- [ ] **Step 1: 编写失败的导入测试**

  覆盖：拒绝非 `.sql` 文件、空文件、超过大小上限文件；接受本工具导出文件与外部 `.sql` dump；含 `DROP`/`TRUNCATE`/无 `WHERE` 的 `DELETE`/`UPDATE` 的文件整文件拒绝；拒绝引擎不一致文件；目标表已存在直接失败且不执行覆盖；主键/唯一键冲突直接失败；新库导入与现成库导入表两条路径；失败落日志且不包含 SQL 数据与密码；只能导入到当前用户连接。

- [ ] **Step 2: 实现文件头校验与预检**

  文件为 `.sql` 即可接收；本工具导出文件按文件头读取引擎与对象清单，外部 dump 按目标连接方言做同引擎校验；执行前扫描危险语句并整文件拒绝；执行前查询目标库/表是否存在，已存在直接拒绝；不执行任何 `DROP`/`TRUNCATE` 语句，遇到此类语句直接判定文件非法并失败。

- [ ] **Step 3: 实现流式解析与执行**

  边读边执行，使用批次提交与明确事务边界；语句解析需正确处理字符串、注释与转义；导入过程中出错停止后续执行并返回已完成对象与失败位置，不宣称成功。

- [ ] **Step 4: 运行导入测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=DbBackupImportServiceTest`

  Expected: 测试通过；危险语句与覆盖场景全部被拒绝。

## Task 7: 数据库迁移比对

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/db/migrate/dto/`（比对请求、任务与结果 DTO）
- Create: `.../migrate/service/DbCompareService.java`、`DbCompareResultService.java`
- Create: `.../migrate/controller/DbMigrateController.java`
- Test: `java-stack-server/src/test/java/com/stack/db/migrate/DbCompareServiceTest.java`

**Interfaces:**
- Produces: `POST /api/db/migrate/structure/compare`：入参 `{sourceConnectionId, sourceDb, targetConnectionId, targetDb, tables?}`，返回逐表结构差异。
- Produces: `POST /api/db/migrate/row-count/compare`：返回逐表源/目标行数与差异。
- Produces: `POST /api/db/migrate/full-data/compare`：返回逐表数据差异摘要与有限样本，无主键表标记为不支持。
- Produces: `GET /api/db/migrate/tasks?page=&size=`、`GET /api/db/migrate/tasks/{taskId}`：仅返回当前用户任务与结果。
- Produces: `DbCompareService` 三个比对方法，均校验源/目标连接归属当前 `user_id`，并保存 `db_compare_task` 与逐表 `db_compare_result`。

- [ ] **Step 1: 编写失败的比对测试**

  覆盖：结构差异识别列、类型、可空、默认值、主键与索引差异；行数一致与不一致；完整比对相同数据返回无差异、单行差异定位到主键且样本数受上限控制；无主键表返回不支持原因；跨引擎结构比对可读但标注方言差异；源或目标连接属于他人时失败；任务与结果只对当前用户可见。

- [ ] **Step 2: 实现结构与行数比对**

  通过 JDBC 元数据读取列与索引信息并按表名对齐；行数使用 `COUNT(*)` 并设置查询超时；结果只保存摘要，不保存整表数据。

- [ ] **Step 3: 实现完整数据比对**

  确定主键或非空唯一键作为排序键，分批读取两侧数据并按主键对齐；对行做规范化哈希比较；只输出差异主键摘要与有限样本，样本上限来自配置；读取过程流式、可超时取消。

- [ ] **Step 4: 运行比对测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=DbCompareServiceTest`

  Expected: 测试通过；无主键表不被误判为一致。

## Task 8: 迁移执行（结构迁移先删后建）与残留清理

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/db/migrate/service/DbMigrationService.java`
- Create: `java-stack-server/src/main/java/com/stack/db/migrate/service/DbCleanupService.java`
- Create: `java-stack-server/src/main/java/com/stack/db/migrate/controller/DbCleanupController.java`
- Modify: `.../migrate/controller/DbMigrateController.java`
- Test: `java-stack-server/src/test/java/com/stack/db/migrate/DbMigrationServiceTest.java`

**Interfaces:**
- Produces: `POST /api/db/migrate/execute`：入参 `{sourceConnectionId, sourceDb, targetConnectionId, targetDb, tables, mode: STRUCTURE|DATA|STRUCTURE_AND_DATA, confirmDrop: true, confirmToken}`，返回迁移结果；`mode` 为 `STRUCTURE` 或 `STRUCTURE_AND_DATA` 且目标表已存在时，必须携带 `confirmDrop = true` 与本次确认令牌（由预检接口签发、一次性、短有效期），否则直接拒绝。
- Produces: `POST /api/db/migrate/precheck`：入参 `{sourceConnectionId, sourceDb, targetConnectionId, targetDb, tables, mode}`，返回本次将新建/删除重建/跳过的表清单与一次性确认令牌；用户确认前前端展示该清单。
- Produces: `GET /api/db/migrate/logs?page=&size=`：当前用户迁移日志。
- Produces: `DbMigrationService.execute(MigrationRequest request, String userId)`：同引擎族校验、确认令牌校验、逐表执行；`STRUCTURE`/`STRUCTURE_AND_DATA` 对已存在目标表先 `DROP` 再重建，`DATA` 仅允许目标表存在且为空表；写 `db_migration_log`（含被删除重建的表名清单）与 `db_created_object`。
- Produces: `GET /api/db/cleanup/artifacts?connectionId=`：要求登录，仅返回当前 `user_id` 的 `ORPHAN` 残留对象列表，每条包含连接快照、库名、表名、来源任务类型与任务 ID，以及实时检查结果 `existsInTarget`（目标库中该表是否仍存在）；连接不属于当前用户时返回统一“资源不存在或无权限”。
- Produces: `POST /api/db/cleanup/drop`：要求登录，入参 `{artifactId, confirmTableName}`，服务端从会话取 `user_id` 并校验对象归属、连接归属与 `ORPHAN` 状态，仅清理本人对象，写迁移日志 `CLEANUP_DROP`；若检查发现表已不存在（例如用户已手工删除），不执行 `DROP`，直接把登记状态更新为 `DROPPED` 并返回“对象已不存在，已标记清理”。

- [ ] **Step 1: 编写失败的安全测试**

  覆盖：结构迁移未携带 `confirmDrop`/确认令牌时对已存在目标表拒绝执行；携带有效确认后目标表被 `DROP` 并重建；`STRUCTURE_AND_DATA` 确认后先 `DROP` 目标表再重建并写入数据；`DATA` 模式目标表非空时拒绝；数据主键/唯一键冲突失败；跨引擎族迁移拒绝；源或目标连接非当前用户失败；执行路径生成的 SQL 不含 `TRUNCATE`、无 `WHERE` 的 `DELETE`/`UPDATE`，`DROP` 仅出现在确认后的结构迁移/结构+数据迁移与残留清理两处；失败与成功均落日志（日志含被删除重建表名）；失败后新表登记为 `ORPHAN`；未登录访问残留列表与清理接口返回 401；清理 `DROP` 仅能清理本人 `ORPHAN` 对象，`ACTIVE`/`STAGING`/他人对象/他人连接/确认表名不一致/目标库原有表全部拒绝，且跨用户拒绝不泄露对象是否存在；对象已不存在时只标记 `DROPPED` 不执行 `DROP`；清理尝试均落审计日志。

- [ ] **Step 2: 实现安全迁移**

  `precheck` 生成待执行清单与一次性确认令牌；`execute` 校验令牌后：`STRUCTURE` 对已存在目标表执行 `DROP` 再按源结构建表；`STRUCTURE_AND_DATA` 对已存在目标表执行 `DROP`，重建后分批写入数据，主键/唯一键冲突即失败并停止后续表；`DATA` 仅允许目标表存在且为空表；不提供 `TRUNCATE`；执行失败时新创建的表登记为 `ORPHAN`，由 `DbCleanupService` 提供显式清理；每次删除/重建写入 `db_migration_log`。

- [ ] **Step 3: 运行迁移测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=DbMigrationServiceTest`

  Expected: 测试通过；未确认的删除重建被拒绝，确认后的删除重建与失败残留清理符合预期。

## Task 9: 前端共享连接管理与加密工具

**Files:**
- Create: `web-stack-vue/src/types/db.ts`
- Create: `web-stack-vue/src/api/dbConnection.ts`
- Create: `web-stack-vue/src/utils/dbCrypto.ts`
- Modify: `web-stack-vue/src/utils/request.ts`（补齐 `http.put`/`http.delete` 与不走 `payload.code` 拦截、自带 `X-XSRF-TOKEN` 的流式下载封装，支持按请求覆盖 `timeout`；下载封装收到 401 时必须先把 Blob 读成文本解析 `Result.message`，再触发 `unauthorizedHandler` 并拒绝，不能把 Blob 当 JSON 读）
- Create: `web-stack-vue/src/components/db/ConnectionManager.vue`、`ConnectionFormDialog.vue`
- Test: `web-stack-vue/src/utils/dbCrypto.spec.ts`、`web-stack-vue/src/api/dbConnection.spec.ts`

**Interfaces:**
- Produces: `dbCrypto.ts` 提供 `fetchDbTransitKey()`、`requestDbChallenge(purpose)`、`encryptDbPassword(password, publicKey)`，输出 Base64 RSA-OAEP 密文，与后端 `DbPasswordTransitService` 解密参数一致。
- Produces: `dbConnection.ts` 提供连接列表、创建、编辑、删除、测试连接、读取库/表清单的强类型函数。
- Produces: `ConnectionManager.vue` 接收 `modelValue` 选中连接并抛出 `update:modelValue`，供备份页与迁移页复用。

- [ ] **Step 1: 先读取 `ui-ux-pro-max` 技能规范**

  实现前加载 `ui-ux-pro-max`，按 Stack 新规范设计连接列表、表单弹窗与状态反馈；不复制 `app-voyage`/`app-aicode` 的界面样式。

- [ ] **Step 2: 编写失败的前端测试**

  覆盖：RSA-OAEP 加密每次生成不同密文；密码不出现在明文请求体；提交前必须获取挑战值；连接列表不展示密码字段；编辑时密码留空不提交密码字段；测试连接加载态与失败反馈。

- [ ] **Step 3: 实现类型、API、加密工具与组件**

  连接表单包含别名、引擎、主机、端口、默认库、用户名、密码；密码输入使用 `autocomplete="new-password"` 且不写入任何持久化存储；所有写操作防重复提交。

- [ ] **Step 4: 运行前端单元测试**

  Run: `npm --prefix web-stack-vue run test -- dbCrypto dbConnection`

  Expected: 测试通过；请求体中无明文密码。

## Task 10: 备份恢复页面

**Files:**
- Create: `web-stack-vue/src/api/dbBackup.ts`
- Create: `web-stack-vue/src/components/db/FeatureInfoDialog.vue`（两个页面共用的感叹号功能说明弹窗）
- Create: `web-stack-vue/src/components/backup/ExportPanel.vue`、`ImportPanel.vue`、`TransferLogTable.vue`
- Create: `web-stack-vue/src/views/DbBackup.vue`
- Modify: `web-stack-vue/src/router/index.ts`、`web-stack-vue/src/components/Layout/Sidebar.vue`
- Test: `web-stack-vue/src/views/DbBackup.spec.ts`

**Interfaces:**
- Produces: 路由 `/db-tools/backup`，`meta.requiresAuth = true`；菜单项“数据库备份恢复”。
- Produces: 页面布局为左侧导出、右侧导入、下方操作日志（支持按导出/导入筛选与分页）；顶部提供共享连接管理入口。
- Produces: 导出流程：选择连接 → 读取/刷新库列表 → 选择库与表（支持整库/部分表一表一文件、`includeIndexes` 开关）→ 估算/精确统计 → 流式下载 `.sql`（优先尝试 File System Access API 流式落盘；该 API 仅在安全上下文 HTTPS/localhost 可用，纯 HTTP 内网下会自动降级为 `blob` 下载，用户主动取消保存时不降级、直接中止；不把内容存入 Store）；附加对象支持先查清单再按视图/存储过程/触发器/函数独立导出。
- Produces: 页面标题旁提供感叹号图标按钮，点击打开 `FeatureInfoDialog`，内容见“界面与交互规范 5. 功能说明弹窗（感叹号）”。
- Produces: 导入流程：选择连接 → 读取/刷新库列表 → 选择模式（新库/现成库）→ 选择单/多 `.sql` 文件 → 按文件名规则展示待导入表标签 → 可选“分析数据量”（调用 `/api/db/backup/analyze`）→ 预检与确认 → 上传执行 → 展示结果与失败原因。导入失败留下 `ORPHAN` 表时，本页只展示提示“存在失败残留对象，请前往数据库迁移比对工具查看并清理”，不提供清理按钮。

- [ ] **Step 1: 编写失败的页面测试**

  覆盖：未登录路由跳转登录；导出按钮在未选连接/库时禁用；导出下载使用流式响应且不把内容存入 Store；导入文件类型与大小前端预校验；目标已存在失败时展示后端明确原因；日志分页与状态标签展示；点击感叹号打开功能说明弹窗并包含读库、导出、导入三段关键逻辑，关闭后可再次打开。

- [ ] **Step 2: 实现页面与组件**

  导出下载使用带 CSRF 头的 Axios 响应类型 `blob` 或等价流式下载封装，文件名从响应头解析；导入使用 `multipart/form-data` 并显示上传进度/执行中状态；所有危险提示只说明“不覆盖已有表”，不提供清空表、覆盖或删除已有表的入口；失败残留只给出前往迁移比对工具的提示。

- [ ] **Step 3: 接入路由与菜单（与 Task 11 共用，避免重复修改）**

  在 `Sidebar.vue` 新增“数据库工具箱”分组（`el-sub-menu`），包含“数据库备份恢复”（`/db-tools/backup`）与“数据库迁移比对”（`/db-tools/migrate`）。必须同步补齐深色侧边栏（`var(--color-primary)`）下的子菜单标题、悬停、展开态以及收起态弹出菜单（popper）样式，避免 Element Plus 默认白底黑字破坏一致性。

- [ ] **Step 4: 运行前端验证**

  Run: `npm --prefix web-stack-vue run test -- DbBackup`

  Expected: 页面测试通过。

## Task 11: 迁移比对页面

**Files:**
- Create: `web-stack-vue/src/api/dbMigration.ts`
- Create: `web-stack-vue/src/components/migration/ComparePanel.vue`、`CompareResultTable.vue`、`MigrationExecutePanel.vue`
- Create: `web-stack-vue/src/views/DataMigration.vue`
- Modify: `web-stack-vue/src/router/index.ts`、`web-stack-vue/src/components/Layout/Sidebar.vue`
- Test: `web-stack-vue/src/views/DataMigration.spec.ts`

**Interfaces:**
- Produces: 路由 `/db-tools/migrate`，`meta.requiresAuth = true`；菜单项“数据库迁移比对”。
- Produces: 源连接/目标连接选择（复用 `ConnectionManager` 或选择器）、数据库与表清单、比对类型切换（结构/行数/完整数据）、结果表格、任务历史。
- Produces: 迁移面板：选择表与模式（结构/数据/结构与数据）。选择结构或结构+数据并点击执行时，先调用 `precheck` 展示确认弹窗：列出将被删除并重建的目标表清单（含库名、表名、行数），提示“已有数据会丢失且不可恢复”，用户必须手动输入 `DROP` 后提交按钮才可用；确认后携带一次性确认令牌调用 `execute`。仅数据模式只在目标表存在且为空表时可用。失败残留面板（`CleanupArtifactPanel`）仅在登录态可见、只列出当前用户的 `ORPHAN` 对象及其实时检查结果（目标库中是否存在），用户输入表名确认后才可清理，表已不存在时只做“标记清理”；未登录时页面与接口均不可用。
- Produces: 页面标题旁提供感叹号图标按钮，点击打开 `FeatureInfoDialog`，内容见“界面与交互规范 5. 功能说明弹窗（感叹号）”。

- [ ] **Step 1: 编写失败的页面测试**

  覆盖：源/目标连接相同时提示或禁止；未选择表时禁用比对；结构/行数/完整数据结果分栏展示；无主键表显示“不支持完整数据比对”原因；迁移按钮在执行中禁用；结构迁移确认弹窗列出将被删除重建的目标表，未输入 `DROP` 时提交按钮禁用；页面不存在独立的清空表/删除表按钮；失败残留清理入口只对 `ORPHAN` 对象显示，确认表名不一致时提交按钮禁用；`existsInTarget = false` 的对象只显示“标记清理”；备份页导入失败只提示前往迁移比对工具；点击感叹号打开功能说明弹窗并包含读库、比对、迁移三段关键逻辑，关闭后可再次打开。

- [ ] **Step 2: 实现页面与组件**

  结果表格仅展示摘要与有限样本，不展示整表数据；长任务提供加载态与超时/失败反馈；跨引擎时结构比对可执行，迁移按钮给出同引擎限制提示；结构迁移确认流程必须先预检、再展示删除重建清单、再输入 `DROP` 确认，不得一键直接执行。

- [ ] **Step 3: 核对路由与菜单**

  确认与 Task 10 共用的“数据库工具箱”菜单分组与路由守卫配置完整，访客访问 `/db-tools/migrate` 跳转登录页。

- [ ] **Step 4: 运行前端验证**

  Run: `npm --prefix web-stack-vue run test -- DataMigration`

  Expected: 页面测试通过。

## Task 12: 全量验证、安全文档与交付检查

**Files:**
- Create: `docs/security/db-tools-threat-model.md`
- Verify: 后端、前端、Flyway 与部署产物

**Interfaces:**
- Consumes: Task 1 至 Task 11 的全部接口。
- Produces: 可构建、可人工验收的数据库工具箱基线。

- [ ] **Step 1: 执行后端全量验证**

  Run: `mvn -f java-stack-server/pom.xml test`

  Run: `mvn -f java-stack-server/pom.xml package -DskipTests`

  Expected: 原有认证测试与新增数据库工具测试全部通过，JAR 打包成功，Flyway 可迁移到 V8。

- [ ] **Step 2: 执行前端全量验证**

  Run: `npm --prefix web-stack-vue run test`

  Run: `npm --prefix web-stack-vue run build`

  Expected: 单元测试、类型检查与 Vite 构建全部通过。

- [ ] **Step 3: 编写威胁模型文档**

  记录：纯 HTTP 无法防主动中间人；连接密码上行 RSA-OAEP 与落库 AES-256-GCM 的密钥分离；无密钥版本，更换 `secret-key` 需重新录入所有连接密码；挑战值绑定用户与用途；导入文件信任边界；GaussDB 驱动来源；数据库工具全部要求登录；不提供 `TRUNCATE` 与独立清空按钮；`DROP` 仅用于“确认后的结构迁移/结构+数据迁移删除并重建目标表”与“显式清理 Stack 任务创建的 `ORPHAN` 残留对象”两类场景及其约束；纯 HTTP 下 File System Access API 不可用、大文件导出走 Blob 会占用浏览器内存的限制。

- [ ] **Step 4: 人工安全验收清单**

  逐项验证：访客打开 `/db-tools/backup` 与 `/db-tools/migrate` 跳转登录；登录后可新建连接并测试连接；抓包请求体中密码为 RSA-OAEP 密文，数据库表中仅存 `Base64(IV+密文)`；重放同一请求因挑战值已消费而失败；响应、日志、Local Storage 中无密码或密文；A 用户不能访问 B 用户连接；连接编辑留空密码保留原密码；备份导出为流式下载且日志成功/失败均记录；导入已有表失败、主键冲突失败、非 `.sql` 文件或含危险语句文件失败；结构/行数/完整数据比对结果正确，无主键表明确不支持；结构迁移未输入 `DROP` 确认时无法执行；确认后已存在目标表被删除并重建，迁移日志记录被删除重建的表名；仅数据迁移目标表非空时失败；跨引擎迁移被拒绝；`STRUCTURE_AND_DATA` 失败后新表登记为 `ORPHAN`；迁移比对工具的失败残留页签能实时检查残留表是否存在；未登录调用残留列表/清理接口返回 401；清理入口只能删除本人 `ORPHAN` 对象且需输入表名确认，任意已有表、`ACTIVE` 对象、他人对象、他人连接均无法删除且不泄露对方对象是否存在；清理尝试均有审计日志；两个页面标题旁的感叹号按钮都能打开功能说明弹窗，文案与最终实现一致；整个页面与接口不存在独立的清空表按钮。

- [ ] **Step 5: 重新构建交付物**

  Run: `cmd /c deploy\build-web-lan.bat`

  Run: `cmd /c deploy\build-server-lan.bat`

  Expected: 产物继续输出到 `bin/stack-web` 和 `bin/stack-server`，目录与文件队形保持一致；数据库凭据密钥只存在于后端 YAML 或环境变量，不进入前端静态资源。

## 界面与交互规范（补充）

本章节用于约束 Task 9 ~ Task 11 的视觉与交互质量，实施阶段配合 `ui-ux-pro-max` 技能落地，不照搬 `app-voyage` / `app-aicode` 的旧样式。

### 1. 视觉风格与令牌对齐
- 复用 `web-stack-vue/src/styles/index.css` 的 CSS 变量：`--color-primary`（`#0f172a`）、`--color-accent`（`#0369a1`）、`--color-background`（`#f8fafc`）、`--color-card`（`#ffffff`）、`--color-border`（`#e2e8f0`）、`--color-success`（`#15803d`）、`--color-destructive`（`#dc2626`）。
- 所有图标统一使用 `@element-plus/icons-vue`，禁止使用旧 Element UI `el-icon-*` 类名或标题 Emoji（如 `📤`/`📥`）。
- 数值列（行数、字节数、耗时、端口）统一右对齐并使用 `font-variant-numeric: tabular-nums`。

### 2. 页面布局与响应式
- **共用顶部工具条**：两个页面顶部均展示页面标题、标题旁的感叹号功能说明按钮、简短安全原则副标题（备份页：“导入不覆盖 · 流式导出 · 密码双层保护”；迁移页：“同引擎校验 · 结构迁移先删后建需确认 · 密码双层保护”）、以及“管理连接”按钮；当前用户尚无任何连接时，展示友好空状态引导“新增第一个连接”。
- **数据库备份恢复（`/db-tools/backup`）**：桌面端（`>= 1100px`）采用 1:1 左右双面板网格（左导出、右导入），窄屏自动堆叠为上下布局；下方为全宽操作日志卡片（支持按“全部 / 导出 / 导入”切换筛选与分页）。连接下拉旁均提供“刷新库列表”图标按钮。导入失败留下 `ORPHAN` 对象时只展示提示并引导前往 `/db-tools/migrate` 的“失败残留对象”页签处理，本页不放置清理按钮。
- **数据库迁移比对（`/db-tools/migrate`）**：纵向四段式清晰结构：
  1. 源库 / 目标库连接选择栏（各自包含连接选择、测试连接状态徽标、数据库选择与刷新、加载表清单、加载数据量）；当两侧引擎族不一致时显示醒目提示条“跨引擎仅支持只读比对，迁移已禁用”；
  2. 操作工具栏（表结构比对、行数比对、完整数据比对、刷新数据，以及当前选中表数量）；
  3. 源/目标对齐表清单（合并两侧表名，区分“源独有 / 目标独有 / 双方存在”，展示表名、表注释、记录数、大小 MB；中间“比对状态”列用三枚语义徽标展示结构/行数/完整数据状态，点击可打开**差异详情弹窗**，仅展示字段差异、行数差异与有限样本，不展示整表数据；右侧“迁移”操作提供“结构 / 仅数据 / 结构+数据”，其中结构与结构+数据标注“将删除并重建目标表”，点击后走预检与输入 `DROP` 的确认弹窗；**不提供 `app-aicode` 那种独立的“清空”“删除”按钮**）；
  4. 下方标签页：比对结果摘要 / 历史比对任务 / 迁移日志 / 失败残留对象（`ORPHAN` 清理）。
- 所有页面自适应 `layout-main` 容器，不出现多余嵌套双滚动条。

### 3. 共享连接管理交互
- `ConnectionManager.vue` 同时支持作为下拉选择器嵌入各面板，以及弹窗/抽屉维护列表（别名、引擎徽标、主机:端口、默认库、用户名、操作：测试/编辑/删除）。
- `ConnectionFormDialog.vue` 表单按“基本信息（别名/引擎）→ 连接地址（主机/端口/默认库）→ 凭据（用户名/密码）”分组；端口随引擎切换自动给出默认值（MySQL/TDSQL `3306`，PostgreSQL `5432`，GaussDB 给出可修改默认提示）；编辑态密码输入框留空占位提示“留空则保留原密码”；弹窗内提供“测试连接”按钮，在未保存前也可验证连通性；密码框统一 `autocomplete="new-password"` 且提供显示/隐藏切换。

### 4. 状态反馈、防误操作与无障碍
- 禁用态按钮若需展示原因提示（Tooltip），必须外包 `<span>`（Element Plus 禁用按钮不触发悬停事件）。
- 长耗时操作（精确 `COUNT(*)`、导出、导入、完整数据比对、迁移执行）必须提供明确加载态、禁用防重提交、耗时提示与超时/失败原因；错误详情支持弹窗查看与一键复制（脱敏后内容）。
- `ORPHAN` 残留对象显式清理（仅位于迁移比对工具）：仅对当前用户的 `ORPHAN` 状态记录显示“清理”按钮，弹窗展示对象所属连接、库名、临时/正式表名、来源任务信息与实时检查结果（目标库中是否存在），要求用户**手动输入完全一致的表名**后提交按钮才变为可用，按钮使用危险色样式并明确说明“仅删除 Stack 任务创建的残留表”；目标库中已不存在的记录只提供“标记清理”。
- 键盘焦点保持可见（`focus-visible`），动画尊重 `prefers-reduced-motion`；侧边栏“数据库工具箱”子菜单及收起弹出层必须适配深色侧栏配色。

### 5. 功能说明弹窗（感叹号）

- 两个页面（`/db-tools/backup`、`/db-tools/migrate`）的页面标题旁各放一个感叹号图标按钮（`@element-plus/icons-vue` 的 `WarningFilled` 或 `InfoFilled`，圆形浅底，hover 提示“功能说明”），点击打开共用组件 `FeatureInfoDialog.vue`。
- 弹窗用 `el-dialog`，标题“功能说明”，只读文本、分段小标题，右下角仅“我知道了”关闭按钮，支持 ESC 与点击遮罩关闭，不提供“不再提示”，每次点击都能重新打开；内容为静态说明，不读取连接信息、不包含任何密码或主机信息。
- 文案只讲关键实现逻辑，控制在 3 段、每段 2～4 条短句，不展示内部类名与代码细节。

**备份恢复页说明文案要点：**

1. **读库**：后端通过 JDBC 连接目标数据库，读取数据库/表/视图/存储过程/触发器/函数清单与表行数、数据大小；行数支持元数据估算与 `COUNT(*)` 精确统计，大小取元数据统计值。
2. **导出**：按表读取结构定义（列、类型、可空、默认值、注释、主键、索引）与数据，数据用游标分批读取，拼接成 `CREATE TABLE` 与分批 `INSERT` 语句后流式写出 `.sql` 文件，不把整库读入内存；整库导出一个文件，部分表按“一表一文件”逐个导出；视图/存储过程/触发器/函数按类型单独导出。
3. **导入**：边读边解析 `.sql` 文件，识别建表与插入语句，先校验文件类型、引擎一致性（MySQL/TDSQL 为 MySQL 兼容族，PostgreSQL/GaussDB 为 PostgreSQL 兼容族）与目标对象不存在，再分批执行；文件中的 `DROP`/`TRUNCATE` 等危险语句会被整文件拒绝，不覆盖已有表；失败时停止并记录日志，已创建的表登记为可清理的残留对象。

**迁移比对页说明文案要点：**

1. **读库**：后端通过 JDBC 连接源库与目标库，从数据库元数据/系统表（如 `information_schema`、`pg_catalog`，MySQL 建表语句通过 `SHOW CREATE TABLE` 读取）获取表清单、列类型与长度、可空、默认值、注释、主键与索引，行数用 `COUNT(*)` 或元数据统计值。
2. **比对**：结构比对把源/目标两侧的列、类型、可空、默认值、主键、索引逐项对齐比较；行数比对分别统计两侧行数；完整数据比对按主键或非空唯一键排序分批读取，对每行规范化后计算哈希并按主键对齐，只输出差异摘要与有限样本，不输出整表数据；无主键且无非空唯一键的表不支持完整数据比对。
3. **迁移**：仅允许同引擎族之间迁移（MySQL/TDSQL 一族、PostgreSQL/GaussDB 一族），跨引擎只做只读结构比对。结构迁移与结构+数据迁移在用户确认后，对已存在的目标表执行 `DROP`，再按源表结构经目标方言的字段类型映射拼接建表、主键、索引与注释语句重建，随后分批 `INSERT` 数据；仅数据迁移只允许目标表存在且为空表；中途失败留下半成品并登记为可清理的残留对象。

## 已确认决策（2026-12-25）

1. **导入文件边界**：首版只接收 `.sql` 文件，不要求必须是本工具导出的格式头；文件内危险语句整文件拒绝。
2. **GaussDB 驱动**：GaussDB/openGauss JDBC 驱动是 Java 依赖，由用户自行加入 `pom.xml` 维护，支持引擎不缩减。
3. **连接别名复用**：逻辑删除后允许重新创建同名连接（删除时改写已删除记录别名）。
4. **完整数据比对范围**：无主键且无非空唯一键的表标记为“不支持完整数据比对”，暂不增加整行哈希全表比对。
5. **日志保留**：备份与迁移日志长期保留，暂不自动清理。
6. **落库密钥变更**：不做密钥版本；更换 `stack.db-tools.secret-key` 会导致已有连接密码失效需重新录入，用户接受该维护代价。
7. **跨引擎**：跨引擎只允许只读比对，迁移直接拒绝。
8. **结构迁移先删后建**：迁移比对工具中，结构迁移与结构+数据迁移在用户显式确认（预检清单 + 输入 `DROP` + 一次性确认令牌）后，对已存在的目标表先 `DROP` 再重建；仅数据迁移只允许目标表存在且为空表；备份导入仍保持不覆盖、拒绝含 `DROP`/`TRUNCATE` 的文件；不提供独立的清空表/删除表按钮与 `TRUNCATE`。
9. **失败残留**：接受迁移失败留下半成品；失败残留的检查与用户保底清理统一通过数据库迁移比对工具完成，只允许用户主动清理 Stack 任务创建的 `ORPHAN` 残留对象；残留清理属于高权限操作，必须登录态执行并按 `user_id` 严格隔离（禁止访客、禁止跨用户）；`AGENTS.md` 4.3 节已补充覆盖上述两类场景的受控 `DROP` 例外。
