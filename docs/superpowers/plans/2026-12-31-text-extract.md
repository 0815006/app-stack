# 斯塔克工具：文本提取复刻 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

> **实施状态：** 2026-12-31 已按本计划完成全部 7 个任务；后端 mvn test 通过，前端 81 项测试 / 类型检查 / 构建通过；浏览器冒烟通过（登录态上传、Excel/Word 转换、删除，未登录接口 401，Flyway V9 已应用）。

**Goal:** 在斯塔克工具复刻 app-aicode 的“文本提取”工具：保留原版“后端文件托管 + 前端浏览器解析”的架构优势（解析零后端成本、重依赖按需加载），但按 stack 基线重做存储与安全层——强制登录、按用户 ID 目录隔离、文件归属校验下载、删除鉴权，全部接口纳入会话与 CSRF 体系。

**Architecture:** 后端新增 `textextract` 模块（Flyway 元数据表 + Service + Controller），文件落盘到 `<storage-root>/<userId>/` 用户专属目录，下载改为带归属校验的受控接口，不再使用 app-aicode 的静态资源映射；前端新增解析引擎 `src/utils/docExtract.ts`（xlsx / mammoth / turndown，动态 import 懒加载）与 `TextExtract.vue` 页面（Vue 3 `<script setup lang="ts">` 重写），接入路由与侧边栏，路由标记 `requiresAuth: true`。

**Tech Stack:** Java 21、Spring Boot 3.4.x、MyBatis Plus 3.5.x、Flyway、Spring Security（已有会话 + CSRF 体系）；Vue 3.5、TypeScript 5.7、Element Plus 2.9、Vite 6、Vitest 5、SheetJS `xlsx`（仓库已有 CDN 0.20.3，不新增）、`mammoth`、`turndown`（新增）。

**Spec:** 本计划依据 2026-12-31 对 app-aicode 文本提取功能的完整走读结论，复刻范围仅限该工具。移植基准源文件（app-aicode 仓库，只读参考）：

- `D:\ProjectDir\app-aicode\java-aicode-server\src\main\java\com\bocfintech\allstar\controller\ExtractFileController.java`
- `D:\ProjectDir\app-aicode\java-aicode-server\src\main\java\com\bocfintech\allstar\config\WebConfig.java`（静态映射方案，本计划明确弃用，见下）
- `D:\ProjectDir\app-aicode\java-aicode-server\src\main\resources\application.yml`（text-extract 配置段）
- `D:\ProjectDir\app-aicode\web-aicode-vue\src\views\TextExtract.vue`
- `D:\ProjectDir\app-aicode\web-aicode-vue\src\api\text-extract.js`

---

## 与 app-aicode 原实现的差异决策

| # | 项 | app-aicode 现状 | 本计划决策 | 理由 |
|---|---|---|---|---|
| 1 | 登录要求 | 无任何身份校验，文件全局共享 | 全部接口强制登录；前端路由 `requiresAuth: true` | stack 规范：持久化写入必须登录 |
| 2 | 存储隔离 | 所有文件存同一目录 | 落盘到 `<storage-root>/<userId>/`，按用户 ID 隔离 | 用户只能触达自己目录内的文件 |
| 3 | 文件下载 | `/api/uploads/text-extract/**` 静态映射，知道文件名即可任意下载 | `GET /api/text-extract/file/content?fileName=` 受控接口：先查当前用户元数据，再校验解析路径仍在用户目录内 | 静态映射无法做归属校验，必须弃用 |
| 4 | 文件清单 | 扫磁盘目录 | 查 `text_extract_file` 元数据表（`user_id` 过滤） | 列表、归属、防重都走数据库，行为可审计 |
| 5 | 上传校验 | 仅扩展名白名单 | 扩展名白名单 + 文件大小上限（默认 20MB）+ 文件名清洗（剥离路径分隔符与非法字符） | 外部输入必须校验 |
| 6 | 解析位置 | 前端浏览器（xlsx / mammoth / turndown） | 保持不变，引擎抽为独立 TS 模块 | 解析零后端成本、动态 import 不占首屏包、只解析用户自己的文件无解析型 DoS 风险 |
| 7 | 响应结构 | `ResultBean` | `Result<T>` + `BusinessException` 稳定业务错误码 | stack 统一基线 |
| 8 | 依赖版本 | `xlsx@0.18.5`（npm registry，有已知漏洞） | 复用仓库已有 `xlsx@0.20.3`（官方 CDN 源）；新增 `mammoth`、`turndown` + `@types/turndown` | 安全基线，前端包管理零额外改动 |

