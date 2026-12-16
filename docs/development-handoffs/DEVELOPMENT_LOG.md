# Development Log

本目录从 2026-11-29 的 AI-CORE 开发开始集中保存后续交接；既有阶段的历史证据仍以 TASKS 中链接为准，不迁移或重写旧记录。

## 2026-12-09 ADM-05 强制首次改密与学生账户批量生成

- 完成 V12 标记、实时数据库 bearer gate、改密后清除标记、登录/profile 标记响应，以及 ADMIN-only 指定/全部未绑定学生账户生成接口。账户导入和管理员密码重置/本地恢复同样标注临时密码。批处理通过有序档案行锁、预检零写和事务回滚保证原子性。
- Added ADMIN account directory generation and forced-password-change UI. ego-browser synthetic review found initial dialog focus could remain behind; after adding focus-on-open, repeated Tab stayed inside the modal and Escape returned focus to the trigger. Synthetic-only screenshots are indexed in `evidence/stage5/role-state/README.md`.
- Verification: after removing nested per-row REQUIRES_NEW audit success events (which could precede outer batch commit), Stage4 lifecycle 11/11, account security 44/44, CAPTCHA login 3/3 passed together (58/58) on disposable `stu_stage4_test_forcebatchaudit20261209`; a later fresh-schema lifecycle rerun also passed 11/11 with audit, duplicate/missing-ID assertions. Frontend 25/25; Vite build passed with the known AssistantChart chunk warning. Isolated schemas/listeners removed; shared MySQL/Redis untouched.
- [Self-contained phase handoff](2026-12-09-adm05-forced-password-change.md) records exact contracts, decisions, evidence, and next steps. Overall product goal continues; remaining browser/API integration for other admin pages and broad SYS-01/QA-22 acceptance remain open.

## 2026-12-06 AI 成绩草稿与确认 UI 续验

- 复核 AI-WRITE 实现后，刷新前端 `npm run build`（通过；AssistantChart 541.09 kB 的 Vite chunk 警告仍在）、修复后重跑 `node --test test/*.test.js`（11/11）和定向 Maven AI 套件（`AiGradeWriteToolTest,AiPermissionExplanationServiceTest,AiProviderStubTest` 通过）；`mvn -DskipTests test-compile` 通过。
- ego-browser 2.2.1 在本机 Vite + synthetic API stub 检查 TEACHER 成绩 76→86 预览及确认密码窗；1440×900、1280×800、768×1024 均无页面横向溢出，密码框聚焦，Escape 关闭。首次检查复现 Escape 未关闭的问题；修复 dialog visibility 独立状态与 draft 状态耦合后再验通过。截图和合成环境限制见 [AI 写页面证据](../evidence/ai-write/README.md)。未提交密码或执行写操作。
- 同步 AI-CONTRACT、API、DATA_MODEL、ARCHITECTURE、REQUIREMENTS、设计稿、TASKS 与 LeiBox 来源记录。实际实现/隔离 MySQL 证据依赖本轮前已有 Stage 3/AI fixtures 结果；本轮尚未刷新所有隔离 DB suites、全 Maven suite、OpenAPI smoke 或全项目 QA-22 路由矩阵，不能据此宣称目标全部完成。
- 设计工具登录受阻：用户说明无法登录 12ui/Superdesign；不生成设计资产。LeiBox `transfer-glow` 与成绩对照/确认状态不符，已记录拒绝理由。
- 下一步：在符合 fixture schema guards 的本地 MySQL/Redis 上刷新 Stage 3、Stage 4、AI 集成及完整 Maven 套件；执行 OpenAPI smoke；继续 AUTH/ADM/PRO/SYS/AOP/QA 逐路由状态矩阵并更新任务总账。生产部署仍不在范围内。

## 2026-12-06 认证逐项证据复核

