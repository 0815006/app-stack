# 斯塔克工具用户认证与密码安全 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为斯塔克工具增加“默认静默访客、可选登录”的账户体系，在不启用 HTTPS 的当前内网部署形态下提供一次性挑战防重放和密码上行加密，使用 Argon2id 保存用户密码，并初始化不可修改的员工号 `2036377` 用户。

**Architecture:** 后端使用 Spring Security 服务端会话、HttpOnly Cookie 和 CSRF 防护；用户密码只保存 Argon2id 哈希。登录、注册和修改密码使用一次性挑战值以及“RSA-OAEP 包裹临时 AES-256 密钥 + AES-256-GCM 加密结构化载荷”的混合信封，认证 RSA 密钥对固定配置在后端 YAML 中。前端使用 Pinia 保存非持久化的登录展示状态，纯 HTTP 内网环境使用 `node-forge`，不依赖只在安全上下文中可用的 Web Crypto API。

**Tech Stack:** Java 21、Spring Boot 3.4.4、Spring Security 6、MyBatis Plus、Flyway、MySQL 8.4、Vue 3、TypeScript、Pinia、Element Plus、`node-forge`。

**Spec:** 本计划依据 2026-12-25 对话中已确认的用户管理策略、密码强度要求、纯 HTTP 部署约束以及 `app-voyage` 的传输加密分析整理；实施前以本文件作为待人工审查规格。

## Global Constraints

- 所有说明和代码注释使用简体中文，代码标识符保持英文。
- 坚持最小改动，只创建完成当前账户认证所需的文件；本计划不实现数据库连接维护、备份恢复或数据迁移功能。
- 访客无需登录即可访问现有无状态工具；任何保存个人数据或使用个人凭据的能力必须要求登录。
- `X-Emp-No` 不再作为认证或授权依据。认证用户的 `user_id` 只能由后端会话获得。
- 7 位员工号是唯一且不可修改的登录标识，保留前导零；数据库唯一约束和注册事务必须阻止重复注册。
- 账户停用只改变状态，不物理删除用户记录，因此已使用的员工号不能再次被注册或复用。
- 认证 RSA 公钥、私钥和固定 `kid` 按项目要求直接配置在后端 YAML 中，不写入前端、文档、日志或异常消息。
- 默认用户通过 Flyway 初始化，员工号为 `2036377`、姓名为“默认用户”、状态为启用；迁移文件只保存 Argon2id 哈希，不保存默认密码明文。
- 密码、确认密码、原密码、传输密文和解密结果不得进入日志、审计详情、URL、Local Storage 或 Session Storage。
- 纯 HTTP 无法抵御主动中间人攻击。本计划实现的是被动抓包下的密码隐藏和请求防重放，不把纯 HTTP 宣称为安全传输边界。
- 用户密码使用 Argon2id 单向哈希，禁止使用 AES 加密用户密码，禁止自研哈希。
- 数据库结构只能通过 Flyway 迁移；不得执行无 `WHERE` 的更新、删除或任何清表操作。
- 所有 Controller 路径以 `/api` 开头，所有接口继续返回 `Result<T>`。

## Review Focus

- 伪造 `X-Emp-No`：即使请求头改成其他 7 位工号，也不能读取或修改该工号用户的个人数据。
- 员工号重复和变更：相同员工号的并发注册只能成功一次；任何接口、页面或更新 SQL 都不能修改已注册员工号。
- 挑战值重放与并发使用：同一挑战值的第二个请求必须失败，过期或用途不匹配的挑战值必须失败。
- 纯 HTTP 中间人：文档和实现都不得暗示应用层加密能够阻止替换公钥或篡改页面；该风险需由部署网络承担。
- 密码边界输入：包含空格、Unicode 字符、超长内容和仅满足表面组合规则的密码，必须有明确且前后端一致的校验结果。
- 会话切换：登录、退出、修改密码后不得保留旧身份；修改密码后旧会话必须失效。
- 访客静默体验：未登录状态首次打开页面不能出现 401 弹窗，只有访问受保护能力时才进入登录页。