## Global Constraints

- 所有说明与代码注释使用简体中文，代码标识符保持英文。
- 后端基线：Controller 只做协议转换与参数校验，业务逻辑进 Service；`@RequestMapping` 以 `/api` 开头，禁止 `/v1` 等版本前缀；统一返回 `Result<T>`；业务错误使用 `BusinessException` + 稳定错误码。
- 身份获取一律通过 `CurrentUserContext`（如 `requireUserId()`），禁止 Controller 向 Service 透传身份参数；禁止恢复 `X-Emp-No` 之类的前端可伪造凭据。
- 前端基线：Vue 3 `<script setup lang="ts">`、禁止 `any`、Element Plus 组件与 `@element-plus/icons-vue` 图标；接口函数集中在 `src/api/text-extract.ts`，走 `src/utils/request.ts`（写操作自动携带 CSRF 头，前端零额外处理）。
- 最小改动：只新增/修改与本计划直接相关的文件；不改 `SecurityConfig`（新增接口已被 `anyRequest().authenticated()` 自然覆盖）、不改 `GlobalExceptionHandler`、不动其他工具页。
- `xlsx` 依赖已在 `package.json`（官方 CDN 0.20.3），禁止改回 npm registry 的 0.18.5。
- 引擎移植纪律：转换函数的输入输出契约、算法结构与常量（`defval: ''`、`raw: false`、`<br>` 换行替换、`headingStyle: 'atx'`、`codeBlockStyle: 'fenced'`、`convertImage` 忽略图片、段落 trim 去空）与原版保持一致；唯一的结构化拆分是把解析逻辑从页面抽到 `docExtract.ts` 并补类型。
- 结果渲染必须使用文本插值（`<pre>{{ text }}</pre>`），禁止 `v-html`，防止文件内容注入脚本。
- 敏感信息纪律：日志不得输出文件内容、会话 Cookie 或密钥；存储目录路径可记录但不含用户文件内容。
- 涉及页面开发的任务（Task 5）在实施时须先加载并使用 `ui-ux-pro-max` 技能（AGENTS.md 前端设计路由铁律）。
- 每个任务结束时运行与风险匹配的验证，全部通过才可提交；Git 提交信息使用中文（如 `文本提取：新增文件元数据表`）。

## Review Focus

- **越权下载**：`file/content` 必须先按 `(当前 userId, fileName)` 查元数据，再 `resolve` + `normalize` + `startsWith` 双重校验物理路径；用另一账号请求他人 `fileName` 必须返回“文件不存在”（Task 2 测试钉死）。
- **路径穿越**：上传与下载对 `fileName` 做清洗/校验后仍不信任——`..`、绝对路径、含路径分隔符的名称一律拒绝（Task 2 测试钉死）。
- **上传补偿**：文件落盘成功但元数据插入失败时必须删除已写入的物理文件，避免产生无归属的孤儿文件（Task 2 测试钉死）。
- **转换行为保真**：多 Sheet JSON 的外层包装、单 Sheet 直接数组、Markdown 表头/分隔行/单元格 `\n`→`<br>`、Word 段落 trim 去空、turndown 移除图片——与 app-aicode 输出逐字节一致（Task 4 测试钉死 Excel 与 HTML→Markdown 路径；mammoth 路径留待 Task 7 冒烟）。
- **XSS**：预览区只允许 `{{ }}` 文本插值；文件名展示同样走插值。

---

## 文件结构

