# AI 写操作测试指南

本指南覆盖 AI 辅助修改的三个功能区：成绩、学生档案、账户与授权。模型只负责选择白名单工具并准备服务端草稿；所有写入都必须经过应用预览、管理员/教师当前密码确认和服务端二次复验。不得把真实密码、真实账户或个人资料放入模型服务。

## 范围与安全边界

| 操作域 | 允许角色 | 白名单 | 仍禁止 AI 执行 |
|---|---|---|---|
| 成绩 | ADMIN、TEACHER | 单条新增/修改/删除 | 批量成绩、导入、绕开授权或版本冲突 |
| 学生档案 | ADMIN | 单条新增/修改/删除（删除草稿可同时解除该档案的学生账户绑定） | 独立的学生账户绑定/解绑、批量建档、修改模型不可见的学号 |
| 账户与授权 | ADMIN | TEACHER/COUNSELOR 员工账户新增、姓名/联系方式/启停修改、逻辑删除；教师课程集合替换；教师/辅导员班级集合替换 | ADMIN/STUDENT 账户新增删除、角色修改、密码重置、独立的学生账户绑定、批量/导入 |

学生号、员工工号/用户名、账户联系方式由管理员在草稿人工补充区填写；账户临时密码只在最后一次执行请求中提交给现有临时账户创建服务，数据库仅保存密码哈希并设置首次改密。以上字段不得被工具清单、工具响应、聊天消息、审计串、草稿预览的模型上下文携带。

## 隔离环境

MySQL 集成测试仅在 URL 符合 `jdbc:mysql://127.0.0.1:<专用端口>/stu_ai_test_*` 时启用；Redis 必须使用专用非 6379 端口。不要在共享 `stu_system` 数据库或共享 Redis 上运行这些测试。完整隔离 AI 用例示例：

```powershell
$env:AI_MYSQL_TEST_URL = 'jdbc:mysql://127.0.0.1:33317/stu_ai_test_aiwritefresh'
$env:AI_MYSQL_TEST_USERNAME = 'root'
$env:AI_MYSQL_TEST_PASSWORD = ''
$env:AI_REDIS_TEST_PORT = '16410'
mvn '-Dtest=ScopedQueryMySqlTest' test
Remove-Item Env:AI_MYSQL_TEST_URL,Env:AI_MYSQL_TEST_USERNAME,Env:AI_MYSQL_TEST_PASSWORD,Env:AI_REDIS_TEST_PORT
```

测试首次由 Flyway 在空 schema 应用 V1–V14。并发场景会主动提交合成 fixture；每轮应使用新建的隔离 schema，避免复用并发测试写入过的 schema。测试后停止本轮服务并确认专用端口关闭；只删除明确以本轮 `stu_ai_test_*` 命名创建的 schema。

## 第一部分：成绩草稿

核心集成用例位于 `ScopedQueryMySqlTest`：

- `teacherGradeDraftUsesPasswordBoundConfirmationAndIdempotentExecution`：教师只能在授权班级与课程交集写入；需预览/当前密码；相同 requestId 幂等。
- `concurrentSameRequestIdConfirmationExecutesBusinessWriteOnce` 与 `concurrentDifferentRequestIdsCannotReuseConfirmation`：同请求只写一次、不同请求竞争只允许一个确认消费。
- `expiredGradeDraftConfirmationIsInvalidatedAndAuditedWithoutWritingGrade`、`tamperedConfirmationTokenIsRejectedWithoutInvalidatingValidConfirmation`、`tamperedGradeDraftDigestInvalidatesConfirmationAndAuditsWithoutWritingGrade`：过期和篡改拒绝、零业务/派生部分写入、审计不含 token。
- `passwordConfirmationFailuresKeepDraftUnconfirmedAndLockFurtherAttempts`：三次错误密码与后续锁定。
- `AiGradeWriteRollbackMySqlTest` 覆盖派生写异常回滚。
- `administrativeDraftRoutesDenyEveryNonAdminWithoutMutation`：TEACHER/COUNSELOR/STUDENT 及另一个 STUDENT 对 ADMIN 学生档案草稿执行准备、读取、补充、确认、执行 HTTP 请求；断言稳定拒绝/统一不可用、密码验证没有被触发、草稿仍为 PREPARED、无 confirmation 和档案写入。
- `counselorAndStudentCannotProbeAiWriteDraftBeforePasswordVerification`：COUNSELOR/STUDENT 尝试准备 TEACHER 成绩草稿并对一份真实 TEACHER 草稿调用读取、补充、确认和执行 HTTP 路由；断言角色拒绝或 owner 统一不可用，成绩行不变且草稿保持 PREPARED、无 confirmation。
- `administrativeDraftsRejectConcurrentProfileAccountAndGrantChanges`：学生档案、员工账户（含 authVersion）及教师授权集合分别在确认后被并发更新；执行均返回 `AI_WRITE_DRAFT_STALE`，保留并发值并将草稿和 confirmation 标记 INVALIDATED。
- 此并发方法还覆盖员工 `realName` 资料：AI 更新草稿确认后，经真实 `IdentityService.updateAdminAccountProfile` 写入另一姓名，旧草稿返回 `AI_WRITE_DRAFT_STALE`，保留并发姓名并使 draft/confirmation INVALIDATED。fresh 定向 **1/1**，完整 fresh `ScopedQueryMySqlTest` **56/54/2 outage opt-in skips**。
- `concurrentAccountUpdateDraftsOnDifferentFieldsNeverLoseAnUpdate` 同时竞争同一 TEACHER 的 `realName` 和 `status=DISABLED` 两份 ACCOUNT_UPDATE 草稿；fresh MySQL 验证字段均可在并发成功时合并，authVersion 相对 fixture baseline 只递增一次，且每个 draft/confirmation terminal state 与结果一致。若重新验证竞争导致 stale，则 loser 必须 INVALIDATED 且字段无部分写入。focused **1/1**、full ScopedQuery **57/55/2 outage opt-in skips**。这不覆盖相同字段 last-write-wins 策略。
- `concurrentSameFieldAccountUpdatesInvalidateTheLosingPreview` uses a deterministic two-confirmed-draft `realName` race; a test-only delay and performance_schema waiter check force the second request to wait for the same account row. Before target-lock fix both drafts succeeded and the later stale preview overwrote the first value. Execution now locks the target before final revalidation, preserving lock ordering used by account status/delete paths; the loser returns `AI_WRITE_DRAFT_STALE`, is fully INVALIDATED, and cannot partially write. Same-field plus different-field tests passed **2/2**; final ScopedQuery **58/56/2 outage opt-in skips**. Same-field policy now rejects stale previews instead of silently overwriting.
- 独立 opt-in `AiWriteLockExpiryMySqlAcceptanceTest#threeFailuresLockForFiveMinutesThenCorrectPasswordWorksAfterExpiry`：fresh schema 和独立 Redis 上等待完整 TTL，确认三次错误后 5 分钟锁实际自动过期，再用正确密码成功。需显式设置 `AI_WRITE_LOCK_EXPIRY_ACCEPTANCE=true` 才运行，正常套件不会静默等待五分钟。
- 独立 opt-in `ScopedQueryMySqlTest#chartAndSummaryExplanationFailClosedWhenDedicatedRedisStops`：MySQL 提供合成身份/成绩，先创建摘要快照，再由测试关闭本轮专用 Redis 进程；摘要 explanation 和图表创建都应返回 `RATE_LIMIT_UNAVAILABLE`/503，无解释/ChartSpec 回退。仅在 `AI_REDIS_OUTAGE_ACCEPTANCE=true` 运行；该用例会关闭配置的 Redis 服务，必须使用可丢弃的独立非 6379 实例。
- `passwordChangeDuringBoundedAiWorkStopsWorkerBeforeReturningItsResult`：fresh MySQL credential-bound worker 等待期间，依次通过真实 `IdentityService.changePassword`、管理员禁用账户、管理员 TEACHER→COUNSELOR 角色变更；每个旧引用都触发 `INVALID_CREDENTIALS`，worker 中断且 Future 不交付合成回答。覆盖真实账户状态与 bounded executor，不代替 ChatClient/SSE route 端到端联动。
- `AiChatCredentialMutationMySqlTest` 实际 `/stream` route 新增 provider 等待期间真实 bearer jti 撤销；fresh DB 中 revoke 后消息以 FAILED 终止、没有 assistant 内容。当前 ChatClient/SSE DB 变更路由改密/禁用/角色/jti 撤销共 **4/4**，其中 jti case 测真实撤销记录路径。
- 同一实际路由类再加短期（2s）synthetic bearer 到期场景：provider 阻塞期间 expiry 到达，worker 被停止，SSE FAILED/no content，账号 authVersion 没有变化。ChatClient/SSE in-flight credential route suite 当前 **5/5**，含改密、禁用、换角色、jti revoke 和 expiry。