---

## 范围边界

本计划只交付账户和认证基础设施：用户注册、登录、退出、查询当前身份、修改密码、访客降级、纯 HTTP 防重放传输以及测试。

本计划不创建数据库连接配置表。后续数据库工具箱功能必须绑定不可变 `user_id`，并把数据库连接密码作为可逆凭据单独设计：AES-256-GCM、随机 96 位 IV、128 位认证标签、后端 YAML 固定 256 位主密钥、密钥版本和禁止返回密文。该部分在数据库连接功能立项后另写实施计划，避免当前提前引入无调用方的加密代码。

## 文件结构

### 后端

- `java-stack-server/src/main/resources/db/migration/V2__user_auth.sql`：用户表、挑战值表和唯一约束。
- `java-stack-server/src/main/resources/db/migration/V3__bootstrap_default_user.sql`：插入员工号 `2036377` 的默认用户及其 Argon2id 哈希。
- `java-stack-server/src/main/java/com/stack/auth/entity/StackUserEntity.java`：用户持久化模型。
- `java-stack-server/src/main/java/com/stack/auth/entity/AuthChallengeEntity.java`：一次性挑战值持久化模型。
- `java-stack-server/src/main/java/com/stack/auth/mapper/StackUserMapper.java`：用户数据访问。
- `java-stack-server/src/main/java/com/stack/auth/mapper/AuthChallengeMapper.java`：挑战值签发、原子消费和过期处理。
- `java-stack-server/src/main/java/com/stack/auth/password/PasswordPolicy.java`：密码强度及相似性校验。
- `java-stack-server/src/main/java/com/stack/auth/password/PasswordEncoderConfig.java`：Argon2id 编码器。
- `java-stack-server/src/main/java/com/stack/auth/transit/TransitKeyProvider.java`：加载后端 YAML 中固定的 RSA 公钥、私钥和 `kid`。
- `java-stack-server/src/main/java/com/stack/auth/transit/AuthEnvelopeService.java`：解开 RSA-OAEP/AES-GCM 混合信封。
- `java-stack-server/src/main/java/com/stack/auth/challenge/AuthChallengeService.java`：签发、校验和一次性消费挑战值。
- `java-stack-server/src/main/java/com/stack/auth/service/AuthService.java`：注册、登录校验、修改密码和退出领域逻辑。
- `java-stack-server/src/main/java/com/stack/auth/security/StackUserDetails.java`：会话主体，包含用户 ID、员工号、姓名和密码版本。
- `java-stack-server/src/main/java/com/stack/auth/security/StackUserDetailsService.java`：按员工号加载有效用户。
- `java-stack-server/src/main/java/com/stack/auth/security/CurrentUserContext.java`：从 `SecurityContext` 读取当前用户，不读取请求头。
- `java-stack-server/src/main/java/com/stack/config/SecurityConfig.java`：公开接口、会话 Cookie、CSRF、401 响应和默认受保护策略。
- `java-stack-server/src/main/java/com/stack/controller/AuthController.java`：认证相关 HTTP 接口。
- `java-stack-server/src/main/java/com/stack/auth/dto/`：登录、注册、修改密码、挑战值和身份响应的不可变 DTO。
- 删除 `EmpContext.java` 与 `EmpContextConfig.java`：搜索确认当前无业务代码依赖后移除请求头身份模型。

### 前端

- `web-stack-vue/src/utils/authCrypto.ts`：获取公钥、申请挑战值并生成混合加密信封。
- `web-stack-vue/src/api/auth.ts`：认证接口和严格类型定义。
- `web-stack-vue/src/stores/auth.ts`：访客、未知、登录三态及初始化、登录、注册、退出、改密动作。
- `web-stack-vue/src/views/Login.vue`：登录页。
- `web-stack-vue/src/views/Register.vue`：注册页。
- `web-stack-vue/src/components/auth/ChangePasswordDialog.vue`：修改密码弹窗。
- 修改 `Header.vue`、`router/index.ts`、`request.ts` 和 `main.ts`，接入登录入口、路由守卫、401 处理和 CSRF 请求头。