- Create: `java-stack-server/src/main/resources/db/migration/V9__text_extract_file.sql` — 文件元数据表
- Create: `java-stack-server/src/main/java/com/stack/textextract/entity/TextExtractFileEntity.java`
- Create: `java-stack-server/src/main/java/com/stack/textextract/mapper/TextExtractFileMapper.java`
- Create: `java-stack-server/src/main/java/com/stack/textextract/dto/TextExtractFileItem.java`（record）
- Create: `java-stack-server/src/main/java/com/stack/textextract/dto/TextExtractFileUploaded.java`（record）
- Create: `java-stack-server/src/main/java/com/stack/textextract/service/TextExtractFileService.java`
- Create: `java-stack-server/src/main/java/com/stack/textextract/controller/TextExtractFileController.java`
- Create: `java-stack-server/src/test/java/com/stack/textextract/service/TextExtractFileServiceTest.java`
- Modify: `java-stack-server/src/main/resources/application.yml` — 新增 `stack.text-extract` 配置段
- Create: `web-stack-vue/src/utils/docExtract.ts` — 解析引擎（自 app-aicode 页面逻辑抽取 + TS 类型化）
- Create: `web-stack-vue/src/utils/docExtract.spec.ts` — 引擎单元测试
- Create: `web-stack-vue/src/api/text-extract.ts` — 接口封装与类型
- Create: `web-stack-vue/src/views/TextExtract.vue` — 文本提取页面（Vue 3 重写）
- Modify: `web-stack-vue/src/router/index.ts` — 新增 `/text-extract` 路由（`requiresAuth: true`）
- Modify: `web-stack-vue/src/components/Layout/Sidebar.vue` — 新增菜单项
- Modify: `web-stack-vue/package.json`（新增 mammoth、turndown、@types/turndown）及 `package-lock.json`

## 数据模型（V9__text_extract_file.sql）

```sql
CREATE TABLE text_extract_file (
    id            VARCHAR(32)  NOT NULL COMMENT '主键，雪花 ID',
    user_id       VARCHAR(32)  NOT NULL COMMENT '归属用户 ID',
    file_name     VARCHAR(255) NOT NULL COMMENT '存储文件名，重名时追加毫秒时间戳',
    original_name VARCHAR(255) NOT NULL COMMENT '用户上传时的原始文件名',
    file_size     BIGINT       NOT NULL COMMENT '文件大小（字节）',
    file_type     VARCHAR(10)  NOT NULL COMMENT '文件类型：word / excel',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_text_extract_file (user_id, file_name),
    KEY idx_text_extract_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='文本提取工具上传文件元数据';
```

## 接口设计（全部需登录会话）

| 方法 | 路径 | 说明 | 请求 | 响应 data |
|---|---|---|---|---|
| POST | `/api/text-extract/upload` | 上传文件 | `multipart/form-data`，字段 `file` | `{ fileName, originalName, fileSize, fileType }` |
| GET | `/api/text-extract/files` | 当前用户文件列表 | — | `[{ fileName, originalName, fileSize, fileType, createTime }]`，按 `create_time` 倒序 |
| GET | `/api/text-extract/file/content` | 下载文件字节流（归属校验后） | query `fileName` | `application/octet-stream` |
| DELETE | `/api/text-extract/file` | 删除文件（记录 + 物理文件） | query `fileName` | `"删除成功"` |

业务错误码（写入常量并保持稳定）：`40010` 文件类型不支持；`40011` 文件超过大小限制；`40012` 文件名不合法；`40410` 文件不存在或无权访问。

---

### Task 1: 数据表与持久层

**Files:**
- Create: `V9__text_extract_file.sql`、`TextExtractFileEntity.java`、`TextExtractFileMapper.java`

**Interfaces:**
- Produces:

```java
@TableName("text_extract_file")
public class TextExtractFileEntity {
    @TableId(type = IdType.ASSIGN_ID) private String id;   // VARCHAR(32) 雪花 ID
    private String userId;         // 归属用户 ID VARCHAR(32)
    private String fileName;       // 存储文件名
    private String originalName;   // 原始文件名
    private Long fileSize;         // 字节
    private String fileType;       // word / excel
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
public interface TextExtractFileMapper extends BaseMapper<TextExtractFileEntity> {}
```

- [x] **Step 1:** 创建 `V9__text_extract_file.sql`，内容为上方“数据模型” DDL，逐字段补中文 COMMENT。
- [x] **Step 2:** 创建实体与 Mapper：实体使用 `@Data`，主键 `@TableId(type = IdType.ASSIGN_ID)`；字段名用驼峰并依赖 MyBatis Plus 驼峰映射，不写 XML。
- [x] **Step 3:** 验证：`mvn test`（用例在 Task 3 补充，本步先保证编译与 Flyway 语法无误）。