运行：

```powershell
mvn '-Dtest=ScopedQueryMySqlTest#teacherGradeDraftUsesPasswordBoundConfirmationAndIdempotentExecution' test
mvn '-Dtest=ScopedQueryMySqlTest' test
```

核对成绩行、学生学期汇总、ALL 汇总和受影响班级排名；任何确认、授权、版本、唯一性或派生失败都必须保持无业务部分提交。

## 第二部分：学生档案草稿

- `studentProfileCreateDraftLeavesStudentNumberForTheAdminToSupply`：通过真实 Spring AI/OpenAI-compatible HTTP 请求断言 ADMIN provider 工具列表包含学生操作且不包含学号/密码输入；工具响应不返回名字/ID/学号；PREPARED 不写档案；PUT `/{id}/details` 人工补学号并刷新摘要后，当前密码确认/执行新增一条档案。
- `studentProfileUpdateAndDeleteReuseLifecycleValidation`：管理员先提交“需要修改学号”意图，在 details 路由补新学号，再连同姓名/专业走 StudentService；删除有成绩档案返回 `STUDENT_HAS_GRADES`，绑定但无成绩档案返回 `STUDENT_ACCOUNT_BOUND`，均无删除；只有无成绩且未绑定档案完成确认后可删除。
- 同一测试追加“准备并确认 `STUDENT_UPDATE` → 通过真实 `StudentService` 删除独立无成绩/未绑定目标 → 执行旧草稿”；fresh schema 中旧草稿执行返回 `AI_TARGET_UNAVAILABLE`，draft/confirmation 均为 `INVALIDATED`，目标仍不存在。定向 1/1，完整 fresh `ScopedQueryMySqlTest` 56 total/54 passed/2 outage opt-in skips。
- 该 RED/GREEN 修复在 `AiAdministrativeWriteSupport.revalidate` 将重验期间 `EmptyResultDataAccessException` 归一化为 `AI_TARGET_UNAVAILABLE`，让执行事务外的拒绝失效逻辑可以提交；其它异常不做此转换。
- 额外人工检查：重复学号、不存在学院/班级、学院班级不匹配、绑定账户档案均拒绝；修改含成绩学生调班时验证原班和新班人数/排名派生更新。

定向运行：

```powershell
mvn '-Dtest=ScopedQueryMySqlTest#studentProfileCreateDraftLeavesStudentNumberForTheAdminToSupply,ScopedQueryMySqlTest#studentProfileUpdateAndDeleteReuseLifecycleValidation' test
```

学号明文只允许存在于管理员当前 draft details 请求/管理员界面与业务档案行；确认审计只记录操作、结果、稳定错误码和 draft ID。

## 第三部分：账户与授权草稿