### 文档与验证

- `docs/security/user-auth-threat-model.md`：说明纯 HTTP 威胁边界和部署责任。
- `java-stack-server/src/test/java/com/stack/auth/**`：后端单元测试和控制器测试。
- `web-stack-vue/src/utils/authCrypto.spec.ts`、`web-stack-vue/src/stores/auth.spec.ts`：前端加密和状态测试。
- 更新 `AGENTS.md` 中已过时的“自由切换工号”和“默认 0000000”描述。

## Task 1: 数据库模型与挑战值原子消费

**Files:**
- Create: `java-stack-server/src/main/resources/db/migration/V2__user_auth.sql`
- Create: `java-stack-server/src/main/java/com/stack/auth/entity/StackUserEntity.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/entity/AuthChallengeEntity.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/mapper/StackUserMapper.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/mapper/AuthChallengeMapper.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/challenge/AuthChallengeService.java`
- Test: `java-stack-server/src/test/java/com/stack/auth/challenge/AuthChallengeServiceTest.java`

**Interfaces:**
- Produces: `StackUserEntity` 字段 `id、empNo、name、passwordHash、status、failedLoginCount、lockedUntil、passwordVersion、lastLoginTime、passwordChangedTime、createTime、updateTime`。
- Produces: `AuthChallengeEntity` 字段 `id、tokenHash、purpose、expiresAt、usedAt、createTime`。
- Produces: `AuthChallengeMapper.consume(String tokenHash, String purpose, LocalDateTime now)`，返回受影响行数。
- Produces: `AuthChallengeService.issue(AuthPurpose purpose)` 与 `consume(String token, AuthPurpose purpose)`。
- Produces: `StackUserMapper` 只提供注册插入、密码更新、登录状态更新和账户状态更新方法；任何更新 SQL 都不包含 `emp_no` 列。

- [ ] **Step 1: 建立迁移和实体测试约束**

  `stack_user` 使用 `VARCHAR(32)` 主键、`emp_no CHAR(7) NOT NULL` 唯一索引、`password_hash VARCHAR(255)`，并包含账户状态、失败次数、锁定时间、密码版本和审计时间。员工号不得设置数据库默认值。`auth_challenge` 使用 `VARCHAR(32)` 主键、`token_hash CHAR(64)` 唯一索引、用途、过期时间和已使用时间。

- [ ] **Step 2: 编写失败的挑战值消费测试**

  `AuthChallengeServiceTest` 至少断言：令牌至少包含 256 位随机熵；数据库只保存 SHA-256 哈希；有效期固定 120 秒；有效挑战首次消费成功；第二次消费失败；过期失败；用途不匹配失败；并发消费只有一个请求成功。

- [ ] **Step 3: 实现迁移、实体、Mapper 与原子更新 SQL**

  实现 `AuthChallengeService`，其 `consume` 使用单条带条件的 `UPDATE`，条件同时包含令牌哈希、用途、`used_at IS NULL` 和 `expires_at > now`。不得先查询再在 Java 中判断后无条件更新。

- [ ] **Step 4: 运行后端测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=AuthChallengeServiceTest`

  Expected: 所有挑战值场景通过，且没有跳过测试。

## Task 2: 密码策略与 Argon2id

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/auth/password/PasswordPolicy.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/password/PasswordEncoderConfig.java`
- Test: `java-stack-server/src/test/java/com/stack/auth/password/PasswordPolicyTest.java`
- Modify: `java-stack-server/pom.xml`

**Interfaces:**
- Produces: `PasswordPolicy.validate(String password, String empNo, String name)`，失败抛出带稳定错误码的 `BusinessException`。
- Produces: `PasswordEncoder passwordEncoder()`，算法固定为 Argon2id，初始参数为内存 64 MiB、迭代 3 次、并行度 1、盐 16 字节、哈希 32 字节。