Run: `mvn -q -f java-stack-server/pom.xml compile`
Expected: 编译通过。

- [x] **Step 4:** 提交：`git add java-stack-server/src/main/resources/db/migration/V9__text_extract_file.sql java-stack-server/src/main/java/com/stack/textextract/entity java-stack-server/src/main/java/com/stack/textextract/mapper && git commit -m "文本提取：新增文件元数据表与持久层"`

---

### Task 2: 后端服务与接口（目录隔离 + 登录权限）

**Files:**
- Create: `TextExtractFileService.java`、`TextExtractFileController.java`、`dto/TextExtractFileItem.java`、`dto/TextExtractFileUploaded.java`
- Modify: `application.yml`

**Interfaces:**
- Consumes: Task 1 的 Mapper 与实体；`CurrentUserContext`；`Result`、`BusinessException`
- Produces: 上方“接口设计”表的 4 个端点；DTO 均为 Java record：

```java
public record TextExtractFileUploaded(String fileName, String originalName, long fileSize, String fileType) {}
public record TextExtractFileItem(String fileName, String originalName, long fileSize, String fileType, LocalDateTime createTime) {}
```

**配置（`application.yml` 合并进已有 `stack:` 段，不新增顶层键）：**

```yaml
stack:
  text-extract:
    storage-root: ${STACK_EXTRACT_DATA_ROOT:D:/data/stack/text-extract}
    max-file-size-mb: 20
```

**Service 行为契约：**

1. `upload(MultipartFile file)`：
   - 空文件、原始文件名为空、含 `\` 或 `/` 路径分隔符 → `BusinessException(40012)`；
   - 扩展名不在 `.docx/.xlsx/.xls` 白名单 → `40010`；`file.getSize()` 超过 `max-file-size-mb` → `40011`；
   - 文件名清洗：取扩展名后，对主名剥离 `\ / : * ? " < > |` 与控制字符，保留中文与常规字符；
   - 存储目录为 `storage-root/<userId>`，不存在则 `Files.createDirectories`；物理文件或元数据记录已存在同名时，主名后追加 `_<System.currentTimeMillis()>`；
   - 先写物理文件，再插元数据；插入失败时删除已写文件并抛业务异常（补偿，防孤儿文件）。
2. `list()`：`LambdaQueryWrapper` 按 `userId` 等值查询、`create_time` 倒序，映射为 `TextExtractFileItem`。
3. `loadContent(String fileName)`：先按 `(userId, fileName)` 查元数据，无记录 → `40410`；再 `Path target = userDir.resolve(fileName).normalize()` 且必须 `startsWith(userDir)`，否则 `40410`；物理文件缺失 → `40410`；返回 `byte[]`。
4. `delete(String fileName)`：同上查元数据并校验路径；删除物理文件（不存在则跳过），再删元数据记录；物理删除失败 → 业务异常“删除失败”。

- [x] **Step 1:** 创建两个 DTO record。
- [x] **Step 2:** 创建 `TextExtractFileService`，用 `@Value` 注入 `storage-root` 与 `max-file-size-mb`，按上方契约实现 `upload/list/loadContent/delete`；`userId` 一律来自 `CurrentUserContext.requireUserId()`。
- [x] **Step 3:** 创建 `TextExtractFileController`：`@RequestMapping("/api/text-extract")`；`upload` 用 `@RequestParam("file") MultipartFile`；`loadContent` 返回 `ResponseEntity<byte[]>`（`MediaType.APPLICATION_OCTET_STREAM`）；三个 JSON 方法用 `Result.success(...)` 包装，content 端点返回字节流，全部逻辑委托 Service（stack 未引入 swagger，不加新注解依赖）。
- [x] **Step 4:** 更新 `application.yml` 配置段。

Run: `mvn -q -f java-stack-server/pom.xml compile`
Expected: 编译通过。

- [x] **Step 5:** 提交：`git add java-stack-server/src/main/java/com/stack/textextract java-stack-server/src/main/resources/application.yml && git commit -m "文本提取：实现用户隔离的文件服务与接口"`

