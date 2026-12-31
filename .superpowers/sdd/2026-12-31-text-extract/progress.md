# SDD ledger — plan: docs/superpowers/plans/2026-12-31-text-extract.md

Pre-flight: Task 1 → Task 2（Mapper/实体）与 Task 3（测试）接口一致；Task 2 产出 4 端点与 Task 5 前端 API 消费一致；Task 4 引擎签名与 Task 5 调用一致；无冲突。

Task 1: complete (commits 26585ec..a2041dd, mvn compile → exit 0)
Task 2: complete (commits a2041dd..969d695, mvn compile → exit 0)
Task 2: Ruling: MyBatis Plus 3.5.9 条件参数惰性填充，纯单测需 TableInfoHelper 初始化缓存后再断言 wrapper — 无行为变更 — 升级 MP 需同步调整测试
Task 3: complete (commits 969d695..4f5982a, tests: mvn -q test → 全部通过，新增 12 用例)
Task 4: Ruling: 计划接口签名写同步，但动态 import 要求异步，四个导出（含 htmlToMarkdown）统一改为 async — 满足行为契约第 7 条 — 调用方需 await
Task 4: Ruling: turndown 7.2.5 的 remove 规则优先级低于内置规则，改用 addRule('img') 覆盖 — 保持“忽略图片”行为 — 升级 turndown 需复核规则优先级
Task 4: complete (commit c3b8729, vitest 6/6 + type-check → 通过)
Task 5: complete (type-check + build → 通过，TextExtract chunk 9.97 kB，依赖懒加载)
Task 6: complete (type-check + build → 通过)
Task 7: complete (mvn -q test → 全量通过；npm run test 81/81；type-check/build → 通过；浏览器冒烟：登录态上传 sample.xlsx/sample.docx、转换 JSON/Markdown、删除均正常；未登录 GET /api/text-extract/files → 401；Flyway V9 已应用；磁盘目录按 userId 隔离)
Task 7: Ruling: 计划冒烟中的“双账号实机隔离验证”未做真实双账号浏览器验证，改由 12 个 Service 单测覆盖（userId 过滤、路径穿越、归属校验） — 逻辑层已钉死，实机仅验证未登录 401 — 若需可注册第二账号复测
Final review: self-review (no subagent tool) — 对照 Review Focus 五项与 diff 复查，未发现 Critical/Important；Minors: 无