- [ ] **Step 1: 编写密码策略失败测试**

  覆盖少于 8 个字符、超过 64 个字符、缺少大小写/数字/特殊字符、与员工号或姓名相同、包含前后空格、Unicode 字符和空密码。密码原值不得被 `trim()` 后保存或校验。

- [ ] **Step 2: 运行测试确认失败**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=PasswordPolicyTest`

  Expected: 因 `PasswordPolicy` 尚不存在或断言未满足而失败。

- [ ] **Step 3: 实现密码策略和 Argon2id Bean**

  后端是强度规则的最终裁决者。特殊字符定义为非字母、非数字的可打印 ASCII 字符；最小长度为 8，最大长度为 64。错误消息不得回显密码内容。

- [ ] **Step 4: 运行测试确认通过**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=PasswordPolicyTest`

  Expected: PASS；同一密码两次编码得到不同哈希，且两次 `matches` 都为真。

## Task 3: 默认用户初始化

**Files:**
- Create: `java-stack-server/src/main/resources/db/migration/V3__bootstrap_default_user.sql`
- Test: `java-stack-server/src/test/java/com/stack/auth/BootstrapUserMigrationTest.java`

**Interfaces:**
- Produces: `stack_user` 中固定主键 `bootstrap_user_2036377`、员工号 `2036377`、姓名“默认用户”、状态 `ACTIVE`、密码版本 `1` 的初始记录。
- Produces: `password_hash` 使用与 Task 2 完全一致的 Argon2id 参数，迁移中不得出现默认密码明文。

- [ ] **Step 1: 编写迁移契约测试**

  `BootstrapUserMigrationTest` 读取 `V3__bootstrap_default_user.sql`，断言员工号为 `2036377`、姓名为“默认用户”、状态为 `ACTIVE`、主键长度不超过 32、密码字段名只有 `password_hash`，且哈希值符合 Argon2id PHC 字符串格式。

- [ ] **Step 2: 运行测试确认失败**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=BootstrapUserMigrationTest`

  Expected: 因迁移文件尚不存在而失败。

- [ ] **Step 3: 生成哈希并创建 Flyway 迁移**

  使用 Task 2 的 Argon2id 参数和用户已提供的默认密码，通过不提交到仓库的本地交互式工具生成一次哈希。禁止把默认密码写入 SQL、Java、测试、计划文档、批处理文件或命令行参数。迁移只插入 `password_hash`、固定员工号和账户基础字段。

- [ ] **Step 4: 运行迁移契约测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=BootstrapUserMigrationTest`

  Expected: 契约测试通过，迁移文件中没有默认密码明文。