- `staffAccountCreateUsesAdminOnlySupplementAndTransientTemporaryPassword`：模型只准备姓名/角色/状态；工号、用户名、联系方式经管理员 details 补充，密码只在 execute 提交；验证 BCrypt 匹配、`must_change_password=true`，草稿 payload 与审计不含初始密码；拒绝 ADMIN 账户创建。
- `staffAccountProfileStatusAndLogicalDeleteUseExistingAccountGuards`：姓名、联系、启停变更复用 IdentityService，状态变更递增 `auth_version`；删除为逻辑删除并清理授权集合。
- `temporaryPasswordIsAcceptedOnlyForStaffAccountCreation`：对成绩草稿附加 `temporaryPassword` 返回 `AI_WRITE_INVALID_CONFIRMATION`，确认被拒且不新增成绩。
- `staffAuthorizationReplacementShowsFullSetAndExecutesAtomically`：预览包含完整旧/新班级或课程名称集合，执行后集合完全替换，空集合表示清空；无效目标和角色/授权类型不匹配拒绝。
- `staffAuthorizationReplacementShowsFullSetAndExecutesAtomically` 同时验证缺失班级目标在准备阶段以 `AI_TARGET_UNAVAILABLE` 拒绝且不插入草稿/改变授权；重复 grant ID 先去重，预览集合只显示一次目标，执行保持集合唯一。
- `adminChatRegistersProfileAccountAndScopeDraftToolsWithoutSecretInputs`：provider 真实请求包含 ADMIN 档案、账户和授权工具定义，不带学生号、工号、用户名、密码或确认 token schema。
- `AiProviderStubTest#adminChatExecutesVisibleDirectoryToolAndReturnsOnlySafeNamesToModel`：受控 OpenAI-compatible HTTP provider 实际发起 ADMIN 目录白名单工具调用，工具结果回送模型时只有可见名称、不含稳定 ID 或个人账户字段；这是 SDK/tool 编排 stub 验收，不代表真实 DeepSeek tool choice。
- 权限拒绝检查：TEACHER 可使用原有成绩白名单，但调用管理草稿返回 `AI_OPERATION_DENIED`；COUNSELOR/STUDENT 无管理写工具，不能通过 confirm/execute 绕过。

运行：

```powershell
mvn '-Dtest=ScopedQueryMySqlTest#staffAccountCreateUsesAdminOnlySupplementAndTransientTemporaryPassword,ScopedQueryMySqlTest#staffAccountProfileStatusAndLogicalDeleteUseExistingAccountGuards,ScopedQueryMySqlTest#staffAuthorizationReplacementShowsFullSetAndExecutesAtomically,ScopedQueryMySqlTest#temporaryPasswordIsAcceptedOnlyForStaffAccountCreation' test
mvn '-Dtest=AiProviderStubTest#adminChatRegistersProfileAccountAndScopeDraftToolsWithoutSecretInputs' test
```

## 前端草稿与完整回归

```powershell
node --test frontend/test/assistant-write-draft.test.js
node --test frontend/test/*.test.js
npm run build
mvn test
```

助手卡应在存在 `requiresInput` 时显示标注清楚的必填输入并禁用确认；保存补充资料仅更新草稿，不创建/修改对象；账户初始密码只出现在最终对话框。失败时保留安全错误、清空密码输入，版本/状态冲突令草稿失效。键盘应可 Tab 到草稿输入和保存，再到确认；对话框 Escape/取消清除临时密码与 token。前端输出不得把管理员输入的字段回填给模型消息。

当前记录的自动化范围不等于完整 AI-QA：真实 DeepSeek 工具选择/真实账户浏览器联动、管理写入其余目标/角色/引用拒绝仍须按 `TASKS.md` 追踪。Email/phone 双草稿竞争、五分钟自动解锁以及顺序重复 email/phone 拒绝已有隔离 MySQL/Redis 实测证据。

## 2026-12-14 ACCOUNT_CREATE uncertain-response retry UI (synthetic)

- Ego-browser 2.2.1 on the current Vue app at 1440×1100 with a synthetic ADMIN identity and task-owned API stub. First `/execute` returned a synthetic 503. The page retained the dialog, cleared current and temporary password inputs, showed the original-request retry instructions, and kept retry disabled until a temporary password was entered again.
- Second request was accepted by the stub only when confirmation token and requestId matched the first attempt; the draft rendered `已完成`, the dialog closed, and the completed card hid its obsolete `requiresInput` fields. Screenshots and script are indexed in `docs/evidence/stage2/real-ui/README.md`.
- A real UI rendering defect was found: completed drafts retained the supplement form when their payload still listed required inputs. The template now hides that form for `EXECUTED` status. Focused frontend suite **17/17**, full frontend suite **60/60**, and `npm run build` passed (existing 541.09 kB chart chunk advisory).
- This proves the client state transition with a synthetic endpoint only. A separate fresh embedded Spring HTTP + MySQL test now proves a GRADE_CREATE execute can commit, lose the first response through TCP RST, then return the saved result for the same token/requestId without duplicating grade/summary/ranking writes. It does not prove the Vue workbench retry against a live API or ACCOUNT_CREATE result replay after TCP loss. The ACCOUNT_CREATE `LOGIN_IDENTIFIER_TAKEN` terminal failure already has separate real UI/API/DB evidence above.

## 2026-12-14 MySQL-backed HTTP/TCP response loss and idempotent replay

- `ScopedQueryMySqlTest#realTcpResponseLossAfterGradeCommitReplaysTheOriginalHttpResultOnce` runs the actual Spring MVC application on a random TCP port with an isolated MySQL fixture. A test-owned TCP proxy forwards the first `POST /api/v1/ai/assistant/write-drafts/{id}/execute`, waits until the API response confirms commit, then resets the client connection before forwarding any response bytes. The client observes an I/O failure.
- Replaying the identical HTTP request through the proxy returns the saved success result. Database assertions verify one grade fact, one set of summary/ranking rows, draft `EXECUTED`, and confirmation `CONSUMED`; a different requestId remains refused by the surrounding existing idempotency test.
- Focused new route **1/1**. Fresh merged AI DB group `ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest,AiChatCredentialMutationMySqlTest`: **76 total / 74 passed / 2 opt-in outage skips / 0 failures/errors**; `ScopedQueryMySqlTest` **64 total / 62 passed / 2 skips**. MySQL 9.6/33523, schema `stu_ai_test_tcploss20261214`, isolated Redis/16645, Flyway V1–V14. The exact schema and task-owned MySQL/Redis instances were removed; shared 3306/6379 and pending CAPTCHA services were untouched.
- This closes actual backend HTTP/TCP replay for a grade create. Live Vue retry UI through the same RST proxy and ACCOUNT_CREATE replay remain Open.

