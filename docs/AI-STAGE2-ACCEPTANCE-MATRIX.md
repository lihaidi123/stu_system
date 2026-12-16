# 阶段二 AI 验收追踪矩阵

本文件把 `FULL-MATRIX-TEST-PLAN.md` 的阶段二交付映射到当前工具契约、测试与浏览器证据。`已有证据` 只表示对应切片已执行；不代表整行所有交叉组合完成。Open 表示仍需补证。

## 工具名与输入白名单

所有工具只准备服务端草稿或返回范围内选项/汇总；模型不能确认或执行写入。工具定义以 `AiGradeWriteTool`、`AiAdministrativeWriteTool` 与 `AiGradeOverviewTool` 为准，测试以链接列为准。

| 工具 | 角色 | 允许输入字段 | 结果/限制 | 证据 |
|---|---|---|---|---|
| `query_visible_grade_summary` | ADMIN/TEACHER/COUNSELOR/STUDENT | `termName`, `className`, `courseName` | 仅返回去标识聚合；当前范围过滤 | `AiProviderStubTest#scopedSummaryToolExecutesThenReturnsOnlyAggregateToModel`; `ScopedQueryMySqlTest` |
| `list_visible_options` | ADMIN/TEACHER | `resource`, `keyword`, `page`, `pageSize` | 学生/班级/课程/学期可见名称，不返回 ID/学号 | `AiProviderStubTest#adminChatExecutesVisibleDirectoryToolAndReturnsOnlySafeNamesToModel`; DB `ScopedQueryMySqlTest` |
| `prepare_grade_create` | ADMIN/TEACHER | `studentName`, `className`, `courseName`, `termName`, `score`, `assessmentType`, `credits` | 单条草稿；不写事实 | `AiGradeWriteToolTest`; DB `ScopedQueryMySqlTest` |
| `prepare_grade_update` | ADMIN/TEACHER | `studentName`, `className`, `courseName`, `termName`, `newStudentName`, `newClassName`, `newCourseName`, `newTermName`, `score`, `assessmentType`, `credits` | 当前/目标范围与版本复验 | `AiGradeWriteToolTest`; DB `ScopedQueryMySqlTest` |
| `prepare_grade_delete` | ADMIN/TEACHER | `studentName`, `className`, `courseName`, `termName` | 版本绑定的单条删除草稿 | `AiGradeWriteToolTest`; DB `ScopedQueryMySqlTest` |
| `list_visible_admin_options` | ADMIN | `resource`, `keyword`, `role` | 管理目录安全名称；不返回稳定 ID/联系方式 | `AiAdministrativeWriteToolTest`; provider schema `AiProviderStubTest#adminChatRegistersProfileAccountAndScopeDraftToolsWithoutSecretInputs` |
| `prepare_student_create` | ADMIN | `fullName`, `gender`, `departmentName`, `className`, `major` | 学号只能管理员在 UI 补充 | `AiAdministrativeWriteToolTest`; DB/UI evidence in `stage2/real-ui/README.md` |
| `prepare_student_update` | ADMIN | `studentName`, `currentClassName`, `fullName`, `gender`, `departmentName`, `className`, `major`, `updateStudentNumber` | 学号本身不能进入模型输入 | `AiAdministrativeWriteToolTest`; DB `ScopedQueryMySqlTest` |
| `prepare_student_delete` | ADMIN | `studentName`, `className` | 有成绩拒绝；绑定账户随删除草稿在确认后解绑 | DB `ScopedQueryMySqlTest` |
| `prepare_account_create` | ADMIN | `realName`, `role`, `status` | 仅 TEACHER/COUNSELOR；工号、用户名、联系和临时密码由管理员补充 | provider schema test; DB `ScopedQueryMySqlTest` |
| `prepare_account_update` | ADMIN | `accountName`, `role`, `realName`, `status` | 联系方式由管理员补充；不支持角色/密码/绑定改动 | DB `ScopedQueryMySqlTest`; UI slice in `stage2/real-ui/README.md` |
| `prepare_account_delete` | ADMIN | `accountName`, `role` | 仅 TEACHER/COUNSELOR 逻辑删除 | DB `ScopedQueryMySqlTest` |
| `prepare_course_scope_replace` | ADMIN | `accountName`, `courseNames` | TEACHER 全集合替换；空集表示清空 | DB/UI `ScopedQueryMySqlTest`, `stage2/real-ui/README.md` |
| `prepare_class_scope_replace` | ADMIN | `accountName`, `role`, `classNames` | TEACHER/COUNSELOR 全集合替换；空集表示清空 | DB `ScopedQueryMySqlTest` |