## Task 4: 纯 HTTP 混合传输加密

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/auth/transit/TransitKeyProvider.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/transit/AuthEnvelopeService.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/dto/TransitEnvelope.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/challenge/AuthPurpose.java`
- Modify: `java-stack-server/src/main/resources/application.yml`
- Test: `java-stack-server/src/test/java/com/stack/auth/transit/AuthEnvelopeServiceTest.java`

**Interfaces:**
- Produces: `TransitKeyProvider.getKeyId()` 与 `getPublicKeySpkiBase64()`，配置键固定为 `stack.auth.transit.key-id`、`stack.auth.transit.rsa-public-key`、`stack.auth.transit.rsa-private-key`。
- Produces: `AuthEnvelopeService.decrypt(TransitEnvelope envelope, Class<T> payloadType)`。
- Consumes: Task 1 的 `AuthChallengeService.issue` 与 `consume`。
- 传输算法固定为 RSA-2048 OAEP-SHA-256（MGF1-SHA-256）包裹临时 AES-256 密钥，载荷使用 AES-256-GCM、12 字节随机 IV 和 128 位认证标签。
- `TransitEnvelope` 字段固定为 `kid、challengeToken、wrappedKey、iv、ciphertext`，均为 Base64URL 或 Base64 字符串。

- [ ] **Step 1: 编写真实加解密往返测试**

  测试使用测试专用临时 RSA 密钥，不使用生产密钥。断言 RSA 为 OAEP-SHA-256/MGF1-SHA-256，临时内容密钥为 AES-256，IV 为 12 字节，篡改任一密文字段或员工号 JSON 后解密失败。

- [ ] **Step 2: 编写密钥配置和字段篡改测试**

  断言 YAML 中 RSA 公钥、私钥或 `kid` 缺失、格式非法或公私钥不匹配时启动失败；`kid` 不匹配时拒绝解密；修改 `wrappedKey`、IV、密文或解密后的用途字段时拒绝处理。测试使用独立测试配置，不读取或输出正式 YAML 中的固定密钥值。

- [ ] **Step 3: 实现混合信封解密和挑战值服务**

  生成一组固定的 RSA-2048 密钥对和固定 `kid`，按项目要求直接写入后端 `application.yml`；后端只读取 YAML，不提供代码内备用密钥，也不从环境变量覆盖。客户端在 AES-GCM 明文中放入 `challengeToken、purpose、empNo` 和本次密码字段。后端先完成密文解密和结构解析，再调用 Task 1 的挑战值服务原子消费挑战值，最后执行业务操作。

- [ ] **Step 4: 运行测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=AuthEnvelopeServiceTest`

  Expected: 加解密、密钥配置和篡改拒绝测试全部通过。

## Task 5: 用户注册、登录校验与修改密码

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/auth/service/AuthService.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/dto/AuthPayloads.java`
- Test: `java-stack-server/src/test/java/com/stack/auth/service/AuthServiceTest.java`

**Interfaces:**
- Produces: `register(RegisterPayload payload)`，返回新建用户。
- Produces: `verifyLogin(LoginPayload payload)`，返回已认证用户主体。
- Produces: `changePassword(String userId, ChangePasswordPayload payload)`。
- 加密载荷字段固定为：登录 `empNo、password`；注册 `empNo、name、password、confirmPassword`；改密 `currentPassword、newPassword、confirmPassword`。

- [ ] **Step 1: 编写注册与登录失败测试**

  覆盖员工号格式、保留前导零、姓名长度、确认密码不一致、重复员工号、停用账户、锁定账户、错误密码、不存在员工号和密码哈希不匹配。错误密码与不存在员工号对外使用同一消息。

- [ ] **Step 2: 编写修改密码测试**

  断言原密码错误时不更新；新密码策略失败时不更新；新旧密码相同失败；成功后替换 `password_hash`、递增 `password_version` 并更新时间。

- [ ] **Step 3: 实现事务化领域服务**

  注册依赖数据库唯一约束处理并发重复，并将唯一键冲突转换为稳定的“该员工号已注册”业务错误；登录成功后清零失败次数并更新最后登录时间；达到 5 次失败后锁定 15 分钟。不得提供修改员工号的领域方法，任何更新都不能携带 `emp_no`。任何日志都不输出密码载荷。

- [ ] **Step 4: 运行测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=AuthServiceTest`

  Expected: 所有成功、失败和并发唯一性场景通过。