- 对照 AUTH-01..06 规格条目、Identity/CAPTCHA 代码、隔离 MySQL/Redis 测试方法及 2026-12-03 浏览器截图，发现 REQUIREMENTS/REMAINING-WORK/handoff 将已有用户协助成功 CAPTCHA 登录误记为未验证。已同步为一次 synthetic ADMIN、1681×800 的有限浏览器证据，并保留多角色 QA-02/QA-22 未完成状态。
- `REQUIREMENTS.md` 新增 AUTH-01..06 表：标明直接集成用例、实现语义和具体未覆盖边界。AUTH-03 记录源码的 5 次/15 分钟规则和第五次失败用例，同时明确没有耗时等待自动解锁的单独集成验证。`REMAINING-WORK.md` 修正路线图已存在及 AI schema guard 范围陈述。
- 验证：对应 captcha 成功截图文件存在；相关测试类/方法和实现阈值静态核对；`git diff --check` 通过，仅有既有 CRLF 规范化提示。此文档复核未运行代码测试或浏览器。
- 后续：继续逐编号核对 ADM/PRO/SYS/AOP/QA 与路由证据，QA-22 仍需页面×状态×键盘×视口矩阵；总目标未完成。

## 2026-12-06 JWT 默认有效期与登录元数据对齐

- 按 `docs/开发文档.md` §7.1 对照当前活动的 `common.JwtService` 和 `/auth/login`，发现代码和 API 文档分别将有效期/`expiresIn` 写死为一小时，而规格要求可配置的七日默认。没有兼容 ADR 记录解释偏差。新增的 `JwtServiceTest` 与 `AuthControllerCaptchaTest` 先观察到 3600 秒与 604800/90 秒预期不符。
- 活动 JWT 签发器现在读取 `security.jwt.expiration-seconds`（默认为 604800；`JWT_EXPIRATION_SECONDS` 用于本地环境覆盖），拒绝非正值；登录响应 `expiresIn` 从同一服务期限读取，和签名凭据期限一致。只恢复规格定义，不改变签名、撤销、authVersion、密码/角色/状态失效或限流策略。此前一小时改成七天会延长默认 bearer 窗口，逐次身份/撤销检查继续生效。
- 验证：修复后 `JwtServiceTest,AuthControllerCaptchaTest` 7/7；Stage 3 MySQL 22/22；Stage 4 + CAPTCHA MySQL/Redis 29/29；AI MySQL/Redis 30/30；完整 Maven suite 243 项、0 failures/errors、84 guarded skips。`application-local.yml` 中是否存在 expiry override 只输出布尔值，未读取/回显本地 secret。专用 schema 已 DROP，MySQL 33311 与 Redis 16401 已停止，共享 3306/6379 未动。
- 已更新 `API.md`、`TESTING.md`、`REQUIREMENTS.md`、handoff 与任务总账。产品总体仍未完成；后续继续逐项角色/资源与 QA-22 矩阵。

## 2026-12-06 PRO-03 密码策略证据

- 规格边界核对发现 `PasswordPolicy` 有实际实现，但无单独密码强度边界测试。新增直接策略用例覆盖长度端点、三类组合、过短/过长、缺类、null 和用户名复用；定向 2/2 通过。未改变生产逻辑。
- 随后完整 `mvn test` 通过 245 项、0 failures/errors、84 guarded skips；相关 Stage 3/4/AI 隔离 suite 在同一 JWT 校正轮次分别通过 22/29/30 项。前端未变化，未重跑构建。
- 更新 `REQUIREMENTS.md` 的 PRO/SYS/AOP 证据矩阵、TASKS 和 TESTING。尚未闭合项明确列为 PRO 输入负例、SYS-01 未知异常、AOP-04 全业务类别和 QA-22 全页面/状态。

## 2026-12-06 V10 登录标识唯一性与迁移恢复

- Stage4 RED 复现表明手工账号创建可令两个账户共用 username/businessNo 标识，直接 SQL 和同时交叉声明也能制造歧义。完成设计及计划，增加 V10 `iam_login_identifier` 规范化 registry、insert/update 事务触发器和 FK 清理；迁移先去重同账户 alias，再显式检查跨账户 owner 冲突。应用手工账号/管理员初始化返回固定 409，用户名、学生号更新保留原错误契约，导入保留 skipped/row report，登录查询从 registry 唯一映射读取。
- 迁移单测真实构造 V1–V9 legacy 冲突，证明 V10 fail-closed；确认无永久 registry 表，移除冲突后执行 Flyway repair + retry 成功且没有残留 procedure。V10 起始会清除之前失败留下的同名 procedure，以支持这条恢复路径。
- 最终 Fresh Stage4 + CAPTCHA 37/37、Stage3 22/22、AI 30/30、legacy migration recovery 1/1；完整 Maven 254 项/0 failures/errors/93 guarded skips；frontend Node 11/11、build 通过（AssistantChart 541.09 kB warning）。`git diff --check` 通过。四个专用 schema 已 DROP，MySQL33311/Redis16401 已停止，共享3306/6379未动；本地 MySQL datadir 保留于 TEMP。用户密码/JWT 本文档不包含。