前端和 fresh DB 的真实应用证据（账户改名、教师班级/课程授权替换与课程授权清空）集中在 [本地 UI/API/DB 证据](evidence/stage2/real-ui/README.md)。

字段表依据当前 Java record 与 normalize 白名单整理，新增或变更工具时必须同步本表及相关验收测试。

## 角色 × 意图 × 数据范围

| 意图/事实 | ADMIN | TEACHER | COUNSELOR | STUDENT | 阶段二状态 |
|---|---|---|---|---|---|
| 成绩概览/摘要 | 管理范围 | 授权班级 ∩ 授权课程 | 负责班级 | 本人 | 2026-12-13 当前源码 Vue/API/fresh DB UI 实测四角色 3/1/2/2 条可见事实及scopeLabel；ADMIN synthetic filter race 迟到快照/解读不覆盖新值。2026-12-14 fresh HTTP/DB 过滤矩阵覆盖四角色授权组合、越权同形、零记录、空授权；可见事实变化后四角色旧 explanation 均 stale/409。Full fresh ScopedQuery 63/61/2 outage skips。见 `evidence/ai-summary/README.md`。真实模型解释、更多 UI filter/role/failure 组合仍 Open |
| 学生/成绩/选项查询 | 管理范围 | 授权班级与课程交集 | 负责班级 | 本人 | fresh DB 四角色范围/越界/空范围有切片；全部资源与参数交叉 Open |
| 图表意图/历史重查 | 管理范围 | 授权班级 ∩ 授权课程 | 负责班级 | 本人 | DB 允许/拒绝、事实变化、撤权重查已有；当前45种 type×metric×group×四角色=180格同时覆盖服务和 `POST /charts` HTTP：57支持/123拒绝，账户限流第11次429也有 focused 实测。2026-12-15 fresh isolated MySQL 当前源码图表用例 8/8，完整 `ScopedQueryMySqlTest` 64 total/62 passed/2 opt-in outage skips/0 failures/errors；四角色经独立 HTTP 历史刷新验证 scope、事实更新后新 chartId/datasetId、TEACHER 撤权拒绝。当前 Vue→Spring Boot→Spring AI ChatModel→本地 OpenAI-compatible provider→MySQL scoped snapshot→SSE→ECharts 四角色 full-stack fixture 4/4，且表格数据逐角色/学期断言通过。详见 `TESTING.md`、`evidence/ai-chat/README.md`。外部真实 provider 规划和真实账户跨角色端到端仍 Open |
| 单条成绩草稿 | 允许 | 仅当前交集允许 | 禁止 | 禁止 | DB、工具和部分真实 UI/API 已验；所有目标与错误组合 Open |
| 学生档案草稿 | 允许 | 禁止 | 禁止 | 禁止 | DB 生命周期/引用切片、STUDENT_CREATE 成功实页、有成绩档案删除拒绝与绑定账户随删除草稿解绑已验；其他角色与目标组合 Open |
| 员工账户/授权草稿 | 允许 | 禁止 | 禁止 | 禁止 | DB 并发/引用已有证据；实际 ADMIN `ACCOUNT_CREATE` 成功/业务号冲突、账户改名、TEACHER 账户删除并清除 class/course grants、TEACHER/COUNSELOR 班级替换、教师课程替换/清空 UI/API/DB 切片已验；最终确认窗口现显示账户删除目标/grants和授权替换旧/新集合。COUNSELOR 删除、引用拒绝 UI及其他字段组合 Open |
| 权限解释 | 自身规则 | 自身规则 | 自身规则 | 自身规则 | Current-source fresh ChatClient/SSE in-flight route **10/10**：凭据5类、TEACHER course/class、COUNSELOR class、STUDENT调班和conversation owner deletion；删除/admission协调 registry **6/6**，含慢取消回调期间仍可拒绝准入。Final current-source merged AI DB **75 total/73 passed/2 opt-in outage skips**，在新 fresh schema/Redis复跑通过。ACCOUNT_CREATE synthetic UI uncertainty retry screenshot covers same token/requestId and password re-entry. Other authorization/resource, external provider and backend/UI cross-product cells remain Open |