## 2026-12-12 实际 AI 学生草稿浏览器/API 流程（本地 provider stub）

- 发现并修复 SSE 集成缺口：AI 管理工具创建了 PREPARED 学生草稿，但 `AiChatService` 在调用模型前复制空的 draft ID 集合，因此没有发 `write_draft_ready`，Vue 不显示详情卡。现在成绩与管理工具共享线程安全 draft ID sink。
- 使用 fresh MySQL 9.6 V14 schema、独立 Redis、当前打包的真实 Spring Boot API 和实际 Vite/Vue 工作台；ego-browser 以合成管理员凭据打开应用。OpenAI-compatible provider 是本地控制 stub，按真实注册工具回传 `prepare_student_create` 调用。
- 实际页面显示草稿、管理员补充学号 `SYN-UI-001`、核对完整预览、输入当前账户密码并执行成功。MySQL 核验学生档案正确创建、班级人数变为 1、draft=`EXECUTED`、confirmation=`CONSUMED`。截图：[成功草稿卡](evidence/stage2/real-ui/student-draft-executed-2026-12-12.png)。此流程不覆盖真实 DeepSeek、登录/CAPTCHA，也不代表其他 AI 管理资源 UI/API 已通过。
- 新增 `AiProviderStubTest#adminChatEmitsTheDraftPreparedByItsToolInTheTerminalSseFrames`，先 RED 失败后 GREEN 通过；provider/tool/permission/race 合并 **43/43**（AiProviderStubTest 34/34）。前端补充信息期间不再显示错误失效提示；前端 suite **45/45**、build 成功。

## 2026-12-13 ADMIN 账户删除 UI/API/DB 实际流程（本地 provider stub）

- Fresh `stu_ai_test_stage2deleteui20261213` + MySQL 9.6/33421 + 独立 Redis/16571 + 当前 Spring Boot API/Vue 工作台；本地 OpenAI-compatible stub 选择真实 `prepare_account_delete` 工具。ego-browser 2.2.1/1440×900 完成 TEACHER 账户删除草稿准备、检查预览、当前密码确认和执行。
- 初次界面检查发现最终确认弹窗把空 `targetAfter` 当成真实目标，导致删除账户名/字段不可见，且卡片缺少具体 grant removal list。新增 `assistant-write-draft.test.js` RED 后，修复 `confirmationTarget()`，在草稿卡和确认弹窗明确显示被删除账户、工号/用户名/角色/状态及将清除的班级/课程授权。定向前端测试 11/11。
- 流程中发现测试夹具 BCrypt hash 曾因 PowerShell 展开 `$` 字符而无效；使用有效 BCrypt 重置 fresh fixture 后重试成功。该失败仅是 synthetic ADMIN 密码 fixture 校验失败，ACCOUNT_DELETE 事实及授权未变化；正式成功后数据库显示账户 `DISABLED/deleted_at`、`auth_version=1`，两类 grant 归零、草稿 `EXECUTED`、confirmation `CONSUMED`、成功审计存在。
- 截图与范围限制见 `docs/evidence/stage2/real-ui/README.md`。关闭一个 ADMIN TEACHER 删除与两类授权清理 UI/API/DB 切片；COUNSELOR/引用拒绝实页、外部模型、登录/CAPTCHA和其它操作矩阵仍开放。
- UI 修复验证：`node --test frontend/test/assistant-write-draft.test.js` **11/11**；完整前端 `node --test frontend/test/*.test.js` **46/46**；`npm run build` 成功（AssistantChart 541.09 kB advisory）。

## 2026-12-13 ADMIN 员工账户新增 UI/API/DB 实际流程（本地 provider stub）

- Fresh `stu_ai_test_stage2accountcreateui20261213` + MySQL 9.6/33422 + Redis/16572 + 当前 Boot/Vue；实际 UI 触发本地 OpenAI-compatible stub 选择 `prepare_account_create`。
- ADMIN 在草稿 details 控件补入合成工号/用户名，核对姓名与 COUNSELOR 角色后输入当前密码及最终窗口单独收集的临时密码。DB 为 ACTIVE COUNSELOR，BCrypt hash length 60，`must_change_password=true`、无学生绑定；draft=`EXECUTED`、confirmation=`CONSUMED`，`result_json={created:true,mustChangePassword:true}`。
- 实际 conversation API 仅持久化安全意图 `新建员工账户 Synthetic Counselor`，会话历史未包含临时密码；执行完成后页面无 password inputs。截图见 `docs/evidence/stage2/real-ui/README.md`。
- 后续同一 fresh UI/API/DB 套件准备第二个 COUNSELOR 时，管理员复用已有 businessNo、改用不同 username；确认执行返回 `LOGIN_IDENTIFIER_TAKEN`，账户总数不变，失败 draft/confirmation=`INVALIDATED` 且 FAILURE audit 匹配。拒绝截图见 README。
- 该项关闭 ADMIN COUNSELOR 新增成功及 businessNo 冲突拒绝两个 UI/API/DB slice；其他标识/联系方式冲突、真实模型、登录/CAPTCHA仍开放。

## 2026-12-13 COUNSELOR 空班级授权真实 UI/API/DB slice

- Fresh `stu_ai_test_stage2counselorscopeui20261213`，合成 COUNSELOR 原有 `Synthetic Class A/B` 两项 class grants。当前 Vue/API + local provider stub 实际选择 `prepare_class_scope_replace`，管理员确认预览将集合从两个班替换为空。
- 在最终密码对话框差异展示补强后，实页 confirmation DOM/screenshot 显示完整 `Synthetic Class A、Synthetic Class B → 无`。执行后 DB grant rows=0，draft=`EXECUTED`、confirmation=`CONSUMED`，`SCOPE_REPLACE` 与 `AI_WRITE_EXECUTE` 成功审计存在。截图见 `evidence/stage2/real-ui/README.md`。
- 这只关闭 COUNSELOR 空 class-set 替换真实 UI/API/DB slice；非空列表、多 counselor、越权目标及外部模型/登录仍按矩阵开放。