## 2026-12-06 PRO-02/05/06 profile API 边界补验

- 新增三个 Stage4 MySQL/MockMvc 真实端点用例：用户名 2/31 字符拒绝、3/30 接受；联系资料 email/phone 格式错误和另账户重复值拒绝且不修改 profile；availability 对 username/email/phone 的 self/other/规范化/无效字段结果。
- 定向 suite 3/3，随后 Stage4/CAPTCHA 完整 suite 40/40；最新完整 `mvn test` 257 项、0 failures/errors、96 guarded skips。前端代码未变，未声称新视觉验收。
- 专用 profile schema 已删除，MySQL33311/Redis16401 已停止，共享服务3306/6379未动。剩余 SYS-01 未知异常、AOP-04 业务审计类别和 QA-22 页面状态键盘视口矩阵仍开放。

## 2026-11-29 AI-SCOPE / AI-PERM 后端

- 用户要求继续推进，按已确认契约开发共享严格读取边界，随后接入固定权限解释接口；使用先失败再实现的测试流程。
- 隔离全上下文启动暴露旧/新包Bean重名，限定现行扫描层次后解决。审查发现并修复排名和概览的全量读取预算问题，保持领域公式与权限不变。
- 最终selected package56项，新AI隔离MySQL15项，独立Stage4回归27项，共98项通过；数据库和自有Redis已清理。未运行真实模型或前端/浏览器。
- [最新自包含交接](2026-11-29-ai-scope.md)：记录查询/权限后端、持续原凭据与数据最小化的缺口和下一步。局部交付待用户验收，整套AI助手仍开发中。

## 2026-11-29 AI-CORE provider 基础接入

- 用户在 AI-DOC-02 正式契约同步后要求“继续”，按已记录下一步推进兼容验证、默认关闭配置与 stub 测试。
- 先完成独立 POM 依赖与 ChatClient 探针，再新增配置测试，观察缺失实现失败；观察默认工具自动执行失败后显式禁用该 advisor 自动注册。
- 最终 selected Maven package：37 tests，0 failures/errors/skips；依赖树及 jar 内容检查通过。无共享 MySQL/Redis、真实 DeepSeek 或浏览器操作。
- [本阶段交接](2026-11-29-ai-core.md)：provider 基础配置与合成验证已交付；完整启动/鉴权与真实供应商验收未完成，AI-CORE 在 TASKS 保持进行中。
- 未收到用户对本阶段结果的单独验收；后续按已授权任务顺序继续 AI-SCOPE，不把记录点当作整套助手完成。

## 2026-12-11 AI write expansion: student profiles, staff accounts and authorization

- Implemented the approved AI write-draft expansion for three groups: grades, student profiles, and staff accounts/authorizations. V14 extends the draft operation enum; ADMIN/TEACHER grade scope, ADMIN profile and staff-account management, and complete grant-set replacement all use existing domain services and one-time password confirmation.
- Student number/account identifiers/contact details are administrator-supplied draft details and excluded from model tool schemas/responses. Staff temporary password travels only in the final execute request, is hashed by the existing account service, and requires first-login change. Role changes, password resets, student binding, ADMIN/STUDENT account creation, batch and import remain outside the AI allowlist.
- Full fresh isolated AI MySQL class `ScopedQueryMySqlTest`: 40/40; provider/tool/permission subset 33/33; full Maven 317 total, 0 failures/errors, 100 guarded/opt-in skips; frontend 37/37 and build passed. ego-browser reviewed synthetic ADMIN draft completion and confirmation UI. Real DeepSeek selection and real authenticated UI/API/DB flow remain unverified. Detailed results: `docs/TESTING.md`; operator guide: `docs/AI-WRITE-TESTING.md`.
- Handoff [AI write three resource groups](2026-12-11-ai-write-three-domains.md) is **Awaiting user acceptance**. Dedicated services and browser task were stopped; no production deployment.