## Task 6: 服务端会话、CSRF 与移除 `X-Emp-No`

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/config/SecurityConfig.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/security/StackUserDetails.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/security/StackUserDetailsService.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/security/CurrentUserContext.java`
- Delete: `java-stack-server/src/main/java/com/stack/common/EmpContext.java`
- Delete: `java-stack-server/src/main/java/com/stack/config/EmpContextConfig.java`
- Modify: `java-stack-server/pom.xml`
- Test: `java-stack-server/src/test/java/com/stack/config/SecurityConfigTest.java`

**Interfaces:**
- Produces: `CurrentUserContext.requireUserId()`、`requireEmpNo()` 与 `optionalEmpNo()`。
- Session Cookie 名称固定为 `STACK_SESSION`，设置 `HttpOnly` 和 `SameSite=Lax`；纯 HTTP 环境不设置 `Secure`。
- 未认证响应状态为 HTTP 401，响应体 `code` 为 `40100`。

- [ ] **Step 1: 编写安全边界测试**

  断言 `/api/health`、`/api/system/info`、认证公钥、挑战值、登录、注册和当前身份查询可匿名访问；修改密码要求认证；未知 `/api/**` 默认要求认证。伪造 `X-Emp-No` 不改变安全上下文。

- [ ] **Step 2: 配置 Spring Security**

  使用服务端 `HttpSession`，登录和注册成功后执行会话固定攻击防护。启用 Cookie CSRF 仓库并暴露安全的 CSRF 获取接口；写操作要求 `X-XSRF-TOKEN`。不配置宽泛 CORS。

- [ ] **Step 3: 接入会话主体和密码版本检查**

  每次认证请求读取用户当前 `password_version`；会话版本落后时判定旧会话失效。修改密码递增版本，使所有旧会话失效。

- [ ] **Step 4: 删除请求头身份模型并运行测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=SecurityConfigTest`

  Expected: 所有匿名、认证、伪造请求头和会话失效测试通过。

## Task 7: 认证 HTTP 接口

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/controller/AuthController.java`
- Create: `java-stack-server/src/main/java/com/stack/controller/AuthCryptoController.java`
- Test: `java-stack-server/src/test/java/com/stack/controller/AuthControllerTest.java`

**Interfaces:**
- `GET /api/auth/transit-key`：返回 `kid、publicKey、algorithm`。
- `POST /api/auth/challenge`：入参 `purpose`，返回 `challengeToken、expiresAt`。
- `POST /api/auth/login`：入参 `TransitEnvelope`，成功建立会话并返回用户信息。
- `POST /api/auth/register`：入参 `TransitEnvelope`，成功建立会话并返回用户信息。
- `GET /api/auth/me`：访客返回 `{authenticated:false,user:null}`，登录返回用户 ID、员工号和姓名。
- `POST /api/auth/password`：要求登录，修改成功后销毁当前会话并要求重新登录。
- `POST /api/auth/logout`：销毁会话。
- `GET /api/auth/csrf`：返回可写 Cookie 的 CSRF 令牌初始化结果。
- 不提供修改员工号接口；`me` 响应中的员工号只读。

- [ ] **Step 1: 编写 MockMvc 协议测试**

  覆盖成功登录、注册后自动登录、错误密码、挑战重放、重复注册、尝试通过额外 `empNo` 字段修改员工号无效、访客 `me`、修改密码、退出和 CSRF 缺失。请求和响应不得出现密码字段。

- [ ] **Step 2: 实现控制器和 DTO 校验**

  Controller 只负责解密信封、调用领域服务、建立或销毁会话以及转换响应。业务校验放在 Service。不得把加密信封或解密载荷写入日志。

- [ ] **Step 3: 运行控制器测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=AuthControllerTest`

  Expected: 所有协议状态、Cookie、错误码和敏感字段检查通过。

## Task 8: 前端混合加密、认证 API 与状态管理

**Files:**
- Create: `web-stack-vue/src/utils/authCrypto.ts`
- Create: `web-stack-vue/src/api/auth.ts`
- Create: `web-stack-vue/src/stores/auth.ts`
- Modify: `web-stack-vue/src/utils/request.ts`
- Modify: `web-stack-vue/src/main.ts`
- Modify: `web-stack-vue/package.json`
- Test: `web-stack-vue/src/utils/authCrypto.spec.ts`
- Test: `web-stack-vue/src/stores/auth.spec.ts`

**Interfaces:**
- Produces: `encryptAuthPayload(purpose, payload, challenge)`，返回后端 `TransitEnvelope`。
- Produces: `useAuthStore()`，状态为 `unknown | guest | authenticated`，动作包括 `initialize、login、register、logout、changePassword`。
- `request.ts` 不再注入 `X-Emp-No`，改为发送 CSRF 头，并把 `code=40100` 交给认证状态模块处理。

- [ ] **Step 1: 增加 `node-forge` 和 Vitest**

  纯 HTTP 的局域网地址不属于浏览器安全上下文，不能依赖 `crypto.subtle`。使用 `node-forge` 完成 RSA-OAEP 和 AES-GCM，并锁定主摘要及 MGF1 均为 SHA-256。

- [ ] **Step 2: 编写加密与状态测试**

  前端测试使用测试专用 RSA 密钥和模拟接口，断言每次生成不同的 AES 密钥与 IV、载荷可被匹配私钥解开、确认密码不会被保存到状态、退出和 401 后状态回到访客。

- [ ] **Step 3: 实现加密工具、API 和 Pinia Store**

  Store 不持久化任何用户资料或密码。应用启动时静默调用 `/auth/me`；网络失败时保持“未知”并允许重试，不伪造登录身份。

- [ ] **Step 4: 运行前端测试和类型检查**

  Run: `npm --prefix web-stack-vue run test`

  Run: `npm --prefix web-stack-vue run type-check`

  Expected: 测试和 TypeScript 检查均通过。

## Task 9: 登录、注册、修改密码与顶栏状态

**Files:**
- Create: `web-stack-vue/src/views/Login.vue`
- Create: `web-stack-vue/src/views/Register.vue`
- Create: `web-stack-vue/src/components/auth/ChangePasswordDialog.vue`
- Modify: `web-stack-vue/src/router/index.ts`
- Modify: `web-stack-vue/src/components/Layout/Header.vue`

**Interfaces:**
- 路由新增 `/login` 与 `/register`，不放在主布局中；需要登录的未来路由使用 `meta.requiresAuth=true`。
- 访客顶栏显示“登录”；登录后显示姓名和只读员工号，下拉菜单只包含“修改密码”和“退出登录”，不提供员工号编辑入口。

- [ ] **Step 1: 编写路由守卫行为测试**

  覆盖访客访问公开工具、访客访问受保护路由、登录后返回原目标、会话过期后降级以及已登录访问登录页。

- [ ] **Step 2: 实现登录和注册页面**

  登录页包含 7 位员工号和密码；注册页包含 7 位员工号、姓名、密码和确认密码。提交期间禁用按钮，回车提交，失败后保留员工号但清空密码。重复注册时明确提示“该员工号已注册”。注册成功后自动进入原目标页，之后页面只能展示员工号，不能编辑。

- [ ] **Step 3: 实现修改密码和顶栏菜单**

  修改密码弹窗包含原密码、新密码和确认密码；成功后提示并回到登录页。退出必须等待服务端成功，失败时不得只清理本地显示状态。

- [ ] **Step 4: 验证前端构建**

  Run: `npm --prefix web-stack-vue run build`

  Expected: 类型检查和 Vite 构建通过；浏览器开发工具中登录、注册、改密请求体不出现密码明文。

## Task 10: 登录限流、日志脱敏与安全文档

**Files:**
- Create: `java-stack-server/src/main/java/com/stack/auth/throttle/LoginThrottleService.java`
- Create: `java-stack-server/src/main/java/com/stack/auth/throttle/ClientAddressResolver.java`
- Create: `docs/security/user-auth-threat-model.md`
- Modify: `java-stack-server/src/main/java/com/stack/auth/service/AuthService.java`
- Modify: `java-stack-server/src/main/java/com/stack/controller/AuthController.java`
- Modify: `java-stack-server/src/main/resources/logback-spring.xml`
- Modify: `AGENTS.md`
- Test: `java-stack-server/src/test/java/com/stack/auth/throttle/LoginThrottleServiceTest.java`

**Interfaces:**
- Produces: `LoginThrottleService.checkAllowed(String accountKey, String clientAddress)` 与 `recordFailure/recordSuccess`。
- 初始阈值：同一员工号 5 次失败锁定 15 分钟；同一客户端地址 20 次登录失败后限流 5 分钟。仅信任显式配置的代理转发头。

- [ ] **Step 1: 编写限流测试**

  覆盖成功清零、达到阈值拒绝、时间窗口结束恢复、不同账号互不影响，以及伪造 `X-Forwarded-For` 不能绕过限流。

- [ ] **Step 2: 实现限流和客户端地址解析**

  默认只使用 `request.getRemoteAddr()`；只有来自配置代理地址的请求才解析转发头。不得使用无界 Map 保存计数，使用带过期策略的缓存。

- [ ] **Step 3: 编写威胁模型并更新顶层规范**

  明确纯 HTTP 无法防御主动中间人、抓到的会话 Cookie 仍可重放、公钥必须由可信服务器下发；记录项目已明确接受“认证 RSA 密钥固定在后端 YAML 中、不轮换”的部署风险。把 `AGENTS.md` 的身份策略改为“访客默认，登录用户由服务端会话识别，禁止自由切换工号；7 位员工号全局唯一且注册后不可修改”。

- [ ] **Step 4: 运行日志与限流测试**

  Run: `mvn -f java-stack-server/pom.xml test -Dtest=LoginThrottleServiceTest`

  Expected: 限流测试通过；测试日志不包含密码和密文字段值。

## Task 11: 全量验证与交付检查

**Files:**
- Verify: 后端、前端和部署脚本
- Modify: `docs/security/user-auth-threat-model.md`，补充实际部署配置说明

**Interfaces:**
- Consumes: Task 1 至 Task 10 的全部接口。
- Produces: 可构建、可人工验收的账户认证基线。

- [ ] **Step 1: 执行后端全量验证**

  Run: `mvn -f java-stack-server/pom.xml test`

  Run: `mvn -f java-stack-server/pom.xml package -DskipTests`

  Expected: 测试全部通过，JAR 打包成功。

- [ ] **Step 2: 执行前端全量验证**

  Run: `npm --prefix web-stack-vue run test`

  Run: `npm --prefix web-stack-vue run build`

  Expected: 单元测试、类型检查和 Vite 构建全部通过。

- [ ] **Step 3: 执行人工安全验收**

  逐项验证：员工号 `2036377` 的用户在迁移后存在且可使用约定默认密码登录；再次注册 `2036377` 失败；该默认密码登录后可以修改密码；访客静默进入；右上角登录入口；注册后自动登录；同一员工号再次注册和并发注册均失败；员工号前导零保持不变；页面和接口均不能修改员工号；错误密码统一提示；修改 `X-Emp-No` 无效；重复使用挑战值失败；退出后旧 Cookie 失效；修改密码后旧会话失效；日志、网络面板和持久化存储中不存在明文密码。

- [ ] **Step 4: 重新构建交付物**

  Run: `cmd /c deploy\build-web-lan.bat`

  Run: `cmd /c deploy\build-server-lan.bat`

  Expected: 产物继续输出到 `bin/stack-web` 和 `bin/stack-server`，文件队形不变化；认证 RSA 密钥只存在于后端 YAML，不进入前端静态资源。

## 后续独立计划：数据库连接密码

数据库连接维护功能实施时必须另写计划并满足以下已确定约束：

- 连接配置使用 `user_id` 归属，不能使用可伪造的 `emp_no`。
- 数据库密码传输继续采用一次性挑战值和混合加密信封。
- 落库采用 AES-256-GCM，随机 12 字节 IV、128 位标签和固定 32 字节密钥。
- AES 主密钥按项目要求配置在后端 YAML 中，不得与认证 RSA 私钥复用；密文保存密钥版本。
- 查询接口不返回明文或密文；后端只在建立连接的单次请求内存中解密。
- 编辑时密码留空表示保留原密文，填写新密码时重新生成 IV 并加密。