## 2026-12-13 course-scope 未知课程目标真实 UI/API/DB 拒绝

- Fresh `stu_ai_test_stage2courseerrorui20261213`：TEACHER 原有 Synthetic Course A。实际 ADMIN Vue→SSE→provider stub→`prepare_course_scope_replace` 提交 `Unknown Synthetic Course`。
- 后端返回给 provider 的安全泛化拒绝在实际 chat UI 中显示为“无法准备该变更。目标可能不唯一、不存在、受保护或内容无效…”，不创建变更卡；DB 中教师原 Course A grant 保留，draft/confirmation 均为 0。
- Screenshot `evidence/stage2/real-ui/course-scope-unknown-target-2026-12-13.png`。仅关闭 course-scope replace 的未知课程 prepare 拒绝 UI/API/DB 样本；完整错误枚举与其它操作组合仍开放。

## 2026-12-13 学生档案删除成绩引用保护真实 UI/API/DB 拒绝

- Fresh `stu_ai_test_stage2studentdeleteui20261213`：学生 `Protected Synthetic Student` 位于 `Protected Class` 且已有一条成绩。当前 UI 对话经本地 provider stub 实际调用 `prepare_student_delete`。
- 草稿准备返回泛化拒绝且页面不出现 draft card；DB 重新检查为 profile=1、grade=1、class headcount=1、draft=0、confirmation=0。截图 `evidence/stage2/real-ui/student-delete-grade-reference-refusal-2026-12-13.png`。
- 只关闭 ADMIN 对有成绩学生档案删除准备阶段的 UI/API/DB 拒绝 slice；账户绑定引用、其他角色/错误和模型路径仍开放。

## 2026-12-13 学生档案删除账户绑定引用真实 UI/API/DB 拒绝

- Fresh `stu_ai_test_stage2studentboundui20261213` 有一份无成绩但绑定到 STUDENT 账户的 synthetic profile。当前 UI/API 经 local provider stub 实际触发 `prepare_student_delete`。
- UI 为泛化拒绝且没有草稿卡；DB 双向 binding (`student_profile.account_id=2` / `iam_account.student_id=41`) 与 class headcount=1 均保持，grade=0，draft/confirmation=0。Screenshot 见 real-ui README。
- 该证据关闭一个 ADMIN account-binding delete prepare 拒绝 slice；其它资源引用、角色与模型/UI状态仍开放。

## 2026-12-13 AI confirmation expiry 实际工作台状态

- Disposable fresh `stu_ai_test_stage2confirmexpiryfinal20261213` 中使用 task-only MySQL trigger 将新插入的 `ai_confirmation.expires_at` 置为已过期；当前 Vue/Boot API 在本地 provider stub 下真实准备 STUDENT_CREATE、补充学号并确认执行。
- `/execute` 返回 `AI_CONFIRMATION_CONSUMED`；UI 关闭最终密码弹窗、清空临时密码输入，把草稿标记“已失效”并显示重做提示。数据库 audit 为 `AI_WRITE_EXECUTE/FAILURE/AI_CONFIRMATION_CONSUMED`，draft/confirmation 均 `INVALIDATED`，新学生与班级人数无写入。
- Screenshot `evidence/stage2/real-ui/write-confirmation-expired-closed-2026-12-13.png`。仅覆盖 expiry 实际 UI/API/DB slice；token篡改、digest tamper、网络响应丢失和其它资源组合仍开放。

## 2026-12-13 实际 confirmation token tamper 与错误码同形

- 当前 Boot/Vue fresh `stu_ai_test_stage2tokenui20261213` 中实际准备/补充/确认 `STUDENT_CREATE`。只通过 ego-browser 本地 XHR hook 将一份 execute 请求 token 的单字符变更；不记录或打印 token。
- 服务端用原有统一 `AI_WRITE_DRAFT_UNAVAILABLE` 拒绝；MySQL 显示新学生0行、confirmation仍 ACTIVE、draft仍 CONFIRMED，failure audit 不含 token。UI显示同一泛化提示，保留 confirmation dialog 与已确认草稿状态，密码已清空。
- 首版错误处理曾把该同形 unavailable 误判为草稿失效；已移除该自动 invalidation 分支。真实过期路径仍由 `AI_CONFIRMATION_CONSUMED` 触发弹窗关闭与 card invalidation，并有上一节实际 UI/DB证据。定向前端 `assistant-write-draft.test.js` 14/14。
- 拒绝截图 `docs/evidence/stage2/real-ui/write-confirmation-token-tamper-rejected-2026-12-13.png`。随后管理员重新输入当前密码请求新 confirmation 并成功提交；数据库仅新增一名学生/一次人数，审计依序包含第一次 execute FAILURE、新 confirmation、DOMAIN_CREATE SUCCESS、最终 execute SUCCESS；成功截图 `write-confirmation-tamper-valid-retry-2026-12-13.png`。此项覆盖基于新 confirmation 的恢复；其他资源、digest tamper及响应丢失/原requestId重放仍开放。
- 使用独立 task-owned MySQL datadir重跑以避免多 mysqld 实例争用 `ibdata1`；schema已精确DROP、task-owned ports关闭。

## 2026-12-14 execute 响应不确定时原请求恢复