---

### Task 3: 后端单元测试

**Files:**
- Create: `TextExtractFileServiceTest.java`

**测试策略：** `@ExtendWith(MockitoExtension.class)` + `@TempDir` 注入临时 `storage-root`，`TextExtractFileMapper` 用 Mockito 打桩；不依赖真实 MySQL。构造真实小文件（`byte[]` 内容不校验格式，Service 只做扩展名/大小/路径处理）。

- [x] **Step 1:** 覆盖用例：
  - 非白名单扩展名（`.txt`）→ 抛 `40010`；
  - 超过大小限制 → 抛 `40011`；
  - 文件名含 `..` 或路径分隔符 → 抛 `40012`；
  - 正常上传：物理文件落在 `<tmp>/<userId>/` 内，元数据字段正确（`fileType` word/excel 推断正确）；
  - 同名重复上传：第二次的 `fileName` 带时间戳后缀；
  - 元数据插入抛异常时：物理文件被删除（补偿生效）；
  - `loadContent`：本人文件返回字节且内容一致；`fileName` 为 `../other/secret.docx` → `40410`；无元数据记录 → `40410`；
  - `delete`：记录与物理文件同时消失；物理文件已不存在时仍删除记录成功。
- [x] **Step 2:** 运行测试。

Run: `mvn -q -f java-stack-server/pom.xml test`
Expected: 全部 PASS（含仓库既有测试）。

- [x] **Step 3:** 提交：`git add java-stack-server/src/test/java/com/stack/textextract && git commit -m "文本提取：补充文件服务单元测试"`

---

### Task 4: 前端解析引擎 docExtract.ts

**Files:**
- Create: `web-stack-vue/src/utils/docExtract.ts`、`web-stack-vue/src/utils/docExtract.spec.ts`
- Modify: `web-stack-vue/package.json`、`package-lock.json`

**Interfaces:**
- Consumes: 无（引擎为纯函数模块，第三方库在函数内动态 import）
- Produces:

```ts
// 全部函数的转换契约与 app-aicode TextExtract.vue 一致
export function excelToJson(buffer: ArrayBuffer): string
export function excelToMarkdown(buffer: ArrayBuffer): string
export async function wordToJson(buffer: ArrayBuffer, fileName: string): Promise<string>
export async function wordToMarkdown(buffer: ArrayBuffer): Promise<string>
export function htmlToMarkdown(html: string): string  // wordToMarkdown 的第二段，独立导出便于测试
```

**行为契约（与原版逐条对应）：**

1. Excel 读法：`XLSX.read(new Uint8Array(buffer), { type: 'array', raw: false })`。
2. `excelToJson`：`sheet_to_json(sheet, { defval: '' })`；单 Sheet 输出数组 JSON，多 Sheet 外层按 Sheet 名包装为对象；空工作簿返回 `'{}'`。
3. `excelToMarkdown`：`sheet_to_json(sheet, { header: 1, defval: '', raw: false })`；首行为表头，第二行 `---` 分隔；多 Sheet 时每个表前加 `## <Sheet名>`；空 Sheet 跳过；单元格内 `\n` 替换为 `<br>`。
4. `wordToJson`：`mammoth.extractRawText({ arrayBuffer })` → 按换行拆分、`trim`、过滤空行 → `JSON.stringify({ fileName, paragraphs }, null, 2)`。
5. `wordToMarkdown`：`mammoth.convertToHtml({ arrayBuffer }, { convertImage: null })`（忽略图片；TS 类型如不接受 `null`，用最小范围 `as` 断言并附一行中文注释，禁止改行为）→ `htmlToMarkdown`。
6. `htmlToMarkdown`：`new TurndownService({ headingStyle: 'atx', codeBlockStyle: 'fenced' })`，`remove('img')` 后 `turndown(html)`。
7. 库加载保持模块级缓存 + 函数内 `await import(...)`（懒加载 chunk，不占首屏包）；`mammoth` 自带类型，`turndown` 用 `@types/turndown`，动态 import 类型从 `import('...')` 推导，禁止 `any`。

- [x] **Step 1:** 安装依赖（先用 Context7 核对 mammoth / turndown 当前版本与类型支持，mammoth 自 1.6 起自带类型，无需 `@types/mammoth`）：