授权必须由服务端 bearer/current account 实时解析。外部模型不接收稳定资源 ID、原始成绩、账户标识、学号、联系方式或密码。匿名、无权限、越界与目标解析的细分证据链接见 `FULL-MATRIX-TEST-PLAN.md` 的 AI-SCOPE/PERM 行。

## 写确认状态机与攻击用例

| 当前状态 | 操作/攻击 | 预期结果 | 现有证据 | 缺口 |
|---|---|---|---|---|
| 无草稿 | 伪造角色/越权准备/重复或未知名称 | 服务端拒绝；不建草稿、不写事实；错误不泄漏目标 | `administrativeDraftRoutesDenyEveryNonAdminWithoutMutation`; `AiAdministrativeWriteToolTest#duplicateOrUnknownVisibleNameCannotPrepareAdministrativeDraft` | 资源与参数完整交叉 Open |
| PREPARED | GET/补充、重复或篡改字段 | owner/原凭据校验；仅允许白名单 details；digest 更新；业务事实不变 | `ScopedQueryMySqlTest` draft route 与 digest cases | 更多字段/攻击组合 Open |
| PREPARED | 错密码 1/2/3 次、锁定 | 不确认/不写；限流后拒绝 | `passwordConfirmationFailuresKeepDraftUnconfirmedAndLockFurtherAttempts`; 五分钟 opt-in lock expiry | HTTP/UI 全角色完整矩阵 Open |
| PREPARED | 正确当前密码确认 | confirmation token 仅一次返回，数据库只存摘要 | `ScopedQueryMySqlTest` confirmation cases | 日志/trace 全通道扫描覆盖仍有限 |
| CONFIRMED | token 篡改、digest 篡改、过期、重复执行 | 稳定拒绝并按合同失效/消费；零部分写 | DB tests cover token tamper and expired grade confirmation; digest tamper now POSTs through real MockMvc `/execute`, returns `AI_WRITE_DRAFT_STALE`, keeps grade/summary/rank unchanged, invalidates draft/confirmation and omits token from audit. Prior actual Vue + synthetic API browser slice covers ACCOUNT_CREATE: synthetic 503 clears passwords, requires temporary-password re-entry, then retries identical token/requestId to a completed card. Fresh embedded Spring HTTP + MySQL test now uses a TCP proxy to RST the first client connection after the API commits a GRADE_CREATE; retry through the same proxy returns the saved result with one grade fact and unchanged summary/ranking cardinality. Final merged AI DB group including the route test **76 total/74 passed/2 outage opt-in skips**; focused route **1/1**. Prior real UI/API/DB duplicate-business-number `LOGIN_IDENTIFIER_TAKEN` branch also verifies zero account write and INVALIDATED draft/confirmation. | Live Vue workbench over the real API during TCP response loss is still Open; the RST test uses a raw HTTP client and fault proxy. Digest UI tamper and other resource×expiry combinations also Open |
| CONFIRMED | 同/异 requestId 并发 | 一次业务写；终态一致；不同请求不能重放 | same-request idempotency 与 concurrent confirmation DB cases | 更多操作×时序组合 Open |
| CONFIRMED | 目标/版本/授权/角色/凭据在执行前改变 | stale/unavailable；draft 与 confirmation 失效；零额外写 | 学生调班/删除、账户状态/字段/授权与同字段锁竞争 DB cases；ChatClient/SSE credential route 5/5 | 其它资源、时序及外部依赖故障 Open |
| EXECUTED | 重放同 requestId/不同 requestId | 同请求安全幂等回放；不同请求拒绝已消费 token | `teacherGradeDraftUsesPasswordBoundConfirmationAndIdempotentExecution` | 所有操作类型交叉仍 Open |

2026-12-14 补 digest 篡改 HTTP slice：`tamperedGradeDraftDigestInvalidatesConfirmationAndAuditsWithoutWritingGrade` 现经真实 MockMvc `/execute`，拒绝为 409 `AI_WRITE_DRAFT_STALE`，grade/summary/ranking 保持，draft/confirmation INVALIDATED，audit 不含 confirmation token。Focused fresh MySQL 1/1；full fresh ScopedQuery 63 total/61 passed/2 opt-in outage skips。此为 HTTP/DB，不是浏览器 UI digest tamper 证据。

## 本轮实际复核