- AI 写入 UI 在 execute 无 HTTP 响应或收到 HTTP 5xx 时保留本页内存中的原 confirmation token 与 requestId，并显示显式“使用原请求安全重试”。后端已按 owner/requestId/token 对已提交请求返回保存结果；该路径不生成新 requestId，因此不会因重试再次执行业务写入。明确返回的 4xx 不自动重试。
- token 不写入 localStorage/sessionStorage；关闭确认框、切换草稿、成功或组件卸载时清除。账户创建临时密码在每次请求后立即清空；若继续同一请求，管理员重新输入，避免保存密码。
- 已进入安全重试态时隐藏当前账户密码输入框，避免暗示需要重新验证；一般写操作把焦点移到安全重试按钮，账户创建把焦点移到必须重输的临时密码框。当前以 source-based Node test 验证结构和焦点目标，尚无该错误态的 Ego-browser 视觉复核。
- fresh MySQL `stu_ai_test_response_retry_final_20261214` 中 focused `ScopedQueryMySqlTest#teacherGradeDraftUsesPasswordBoundConfirmationAndIdempotentExecution` **1/1**：MockMvc 第一次 execute 成功但客户端结果被测试丢弃，再以相同 token/requestId 发真实 HTTP POST，获得同一安全结果；grade 只有一行，summary/ranking 行数重放前后不变。新 fresh `stu_ai_test_response_retry_suite_20261214` 全类 **58 total / 56 passed / 2 opt-in outage skips / 0 failures/errors**。
- 最新 UI 调整后，`assistant-write-draft.test.js` **16/16**、前端全套 **59/59**，`npm run build` 成功（AssistantChart 541.09 kB advisory）；本轮未运行 Java 测试。一次初始测试断言误假设 fixture 必有 summary 行，已改为比较请求后重试前后计数；MockMvc 被设置为 `MockMvcPrint.NONE`，当前 `ScopedQueryMySqlTest` Surefire 报告未含 bearer trace。并行更新的其它集成报告未读取或修改。
- 隔离 MySQL 9.6/33473、独立 Redis/16593；本轮创建的三个精确 schema 均 DROP，专用服务已停止，端口释放，共享3306/6379未触碰。当前没有真实浏览器/TCP 层提交后响应断开注入，也未覆盖 ACCOUNT_CREATE 两种终态；该部分保持 Open。

## 2026-12-11 阶段二增量闭环

- 2026-12-12 增加图表聊天生成后的 provider 失败路由格：ChatClient stub 规划阶段给出有效合成 ChartSpec，回答生成 HTTP 503；实际 `/stream` SSE 按 `message_start → chart_pending → error(AI_PROVIDER_UNAVAILABLE)` 唯一终止，不发未审核文本和 chart_ready，并将消息置 FAILED。定向 **1/1**；provider/tool/permission/race 子集 **39/39**（AiProviderStubTest 30/30）。
- 2026-12-12 补 ChartIntent 规划 provider 503：真实 planner+ChatClient 只向本地 stub 发一次去标识概况请求，返回固定安全未生成原因，不 revalidate snapshot、不调用图表创建；定向 1/1。另补 planner 8 秒 HTTP timeout 同样 fail closed；定向 1/1。合并 provider/tool/permission/race 子集 41/41（AiProviderStubTest 32/32）。
- 2026-12-12 补 ChartIntent 规划超时：本地 provider 延迟超过 8 秒 HTTP 时限，实际规划器 fail closed，返回固定不可用说明，不创建/重验图表，且未外发班名/ID/digest；定向 1/1，合并 provider/tool/permission/race **41/41**（AiProviderStubTest 32/32）。
- 2026-12-12 补 ChartIntent 规划期间用户取消的路由/SSE格：阻塞的规划 worker 实际中断，pending 后只发 terminal `message_end:cancelled`，无错误、回答或图表块；消息终态 CANCELLED。定向 1/1；合并 provider/tool/permission/race **42/42**（AiProviderStubTest 33/33）。
- 2026-12-12 `ScopedQueryMySqlTest#studentProfileCreateDraftLeavesStudentNumberForTheAdminToSupply` 加入不存在 classId 与不存在 departmentId 的真实 AI 草稿准备拒绝；二者都泛化为 `AI_TARGET_UNAVAILABLE` 且档案/草稿零新增。Fresh schema 完整 ScopedQuery **54 total / 52 passed / 2 outage opt-in skips**；Flyway V1–V14。schema 与 task-owned 服务已清理。
- 同方法继续覆盖 ADMIN 为 `STUDENT_CREATE` 补重复学号：HTTP 409 `STUDENT_NUMBER_EXISTS`，原草稿保持 PREPARED，档案/草稿行数不变；随后同一 draft 补新号码并确认执行成功。fresh `stu_ai_test_stage2studentdupcreate20261212` 完整 ScopedQuery **54 total / 52 passed / 2 opt-in outage skips**，schema 与 MySQL/Redis 服务已清理。
- 2026-12-12 修复并覆盖 AI `ACCOUNT_DELETE` 目标枚举：目标不存在与已有 STUDENT（该操作不支持管理）现在都映射同一 `AI_TARGET_UNAVAILABLE` code/message，且无 draft/account 副作用。RED 曾在 fresh DB 观察到不存在目标泄露 `ACCOUNT_NOT_FOUND`；修复后 focused 1/1、另一个 fresh schema 完整 ScopedQuery 54 total / 52 passed / 2 opt-in outage skips。只归一化明确的 not-found 域响应，其它依赖故障不被伪装成目标不存在。
- 同一员工账户解析边界继续通过 fresh DB 扩测 ACCOUNT_UPDATE 与 CLASS_SCOPE_REPLACE：missing account 对比存在但 AI 禁止管理的 STUDENT account 均返回相同 AI_TARGET_UNAVAILABLE，草稿/资料/授权/学生账户零副作用。红测发现 ACCOUNT_UPDATE 也曾暴露 ACCOUNT_NOT_FOUND；修复后 focused 1/1，fresh full ScopedQuery 54/52/2 skips。
- 学生档案删除引用保护断言已加强：有成绩目标和绑定账户目标拒绝删除时分别断言稳定错误码、AI 草稿计数与引用事实均零副作用；显式解绑后才允许成功删除。Fresh full ScopedQuery **56/54/2 opt-in skips**。
- AI ACCOUNT_DELETE 引用清理也覆盖 TEACHER 双 grant：删除预览列出班级和课程授权，执行后账户逻辑删除并清空 class/course grant；COUNSELOR 原有班级 grant 删除断言保留。定向 1/1，fresh full ScopedQuery **56/54/2 opt-in skips**。
- 2026-12-12 新增 ACCOUNT_UPDATE 双草稿并发争用同 email。RED 复现业务唯一键拒绝正确但 loser draft/confirmation 状态错误保留 CONFIRMED/ACTIVE。根因是 `AiWriteDraftService.execute` 五参数事务包装器的外层事务吞并拒绝后失效化，再因异常回滚；移除包装层事务注解，底层执行仍由 `AiWriteExecutionTransaction` 原子提交。GREEN 定向 fresh schema 1/1，完整 fresh `ScopedQueryMySqlTest` 55 total/53 passed/2 opt-in outage skips，包含创建账户联系方式并发回归。失败草稿/confirmation 现均 INVALIDATED。
- 同一机制新增 ACCOUNT_UPDATE phone 竞争场景，email/phone 定向并发 **2/2**。完整 fresh `ScopedQueryMySqlTest` 最终 **56 total / 54 passed / 2 opt-in outage skips**，其中两个 outage 用例另有独立实测通过记录；账号创建和账号资料更新的 email/phone 唯一性竞争均有隔离 MySQL 证据。
- 本轮联系方式并发证据覆盖 ACCOUNT_CREATE 与 ACCOUNT_UPDATE 的 email 和 phone；realName/status 账户字段的不同账户并发更新语义未由联系方式竞争测试覆盖，继续保持开放。
- AI `ACCOUNT_UPDATE(status=DISABLED)` 以实际 MockMvc bearer 路由验证：禁用前签发的 TEACHER token 随 auth_version 增加立即从 `/me/profile` 得到 401 `UNAUTHORIZED`。fresh full ScopedQuery **56/54/2 opt-in skips**。该证据验证禁用凭据失效，不定义 realName/status 并发写入策略。
- 同一 fresh DB concurrency class 另外验证禁用与已确认 AI realName draft 的交错：禁用通过真实 IdentityService 完成后，旧草稿 stale 被拒绝并失效，保留并发姓名/禁用状态。完整 ScopedQuery **56/54/2 opt-in skips**。不同 profile 字段之间的合并策略仍开放。
- `administrativeDraftsRejectConcurrentProfileAccountAndGrantChanges` 现用实际 StudentService 在已确认 AI STUDENT_UPDATE 草稿后调班；旧草稿 execute 被 `AI_WRITE_DRAFT_STALE` 拒绝，保留新 classId/姓名并失效化 confirmation/draft。fresh `stu_ai_test_stage2studenttransfer20261212` 完整 ScopedQuery **54/52/2 opt-in skips**，schema 与独立服务已清理。