Run: `cd web-stack-vue && npm install mammoth turndown && npm install -D @types/turndown`
Expected: `package.json` dependencies 出现 `mammoth`、`turndown`，devDependencies 出现 `@types/turndown`；`xlsx` 保持 CDN 地址不变。

- [x] **Step 2:** 实现 `docExtract.ts`（文件头注释注明“自 app-aicode TextExtract.vue 抽取并类型化”）。
- [x] **Step 3:** 编写 `docExtract.spec.ts`：
  - 用 `XLSX.utils.book_new/book_append_sheet/aoa_to_sheet` + `XLSX.write(wb, { type: 'array' })` 在测试内构造真实 Excel 缓冲，覆盖：单 Sheet JSON 为数组、多 Sheet JSON 按 Sheet 名包装、空单元格补 `''`、Markdown 表头/分隔行/多 Sheet `##` 标题、单元格换行 → `<br>`、空 Sheet 跳过；
  - `htmlToMarkdown`：`<h1>` → 一级标题、代码块 → 围栏、`<img>` 被移除；
  - `wordToJson` / `wordToMarkdown` 的 mammoth 路径不写单测（需真实 docx），留待 Task 7 冒烟验证。
- [x] **Step 4:** 运行测试与类型检查。

Run: `cd web-stack-vue && npx vitest run src/utils/docExtract.spec.ts && npm run type-check`
Expected: 全部 PASS，无 TS 报错。

- [x] **Step 5:** 提交：`git add web-stack-vue/src/utils/docExtract.ts web-stack-vue/src/utils/docExtract.spec.ts web-stack-vue/package.json web-stack-vue/package-lock.json && git commit -m "文本提取：移植前端解析引擎"`

---

### Task 5: 前端 API 封装与页面

**Files:**
- Create: `web-stack-vue/src/api/text-extract.ts`、`web-stack-vue/src/views/TextExtract.vue`

**Interfaces:**
- Consumes: Task 2 的 4 个端点；Task 4 的引擎；`@/utils/clipboard`
- Produces: 路由名 `TextExtract`（Task 6 接入）

```ts
// src/api/text-extract.ts
export interface TextExtractFileInfo {
  fileName: string
  originalName: string
  fileSize: number
  fileType: 'word' | 'excel'
  createTime: string
}
export interface TextExtractFileUploaded {
  fileName: string
  originalName: string
  fileSize: number
  fileType: 'word' | 'excel'
}
export function uploadTextExtractFile(file: File): Promise<TextExtractFileUploaded>
export function listTextExtractFiles(): Promise<TextExtractFileInfo[]>
export function deleteTextExtractFile(fileName: string): Promise<string>
export function loadTextExtractBuffer(fileName: string): Promise<ArrayBuffer>  // responseType: 'arraybuffer'，fileName encodeURIComponent
```

**页面行为（以 app-aicode TextExtract.vue 为基准，Vue 3 重写）：**

- 布局沿用原版双栏结构（左侧 320px 文件列表 + 右侧内容预览），外层套 stack 工具页 hero 风格；hero meta 文案为“支持 .docx / .xlsx / .xls · 登录后使用 · 文件按用户隔离存储”（不写“本地处理 · 数据不上传”，本工具会上传）。
- 文件列表：图标按 `fileType` 区分、大小格式化、上传时间展示、删除按钮（`ElMessageBox.confirm` 确认）；空状态 `el-empty`。
- 上传：隐藏 `<input type="file" accept=".docx,.xlsx,.xls">`；选择后前端先做大小预检（20MB，与后端配置一致，超限直接提示不发请求）；上传期间 loading 遮罩 + 按钮防重复；成功后刷新列表并提示。
- 转换：选中文件后点「转成 JSON」/「转成 Markdown」→ `loadTextExtractBuffer` 拉取字节（`rawBuffer` 按当前文件缓存，切文件失效）→ 调引擎 → 预览区展示；转换期间按钮 loading、禁用另一个转换按钮。
- 预览区：结果类型 tag（JSON/Markdown）+ 行数统计 + `<pre>{{ text }}</pre>` 深色代码区（文本插值，禁止 `v-html`）；「复制」按钮用 `copyToClipboard`，无内容时禁用。
- 状态：`fileList / selectedFile / extractedContent / activeMode('json'|'markdown') / converting / uploading / listLoading / rawBuffer`；`this.$message` → `ElMessage`、`this.$confirm` → `ElMessageBox.confirm`、`size="mini"` → `size="small"`。
- 错误处理：转换失败清空结果并 `ElMessage.error`；`40410`（文件已被服务端清理）时提示并自动刷新列表。

