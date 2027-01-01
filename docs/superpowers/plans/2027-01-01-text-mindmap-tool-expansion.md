# 文本与导图工具补齐建议 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**状态：暂不实施，仅作为后续决策记录。**

**Goal:** 在“文本与导图”分组内补齐高频纯文本处理能力，并以现有工具增强的方式建立 Markdown 大纲与思维导图之间的联系，避免继续增加零散菜单。

**Architecture:** 第一阶段新增独立的“文本整理”工具；第二阶段把 Markdown 大纲导入/导出放入现有思维导图；第三阶段评估在现有文本提取中增加文本型 PDF 支持。实施时拆为三个独立计划，不同时开发。

**Tech Stack:** Vue 3、TypeScript、Element Plus、Vite、Vitest。

**Spec:** 暂无独立设计文档；本文件记录当前推荐范围、优先级和后续拆分方式。

## Global Constraints

- 保持现有“文本与导图”分组名称，不新增工具分组。
- 文本整理和文本型 PDF 解析优先在浏览器本地完成，不上传用户输入。
- Markdown 大纲与思维导图互转放入现有思维导图能力，不增加独立菜单入口。
- 第一阶段不引入 OCR、AI 总结、云端协作或新的重型解析依赖。
- 所有实现遵循最小改动原则，并复用现有工具页、文件处理、错误提示和测试模式。

## Review Focus

- 空文本、仅空白字符、Windows CRLF 与末尾换行应得到稳定且可预期的结果。
- 去重默认保留首次出现的行，排序不应意外改变相同行的稳定顺序。
- 正则查找替换遇到非法表达式时，应显示明确错误并保留原文本。
- Markdown 大纲与思维导图互转只保证标题、列表层级和节点文字，不承诺保留原始 Markdown 排版。
- PDF 没有可提取文本时应明确提示暂不支持扫描件，不得返回空结果冒充成功。

---

## 推荐顺序

### 第一阶段：新增“文本整理”

这是最值得补的独立工具，用于处理用户直接粘贴或上传的普通文本。

建议首版范围：

- 去除每行首尾空格
- 删除空行、重复行
- 按升序或降序排序
- 为每行添加前缀、后缀或行号
- 按分隔符拆分、合并行
- 查找替换，支持普通文本和正则表达式
- 一键复制或下载处理结果

建议文件边界：

- 新建 `web-stack-vue/src/utils/textCleanup.ts`：只负责文本转换，不依赖 Vue 或 DOM。
- 新建 `web-stack-vue/src/utils/textCleanup.spec.ts`：覆盖空输入、换行格式、去重顺序、排序、前缀后缀和非法正则。
- 新建 `web-stack-vue/src/views/TextCleanup.vue`：负责输入、选项、结果预览和复制下载。
- 修改 `web-stack-vue/src/router/index.ts`：增加 `/text-cleanup`，标题为“文本整理”。
- 修改 `web-stack-vue/src/components/Layout/Sidebar.vue`：在“文本与导图”对应位置增加菜单项。
- 修改 `web-stack-vue/src/views/Home.vue`：在“文本与导图”分组加入“文本整理”。

验收标准：

- 所有文本转换逻辑由纯函数完成，并有单元测试。
- 非法正则不会阻塞页面，原文本保持不变并显示错误。
- 工具不要求登录，不调用后端接口。
- 首页、侧边栏和路由名称保持一致。

### 第二阶段：思维导图支持 Markdown 大纲导入/导出

该项属于现有思维导图的能力增强，不新增菜单。

建议范围：

- 根据 Markdown 标题层级和列表层级生成导图节点。
- 将当前导图导出为 Markdown 标题或嵌套列表大纲。
- 导入前显示节点数量和结构预览，确认后再替换或合并当前内容。
- 明确转换只保留层级和文字，不保证保留 Markdown 原始排版。

建议文件边界：

- 新建 `web-stack-vue/src/utils/markdownOutline.ts` 与对应单元测试。
- 修改 `web-stack-vue/src/components/xmind/XmindToolbar.vue`：增加“导入 Markdown 大纲”。
- 修改 `web-stack-vue/src/components/xmind/XmindExportBar.vue`：增加 Markdown 导出格式。
- 修改 `web-stack-vue/src/views/Xmind.vue`：接入解析结果预览与当前导图状态更新。

验收标准：

- 标题和列表的父子关系正确。
- 空文档、只有标题、混合标题与列表均有明确结果。
- 导入不会静默覆盖当前导图。
- 往返转换后节点文字和层级一致，不比较原始 Markdown 排版。

### 第三阶段：文本提取增加文本型 PDF

该项先作为现有“文本提取”的扩展评估，不单独新增工具。

建议范围：

- 仅支持包含可复制文字的 PDF。
- 输出为纯文本或 Markdown，不追求复杂版面还原。
- 扫描件、图片型 PDF 和加密 PDF 给出明确提示，暂不引入 OCR。
- 先验证解析依赖体积、浏览器兼容性和现有文件存储策略，再决定是否实施。

建议关注文件：

- `web-stack-vue/src/views/TextExtract.vue`
- `web-stack-vue/src/components/` 下现有文本提取子组件
- `web-stack-vue/src/utils/` 下新增的 PDF 提取纯函数与测试
- 如需持久化，再按现有后端文件隔离与鉴权方式扩展，不在前端直接存储原文件

验收标准：

- 可提取文本的 PDF 能生成正确结果。
- 无文本、损坏或加密 PDF 均有明确失败反馈。
- 未引入 OCR 或扫描件能力，不扩大本轮范围。

## 暂不单独增加的工具

- **独立正则测试工具：** 首版作为“文本整理”的高级能力即可。
- **OCR 与图片文字识别：** 依赖和运维范围明显增大，暂不纳入。
- **AI 总结、AI 生成导图：** 不属于当前本地确定性工具范围。
- **Markdown 大纲转换独立菜单：** 与思维导图职责重复，应作为导图导入导出能力。

## 启动实施前的拆分

真正开始实施时，按以下三个独立计划分别推进，避免一次修改跨越文本处理、导图结构和 PDF 解析三个领域：

1. `text-cleanup`：第一阶段完整实现与验证。
2. `xmind-markdown-outline`：第二阶段完整实现与验证。
3. `text-extract-pdf`：先做依赖与兼容性验证，再决定是否进入实现。