- `AiAdministrativeWriteToolTest#duplicateOrUnknownVisibleNameCannotPrepareAdministrativeDraft` 增加已存在 COUNSELOR 被按 TEACHER 查找的账户角色不匹配场景，覆盖账户更新与班级授权准备。两种响应分别与不存在目标及已有重复名场景完全相同，不携带目标名称/ID，且不调用草稿准备服务；定向测试 **1/1** 通过。该项是工具解析层拒绝证据，不替代真实 DB 授权矩阵。

- 2026-12-11 fresh AI DB 回归：独立 MySQL 9.6/33376、Redis 16480、`stu_ai_test_stage2matrixfinal20261211` 上 `AiChatCredentialMutationMySqlTest,ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest` **57 total / 55 passed / 2 opt-in outage skips / 0 failures/errors**。ChatClient/SSE 路由请求在 provider 等待期间执行真实改密，旧 credential 的流终态失败且不泄露合成回答，通过 **1/1**。ScopedQuery 完整类 54 total / 52 passed / 2 skips。schema 已删除，服务停止、端口关闭。
- `AiChatService` 补发契约中定义但此前缺失的 `chart_pending`：图表请求收到 `message_start` 后即发 `status=preparing`；stub HTTP/SSE 测试验证 conversationId/messageId/clientRequestId 与 sequence=1，并验证后续内容、chart_ready、message_end 顺序。定向 **1/1** 通过。前端显示准备提示并在 ready/error/end/断流时清除；全前端 **42/42**、build 成功。该验收只覆盖图表 pending 状态，不代表所有 SSE 类型及浏览器失败矩阵关闭。
- `AiProviderStubTest` **28/28**：成功文字/图表、输出安全拒绝、取消、撤销和过期 SSE 均逐帧验证 owner/request IDs、连续 sequence，以及唯一且最后出现的 `message_end` 或 `error`。断网竞态和重复 requestId 的具体重试响应仍开放。
- `AiProviderStubTest` 更新为 **29/29**：新增相同 `clientRequestId`/同意图的 route retry 实测；首请求完成后再试返回 409 `AI_REQUEST_CONFLICT`，沿用同一消息且 provider 不再调用。消息 repository/service 的同 ID 内容复用和不同内容冲突由原隔离 DB/单测覆盖。断流恢复 UI 后续已用 synthetic EOF 与 TCP reset 浏览器验收；细节如下。
- 合并 provider/tool/permission/race 子集 **38/38**（`AiProviderStubTest,AiAdministrativeWriteToolTest,AiGradeWriteToolTest,AiPermissionExplanationServiceTest,DomainCreateServiceContactUniquenessTest`），0 failures/errors/skips。
- Synthetic ego-browser EOF 断流验收：SSE 在 partial content 后关闭且无 terminal event，助手清除不完整文本/忙碌状态，提供只读 conversation 状态检查；GET 后恢复 FAILED 消息状态和服务器已有学生档案草稿，未重发聊天 POST。随后 TCP reset 浏览器验收见下一条。真实模型/真实账户 UI 仍未验。
- TCP reset 后续已实际完成：专用静态测试代理将 fixture 的 Node `resetAndDestroy()` 传到 Chromium，触发 `reader.read()` rejection；恢复 UI 只读 GET 并恢复现存 draft，无重复 POST。运行时 helper 单测验证断流清理及 AbortError 区分；前端 suite 45/45，build 成功。Vite dev proxy自身并未实测为可正确传播 RST；真实 API/账户和模型仍未验。