- `mvn -DskipTests test-compile`：2026-12-13 成功；编译 Java 23 主/测试源码。
- `mvn '-Dtest=AiMessageSafetyGuardTest,AiProviderStubTest,AiAdministrativeWriteToolTest' test`：42/42，通过。运行前修正 `AuthCaptchaLoginMySqlTest` 测试编译错误：显式限定 MockMvc `jsonPath`，用 `StringRedisTemplate.hasKey` 逐键计数。该修正确保完整测试源码编译，不改变产品逻辑。
- `node --test frontend/test/*.test.js`：45/45，通过。
- 为复核账户目标锁范围收窄，独立启动本轮 MySQL 9.6/33420 与 Redis/16570；空 schema `stu_ai_test_lockshrink20261213` 经 Flyway V1–V14。账户相同字段、不同字段、外部 IdentityService 修改与 draft 并发 focused **3/3**；完整 `ScopedQueryMySqlTest` **58 total / 56 passed / 2 opt-in skips / 0 failures/errors**。
- 第二空 schema `stu_ai_test_stage2merge20261213` 上合并运行 `ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest,AiChatCredentialMutationMySqlTest`：**65 total / 63 passed / 2 opt-in outage skips / 0 failures/errors**。在途 ChatClient/SSE 凭据变化测试为 5/5。
- 两项 outage opt-in 在 task-owned 端口独立运行：Redis 中断后 fail closed **1/1**（约 190 秒）；MySQL 中断后 chart/stream fail closed **1/1**。MySQL 用例按预期关闭专用实例。
- 两个 schema 均精确 DROP；本轮 MySQL/Redis 服务停止，33420/16570 无监听，共享服务 3306/6379 未用于 AI 测试。
- 本轮早期未运行前端 build/ego-browser；后续分别补跑，见下面的最终计数与角色证据。
- 2026-12-13 后续 ego-browser ADMIN synthetic 实页验收（1440×900）：故意让旧学期快照 1.8 秒、旧解释 2.2 秒延迟，最新快照/解释 120ms 返回。stub 记录 `all→81→82→81→82` 与解释请求 `all→82→81→82`；所有响应结束后页面仍为最新学期，5 条成绩、加权均分 94、最新摘要均未被旧响应覆盖。截图与限制见 `evidence/ai-summary/README.md`。这只关闭 ADMIN synthetic UI 竞态切片。
- 2026-12-13 ADMIN AI-SUM 单筛选 stale race 实际 UI/API/DB：80分解释等待时真实 `/grades/101` PATCH 改为95；过期 snapshot解释被拒绝，UI自动刷新并显示新统计/重新解释。fresh DB 同时验证 grade version1/95 与学生 summary 95/GPA4，见 `evidence/ai-summary/stage2-admin-db-stale-summary-recovered-2026-12-13.png`。
- 2026-12-13 fresh DB task-only expiry trigger + real ADMIN UI：`STUDENT_CREATE` confirmation expire后 execute 返回 `AI_CONFIRMATION_CONSUMED`；password dialog closes, draft/confirmation INVALIDATED, zero student/headcount writes. Evidence `evidence/stage2/real-ui/write-confirmation-expired-closed-2026-12-13.png`。
- 2026-12-13 当前源码四角色历史图表 synthetic 实页：ADMIN/TEACHER/COUNSELOR/STUDENT 各自首个重查 503 无图并可重试，二次成功后 scope label、canvas、两行表格与键盘 focus 通过；API 每角两次请求。详见 `evidence/ai-chat/README.md`。
- 2026-12-13 后续 AI-WRITE 实际 Vue/API/DB：COUNSELOR `ACCOUNT_CREATE` 成功及重复工号 `LOGIN_IDENTIFIER_TAKEN` 零新增、失败确认失效；TEACHER `ACCOUNT_DELETE` 清除两类 grant；COUNSELOR 空 class scope 替换。删除确认缺失目标/grant、替换确认漏旧值的前端问题已修，`assistant-write-draft.test.js` 覆盖。
- 当前最终前端全套 `node --test frontend/test/*.test.js` **56/56**、`npm run build` 成功（AssistantChart 541.09 kB advisory）；`node --check` stage2 QA scripts 与 `git diff --check` 通过。

## 尚未关闭的阶段二门槛

真实外部模型工具选择与真实凭据目前未配置；真实登录/CAPTCHA联动未执行；AI-SUM 其它角色/筛选外失效状态与真实 API/DB UI，AI-CHART 全 ChartIntent/auth/failure时序，其它管理目标/引用/并发格仍开放。账户目标锁范围收窄已在 fresh DB 并发与完整 AI DB merge 上复验通过。阶段二整体仍进行中。