- [x] **Step 1:** 加载 `ui-ux-pro-max` 技能，视觉基线参照 `src/views/JsonToExcel.vue` 的 tool-page 结构。
- [x] **Step 2:** 实现 `src/api/text-extract.ts`（类型 + 4 个函数；`loadTextExtractBuffer` 走 `request` 实例并显式 `responseType: 'arraybuffer'`，拦截器对该类型已有直通分支）。
- [x] **Step 3:** 实现 `TextExtract.vue`（`<script setup lang="ts">`，复杂度集中单页可接受；如需拆分，列表抽到 `src/components/text-extract/FileListPanel.vue`）。
- [x] **Step 4:** 验证。

Run: `cd web-stack-vue && npm run type-check && npm run build`
Expected: 通过。

- [x] **Step 5:** 提交：`git add web-stack-vue/src/api/text-extract.ts web-stack-vue/src/views/TextExtract.vue && git commit -m "文本提取：按新基线重写页面"`

---

### Task 6: 路由与菜单接入

**Files:**
- Modify: `web-stack-vue/src/router/index.ts`、`web-stack-vue/src/components/Layout/Sidebar.vue`

- [x] **Step 1:** 在 `json-to-excel` 路由之后、`db-tools/backup` 之前插入：

```ts
{
  path: 'text-extract',
  name: 'TextExtract',
  component: () => import('@/views/TextExtract.vue'),
  meta: { title: '文本提取', requiresAuth: true },
},
```

- [x] **Step 2:** 在 `Sidebar.vue` 的 `/json-to-excel` 菜单项之后、`db-tools` 子菜单之前插入（复用已导入的 `Document` 图标，无新增导入）：

```vue
<el-menu-item index="/text-extract">
  <el-icon aria-hidden="true"><Document /></el-icon>
  <template #title>文本提取</template>
</el-menu-item>
```

- [x] **Step 3:** 验证。

Run: `cd web-stack-vue && npm run type-check && npm run build`
Expected: 通过。

- [x] **Step 4:** 提交：`git add web-stack-vue/src/router/index.ts web-stack-vue/src/components/Layout/Sidebar.vue && git commit -m "接入文本提取路由和菜单"`

---

### Task 7: 全量验证与手动冒烟

**Files:** 无新增（验证任务）

- [x] **Step 1:** 全量自动化验证。

```bash
mvn -q -f java-stack-server/pom.xml test
cd web-stack-vue && npm run test && npm run type-check && npm run build
```

Expected: 全部通过。

- [x] **Step 2:** dev 联调冒烟（后端 `mvn spring-boot:run` + 前端 `npm run dev`，需本地 MySQL 且 Flyway 已建 `stack_db`）：

  - 未登录访问 `/text-extract` → 跳转登录页；登录后正常进入。
  - 上传 `.docx` 与 `.xlsx` → 列表出现、类型图标正确；上传 `.txt` / 超大文件 → 明确报错。
  - Word：转 JSON 输出段落（无空行）、转 Markdown 保留标题层级且无图片；Excel：单/多 Sheet 两种 JSON 形态、Markdown 表格与 `<br>` 换行。
  - 复制结果成功；删除文件带确认框，删除后列表刷新。
  - 同名文件重复上传 → 第二次带时间戳后缀。
  - **隔离验证**：注册第二个账号登录 → 列表为空；以第二账号请求第一账号的 `/api/text-extract/file/content?fileName=<对方文件>` → 返回“文件不存在或无权访问”。
  - 检查磁盘：`storage-root` 下仅存在 `<userId>/` 一级用户目录，文件都在各自目录内。

- [x] **Step 3:** 冒烟中修复的问题单独提交（中文说明），`git status` 确认无遗留改动。