- 管理员工具目标解析：`AiAdministrativeWriteToolTest#duplicateOrUnknownVisibleNameCannotPrepareAdministrativeDraft` 对重复/不存在的部门名、员工名、班级授权名返回同形泛化错误响应，不暴露名称/ID且不调用草稿写服务；定向 **1/1**。
- `concurrentStaffAccountDraftsCannotClaimTheSameEmail`：两个真实账户草稿用不同 businessNo/username 同时执行并争用 email，fresh MySQL 只写入一个账户，另一执行返回 `EMAIL_TAKEN`，confirmation/draft 终态和孤儿行均有断言。
- `concurrentStaffAccountDraftsCannotClaimTheSamePhone`：相同并发状态用不同 email、不同登录标识争用同一 phone；fresh MySQL 仅创建一个账户，另一个稳定返回 `PHONE_TAKEN`，无重复/孤儿资料且确认草稿终态正确。
- `anotherAdministratorCannotReadOrAdvanceAnOwnedDraft`：第二个有效管理员凭据对其他管理员拥有的草稿进行读取、补充、确认、执行均获得同形 unavailable，不改变 PREPARED 草稿、档案数据或确认记录。
- 学生删除保护：最新 AI MySQL 全组的 `studentProfileUpdateAndDeleteReuseLifecycleValidation` 覆盖已有成绩拒绝 `STUDENT_HAS_GRADES`，以及无成绩但账户绑定拒绝 `STUDENT_ACCOUNT_BOUND` 并保留关联；显式解绑后删除才成功。
- `staffAccountDraftsRejectDuplicateEmailAndPhoneWithoutMutation` 先在 fresh MySQL RED 复现：AI 临时员工账户重复邮箱冲突被包装为 `AI_REQUEST_CONFLICT`，并暴露 ACCOUNT_UPDATE 邮箱/手机号唯一性回归断言缺失。修改 `DomainCreateService` 后，创建前做 email/phone 唯一预检查，唯一索引竞争时分别返回 `EMAIL_TAKEN` / `PHONE_TAKEN`；AI 账户资料修改继续经过 `IdentityService` 已有联系方式校验。
- 定向测试 fresh `stu_ai_test_stage2contactgreenfinal` **1/1**：ACCOUNT_CREATE 重复邮箱/手机号、ACCOUNT_UPDATE 与其他账户冲突 email/phone 均稳定拒绝；没有账户部分插入、账户资料不变，draft/confirmation 失效。紧接着完整 Stage4 安全 + AI DB fresh schema 回归合计 **91/91**：`Stage4AccountSecurityMySqlTest` **43/43**、`ScopedQueryMySqlTest` **46/46**、`HistoricalChartFactsMySqlTest` **1/1**、`AiGradeWriteRollbackMySqlTest` **1/1**，0 failures/errors/skips。Stage4/AI 分离 schema `stu_stage4_test_aiwritecontacts` / `stu_ai_test_aiwritecontacts`，MySQL 9.6:33335，独立 Redis 16427/16428；V1–V14 均应用。准确 schema 已删除，任务服务已停止，三个端口关闭。

- `ScopedQueryMySqlTest#administrativeDraftRoutesDenyEveryNonAdminWithoutMutation` 和 `#administrativeDraftsRejectConcurrentProfileAccountAndGrantChanges` 通过 fresh schema `stu_ai_test_stage2race2`；完整 `ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest` **44/44**。专用 MySQL/Redis 停止，33327/16418 关闭。
- 最新 chart-intent 增量另覆盖 `ScopedQueryMySqlTest#chartIntentHttpMatrixEnforcesRoleCombinationScopeAndEmptyData`；同三类 AI DB 测试在 fresh schema `stu_ai_test_stage2chart2` **45/45**，其中 `ScopedQueryMySqlTest` 43/43。矩阵通过真实 `/summary` 快照和 `POST /charts` 覆盖四角色代表性允许/拒绝、权限范围聚合与空授权拒绝空图。服务停止，33329/16420 关闭。
- 锁定时序验收 `AiWriteLockExpiryMySqlAcceptanceTest#threeFailuresLockForFiveMinutesThenCorrectPasswordWorksAfterExpiry` 在 fresh `stu_ai_test_stage2lock` + Redis 16416 通过 **1/1**，实际耗时 312.2 秒；schema 与服务清理，33325/16416 关闭。
- Redis outage 验收 `ScopedQueryMySqlTest#chartAndSummaryExplanationFailClosedWhenDedicatedRedisStops` 在 fresh `stu_ai_test_stage2redisoutage` + Redis 16431 通过 **1/1**，134.7 秒；关闭 Redis 后 explanation 与 chart endpoints 均返回 `RATE_LIMIT_UNAVAILABLE`/503，未回退生成；schema/服务清理，33338/16431 关闭。
- 最新常规 AI DB 组在 fresh `stu_ai_test_stage2final14` 报告 **55 total / 53 passed / 2 skipped / 0 failures/errors**；`ScopedQueryMySqlTest` **53 total / 51 passed / 2 skipped**，两个 skip 为 destructive opt-in 的 Redis/MySQL outage cases（均已独立实测通过）。本轮验证学生档案有成绩时转班并更新两个班级人数/排名、绑定账户档案删除拒绝、双员工账户草稿并发争抢 email/phone、跨管理员 owner 隔离、改密/禁用/换角色中断在途 worker、scope 缺失目标拒绝和重复 ID 去重。图表/history HTTP fixture 使用隔离 synthetic admin/rate-limit buckets，以避免测试方法顺序累积触发产品 limiter。
- 真实 DeepSeek 工具选择及真实登录账户 UI/API 联动未运行；本轮没有设置 `AI_REAL_*` 验收变量，不能把 provider stub 或 synthetic 浏览器结果写成真实联调。账户联系方式并发唯一性及身份变更在实际 AI 工具执行中的所有时序也未穷尽。
