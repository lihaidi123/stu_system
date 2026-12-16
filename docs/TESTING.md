# Testing and Acceptance

## 2026-12-15 四角色 AI 图表绘制与历史刷新验收

- Full UI/API/provider-stub pass: started the current Spring Boot app against isolated MySQL `stu_ai_test_goalchartlive20261215` and Redis/16379; AI used `ai.assistant.base-url=http://127.0.0.1:18199/v1`, a local OpenAI-compatible HTTP fixture, and a synthetic-only API key. Current Vue/Vite/5213 used its proxy to Spring/8080. Flyway V1–V14 applied to the fresh schema.
- ego-browser 2.2.1 at 1440×900 injected role-scoped synthetic bearer tokens matching four ACTIVE fixture accounts, enabled chart mode, sent `请生成当前授权范围的成绩分布图。`, and exercised actual Spring AI ChatModel HTTP requests. Provider received **4 chart selections + 4 answer generations + 4 titles**. The backend stored four owned conversations and four `DISTRIBUTION/SCORE_DISTRIBUTION/TERM` chart blocks. Each browser page received the real backend SSE `chart_ready`, rendered ECharts canvas and five-band table, and showed the role scope. Exact table counts were asserted per role against seeded grades. Document width matched the 1440px viewport for all four; screenshots: `goal-realapp-{admin,teacher,counselor,student}-chart-2026-12-15.png`; all four were visually reviewed.
- This exercises the production Spring AI OpenAI-compatible adapter, chart planner, real scoped MySQL aggregation, persisted chart intent/history, SSE route, and current Vue/ECharts rendering. The model behavior is deterministic local fixture output; it does not test an external provider's semantic intent selection or real accounts/login. No real key was available or used.
- One browser selector initially targeted Element Plus's zero-sized internal switch input and sent no API request; it was corrected to click the visible switch surface. A first counselor expected-count assertion accidentally included a different class; the DB facts, actual chart, and rendered table agreed, so only the harness expectation was corrected before the final four-role pass.
- Fresh isolated MySQL 9.6 schema `stu_ai_test_chartgoal20261215` and Redis/16379; Java 23, Flyway V1–V14. Eight `ScopedQueryMySqlTest` chart cases passed **8/8**: per-role visible chart facts, role/intent matrix, rate limit, 180 type/metric/group combinations across four roles, stale snapshot rejection, history ownership/expiration, current-scope refresh, fact-change dataset replacement, and TEACHER grant-revocation denial.
- The previous history refresh, stale-fact, and expiry failures were caused by using MockMvc within the test's outer `@Transactional` transaction: direct SQL fixture changes and subsequent requests reused the same MyBatis SqlSession local cache, unlike independent production HTTP requests. These cases now commit the fixture and invoke the embedded random-port server over actual HTTP; all three regressions plus empty-scope-after-revocation passed. This changes test boundaries, not product rules.
- A fresh full-class rerun then passed `ScopedQueryMySqlTest`: **64 total / 62 passed / 2 opt-in outage skips / 0 failures / 0 errors**. It found `findGrades` returned the grade row `id` as a numeric `Long` after mapper migration while stable relationship IDs were strings; changing SQL to `CAST(g.id AS CHAR)` restores string serialization. The four role query assertions, summary empty-filter case, auth-scope changes, stale identity checks and student account binding lifecycle now pass. Fixture-only direct JDBC updates clear the MyBatis local cache before repeated-query assertions; no runtime query behavior is altered by these test helper calls.
- Current Vue workspace reviewed with ego-browser 2.2.1 at 1440×900, using only synthetic identities and the local chart-history API fixture. ADMIN/TEACHER/COUNSELOR/STUDENT each showed the chart-history placeholder, handled one synthetic 503 with a retry and no chart, then rendered the ECharts canvas and two-row table on retry. Role scope labels were respectively admin-visible, teacher class/course intersection, assigned counselor classes, and the student's own data. Document width equaled viewport for all four; stub counted exactly two chart requests per role. Twelve screenshots named `goal-{role}-chart-{initial,failure,rendered}-2026-12-15.png` are indexed in `docs/evidence/ai-chat/README.md`; ADMIN rendered screenshot was visually reviewed. Reproduction script: `frontend/qa/goal-four-role-chart-browser-2026-12-15.mjs`.
- Frontend focused chart tests **5/5**; server chart provider/service/history tests **44/44**. No real account, credential, external AI provider or live-model intent selection was used. The browser checks rendering/retry of a service-shaped chart spec; it does not establish real model planning or authenticated real-account E2E.
- Cleanup verified zero account/grade fixture rows, dropped only the named isolated schema, and stopped only task-owned Redis/16379, stub/8188, and Vite/5213. Shared MySQL/3306 and Redis/6379 remained running.

## 2026-12-14 PRO-04 concurrent sensitive-password verification

- Added `Stage4AccountSecurityMySqlTest#concurrentSensitivePasswordFailuresStillFailClosedAfterLockThreshold`. Eight real concurrent POST `/api/v1/me/password-verifications` requests submit a wrong password for the same TEACHER bearer. Every response is 401 or the expected 429 lock response; account-scoped Redis protection state remains present, a subsequent correct password is still rejected with `SENSITIVE_VERIFICATION_LOCKED`, and the password hash is unchanged.
- Focused result **1/1** on verified task-owned MySQL 9.6/5010 and Redis/5011, fresh schema `stu_stage4_test_concurrentverify`, Java 23. The schema was dropped and both task-owned listeners were shut down after verification. This closes the concurrent failure threshold slice; Redis outage and exact five-minute boundary remain open.

## 2026-12-14 AUTH-02 CAPTCHA peer-address and forwarded-header boundary

- Focused `AuthCaptchaLoginMySqlTest#captchaHttpRateLimitUsesPeerAddressAndIgnoresForwardedAddressHeaders`: **1/1** on verified task-owned MySQL 9.6/5010, Redis/5011, fresh schema `stu_stage4_test_captchaheaders`.
- Ten real `GET /api/v1/auth/captcha` calls used one servlet peer address while rotating `X-Forwarded-For` and `Forwarded`; the eleventh returned 429 `CAPTCHA_RATE_LIMITED`. A second peer returned 200 even when its headers spoofed the first peer. Redis contained exactly 10 and 1 peer buckets; forwarded-address buckets remained empty and audit count was unchanged.
- The test reflects `server.forward-headers-strategy: none`; no trusted proxy interpretation is enabled. Full Stage4 CAPTCHA class was then run **7 total / 6 passed / 1 opt-in outage skipped / 0 failures/errors**. Log: `target/stage1-verified-stage4-20261214/maven-captcha-current.log`.
- Schema had 22 application tables before exact DROP; only verified MySQL/5010 and Redis/5011 were shut down, and both ports are free. This closes the peer/header rate-bucket slice only; trusted-proxy deployment behavior and broader AUTH/QA-02 remain open.

## 2026-12-14 Stage1 Stage4 regression after CAPTCHA peer/header boundary

- Current-source fresh command `mvn '-Dtest=Stage4AccountSecurityMySqlTest,Stage4AccountLifecycleMySqlTest,Stage4StudentAdminMaintenanceMySqlTest,AuthCaptchaLoginMySqlTest' test`: **108 total / 105 passed / 3 gated skipped / 0 failures/errors**. Class totals: CAPTCHA 7/6/1, Lifecycle 29/29, Security 62/60/2, Student Maintenance 10/10. Log: `target/stage1-verified-stage4-20261214/maven-stage4-after-captcha-header.log`.
- The three skips remain explicit Redis outage, MySQL outage and five-minute sensitive-password expiry opt-ins. Verified fresh schema had 22 application tables; exact schema DROP and only task-owned MySQL/5010 and Redis/5011 shutdown completed, with both ports free. Shared and user-owned services were untouched.

## 2026-12-14 actual HTTP/TCP response loss after MySQL commit

- Added `ScopedQueryMySqlTest#realTcpResponseLossAfterGradeCommitReplaysTheOriginalHttpResultOnce`. The real embedded Spring Boot application accepted an authenticated grade-draft execute through a task-owned TCP proxy. The proxy waited for the backend's successful response (commit completed), then sent TCP RST to the test client without forwarding response bytes. The first client call observed `IOException`; retrying the identical token/requestId returned HTTP 200 with the stored result.
- DB assertions after the reset and replay verified exactly one grade fact and unchanged student-summary/class-ranking cardinalities; the draft was `EXECUTED` and confirmation `CONSUMED`. The route is not MockMvc; it uses embedded random-port Tomcat and raw HTTP/1.1 sockets.
- Focused test: **1/1**. Final fresh merged `ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest,AiChatCredentialMutationMySqlTest`: **76 total / 74 passed / 2 opt-in outage skips / 0 failures/errors**; `ScopedQueryMySqlTest` **64 tests / 62 passed / 2 skips**. MySQL 9.6/33523, fresh schema `stu_ai_test_tcploss20261214`, dedicated Redis/16645, Java 23, Flyway V1–V14. Exact schema dropped, task-owned 33523 and 16645 stopped; shared 3306/6379 and QA-22 33488/16608/8202/5222 were untouched.
- This establishes backend TCP-loss idempotency for GRADE_CREATE. A live Vue workbench wired to this TCP reset path and ACCOUNT_CREATE replay remain unverified.

## 2026-12-14 QA-22 evidence-reference audit

- Added `frontend/qa/qa22-evidence-reference-audit.mjs` and `npm run qa:evidence` to validate screenshot references in the QA-22 matrix and role-state README. It expands brace groups, globs, and date ranges; schematic `{role}`/category groups and `...` abbreviations are reported as templates.
- First strict run identified three student-directory references that claimed coverage through December 8, 2026 although no matching screenshots existed that date. The matrix now points separately to the synthetic December 7 artifacts and real-API scope screenshots from December 9.
- Final `npm run qa:evidence`: **459 references**, **439 matched files**, 13 unique schematic templates (20 reference occurrences), **0 unresolved patterns**, **0 incomplete references**. Script syntax check and `git diff --check` passed. This validates index-to-file consistency only; it does not visually review screenshots or prove their recorded scenarios.
- Current frontend suite: `node --test test/*.test.js` **60/60**; `npm run build` succeeded with the existing AssistantChart 541.09 kB warning. No browser session was run because TaskSpace 10 remains delegated to the user; real CAPTCHA login and its following QA-22 browser checks remain open.
- The audit also reads every uniquely referenced PNG and checks the 8-byte signature, 13-byte IHDR chunk, and nonzero dimensions. Latest output: 459 references, 439 matched references, 399 unique referenced PNG files, 20 schematic references, and 0 unresolved, incomplete, or malformed PNG items. This checks file structure only, not visual content or scenario correctness.
- 2026-12-14 follow-up after correcting the Student Directory / STUDENT N/A row: `npm run qa:evidence` reports **461 references / 441 matched references / 399 unique referenced PNG / 0 unresolved or malformed**. `node --test test/student-load-error.test.js` passed **2/2** and the full frontend suite passed **61/61**. The existing student real-API scope screenshot was visually inspected; no new browser/API run was performed.

## 2026-12-14 QA-22 TEACHER AI delayed session-list synthetic UI

- ego-browser 2.2.1 tested the actual Vue TEACHER workspace at `127.0.0.1:5199` with the synthetic API stub at `127.0.0.1:8188`, in separate task-owned TaskSpace 16. The user-delegated CAPTCHA TaskSpace 10 and its MySQL/Redis/Spring/Vite ports 33488/16608/8202/5222 were not taken over or changed.
- A 2500 ms synthetic conversation-list delay showed the polite “正在读取会话…” status, zero session rows, and no false successful empty state. The TEACHER class/course intersection permission notice remained present. On response, one synthetic “Synthetic 图表验收” session appeared and loading disappeared; viewport/document width was 1132 px with no horizontal overflow.
- Screenshots `docs/evidence/stage5/role-state/qa22-teacher-ai-sessions-loading-2026-12-14.png` and `qa22-teacher-ai-sessions-recovered-2026-12-14.png` were visually inspected. This closes only TEACHER AI session-list initial synthetic delayed-loading UI; it does not establish real CAPTCHA login, real API/database, or model behavior.

## 2026-12-14 ACCOUNT_CREATE uncertain execution retry UI

- Ego-browser 2.2.1, current Vue/Vite app at 1440×1100, synthetic ADMIN identity, task-owned API stub only. The first execute returned a synthetic 503; the confirmation dialog stayed open, both password inputs cleared, retry remained disabled until temporary-password re-entry, and the second request was accepted only when original confirmation token/requestId matched. Final card showed `已完成`, dialog closed, and supplement controls were hidden.
- Screenshots: `docs/evidence/stage2/real-ui/account-create-uncertain-retry-2026-12-14.png` and `account-create-uncertain-retry-executed-2026-12-14.png`; both visually reviewed. Ego TaskSpaces 12–14 and task Vite/stub ports 5230/8190 were closed afterward; user CAPTCHA TaskSpace/services were not touched.
- The browser pass exposed and fixed a completed-card rendering bug: hide the stale supplement form when status is `EXECUTED`. Focused `node --test test/assistant-write-draft.test.js`: **17/17**; full `node --test test/*.test.js`: **60/60**; `npm run build` succeeded with the existing AssistantChart 541.09 kB advisory. This remains synthetic UI evidence; actual HTTP/TCP retry and database idempotency were not exercised here.

## 2026-12-14 Stage1 Stage3 matrix regression and server-isolation incident

- `mvn '-Dtest=GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest' test`: **76/76**, GradeConsistency **56/56**, TeachingCatalog **20/20**, 0 failures/errors/skips. The test process used schema `stu_stage3_test_phase1`, Java 23, MySQL 9.6/Flyway V1–V14, and Redis 127.0.0.1:16641. Log: `target/stage1-current-20261214/maven-stage3-current.log`.
- Initial attempt used a schema suffix rejected by the fixture guard; Spring context stopped before fixture SQL. The corrected run passed. Its schema was created empty and Flyway applied all 14 migrations.
- **Isolation incident:** after the first run, process inspection showed port 33521 was served by a MySQL process whose command line points to another task's datadir `C:\Users\ASUS\AppData\Local\Temp\stu-stage2-delete-race-20261214\mysql-data`. The test schema was dropped from that server. The cleanup script also attempted to stop the listener PID observed at that time; process ownership may have changed during the run, so no claim is made that this was exclusively a task-owned MySQL process. No further action was taken against port 33521 after discovering the mismatch.
- Port 16641 was also not verified before use. Later process inspection showed its Redis listener command line used direct `--bind/--port/--save/--appendonly` arguments that did not match the task's redis.conf invocation or data/log paths. A `SHUTDOWN NOSAVE` was sent to port 16641 and the listener disappeared. It may have been another task's Redis instance; because that process had persistence disabled, any volatile state may have been lost. The affected task/data are unknown and no restart or further request was attempted. Shared 3306/6379 were not used.
- To replace that unverified-server result, reran the exact test command on task-owned MySQL 9.6 whose listener process command line and config both pointed to `target/stage1-verified-server-20261214`, and task-owned Redis 5.0 on port 5009. Fresh schema `stu_stage3_test_verified`; Flyway V1–V14; **76/76** (56+20, zero failures/errors/skips). Log: `target/stage1-verified-server-20261214/maven-stage3-current.log`. Before cleanup, rechecked owning PIDs/commands, verified the exact schema had 22 application tables, dropped only that schema, and used MySQL/Redis client shutdown on the verified task-owned instances; ports 5008/5009 then had no listeners. The initial 33521 service and all unrelated instances were left alone after discovery. The verified rerun confirms only the selected Stage3 integration classes; Stage1 remains open.

## 2026-12-14 Stage1 fresh Stage4 identity/account/security matrix

- `mvn '-Dtest=Stage4AccountSecurityMySqlTest,Stage4AccountLifecycleMySqlTest,Stage4StudentAdminMaintenanceMySqlTest,AuthCaptchaLoginMySqlTest' test`: **107 total / 104 passed / 3 skipped / 0 failures/errors** on verified task-owned MySQL 9.6/datadir `target/stage1-verified-stage4-20261214`/5010 and Redis 5.0/5011. Fresh schema `stu_stage4_test_verified`; Flyway V1–V14. Class results: CAPTCHA **6 total/5 passed/1 skipped**, Lifecycle **29/29**, Security **62 total/60 passed/2 skipped**, Student Maintenance **10/10**. Log: `target/stage1-verified-stage4-20261214/maven-stage4-current.log`.
- Surefire identifies the three skips as `captchaHttpFailsClosedWhenDedicatedRedisStops` (`CAPTCHA_REDIS_OUTAGE_ACCEPTANCE`), `profileBearerFailsClosedWhenDedicatedMysqlStops` (`AUTH_MYSQL_OUTAGE_ACCEPTANCE`), and `sensitivePasswordVerificationUnlocksAfterFiveMinutesOverHttp` (`SENSITIVE_PASSWORD_LOCK_EXPIRY_ACCEPTANCE`). Outage/expiry evidence has separate opt-in executions recorded in earlier dated entries; these gated skips are not counted as passes in this run.
- Listener PIDs and full command lines were checked against this run's config/datadir before schema creation and again before cleanup. Confirmed the exact schema contained 22 application tables, dropped only `stu_stage4_test_verified`, and shut down only these task-owned MySQL/Redis instances; ports 5010/5011 have no listeners. The user-owned CAPTCHA handoff services and other task instances were untouched. This verifies the selected Stage4 identity/account integration classes only; full Stage1 and UI gates remain open.
- Revalidated after the later `/scope/options` account shared-lock change using the same now-empty, verified task-owned MySQL/Redis datadirs: `mvn '-Dtest=Stage4AccountSecurityMySqlTest,Stage4AccountLifecycleMySqlTest,Stage4StudentAdminMaintenanceMySqlTest,AuthCaptchaLoginMySqlTest' test` again **107 total/104 passed/3 gated skipped/0 failures/errors**. Class totals remained CAPTCHA 6/5/1, Lifecycle 29/29, Security 62/60/2, Student Maintenance 10/10. Final source log: `target/stage1-verified-stage4-20261214/maven-stage4-current-after-scope-options.log`. After verifying the same task-owned listener commands, the schema had 22 tables; exact schema was dropped and only these listeners were shut down. Ports 5010/5011 are free. The three opt-in cases remain separate and are not passes in this run.

## 2026-12-14 SYS-01 `/scope/options` authorization and identity race

- Current-source RED/GREEN evidence: with the endpoint guard removed, the route test returns before a held grant transaction commits; the test fails as expected. With the guard active, the actual GET waits and the verified actor/current grants are returned.
- `TeachingAdminService.options` now reads and validates the active, non-deleted account's role, `auth_version`, and student binding inside a transaction using `SELECT ... FOR SHARE`. Multiple options GETs can hold compatible shared locks; course/class replacement, role/status changes, logical deletion, and student-binding changes take conflicting write locks. Stale identity returns 401 `UNAUTHORIZED` without options.
- Both grant writers are actual ADMIN HTTP PUT routes. MySQL triggers signal the exact insert window and pause before commit. Teacher course-set replacement and counselor class-set replacement each return HTTP 200 with matching `SCOPE_REPLACE` success audit; the concurrent options GET waits and exposes only the committed replacement set.
- Six focused methods pass **6/6**: teacher and counselor grant replacement, teacher role/authVersion mutation, student binding/authVersion mutation, disabled/logically deleted account mutation, and concurrent GET reads under a shared account lock. The disable/delete cases are two iterations within one test method. The old exclusive-lock control failed the shared-reader test as expected; a first INFORMATION_SCHEMA-based wait detector was discarded and replaced by future timeout assertions.
- Final fresh full Stage3 pair: **82/82** (GradeConsistency **62/62**, TeachingCatalog **20/20**, no failures/errors/skips), MySQL 9.6/Redis 5.0, Flyway V1–V14, schema `stu_stage3_test_scopeopts`; log `target/stage1-scope-options-20261214/maven-stage3-current-final.log`. Rechecked listener ownership, verified the exact schema had 22 application tables, dropped only that schema, and shut down only MySQL/33552 and Redis/16652; both ports are free. Anonymous/invalid bearers, dependency outages, and the broader Stage1 route matrix remain open.

## 2026-12-14 conversation deletion admission coordination

- Owner DELETE now creates a per-account/conversation in-process admission window before cancelling the matching active SSE lease and calling the transactional conversation delete. New matching stream admission receives `AI_CONVERSATION_UNAVAILABLE` during the window. Overlapping deletes use a reference count so one request cannot clear another request's active window.
- `mvn '-Dtest=AiActiveStreamRegistryTest,AiProviderStubTest,AiMessageSafetyGuardTest' test`: **46/46**, 0 failures/errors/skips (registry 5, provider stub 34, message safety 7). Java 23 compilation completed. This run had no AI MySQL/Redis environment and does not verify the HTTP/DB deletion route or multi-process coordination.
- Fresh route class `AiChatCredentialMutationMySqlTest`: **10/10** on isolated MySQL 9.6/33521 and Redis/16641. Fresh merged `ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest,AiChatCredentialMutationMySqlTest`: **75 total / 73 passed / 2 opt-in outage skips / 0 failures/errors** on a newly recreated schema and clean Redis/16642. A first merged run reused rate-limit state from the earlier route run; it failed six cases before async start and was discarded. The clean rerun passed.
- Exact schema dropped; task-owned MySQL/33521 and Redis/16641/16642 stopped; these ports were confirmed closed. Shared 3306/6379 and the pending QA-22 33488/16608 services were untouched. Registry coordination exists only within one app process; multi-process coordination is not established by these local tests.
- Final current-source rerun after moving synchronous cancellation callbacks outside the admission stripe: fresh MySQL 9.6/33522 schema `stu_ai_test_deleteracefinal20261214` + dedicated Redis/16643; merged AI DB group **75 total / 73 passed / 2 opt-in outage skips / 0 failures/errors**, including ChatClient/SSE route **10/10**. Registry test after the same change: **6/6**. Exact schema dropped and only task-owned 33522/16643 stopped; shared and QA-22 services remained untouched.

## 2026-12-14 QA-22 TEACHER current-password verification error and recovery

- Focused `Stage4AccountSecurityMySqlTest#profileAuditCapturesOutcomesWithoutPasswordsOrBearerTokens`: **1/1** in fresh schema `stu_stage4_test_qa22passwordverifyerrorui20261214`, MySQL 9.6/33495, dedicated Redis/16615. The real HTTP test asserts wrong-current-password refusal, audit redaction, bearer/session still usable, and removes its single-attempt Redis keys in `finally`.
- Actual TEACHER profile UI through Vite/5224 → Spring Boot `test` API/8204 at 1348×663: one incorrect current-password request returned 401 `CURRENT_PASSWORD_INVALID`; the message appeared, the current-password entry stayed, new password remained empty, Update remained disabled, and session persisted. Replacing with the correct synthetic current password yielded successful verification; the field was cleared and no password change was submitted.
- DB post-check: TEACHER ID 3 remains ACTIVE at `auth_version=0`; no `PROFILE_PASSWORD_CHANGE` event (verify endpoint only), one FAILURE/CURRENT_PASSWORD_INVALID audit, and no new contact write. Test cleanup plus successful verification left the account's sensitive failure/lock keys absent. Screenshots are indexed in role-state README.
- Disposable schema/services removed; shared MySQL/Redis untouched. This is one wrong-current-password UI/API recovery path, not the three-attempt lockout or complete profile-password matrix.

## 2026-12-14 Stage1 teacher XLSX import vs course/class-scope revocation

- Earlier selected Stage3 checkpoint (superseded by current 76/76 route-matrix regression below): `mvn '-Dtest=GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest' test` **74/74**, GradeConsistency **54/54**, TeachingCatalog **20/20**, 0 failures/errors/skips. MySQL 9.6/33492 schema `stu_stage3_test_importrevoke20261214`, isolated Redis/16612, Flyway V1–V14, Java 23.
- `GradeConsistencyMySqlTest` exercises actual TEACHER multipart `/api/v1/grades/import` with `/admin/accounts/{id}/course-scope` replacement in both transaction orders and the same with class-scope replacement. Write-first imports allowed facts before revoke commit. Revoke-first imports return 403 `GRADE_IMPORT_REJECTED`, with inner `SCOPE_DENIED`; grade facts, summaries, rankings and class census remain unchanged, and corresponding outer/inner audits are asserted. The complete class also covers corresponding single/batch/PATCH/DELETE grade write races.
- Test-owned MySQL/Redis and exact schema were cleaned; MySQL required a short restart from the task-owned datadir to verify/drop the schema after the Maven child session exited. The initial endpoint candidates 33489/16612 were found busy/contended before creating the test schema; final run used 33492/16612 and a separate data directory. Shared MySQL/Redis and pending CAPTCHA-login handoff services were untouched.
- This closes the tested teacher grade/import scope-revocation ordering cases, not the complete Stage1 role/error/dependency matrix or any whole-stage gate.

## 2026-12-14 current-checkout non-database Maven suite

- `mvn test`: **443 total / 186 passed / 257 skipped / 0 failures / 0 errors**. Used disposable task Redis `127.0.0.1:16611`; `MYSQL_TEST_URL` and MySQL credentials were unset. Stage3/Stage4/AI schema-guard suites skipped; this result is not database integration evidence. AuditAspect ERROR logs from injected persistence failures are expected and their tests passed.
- Dedicated Redis/16611 was shut down. Separate pending CAPTCHA-login handoff services/schema on 33488/16608/8202/5222 were not touched. Frontend full suite/build were not rerun in this Maven pass; latest recorded frontend is 58/58 plus successful build from the current source checkpoint.

## 2026-12-14 Stage1 fresh Stage3 current-source revalidation

- `mvn '-Dtest=GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest' test`: **71/71**; GradeConsistency **51/51**, TeachingCatalog **20/20**, 0 failures/errors/skips. Fresh MySQL 9.6 schema `stu_stage3_test_qa22`/33490 and isolated Redis/16610, current checkout, Flyway migrations applied.
- Several injected derived-data SQL failures emit expected ERROR audit-aspect log lines; Surefire reports those rollback tests as passing and the full selected group completes successfully.
- Exact schema dropped; task-owned MySQL/Redis stopped after schema inspection. Shared 3306/6379 and the separate pending password-login handoff schema/services were untouched. This confirms only the selected Stage3 DB group, not Stage1 overall closure.

## 2026-12-14 QA-22 password rotation followed by real CAPTCHA login (human step pending)

- Fresh `Stage4AccountSecurityMySqlTest#usernameAndPasswordChangesInvalidateOldBearerCredentials`: **1/1** on `stu_stage4_test_qa22passwordlogin20261214`, MySQL 9.6/33488 and Redis/16608. Actual Vue profile password rotation then cleared the session; old bearer returned 401; new credential passed `/me/password-verifications` through a test-only current-version bearer. The browser did not call `/auth/login`.
- Ego-browser TaskSpace 10 is currently delegated to the user with the real login page open. A synthetic test identifier/new password are prefilled (password masked), real random CAPTCHA image loaded, answer blank. Login has not been submitted yet. User must enter the displayed CAPTCHA and press Enter System; after confirmation, continue in the same TaskSpace to verify TEACHER workspace, DB state and old bearer.
- Disposable MySQL/Redis/API/Vite remain running only for this pending handoff; schema is `stu_stage4_test_qa22passwordlogin20261214`, ports 33488/16608/8202/5222. Do not report login success or clean this active fixture before the handoff is completed. No shared 3306/6379 use.

## 2026-12-14 ChatClient/SSE in-flight authorization-range change (staff grants and student transfer)

- Four real `/api/v1/ai/assistant/stream` scope-change cases cover TEACHER course grant revoke, TEACHER class grant revoke, COUNSELOR class grant revoke, and a STUDENT profile class transfer while the local OpenAI-compatible provider is blocked on its final answer. Each completes the real `query_visible_grade_summary` tool round first; ADMIN then applies the live grant change/student PATCH. After provider release, SSE ends FAILED with `AI_SCOPE_CHANGED` and no answer content; grant/profile mutation and unrelated facts remain persisted consistently.
- Focused scope-change mutations: **4/4**; full opt-in `AiChatCredentialMutationMySqlTest`: **9/9**, including password, disable, role, jti revoke and expiry. `AiProviderStubTest,ScopedQueryServiceTest,AiSummarySnapshotServiceTest`: **46/46**. Final fresh merged AI DB command: **74 total / 72 passed / 2 skipped / 0 failures / 0 errors**. The skips are dedicated MySQL/Redis outage opt-ins. Task-owned DB/cache instances were isolated and cleaned; shared 3306/6379 and the pending CAPTCHA handoff were untouched. Java 23 test compilation succeeded.
- Student-transfer test fixture initially used a term code longer than the schema column, then its first cleanup missed the derived ranking FK. Both fixture issues were corrected; final focused/full reruns pass with ranking and summary cleanup ordered before student deletion. Stage1 compile cleanup separately replaced undefined `teacher()/admin()` test helper calls with fixture CurrentUser values; its fresh focused DB test passed **1/1**.

## 2026-12-14 conversation deletion cancels an active AI stream

- `AiActiveStreamRegistryTest`: **3/3** including owner/conversation keyed cancellation.
- Actual owner `DELETE /api/v1/ai/assistant/conversations/{id}` while an AI provider request is pending cancels only the matching active lease. The SSE ends CANCELLED with no generated answer; the conversation/message rows cascade-delete and the provider transport closes. Focused fresh MySQL/schema route: **1/1**; complete opt-in `AiChatCredentialMutationMySqlTest`: **10/10**.
- Final fresh merged AI DB group: **75 total / 73 passed / 2 skipped / 0 failures / 0 errors**. Two skips remain MySQL/Redis outage opt-ins. Exact task schemas on MySQL/33520 were dropped and task MySQL/Redis/33520/16640 stopped; shared and user-owned QA fixtures were untouched. Browser delete-confirm/loading UX and concurrent multi-conversation cases remain open.

## 2026-12-14 Stage1 teacher grade write serialized with course-scope replacement

### Invalid later XLSX row leaves no partial grade import

- Focused real-HTTP Stage3 test `GradeConsistencyMySqlTest#teacherGradeImportInvalidLaterRowLeavesNoPartialFactsOrProjections`: **1/1** on fresh `stu_stage3_test_scoperace20261214`. A POI workbook has a valid first grade row and an invalid second row with score 101. TEACHER multipart import returns 400 `GRADE_IMPORT_INVALID_ROW` identifying sheet row 3.
- Entire grade facts, student term summaries, class rankings, class census stay equal to the pre-request snapshots. The first valid row is absent; audit has one import FAILURE and no SUCCESS; inner `GRADE_BATCH_CREATE` is not invoked, confirming validation rejects before the transactional batch write.
- Final current Stage3 fresh pair: **76/76** (GradeConsistency56/56 + TeachingCatalog20/20). Latest no-schema Maven: **450 total / 186 passed / 263 skipped / 0 failures / 0 errors**; DB-guard suites skipped by design. Empty/malformed workbook focused: `target/stage1-scope-race-20261214/maven-import-structure-focused.log` **1/1**; final Stage3/full logs `maven-stage3-workbook-structure-final.log` / `maven-full-current-structure.log`.

- RED on fresh `stu_stage3_test_scoperace20261214`: a MySQL trigger paused a TEACHER grade INSERT before commit. Concurrent ADMIN course-scope clear and grade POST both returned HTTP 200; the grade row committed although the grant was gone afterward.
- `GradeRecordRepository.lockActiveTeacherAccount` now locks the active TEACHER account row before TEACHER grade create/batch/update/delete and corresponding preview validations acquire student/class/grade locks. ADMIN grant replacement already locks that row before changing grants. Both operations therefore have a stable transaction ordering point; ADMIN grade writes do not acquire the additional lock.
- Added parallel real-route cases for `/api/v1/grades/batch`, PATCH `/api/v1/grades/{id}`, and DELETE `/api/v1/grades/{id}`. Focused write/batch cases: **2/2**; focused PATCH/DELETE case: **1/1**. All four route shapes exercise write-first/revoke-second and revoke-first/write-second. Denied operations return 403 `SCOPE_DENIED`, retain matching failure audit, and preserve grade/summary/ranking snapshots. Fresh combined `GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest`: **70/70**, class counts 50/50 and 20/20, no failures/errors/skips.
- Added actual XLSX multipart `/api/v1/grades/import` × course-scope revoke in both directions. Focused import race **1/1**; denied path verifies HTTP403 `GRADE_IMPORT_REJECTED`, inner batch `SCOPE_DENIED`, outer import audit and unchanged grade/summary/ranking/census snapshots. Final fresh combined Stage3 pair: **72/72** (52/52 + 20/20).
- Added XLSX import × class-scope revoke in both directions; the two import-scope focused cases passed **2/2**. Denied import keeps outer `GRADE_IMPORT_REJECTED` and inner `SCOPE_DENIED` audits with grade/summary/ranking/census snapshots unchanged. Final Stage3 pair: **73/73** (53/53 + 20/20).
- Each trigger acquires a unique MySQL named lock to signal that its transaction entered the insert or revocation window; the competing HTTP request starts only after that signal. Intermediate MEMORY-table signal trigger was discarded.
- A first full Stage3 rerun after adding PATCH/DELETE stopped at one account-alias case with `AUTH_STATE_UNAVAILABLE`; its dedicated Redis process had exited. Starting isolated Redis as a hidden process restored the service, the account-alias focused check and full Stage3 pair both passed.
- Added batch create × `class-scope` revoke (focused **1/1**) and XLSX import × both `course-scope` and `class-scope` revoke (focused **2/2**). Final fresh combined `GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest`: **73/73** (53/53 + 20/20), 0 failures/errors/skips.
- Current no-schema full `mvn test`: **445 total / 186 passed / 259 skipped / 0 failures / 0 errors**; MySQL suites skipped under their guards. Final logs: `target/stage1-scope-race-20261214/maven-import-both-scope-focused.log`, `maven-stage3-import-class-final.log`, and `maven-full-both-import-final.log`. Task-owned MySQL 9.6/33487 schema was dropped and Redis/16611 stopped. Port 33486 belongs to a different `stu_ai_test_*` datadir and was left untouched; shared MySQL/Redis 3306/6379 also untouched. This closes TEACHER grade create/batch/update/delete × course-scope, batch create × class-scope, and XLSX import × course/class-scope orderings; other roles and dependency-failure concurrency remain open.

## 2026-12-14 QA-22 TEACHER profile password rotation browser

- Focused `Stage4AccountSecurityMySqlTest#usernameAndPasswordChangesInvalidateOldBearerCredentials`: **1/1** on fresh MySQL 9.6 schema `stu_stage4_test_qa22passwordui20261214`/33483 and Redis/16603. The route test changes the synthetic TEACHER username, changes password by authenticated HTTP, proves old bearer denial and authenticates the new test credential.
- Actual Vue profile workflow through Vite/5221 → Spring Boot 4 `test`/8201: current-password verification succeeded, a policy-valid synthetic new password was entered only in a masked input and submitted, and the app returned to login with local token/user/password/CAPTCHA-answer cleared. The pre-change bearer GET `/me/profile` returned 401. No `/auth/login` request was issued by the browser run. For independent new-hash confirmation, a disposable schema-only, current-version synthetic bearer called `/me/password-verifications` with the new test password; response was HTTP 200/verified=true. The operation does not create a persistent verification grant.
- DB post-check: TEACHER ID 7 username `teacher-new`, ACTIVE, `auth_version=3`, `must_change_password=0`; username-change and password-change audits SUCCESS. One password-change audit is from the focused HTTP test, the later one from the browser request. No hash, token, or plaintext password was printed or included in screenshots. Browser script/TaskSpace results and three screenshots are indexed in role-state README.
- All accounts/secrets existed only in the disposable schema; shared MySQL/Redis untouched. This is one TEACHER password-rotation browser path, not the full profile password/role/error matrix.

## 2026-12-14 ChatClient/SSE abort after in-flight role-scope grant revocation

- RED: real `/api/v1/ai/assistant/stream` performed the `query_visible_grade_summary` tool request for a TEACHER while its course grant was valid. The local OpenAI-compatible provider then blocked on the final answer. An ADMIN removed the grant through `TeachingAdminService.replaceCourseScope`; releasing the provider previously caused the unauthorized answer to appear in SSE and the message to finish COMPLETED.
- Added a `QueryScopeGuard` snapshot at ChatService request start and revalidation before every text delta, chart/write block, chart-history persistence and successful terminal completion. The same scenario now ends FAILED with terminal `AI_SCOPE_CHANGED` and no `content_delta`, chart block, draft block or provider answer in SSE; the course grant stays revoked and grade fact unchanged.
- Focused in-flight grant revoke routes: **3/3** (TEACHER course/class, COUNSELOR class). Complete opt-in `AiChatCredentialMutationMySqlTest`: **8/8** across these and password change, disable, role change, jti revoke and token expiry. `AiProviderStubTest,ScopedQueryServiceTest,AiSummarySnapshotServiceTest`: **46/46**. Final merged fresh AI DB group (`ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest,AiChatCredentialMutationMySqlTest`): **73 total / 71 passed / 2 skipped / 0 failures / 0 errors**; skips are the dedicated MySQL and Redis outage opt-ins. Java 23 `mvn -DskipTests test-compile` passed.
- RED route, focused routes, complete route class and merged DB group used task-owned MySQL/Redis on 33482/16602 and exact fresh schemas; all schemas dropped and task services stopped. Separate QA-22 33483/16603 was verified by datadir/process command and left untouched. Shared 3306/6379 untouched. Current chat-route report contains no bearer trace.
- Closes in-flight TEACHER course-grant and COUNSELOR class-grant revocation route slices. Other scope-resource/role intersections, UI/browser visualization, real external provider and real login/CAPTCHA remain open. No browser or visual acceptance ran this turn.

## 2026-12-14 complete ChartIntent HTTP role matrix

- Added `ScopedQueryMySqlTest#everyChartIntentCombinationIsEnforcedThroughChartsHttpForAllFourRoles`. It sends all 3 chart types × 5 metrics × 3 groups × 4 roles through actual `POST /api/v1/ai/assistant/charts` (180 requests). Five synthetic accounts per role each make nine chart requests, below the existing 10/account/minute limit; every request gets its own owner-bound summary snapshot. Special course filters isolate one student for the only supported TERM_GPA line/bar cases.
- Each supported response verifies schemaVersion, chartType, metric, unit, nonempty categories, series/array dimensions, and distribution bands. Class chart categories must be exactly the two visible classes; TEACHER course charts include only the two shared authorized courses and the actor's own specially granted course when present. Unsupported requests return 400 `AI_CHART_UNSUPPORTED`. Across roles: 57 supported ChartSpecs and 123 expected refusals.
- Focused fresh `stu_ai_test_charthttpmatrix20261214`: **1/1** for the 180 HTTP role/intention requests. Added `chartHttpAccountRateLimitAllowsTenAndRejectsTheEleventhRequest`, focused `stu_ai_test_chartrate20261214`: **1/1** (ten 200 responses, then 429 `AI_RATE_LIMITED`). The pre-rate-limit full `stu_ai_test_charthttpfull20261214` was **62/60/2**. After adding the rate-limit case, one full fresh run `stu_ai_test_chartmatrixfull20261214` hit a test-class `NoClassDefFoundError` for the enum switch helper, with zero assertion failures; replaced the test-only helper switch with conditionals, `mvn -DskipTests test-compile` succeeded, and the final fresh full run `stu_ai_test_chartmatrixfinal20261214` passed **63 total / 61 passed / 2 skipped / 0 failures / 0 errors**. The two skips are the opt-in dedicated MySQL/Redis outages. MySQL 9.6/33479, dedicated Redis/16599, Flyway V1–V14. All schemas from these runs were dropped; task services stopped; ports released; shared services untouched.
- This covers the chart creation HTTP whitelist and scope route. It does not cover provider-selected intent end-to-end, all chart refresh/history/session/error timing, or browser rendering for every combination.

## 2026-12-14 historical chart refresh after fact change for all roles

- Expanded `ScopedQueryMySqlTest#historicalChartRefreshUsesEachRolesCurrentScopeAndStopsAfterTeacherGrantRevocation`. ADMIN, TEACHER, COUNSELOR and STUDENT each create a conversation history block and receive an initial term score distribution. The shared visible score 80 is changed to 59; each role's actual history-chart GET recomputes data, moves one record from `[80,90)` to `[0,60)`, preserves the role-specific total, and returns new chartId/datasetId. Revoking the TEACHER course grant afterward makes its history read return `AI_CHART_INSUFFICIENT_DATA`.
- Focused fresh schema **1/1**. Full fresh `ScopedQueryMySqlTest`: **63 total / 61 passed / 2 skipped / 0 failures / 0 errors**; skips are dedicated MySQL/Redis outage opt-ins. MySQL 9.6/33481, task Redis/16601, Flyway V1–V14. Both schemas dropped, services stopped and ports released; shared services untouched. Current Surefire report has no bearer trace.
- This is actual HTTP/DB historical requery, not browser rendering or provider planning. A separate local Spring Boot background launch attempt for browser work was rejected by automatic execution policy (`blocked by policy`); no alternate startup route was tried, so this slice has no browser screenshots or visual review.

## 2026-12-14 AI-WRITE digest tamper over execute HTTP

- Extended `ScopedQueryMySqlTest#tamperedGradeDraftDigestInvalidatesConfirmationAndAuditsWithoutWritingGrade`: after preparing and confirming a grade draft, mutate only its stored digest and send the original bearer, confirmation token and request ID through the real MockMvc `/execute` controller. It returns 409 `AI_WRITE_DRAFT_STALE`; grade, student term summary and class ranking counts remain unchanged, draft and confirmation become INVALIDATED, and failure audit omits the confirmation token.
- Focused fresh `stu_ai_test_digesthttp20261214`: **1/1**. Fresh full `stu_ai_test_finalaimatrix20261214`, `mvn '-Dtest=ScopedQueryMySqlTest' test`: **63 total / 61 passed / 2 skipped / 0 failures / 0 errors**. Skip cases are the opt-in dedicated MySQL and Redis outages. MySQL 9.6/33480, dedicated Redis/16600, Flyway V1–V14. Both schemas dropped; task services stopped; shared 3306/6379 untouched. `MockMvcPrint.NONE` is enabled; current Surefire report has no bearer trace.
- This closes the server HTTP/DB digest tamper denial. No browser UI was run for this slice; the attempted local Spring Boot background launch was rejected by automatic execution policy, which returned only `blocked by policy` without a detailed reason. No alternate launch path was attempted. Actual UI digest tampering remains open.

## 2026-12-14 final local regression gates

- Stage3 DB suites: **76/76**, separate `GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest` command/schema (56/56 + 20/20). Stage4 DB suites: **107 total / 104 passed / 3 skipped / 0 failures / 0 errors**, separate Security/Lifecycle/Student Maintenance/CAPTCHA command/schema. Surefire identified skips as MySQL outage, five-minute password lock expiry, CAPTCHA Redis outage; each has independent opt-in evidence. These are separate Maven invocations.
- Full non-DB `mvn test`, with datasource pinned to unlistening `127.0.0.1:33461`, no Stage3/Stage4/AI schema variables, and task-owned Redis/16611: **450 total / 186 passed / 263 skipped / 0 failures / 0 errors**. DB-guard suites skipped here; the Stage3/4 DB passes are separate fresh-schema runs above.
- Frontend `node --test test/*.test.js`: **58/58**. `npm run build`: success; existing AssistantChart 541.09 kB chunk advisory remains. `git diff --check`: passed with existing CRLF-to-LF normalization warnings.
- Task-owned Redis used `target/stage1-counselor-batch-20261213/redis-data`, then was shut down; 16560 and 33461 have no listener. Shared MySQL/Redis 3306/6379 were not used for test writes and remain running.
- These gates verify the selected current worktree and suite boundaries; full Stage1 route×role×scope×error/time/concurrency matrix and overall Stage2/Stage3 goals remain open.

## 2026-12-14 final selected Stage1 DB regression

- Stage3 `mvn '-Dtest=GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest' test`: **67/67**, 0 failures/errors/skips; class counts 47/47 and 20/20. This suite was rerun after the grade-batch summary-failure test on fresh schema `stu_stage3_test_finald20261214` (the preceding 67/67 checkpoint was `stu_stage3_test_finalb20261214`).
- Stage4 `mvn '-Dtest=Stage4AccountSecurityMySqlTest,Stage4AccountLifecycleMySqlTest,Stage4StudentAdminMaintenanceMySqlTest,AuthCaptchaLoginMySqlTest' test`: **107 total / 104 passed / 3 skipped / 0 failures / 0 errors** on the latest schema `stu_stage4_test_finalb20261214`; class counts 62/60/2, 29/29, 10/10 and CAPTCHA 6/5/1. Surefire identifies opt-in skips as MySQL outage, five-minute password lock expiry and CAPTCHA Redis outage; each has separate acceptance evidence. An earlier 107/104/3 run on `finala` had CAPTCHA 5/4/1 and is superseded.
- These are two ordered commands and isolated schemas, arithmetic total 174/171/3 rather than a single Maven invocation. Java 23/Maven, MySQL 9.6/33460, task-owned Redis/16560 data dir `target/stage1-counselor-batch-20261213/redis-data`; exact schemas were dropped and dedicated services stopped. Shared MySQL/Redis 3306/6379 untouched.
- This is the fresh selected Stage1 DB suite evidence. The non-DB and frontend gates are recorded in the final local regression section; full Stage1 and all-stage gates remain open.

## 2026-12-14 Stage1 ADMIN grade-batch summary projection failure rollback

- Added `GradeConsistencyMySqlTest#summaryFailureRollsBackAdminGradeBatchOverHttp`: establish baseline fact/projection, submit two valid rows through actual ADMIN `/grades/batch`, then inject failure before `student_term_summary` INSERT. HTTP returns 500 `INTERNAL_ERROR`; neither target grade commits, complete grade/summary/ranking snapshots remain unchanged, no batch SUCCESS audit appears, and one `OPERATION_FAILED` failure audit is written.
- Fresh full Stage3 `GradeConsistencyMySqlTest`: **47/47**, 0 failures/errors/skips; final combined Stage3 suites **67/67** on `stu_stage3_test_finalb20261214`, MySQL 9.6/33460, task-owned Redis/16560, Flyway V1–V14. Schema and services cleaned, shared services untouched.
- This closes ADMIN grade-batch summary INSERT failure in addition to the separately tested batch ranking INSERT failure. Batch import and other derived failure combinations remain open.

## 2026-12-14 AI-SUM four-role filter and stale-snapshot HTTP matrix

- `ScopedQueryMySqlTest#dashboardSummaryFilterMatrixKeepsRoleScopeAndEmptyMetricsConsistent` verifies allowed term/class/course filter combinations and exact synthetic counts/averages for ADMIN, TEACHER, COUNSELOR, STUDENT; out-of-scope targets return `AI_TARGET_UNAVAILABLE`; no-result and empty authorization return zero counts and null averages/GPA/pass rate. The scenario clears TEACHER course grants, COUNSELOR class grants and STUDENT grade facts within the test transaction.
- `ScopedQueryMySqlTest#staleSummaryExplanationIsRejectedForEveryRoleAfterVisibleFactChanges` captures four role-bound term snapshots, changes one shared visible grade, and POSTs each old ID to `/summary/explanation`; all four receive 409 `AI_SNAPSHOT_STALE` before provider lookup. AI is disabled in this test context; a new TEACHER snapshot reads the updated 95 score.
- Focused fresh-schema tests: **2/2**. Full `mvn '-Dtest=ScopedQueryMySqlTest' test` on fresh `stu_ai_test_summmatrixfull20261214`: **61 total / 59 passed / 2 skipped / 0 failures / 0 errors**. Existing opt-in skips: dedicated MySQL outage and Redis outage. MySQL 9.6/33477, dedicated Redis/16597, Flyway V1–V14. Both schemas dropped and services stopped; ports released; shared services untouched.
- `mvn -DskipTests test-compile` succeeded after adding the missing `ArrayList` test import. `git diff --check` passed with existing CRLF normalization warnings. No live model, browser UI, or visual review was part of these HTTP/DB tests.

## 2026-12-14 QA-22 TEACHER real API grade-import scope refusal

- `Stage4AccountSecurityMySqlTest#gradeImportScopeFailureRollsBackEveryRow`: **1/1**, real multipart HTTP 403 `GRADE_IMPORT_REJECTED`, row 3 context, no grade or summary rows. Fresh task-owned MySQL 9.6 schema `stu_stage4_test_qa22realimport20261214`/33475 and Redis/16595; Flyway V1–V14.
- `BrowserAcceptanceWorkbookFixtureTest`: **1/1**, generated and reopened `qa22-real-grade-import-rejected.xlsx` with authorized row 2 followed by unauthorized row 3.
- Actual Ego-browser 2.2.1 UI against Spring Boot 4 `test` profile/8193, Vite/5214 and the same isolated schema: TEACHER upload produced visible inline row-3 error, preserved the selected workbook/retry, and displayed zero rows. Post-browser DB query: grade/summary/ranking counts all 0; latest import audit `FAILURE/GRADE_IMPORT_REJECTED`, batch audit `FAILURE/SCOPE_DENIED`, both actor ID 3. Screenshots are indexed in role-state README. Browser token and all records are synthetic and confined to this disposable schema.
- No shared MySQL/Redis touched. Exact schema and all task-owned services were removed/stopped and their ports checked closed. Scope limited to one TEACHER mixed-authority import refusal cell.

## 2026-12-14 QA-22 TEACHER profile contact real API save

- Focused `Stage4AccountSecurityMySqlTest#profileReturnsNoCredentialFieldsAndContactUpdatesNormalizeAndClear`: **1/1** against fresh isolated `stu_stage4_test_qa22profileui20261214`, MySQL 9.6/33476 and task Redis/16596. It verifies `/me/contact` update and null clearing through MockMvc, DB values, and normalized-email availability. Fixture then explicitly reset TEACHER ID 3 email/phone to null before the real workbench run.
- Ego-browser 2.2.1 against Vite 5215 → local Spring Boot 4 `test` API/8194 on the same schema: TEACHER actual profile page submitted synthetic email/phone; browser observed `PATCH /api/v1/me/contact` 200, visible success feedback, then page reload and profile API repopulation of the same values. MySQL independently confirmed them and a `PROFILE_CONTACT_CHANGE SUCCESS` audit for actor 3; `auth_version` stayed 0.
- Screenshots `qa22-teacher-profile-realapi-contact-{before,saved,persisted}-2026-12-14.png` are indexed in role-state README. Shared MySQL/Redis untouched; exact schema dropped and all task-owned API/Vite/MySQL/Redis services stopped, ports checked closed. This is one TEACHER contact-success browser cell, not the broader profile matrix.

## 2026-12-14 QA-22 ADMIN/COUNSELOR profile contact uniqueness browser flow

- Focused `Stage4AccountSecurityMySqlTest#profileReturnsNoCredentialFieldsAndContactUpdatesNormalizeAndClear`: **1/1** on isolated MySQL 9.6/33477 schema `stu_stage4_test_qa22profilecollision20261214`, Redis/16597. The persisted fixture includes ADMIN ID 1 and COUNSELOR ID 5 with initially empty contacts.
- Actual Vue profile pages through Vite 5216 → Spring Boot 4 `test` API/8195. ADMIN saves the unique owner contact and receives HTTP 200. COUNSELOR posts the same email: HTTP 409 `EMAIL_TAKEN`, visible “邮箱已被使用” message, both form values retained and session remains active. COUNSELOR then submits distinct email/phone and receives HTTP 200; reloaded profile GET returns both saved values.
- Post-browser DB: owner/admin and counselor rows each retain their own unique values, both `auth_version=0`; audits contain actor 1 SUCCESS, actor 5 FAILURE/EMAIL_TAKEN, then actor 5 SUCCESS. Ego screenshots are listed in role-state README and were visually reviewed.
- Synthetic test values only; no shared MySQL/Redis touched. The exact schema was dropped and all task-owned services/ports closed. Scope is limited to these ADMIN/COUNSELOR contact success/conflict cells; STUDENT email/phone malformed input and phone-collision behavior are covered by separate entries below.

## 2026-12-14 QA-22 STUDENT profile contact real API uniqueness flow

- Focused `Stage4AccountSecurityMySqlTest#profileReturnsNoCredentialFieldsAndContactUpdatesNormalizeAndClear`: **1/1** with fresh MySQL 9.6 schema `stu_stage4_test_qa22studentprofile20261214`/33478 and dedicated Redis/16598. The seeded STUDENT account ID 4 is bound to profile ID 1. A synthetic owner email/phone was inserted only into ADMIN ID 1 in this schema.
- Ego-browser 2.2.1 actual STUDENT workbench at 1348×663, Vite/5217 → Spring Boot 4 `test` API/8196: duplicate email submission returned XHR 409 `EMAIL_TAKEN`, displayed “邮箱已被使用”, retained both inputs and session; submitting a unique email/phone returned XHR 200; reloaded profile GET returned the persisted values.
- DB post-check confirms ADMIN retains its owner contact, STUDENT retains its own new contact and stable student binding, `auth_version` remains 0, no duplicate email exists, and actor 4 has FAILURE/EMAIL_TAKEN followed by SUCCESS `PROFILE_CONTACT_CHANGE` audits. Grade count stayed zero. Screenshots are listed in role-state README.
- All values/accounts are synthetic and confined to the disposable schema. Exact schema dropped, task-owned services stopped, ports closed; shared MySQL/Redis untouched. Other format boundaries, password/avatar and remaining profile states stay open.

## 2026-12-14 QA-22 STUDENT phone uniqueness refusal and retry

- Reused the Stage4 profile API focused test **1/1** in a separate fresh schema `stu_stage4_test_qa22studentphone20261214`/MySQL 9.6/33479 with Redis/16599. In this test-only schema ADMIN ID 1 was assigned a synthetic owner phone; STUDENT ID 4 remains linked to profile ID 1.
- Actual Student profile page through Vite 5218 → Spring Boot 4 test API/8197 submitted a unique email with ADMIN's phone. XHR returned 409 `PHONE_TAKEN`; visible error “手机号已被使用”; both entered values/session remained. Replacing the phone with a unique number produced HTTP 200. After reload, profile GET returned the corrected values.
- DB check: owner phone unchanged, Student ID 4 retains `student_id=1` and the corrected contact pair, no duplicate phone/email, no grade rows added; `PROFILE_CONTACT_CHANGE` actor 4 audit `FAILURE/PHONE_TAKEN` followed by `SUCCESS`. Screenshots and visual review are indexed in role-state README.
- All values were synthetic and isolated. The disposable schema and task-owned services were cleaned up; shared MySQL/Redis untouched. This closes a phone-uniqueness UI/API/DB slice only; other format boundaries and profile states remain open.

## 2026-12-14 QA-22 STUDENT malformed email/phone rejection and correction

- `Stage4AccountSecurityMySqlTest#contactUpdateRejectsMalformedAndOtherAccountsValuesWithoutChangingProfile`: focused **1/1** on fresh `stu_stage4_test_qa22studentcontactinvalid20261214`, MySQL 9.6/33480 and Redis/16600. Initial testCompile failed because another current test source called nonexistent `CaptchaService.Challenge.answer()`; upon reinspection the deterministic CAPTCHA fixture used `ABCDE`, and an unchanged rerun compiled and passed. No source was edited by this QA task.
- Actual STUDENT Vue profile UI through Vite/5219 → Spring Boot 4 `test` API/8198: malformed email returned 400 `INVALID_EMAIL` and preserved the value; valid email plus malformed phone returned 400 `INVALID_PHONE` and preserved both values/session. After correcting the phone, real PATCH returned 200; reload GET returned the persisted contacts. Ego-browser 2.2.1, 1348×663; five screenshots indexed in role-state README.
- MySQL confirms no contact values were written by either rejection, then valid email/phone were saved for STUDENT ID 4; ADMIN owner was unchanged; audits were `FAILURE/INVALID_EMAIL`, `FAILURE/INVALID_PHONE`, `SUCCESS`; no duplicate contact or grade record appeared. Disposable schema/services were cleaned; shared ports untouched. Other format length/boundary cases remain open.

## 2026-12-14 exhaustive AI ChartIntent service matrix

- Added `ScopedQueryMySqlTest#everyChartIntentCombinationIsValidatedForAllFourRolesAgainstScopedFacts`. It executes all 3 chart types × 5 metrics × 3 groups × 4 roles (180 combinations) using owner-bound snapshots and production `AiChartService.createForAssistant`. The fixture supplies two terms, courses and visible classes where required; TERM_GPA snapshots are constrained to one visible student. Supported cases verify schema/type/metric/unit, categories and `values`/`recordCounts`/`studentCounts` lengths, denominator non-negativity and fixed score bands; unsupported cases require `AI_CHART_UNSUPPORTED`.
- Focused fresh `stu_ai_test_chartintentmatrix20261214`: **1/1**. Full fresh `stu_ai_test_chartintentfull20261214`, `mvn '-Dtest=ScopedQueryMySqlTest' test`: **59 total / 57 passed / 2 skipped / 0 failures / 0 errors**. The exact skips are the dedicated MySQL and Redis outage opt-ins. MySQL 9.6/33476, dedicated Redis/16596, Flyway V1–V14. Both schemas dropped; task services stopped; ports released; shared 3306/6379 and occupied 33475/16595 were untouched.
- This exhausts the service-level combination validator, not the HTTP endpoint, planner/provider, history/session/time/error cross-products, or browser UI for all 180 cases. Existing HTTP representative cases and synthetic browser error slices remain separate evidence.

## 2026-12-14 QA-22 ADMIN grade import inline rejection and retry

- Ego-browser 2.2.1 rendered the actual RoleWorkspace at 1348×663 with a synthetic ADMIN session and the POI XLSX fixture. The loopback stub returned 400 `GRADE_IMPORT_INVALID_ROW` for row 2; the rendered `role=alert` contained the error text, the selected file and enabled retry remained, and the grade row snapshot was unchanged. Retrying the same file with the stub's success response displayed one created row.
- Browser screenshots were visually reviewed. UI/API were synthetic; this does not establish database non-mutation or real workbook-parser rejection. Existing isolated `Stage4AccountSecurityMySqlTest#gradeImportScopeFailureRollsBackEveryRow` remains separate real HTTP/DB rejection evidence.
- `node --test frontend/test/import-error-feedback.test.js`: **1/1**; final full `node --test test/*.test.js`: **58/58**. `npm run build` succeeded with the existing AssistantChart 541.09 kB advisory. QA browser script/stub syntax and `git diff --check` passed with only existing CRLF normalization notices.

## 2026-12-14 AI-WRITE execute same-request HTTP replay

- Extended `ScopedQueryMySqlTest#teacherGradeDraftUsesPasswordBoundConfirmationAndIdempotentExecution`: the first real MockMvc execute response is intentionally discarded, then the exact same token and request ID are posted again. The retry receives the stored successful result; the grade remains exactly one row and summary/ranking row counts are unchanged from immediately after the first execution. This models a lost client response at the HTTP contract level; it does not cut the TCP connection after commit.
- Focused fresh-schema test **1/1** on `stu_ai_test_response_retry_final_20261214`; subsequent fresh complete `ScopedQueryMySqlTest` **58 total / 56 passed / 2 skipped / 0 failures / 0 errors** on `stu_ai_test_response_retry_suite_20261214`. The two skips are the existing opt-in dedicated-MySQL and dedicated-Redis outage tests. MySQL 9.6/33473 and task-owned Redis/16593, Flyway V1–V14. Exact three schemas created during this run were dropped; both services stopped; ports verified closed; shared MySQL/Redis 3306/6379 untouched.
- Frontend `node --test test/assistant-write-draft.test.js`: **15/15**; full frontend `node --test test/*.test.js`: **57/57**; `npm run build` succeeded with the existing AssistantChart 541.09 kB advisory. Java 23 `mvn -DskipTests test-compile` succeeded. `git diff --check` passed with existing CRLF normalization warnings.
- Test UI now retries only uncertain network/5xx outcomes with the original in-memory confirmation token and requestId; explicit HTTP 4xx is not replayed. Token is not persisted, account temporary password is cleared after each attempt and must be re-entered for retry. Real browser transport loss, TCP post-commit disconnect, and ACCOUNT_CREATE response-loss branches remain open. MockMvc printing is disabled for this class so failure diagnostics do not serialize the synthetic Authorization header. The current `ScopedQueryMySqlTest` report has no bearer trace; another concurrently updated integration report was not read or changed.
- Follow-up accessibility review found the uncertain-result retry modal still displayed the current-password input after clearing its value. The UI now hides that field in retry state, announces that the password was cleared, focuses the original-request retry button (or the required temporary-password field for account creation), and the retry action control has a stable focus target. `assistant-write-draft.test.js` focused **16/16**, full frontend suite **59/59**, `npm run build` succeeded with the existing 541.09 kB chunk advisory, and `git diff --check` had no whitespace errors. No browser was used for this follow-up, no Java tests were rerun, and the AI teacher delayed-loading QA-22 row remains open.

## 2026-12-13 final Stage1 Stage3/Stage4 fresh regression

- Final-source Stage3 command `mvn '-Dtest=GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest' test`: **65/65**, 0 failures/errors/skips, on fresh schema `stu_stage3_test_finalstage1r220261213`; class counts are `GradeConsistencyMySqlTest` **45/45** and `TeachingCatalogAdminMySqlTest` **20/20**.
- Final-source Stage4 command `mvn '-Dtest=Stage4AccountSecurityMySqlTest,Stage4AccountLifecycleMySqlTest,Stage4StudentAdminMaintenanceMySqlTest,AuthCaptchaLoginMySqlTest' test`: **102 total / 99 passed / 3 skipped / 0 failures / 0 errors**, on separate fresh schema `stu_stage4_test_finalstage1r2_20261213`. This rerun includes the additional student-delete census failure rollback assertions. Surefire names the skips as MySQL bearer outage, five-minute sensitive-password lock expiry, and CAPTCHA Redis outage; each has separate opt-in acceptance evidence.
- These are sequential Stage3 and Stage4 runs, using Java 23.0.1/Maven 3.9.13, MySQL 9.6/33460 and isolated task-owned Redis/16560 data dir `target/stage1-counselor-batch-20261213/redis-data`. Their arithmetic total is 167/164/3, not one Maven invocation. Both exact schemas were dropped and dedicated services stopped; shared 3306/6379 remained untouched.
- This final regression covers the selected Stage1 database suites after the current edits. The non-DB full Maven suite and frontend tests/build were not rerun here; the full Stage1 route matrix remains open.

## 2026-12-13 Stage1 COUNSELOR authorized-class grade-batch denial

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: after existing directory and analytics assertions, a COUNSELOR with assigned classes submits a valid `POST /api/v1/grades/batch` row for a new synthetic student in an assigned class. The actual response is 403 `SCOPE_DENIED`; grade, summary and ranking counts plus the target fact stay unchanged, and one matching `GRADE_BATCH_CREATE` failure audit is recorded.
- Full fresh Stage3 `GradeConsistencyMySqlTest`: **41/41**, 0 failures/errors/skips; Java 23.0.1/Maven 3.9.13, MySQL 9.6 on `127.0.0.1:33460`, schema `stu_stage3_test_counselorb20161213`, dedicated Redis `127.0.0.1:16560`, Flyway V1–V14. The first server startup failed before the context loaded because the new MySQL datadir needed `log_bin_trust_function_creators=1`; the schema was recreated empty after setting that variable. The first fixture reused an existing grade and correctly received 409 `DUPLICATE_GRADE`; the final fixture uses a new synthetic profile and passed in the complete-class run.
- This closes one COUNSELOR grade-batch denial cell only. Other route-role/filter/error/time/concurrency combinations remain open. The exact schema and this run's MySQL/Redis are cleaned after recording the result; shared ports 3306/6379 were not used.
- Isolation correction: that first 41/41 run's Redis default directory was the workspace and its startup log reported loading disk state, so that run is not counted as compliant dedicated-Redis evidence. The later full 42/42 rerun documented below re-executed this COUNSELOR case with Redis isolated under the task-owned data directory; it is the authoritative pass. The first Redis was stopped with `shutdown nosave`, and its loaded data was not inspected.

## 2026-12-13 Stage1 single-grade ranking projection failure rollback

- Added `GradeConsistencyMySqlTest#rankingFailureRollsBackAdminSingleGradeCreateOverHttp`: after creating a baseline grade and derived projections, a disposable `class_term_ranking` INSERT trigger forces a real ADMIN `/grades` POST to return 500 `INTERNAL_ERROR`. Once the trigger is removed, the complete summary/ranking snapshots and grade fact count match their pre-request values, the target grade is absent, no new `GRADE_CREATE` SUCCESS exists, and one `OPERATION_FAILED` FAILURE audit is retained.
- Full fresh Stage3 `GradeConsistencyMySqlTest`: **42/42**, 0 failures/errors/skips, Java 23.0.1/Maven 3.9.13, MySQL 9.6 on `127.0.0.1:33460`, schema `stu_stage3_test_rankrollback20261213`, task-owned Redis 16560 with its data directory under `target/stage1-counselor-batch-20261213/redis-data`, Flyway V1–V14. An initial test draft ordered projection snapshots by a nonexistent `id` column and failed before the HTTP request; it was corrected to use current projection business keys and then passed in the full class.
- This closes the single-grade ranking-write failure sample only. Other derived-write failure points and batch/import exception variants remain open. Exact schema and task-owned service cleanup performed after this run; shared 3306/6379 untouched.

## 2026-12-13 Stage1 rebuild ranking projection failure rollback

- Added `GradeConsistencyMySqlTest#derivedDataRebuildRankingFailureRollsBackExistingProjectionsOverHttp`: prepare a real grade and full summary/ranking snapshots, set census to synthetic 99, then fail `class_term_ranking` INSERT during ADMIN rebuild. The real endpoint returns 500 `INTERNAL_ERROR`; both projection snapshots and census 99 are restored, no rebuild SUCCESS audit is written, and one `OPERATION_FAILED` FAILURE audit remains.
- Fresh full Stage3 `GradeConsistencyMySqlTest`: **45/45**, 0 failures/errors/skips on `stu_stage3_test_rebuildrankfail20261213`, MySQL 9.6/33460 and task-owned Redis 16560 isolated data dir, Flyway V1–V14. The subsequent final Stage3+catalog run passed **65/65** on `stu_stage3_test_finalstage1r220261213`.
- This closes rebuild ranking INSERT rollback only. Rebuild census-update failure, other malformed input states and concurrent rebuild remain open.

## 2026-12-13 Stage1 rebuild census failure rollback

- Added `GradeConsistencyMySqlTest#derivedDataRebuildCensusFailureRollsBackExistingProjectionsOverHttp`: after establishing grade facts and derived snapshots, set census to 99 and inject an `academic_class` UPDATE failure during actual ADMIN rebuild. HTTP returns 500 `INTERNAL_ERROR`; summary/ranking snapshots and census 99 are unchanged, no rebuild SUCCESS audit is written, and one `OPERATION_FAILED` FAILURE audit is retained.
- Fresh full Stage3 `GradeConsistencyMySqlTest`: **46/46**, 0 failures/errors/skips, on `stu_stage3_test_rebuildcensusfail20261213`, MySQL 9.6/33460, task-owned Redis/16560 isolated data dir, Flyway V1–V14. Exact schema dropped and dedicated services stopped; shared 3306/6379 untouched.
- Rebuild summary, ranking and census write failures now each have a real HTTP/DB rollback sample; malformed source projections and concurrent rebuild remain open.

## 2026-12-13 Stage1 grade-batch ranking projection failure rollback

- Added `GradeConsistencyMySqlTest#rankingFailureRollsBackAdminGradeBatchOverHttp`: with an existing baseline grade/projection snapshot, an ADMIN submits two distinct valid rows while a disposable ranking INSERT trigger forces failure. The real endpoint returns 500 `INTERNAL_ERROR`; neither target fact exists afterward, grade count and all summary/ranking snapshot fields match the baseline, no batch SUCCESS audit is written, and a `GRADE_BATCH_CREATE`/`OPERATION_FAILED` FAILURE audit is retained.
- Fresh Stage3 full `GradeConsistencyMySqlTest`: **43/43**, 0 failures/errors/skips on MySQL 9.6/33460, `stu_stage3_test_batchrankfail20261213`, task-owned Redis 16560 with isolated data directory `target/stage1-counselor-batch-20261213/redis-data`, Flyway V1–V14. This same full-class run also reran the COUNSELOR batch denial and single-grade ranking rollback tests. Exact schema and task-owned services were removed/stopped; shared 3306/6379 remained running and untouched.
- This covers one two-row batch ranking-failure point; summary, census, audit-persistence and import failure permutations remain open.

## 2026-12-13 Stage1 grade update/delete ranking projection failure rollback

- Added `GradeConsistencyMySqlTest#rankingFailureRollsBackAdminGradeUpdateAndDeleteOverHttp`. With two same-class baseline grades so ranking is recreated after deletion, actual ADMIN PATCH and DELETE each encounter a disposable ranking INSERT failure and return 500 `INTERNAL_ERROR`. PATCH retains the old score/version; DELETE retains the original grade; both retain the original full summary/ranking snapshots and grade count, create no SUCCESS audit, and each records `OPERATION_FAILED` FAILURE audit.
- Fresh Stage3 full `GradeConsistencyMySqlTest`: **44/44**, 0 failures/errors/skips on `stu_stage3_test_rankmutationfail20261213`, MySQL 9.6/33460, task-owned Redis 16560 with isolated data dir, Flyway V1–V14. The first deletion fixture had no remaining rank row and therefore did not execute an INSERT; adding the second baseline student made the failure point observable, and the full rerun passed.
- This closes ranking INSERT failure samples for grade create, batch create, update and delete. Other projection failure points and ownership/ranking concurrency remain open.

## 2026-12-13 Stage1 COUNSELOR/STUDENT grade update/delete denial

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: COUNSELOR and STUDENT each attempt PATCH and DELETE against an existing synthetic grade. All four actual HTTP requests return 403 `SCOPE_DENIED`; each actor/action has one matching failure audit, and full grade facts, term summaries and rankings are byte-for-field unchanged in database snapshots.
- Final fresh Stage3 `GradeConsistencyMySqlTest`: **44/44**, 0 failures/errors/skips, on `stu_stage3_test_finalauthgradewrites20261213`, MySQL 9.6/33460, task-owned Redis/16560 isolated data directory, Flyway V1–V14. Exact schema and task-owned services were removed/stopped; shared 3306/6379 untouched.
- This closes two read-only-role mutation route samples; teacher update/delete scope intersections and remaining invalid-version/error/concurrency combinations remain open.

## 2026-12-13 Stage1 COUNSELOR/STUDENT grade import denial

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: COUNSELOR and STUDENT each request the grade import template and submit a multipart import. All four actual HTTP requests return 403; the test verifies grade, term summary, ranking, census and total audit counts do not change. COUNSELOR responses retain the existing `FORBIDDEN` code.
- Fresh Stage3 full `GradeConsistencyMySqlTest`: **46/46**, 0 failures/errors/skips, on `stu_stage3_test_importdenialsideeffects20261213`, MySQL 9.6/33460, task-owned Redis/16560 isolated data dir, Flyway V1–V14. Exact schema dropped and dedicated services stopped; shared 3306/6379 untouched.
- Other import parameter/content combinations and dependency failure states remain open.

## 2026-12-13 Stage1 STUDENT grade-batch denial

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: STUDENT posts one syntactically valid, nonduplicate grade row to `/grades/batch`; HTTP returns 403 `SCOPE_DENIED`. Grade, term-summary, ranking, class-census and target-fact snapshots remain unchanged; a matching `GRADE_BATCH_CREATE` FAILURE audit is added for that student actor.
- Fresh full Stage3 `GradeConsistencyMySqlTest`: **46/46**, 0 failures/errors/skips on `stu_stage3_test_studentbatchdenial20261213`, MySQL 9.6/33460, task-owned Redis/16560 isolated data dir, Flyway V1–V14. Exact schema dropped and dedicated services stopped; shared 3306/6379 untouched.
- Counselor and student valid-batch denials now both have direct side-effect assertions; other role/range/error/concurrency combinations remain open.

## 2026-12-14 Stage1 TEACHER grade update/delete scope denial

- Strengthened `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: a TEACHER attempts PATCH of a grade outside its course grant and DELETE of the same out-of-scope fact. Both actual HTTP calls return 403 `SCOPE_DENIED`; complete grade facts, summary, ranking and class-census snapshots remain unchanged, and each actor/action receives a matching failure audit.
- Fresh full Stage3 `GradeConsistencyMySqlTest`: **46/46**, 0 failures/errors/skips on `stu_stage3_test_teachermaintdenial20261214`, MySQL 9.6/33460, task-owned Redis/16560 isolated data dir, Flyway V1–V14. Exact schema dropped and services stopped; shared 3306/6379 untouched.
- This closes teacher course-scope denial for existing grade PATCH/DELETE in this fixture. Other class/owner migration and concurrent authorization changes remain open.

## 2026-12-14 Stage1 TEACHER in-scope grade ownership migration

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: within its granted class/course intersection, a TEACHER PATCH moves an existing fact from student A/term A to student B/a newly created term. HTTP succeeds with incremented version. Assertions cover updated fact ownership/term/score, old and new term summaries, both students' ALL summaries, old/new class-term ranking rows and unchanged class census; actor receives one matching success audit. A later attempted move outside the teacher's class remains denied.
- Fresh full Stage3 `GradeConsistencyMySqlTest`: **46/46**, 0 failures/errors/skips on `stu_stage3_test_teachermigratefinal20261214`, MySQL 9.6/33460, isolated task-owned Redis/16560, Flyway V1–V14. Exact schema dropped and dedicated services stopped; shared ports untouched.
- This closes one positive teacher old/new ownership migration. Other class/term/course migration combinations and concurrency remain open.

## 2026-12-14 Stage1 TEACHER destination-course scope denial

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: from an existing grade whose source student/course is authorized, TEACHER attempts PATCH to an ungranted `courseId`. HTTP returns 403 `SCOPE_DENIED`; complete grade facts, term/ALL summaries, rankings and census remain unchanged, with one actor-scoped `GRADE_UPDATE` failure audit.
- Final fresh Stage3 suites `GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest`: **67/67**, 0 failures/errors/skips on `stu_stage3_test_finald20261214`; the run also contains the positive authorized student/term migration case. MySQL 9.6/33460, task-owned Redis 16560, Flyway V1–V14; exact schema/service cleanup completed, shared services untouched.
- Teacher update source/destination class/course combinations not listed here remain open.

## 2026-12-13 Stage1 student-delete census failure rollback

- Extended `Stage4StudentAdminMaintenanceMySqlTest#censusFailureRollsBackAdminStudentTransferOverHttp` to inject `academic_class` census UPDATE failure during actual ADMIN DELETE of a synthetic unbound, ungraded profile. HTTP returns 500 `INTERNAL_ERROR`; the complete profile snapshot and class headcount remain unchanged, no `STUDENT_DELETE` SUCCESS audit is added, and one matching `OPERATION_FAILED` FAILURE audit is retained.
- Full Stage4 regression after this assertion: **102 total / 99 passed / 3 opt-in skipped / 0 failures / 0 errors**. The `Stage4StudentAdminMaintenanceMySqlTest` class itself passed **10/10**. Fresh schema `stu_stage4_test_finalstage1r2_20261213`, MySQL 9.6/33460, task-owned Redis/16560 isolated data directory, Flyway V1–V14. Exact schema dropped and task services stopped; shared ports untouched.
- This closes one delete census-failure rollback sample. Other AOP delete/derived fault points and concurrent profile deletion remain open.

## 2026-12-13 Stage1 course-scope set replacement versus role change

- Added `Stage4AccountSecurityMySqlTest#concurrentCourseScopeReplacementAndTeacherToCounselorChangeSerializeWithoutTeacherGrantLeak`: two barrier-synchronized ADMIN HTTP requests replace a TEACHER's course scope with a two-course set while changing that account to COUNSELOR. The test accepts only the legal serial outcomes (replacement succeeds before role change clears it, or role change wins and replacement returns 400 `INVALID_SCOPE`). The final account is COUNSELOR with no teacher-course or staff-class grants; each route has one result audit.
- Fresh full Stage4 `Stage4AccountSecurityMySqlTest`: **57 total / 55 passed / 2 skipped / 0 failures / 0 errors** on `stu_stage4_test_scopereplacerace20261213`, MySQL 9.6/33460, dedicated Redis 16560 with task-owned data directory, Flyway V1–V14. Surefire XML confirms the new race ran. Two skipped methods remain opt-in outage/long-timer cases with separate evidence. Exact schema dropped and services stopped; shared 3306/6379 untouched.
- This closes one course-scope replacement/role-change interleaving; class-scope replacement, grant revoke, target deletion and larger fan-in races remain open.

## 2026-12-13 Stage1 local administrator recovery

- Added `StudentSystemApplicationTest#adminRecoveryProfileGuardAcceptsOnlyLocalActiveOrDefaultProfile`: the guard accepts active/default `local` and rejects `test`/`prod`; focused **1/1**.
- Added `Stage4AccountSecurityMySqlTest#localAdminRecoveryEnforcesSingleActiveAdminAndInvalidatesOldCredentials`: zero or multiple active administrators are refused; invalid policy and password reuse preserve hash/authVersion; successful service recovery changes hash, increments authVersion, sets `must_change_password`, and makes the old bearer receive 401. Audit success/failure targets the recovered account and contains no recovery password.
- Fresh full `Stage4AccountSecurityMySqlTest`: **59 total / 57 passed / 2 skipped / 0 failures / 0 errors**. Surefire confirms the recovery case ran; skips remain MySQL outage and five-minute lock-expiry opt-ins with independent evidence. Dedicated schema `stu_stage4_test_adminrecovery20261213` and task-owned MySQL/Redis were cleaned; shared 3306/6379 untouched.
- Recovery is a local-only password setter, not a remote password-guessing endpoint; request rate limiting is N/A. QA-22 browser evidence is N/A because no workspace page exists. Missing/invalid recovery environment input subprocess cases remain open.

## 2026-12-13 local recovery command process-boundary acceptance

- `recoverAdminCommandRefusesNonLocalProfileWithoutChangingAccountOrAudit` calls the actual application entrypoint with the test profile and confirms local-only refusal before selecting/recovering an account. Account security snapshot/password hash and recovery audit count remain unchanged; focused method passed as part of the suite below.
- `recoverAdminCommandResetsCredentialThroughLocalChildProcess` launches a separate Java process using `recover-admin`, `local` profile and a child-only `ADMIN_RECOVERY_PASSWORD`. The child exits 0; parent DB checks show password hash changed, authVersion incremented, forced change enabled, one target-scoped recovery audit with null actor/no password, and the pre-recovery bearer receives 401. Output is discarded; password is not a process argument.
- Full fresh `Stage4AccountSecurityMySqlTest`: **61 total / 59 passed / 2 skipped / 0 failures / 0 errors**, schema `stu_stage4_test_recoverychild20261213`, task-owned MySQL/Redis 33460/16560. Surefire verifies execution; the two skips are existing MySQL-outage and five-minute-lock opt-ins. Exact schema and dedicated services cleaned; shared 3306/6379 untouched.
- The first full-class run before port stabilization had the restart-revocation test's second JVM fail health startup while reusing the same recently released port. It was changed to allocate a new free port per JVM, the focused restart test passed **1/1**, and the next complete 61-test class passed. No credential material was emitted.

## 2026-12-14 recover-admin child environment failure cases

- Added `Stage4AccountSecurityMySqlTest#recoverAdminCommandRejectsMissingAndInvalidEnvironmentPasswordWithoutCredentialMutation`. The actual local-profile child command is launched once without `ADMIN_RECOVERY_PASSWORD` and once with a noncompliant value; both exit nonzero. Missing input produces no recovery audit; invalid input creates only an `INVALID_PASSWORD` target audit. Both preserve the administrator password hash/authVersion/must-change flag. The candidate secret exists only in the child environment and is never put in command arguments or output.
- Fresh full Stage4 `Stage4AccountSecurityMySqlTest`: **62 total / 60 passed / 2 skipped / 0 failures / 0 errors** on `stu_stage4_test_recoveryenv20261214`, MySQL 9.6/33460 and isolated Redis/16560. Surefire confirms missing/invalid paths, prior successful recovery child, non-local refusal, and restart revocation ran. Exact schema dropped; task-owned services stopped; shared services untouched.
- Local recovery environment input tests close the requested input/audit/cursor/state matrix. Power interruption/forced termination simulation was not added because it is outside the documented local recovery command contract.

## 2026-12-14 non-admin account workbook route denial

- Strengthened `Stage4AccountSecurityMySqlTest#accountImportRouteIsAdministratorOnly`: TEACHER, COUNSELOR and STUDENT each attempt template GET, export GET, and multipart import POST using a valid synthetic account row plus temporary password. All are denied; no target identity is created, account/student/grant counts stay unchanged, the teacher account security snapshot stays unchanged, and no import/export SUCCESS audit appears.
- Fresh full `Stage4AccountSecurityMySqlTest`: **62 total / 60 passed / 2 skipped / 0 failures / 0 errors** on `stu_stage4_test_adminimportdenial20261214`, MySQL 9.6/33460, isolated Redis 16560 task data directory, Flyway V1–V14. Surefire confirms the route case, local recover-admin child tests, and other new security cases ran. Exact schema dropped; task services stopped; shared DB/cache untouched.
- Two skipped cases remain independent opt-in MySQL outage and five-minute lock-expiry tests with separate evidence.

## 2026-12-13 Stage1 class-scope set replacement versus role change

- Added `Stage4AccountSecurityMySqlTest#concurrentClassScopeReplacementAndTeacherToCounselorChangeLeaveOnlyValidCounselorGrants`: synchronized ADMIN HTTP replacement of a two-class set races TEACHER→COUNSELOR. Both calls succeed; only valid serial outcomes are accepted, leaving either 0 class grants if the role update clears the earlier set or 2 grants if replacement runs after the role update. The final COUNSELOR has no teacher-course grants, no duplicate/orphan class links, and paired SUCCESS audits.
- Fresh full Stage4 `Stage4AccountSecurityMySqlTest`: **58 total / 56 passed / 2 skipped / 0 failures / 0 errors** on `stu_stage4_test_classreplacerace20261213`, MySQL 9.6/33460 and task-owned Redis 16560 with isolated data dir, Flyway V1–V14. Surefire confirms both newly added class/course replacement races executed in this run. Exact schema dropped; task-owned services stopped; shared ports untouched.
- This closes one class-scope replacement/role-change interleaving. Other role transitions, grant revocation, target deletion and multi-admin replacements remain open.

## 2026-12-13 Stage1 class deletion versus counselor scope replacement

- Added `TeachingCatalogAdminMySqlTest#concurrentClassDeleteAndCounselorScopeReplacementSerializeWithoutOrphanGrant`: synchronized ADMIN HTTP requests race deletion of an otherwise unreferenced class against replacing a COUNSELOR's class set to include it. The only accepted outcomes are replacement success followed by delete 409 `CLASS_IN_USE`, or delete success followed by replacement 400 `SCOPE_TARGET_NOT_FOUND`. The final checks cover class existence, counselor grant reference count, absence of orphan class grants and both route audit results.
- Fresh full Stage3 `TeachingCatalogAdminMySqlTest`: **20/20**, 0 failures/errors/skips on `stu_stage3_test_classdeletegrant20261213`, MySQL 9.6/33460, task-owned Redis/16560 with isolated data dir, Flyway V1–V14. Surefire XML confirms the race method ran. Exact schema dropped and dedicated services stopped; shared ports untouched.
- This closes one class-delete/scope-replacement interleaving. Other class/student references, multi-admin target changes and remaining scope operations stay open.

## Stage 2 completion-gate regression set (2026-12-12)

- Final `mvn test` on task-owned Redis port 16379: **386 total / 185 passed / 201 skipped / 0 failures / 0 errors**. Skipped cases are guarded DB suites because Stage3/Stage4/AI schema variables were not set in this broad non-database run, plus their explicit opt-in disruptive/long tests. The full AI group was separately rerun fresh at **65/63/2 opt-in outage skips**, and both AI outage opt-ins passed separately 1/1 each.
- Frontend `node --test test/*.test.js`: **45/45**; `npm run build` succeeded with the existing AssistantChart 541.09 kB chunk advisory; `git diff --check` and `node --check frontend/qa/stage2-provider-stub.mjs` passed. Task Redis stopped and 16379 closed; no task-owned listeners remain on its test ports.

## ADM-02 invalid account status on admin update route (2026-12-12)

- Added `Stage4AccountLifecycleMySqlTest#adminStatusChangeRejectsUnknownStatusWithoutMutation`. ADMIN PUT `/api/v1/admin/accounts/{id}/status` with `PAUSED` returns 400 `INVALID_STATUS`; account status/role/authVersion/delete/forced-change snapshot and staff class/course grants are unchanged, with one matching `ACCOUNT_STATUS_CHANGE` FAILURE audit.
- Fresh Stage4 complete `Stage4AccountLifecycleMySqlTest`: **21/21**, 0 failures/errors/skips, on `stu_stage4_test_statusinvalid20261212`, MySQL 9.6/33399 and dedicated Redis/16489, Flyway V1–V14. Schema dropped and task services stopped; ports closed; shared services untouched.
- Closes invalid status value on the ADMIN status mutation route only; valid transition, last-admin and concurrency cases are tracked separately.

## SYS-01 grade-list malformed term filter across roles (2026-12-12)

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: ADMIN, TEACHER, COUNSELOR and STUDENT each request `/grades?termId=not-a-long`; every response is 400 `VALIDATION_ERROR`. Snapshot assertions verify grade, term-summary, ranking and audit counts stay unchanged.
- Fresh Stage3 full `GradeConsistencyMySqlTest`: **36/36**, 0 failures/errors/skips, on `stu_stage3_test_gradeinvalidtermroles20261212`, MySQL 9.6/33395 and dedicated Redis/16485, Flyway V1–V14. Exact schema dropped and task services stopped; ports closed, shared services untouched.
- Closes only the malformed term type sample across these four roles; other parameter combinations remain open.

## ADM-13 stale grade update and delete over HTTP (2026-12-12)

- Expanded `GradeConsistencyMySqlTest#httpGradeMutationRejectsStaleVersionAndBatchReportsFailingRow`: ADMIN PATCH and DELETE with stale version each return 409 `VERSION_CONFLICT`. Grade version/score and grade, summary and ranking counts remain unchanged; each route emits its own matching FAILURE audit.
- Fresh Stage3 full `GradeConsistencyMySqlTest`: **36/36**, 0 failures/errors/skips, on `stu_stage3_test_stalegradedelete20261212`, MySQL 9.6/33391, dedicated Redis/16481, Flyway V1–V14. Exact schema dropped and task processes stopped; ports closed, shared services untouched.
- Closes stale-version HTTP samples for ADMIN update/delete only; role/scope, malformed-version and concurrency permutations remain open.

## SYS-01 missing student grade-detail target (2026-12-12)

- `GradeConsistencyMySqlTest#adminStudentGradeDetailReturnsNotFoundForMissingProfileWithoutMutation` first reproduced HTTP 500 for ADMIN on a syntactically valid but nonexistent student ID. This violated the API error contract (missing resource → 404 `NOT_FOUND`). `GradeQueryService.summary` now maps the missing row from its `FOR UPDATE` lookup to 404 for ADMIN and 403 `SCOPE_DENIED` for TEACHER/COUNSELOR, keeping non-admin responses indistinguishable for unknown and out-of-scope targets.
- The actual HTTP test asserts ADMIN 404 and TEACHER/COUNSELOR 403; grade, summary, ranking and audit counts stay unchanged. Focused fresh-schema test passed **1/1**; full Stage3 `GradeConsistencyMySqlTest` passed **36/36**, 0 failures/errors/skips, on `stu_stage3_test_adminmissingdetail20261212`, MySQL 9.6/33390, isolated Redis/16480, Flyway V1–V14.
- Schema dropped; task-owned services stopped and ports closed; shared 3306/6379 untouched. Impact: corrects the documented not-found response while preserving target-existence privacy for scoped staff. Other role/detail/error combinations remain open.
- Privacy regression now compares the missing ID with a real synthetic student in an unassigned third class: COUNSELOR gets the same 403 `SCOPE_DENIED` response and identical message for both, while the same student-detail route for a valid assigned-class student remains 200 (empty detail). Full Stage3 class after these assertions: **36/36** on the same fresh schema.

## SYS-01 STUDENT self-grade term filter (2026-12-12)

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: STUDENT `/me/grades` with the existing term returns the two own rows; a well-formed nonexistent term returns an empty page. Both responses contain only the linked student's records, and grade/audit counts remain unchanged.
- Fresh Stage3 full `GradeConsistencyMySqlTest`: **35/35**, 0 failures/errors/skips, on `stu_stage3_test_studentselfterm20261212`, MySQL 9.6/33388 and isolated Redis/16478, Flyway V1–V14. Schema dropped; task services stopped and ports closed; shared services untouched.
- Closes STUDENT self-grade existing/unknown term parameter samples; binding lifecycle and other parameter cross-products remain open.

## SYS-01 counselor grade-list combined class/course filters (2026-12-12)

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: a COUNSELOR requests `/grades` filtered to an assigned class and a specific course. HTTP returns exactly the one matching grade row (the expected student/course/score); grade and audit counts remain unchanged by the read.
- Fresh Stage3 full `GradeConsistencyMySqlTest`: **35/35**, 0 failures/errors/skips, on `stu_stage3_test_counselorgradefilter20261212`, MySQL 9.6/33383, dedicated Redis/16473, Flyway V1–V14. Schema dropped and task processes stopped; ports closed, shared services untouched.
- Closes one counselor class∩course list-filter sample. Other keyword/range/term combinations and roles remain open.
- Extended the same route fixture with COUNSELOR class + course + `scoreMin=85` + student keyword. The real response is exactly the expected student/course/90-score row; audit count remains unchanged. The final fresh Stage3 full class rerun was **35/35** on `stu_stage3_test_counselorcombinedfilters20261212`, MySQL 9.6/33384 and dedicated Redis/16474; schema/processes cleaned and ports closed.

## SYS-01 COUNSELOR grade-detail term/course filters (2026-12-12)

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: a COUNSELOR requests an assigned student's detail with explicit `termId` and `courseId`. HTTP returns exactly the matching course record and one summary with `recordCount=1` and average 70; grade, summary, ranking and audit counts remain unchanged.
- Fresh Stage3 full `GradeConsistencyMySqlTest`: **35/35**, 0 failures/errors/skips, on `stu_stage3_test_counselordetailfilter20261212`, MySQL 9.6/33387, dedicated Redis/16477, Flyway V1–V14. Schema dropped and services stopped; ports closed, shared services untouched.
- Closes one counselor assigned-student detail filter combination. Other filter permutations, authorization changes and dependency failures remain open.

## SYS-01 TEACHER grade-detail authorized term/course filters (2026-12-12)

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: TEACHER detail request for an authorized-class student with explicit authorized `termId` and `courseId` returns the matching score and one-record summary. An explicit unauthorized course still returns empty records/summaries. Reads leave grade, summary, ranking and audit counts unchanged.
- Fresh Stage3 complete `GradeConsistencyMySqlTest`: **36/36**, 0 failures/errors/skips, on `stu_stage3_test_teacherdetailfilter20261212`, MySQL 9.6/33396, dedicated Redis/16486, Flyway V1–V14. Schema dropped, task services stopped and ports closed; shared services untouched.
- Closes one TEACHER detail class∩course×term filter sample; other class/course/term combinations and authorization-change races remain open.

## SYS-01 teacher grade-list intersection and combined filters (2026-12-12)

- Extended `GradeConsistencyMySqlTest#teacherHttpListOnlyIncludesGrantedCourseAndPageTotalIsScoped`: authorized class + authorized course + `scoreMin=85` + student keyword returns exactly the matching 90-score row. An explicit same-class but unauthorized-course filter returns an empty page. Both reads leave grade and audit counts unchanged.
- Fresh Stage3 complete `GradeConsistencyMySqlTest`: **35/35**, 0 failures/errors/skips, on `stu_stage3_test_teachercombinedfilters20261212`, MySQL 9.6/33386 and dedicated Redis/16476, Flyway V1–V14. Exact schema dropped and task services stopped; ports closed; shared services untouched.
- Closes one teacher permission-intersection × filter combination and one explicit unauthorized-course filter sample. Other term/score/keyword permutations and wider role cross-products remain open.

## SYS-01 ADMIN ranking for an unknown term (2026-12-12)

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: ADMIN requests the single-term class ranking with a well-formed but nonexistent `termId`. Actual HTTP returns 200 with an empty list, matching the documented rule that nonexistent terms produce no ranking rows.
- Focused method **1/1**; complete fresh Stage3 `GradeConsistencyMySqlTest` **35/35**, 0 failures/errors/skips, on `stu_stage3_test_adminunknownterm20261212`, MySQL 9.6/33381, dedicated Redis/16471, Flyway V1–V14. Exact schema dropped and services stopped; ports closed, shared 3306/6379 untouched.
- Closes only ADMIN × existing class × unknown term for single-term ranking. Remaining role/ID/parameter/exception combinations stay open.

## SYS-01 ADMIN ranking malformed term parameter (2026-12-12)

- Extended the same Stage3 HTTP fixture with ADMIN request `/classes/{classId}/rankings?termId=not-a-long`. It returns 400 `VALIDATION_ERROR`; grade, summary, ranking and audit counts remain unchanged.
- Fresh Stage3 full `GradeConsistencyMySqlTest`: **35/35**, 0 failures/errors/skips, on `stu_stage3_test_adminmalformedrank20261212`, MySQL 9.6/33382 and dedicated Redis/16472, Flyway V1–V14. Schema dropped and task services stopped; ports closed, shared services untouched.
- Closes only ADMIN malformed term syntax for the single-term ranking route; other route/role parameter cross-products remain open.

## ADM-01 invalid account role on manual creation (2026-12-12)

- Added `Stage4AccountLifecycleMySqlTest#adminAccountCreationRejectsUnknownRoleWithoutCreatingIdentity`. An ADMIN POST to `/api/v1/admin/accounts` with an unsupported role returns 400 `INVALID_ROLE`; account rows, `iam_login_identifier` rows and the proposed identifiers remain absent, with one `DOMAIN_CREATE` FAILURE audit carrying `INVALID_ROLE`.
- Fresh Stage4 complete `Stage4AccountLifecycleMySqlTest`: **18/18**, 0 failures/errors/skips, on `stu_stage4_test_invalidrole20261212`, MySQL 9.6/33379 and dedicated Redis/16469, Flyway V1–V14. Exact schema dropped, task services stopped and ports closed; shared services untouched.
- Closes one manual account-create validation cell; remaining account fields, error combinations and broader concurrency matrix remain open.

## ADM-01 invalid contacts on manual account creation (2026-12-12)

- Added `Stage4AccountLifecycleMySqlTest#adminAccountCreationRejectsMalformedEmailAndPhoneWithoutMutation`. Real ADMIN POST `/api/v1/admin/accounts` with a malformed email or phone returns 400 `INVALID_EMAIL` or `INVALID_PHONE`; no account or login-identifier rows/values are created, and matching `DOMAIN_CREATE` FAILURE audits are written.
- Fresh Stage4 complete `Stage4AccountLifecycleMySqlTest`: **23/23**, 0 failures/errors/skips, on `stu_stage4_test_accountcreatecontact20261212`, MySQL 9.6/33402 and dedicated Redis/16492, Flyway V1–V14. Schema dropped and services stopped; ports closed, shared services untouched.
- Closes two manual account-create contact-format cells; remaining payload fields and boundary combinations remain open.

## ADM-01 empty profile PATCH and invalid real name (2026-12-12)

- Added `Stage4AccountLifecycleMySqlTest#adminAccountProfilePatchRejectsEmptyBodyAndBlankNameWithoutMutation`. An empty profile PATCH returns 400 `VALIDATION_ERROR`; whitespace-only `realName` returns 400 `INVALID_REAL_NAME`. Account/security profile values and login identifiers remain unchanged, and both failures have matching `ACCOUNT_PROFILE_UPDATE` audit rows.
- Fresh Stage4 complete `Stage4AccountLifecycleMySqlTest`: **24/24**, 0 failures/errors/skips, on `stu_stage4_test_accountemptyprofilepatch20261212`, MySQL 9.6/33403 and dedicated Redis/16493, Flyway V1–V14. Schema dropped, services stopped and ports closed; shared services untouched.
- Closes two admin account profile PATCH validation cells; remaining field-length/contact-null and lifecycle combinations stay open.

## ADM-01 forbidden fields on account-profile PATCH (2026-12-12)

- Strengthened `Stage4AccountLifecycleMySqlTest#patchAccountUpdatesOnlyProfileAndContactFields`. PATCH attempts to change `role`, `password`, or `authVersion` each return 400 `INVALID_ACCOUNT_FIELD`. Before/after assertions cover realName, contacts, role, password hash, authVersion, status, forced-change flag and login-identifier count; all three requests write matching `ACCOUNT_PROFILE_UPDATE` FAILURE audits.
- Fresh Stage4 complete `Stage4AccountLifecycleMySqlTest`: **19/19**, 0 failures/errors/skips, on `stu_stage4_test_accountpatchfields20261212`, MySQL 9.6/33397 and dedicated Redis/16487, Flyway V1–V14. A first run exposed a test-source parenthesis typo before execution; after correction the full class passed. Exact schema dropped and task services stopped; ports closed, shared services untouched.
- Closes forbidden profile-field handling for those three fields only; other validation combinations and lifecycle cross-products remain open.

## ADM-01 invalid contact formats on admin account-profile PATCH (2026-12-12)

- Added `Stage4AccountLifecycleMySqlTest#adminAccountProfilePatchRejectsMalformedEmailAndPhoneWithoutMutation`. Invalid email and phone submitted through the ADMIN PATCH route return 400 `INVALID_EMAIL` and `INVALID_PHONE` respectively. The full account profile/security snapshot and login-identifier count remain unchanged, with one matching FAILURE audit for each request.
- Fresh Stage4 complete `Stage4AccountLifecycleMySqlTest`: **20/20**, 0 failures/errors/skips, on `stu_stage4_test_accountformat20261212`, MySQL 9.6/33398 and dedicated Redis/16488, Flyway V1–V14. Schema dropped and services stopped; ports closed, shared services untouched.
- Closes two account-profile contact-format cells; length boundaries, null/clear combinations and cross-field races remain separately tracked.

## ADM-01 forbidden account-profile PATCH fields (2026-12-12 final rerun)

- Final strengthened `patchAccountUpdatesOnlyProfileAndContactFields` rejects `role`, `password`, and `authVersion` individually with 400 `INVALID_ACCOUNT_FIELD`; profile/security values and identifier rows remain unchanged, and all three failures have matching audit rows.
- The first attempt after editing had a test-source closing-parenthesis typo and failed compilation before test execution. After correction, fresh Stage4 `Stage4AccountLifecycleMySqlTest` passed **22/22**, 0 failures/errors/skips, on `stu_stage4_test_invalidrolechange20261212`, MySQL 9.6/33400 and dedicated Redis/16490, Flyway V1–V14.
- Post-run cleanup found the test MySQL listener had already exited and port 33400 became occupied by a process with no visible command line, so it was left untouched. The task-owned datadir was restarted on confirmed-free 33401, the exact schema was dropped, and that cleanup instance shut down. Ports 33401/16490 are closed; shared 3306/6379 were untouched. The initialized task datadir/log/config remain under `%TEMP%\stu-matrix-account-invalid-role-change-20261212`.

## SYS-01 unbound STUDENT self-grade routes (2026-12-12)

- Added `Stage4AccountSecurityMySqlTest#unboundStudentGetsEmptySelfGradePageAndStableMissingProfileSummaryError`. An ACTIVE STUDENT account without a linked profile uses its real bearer: `GET /me/grades` returns 200 with an empty page; `GET /me/grade-summary` returns 400 `STUDENT_REQUIRED`. Grade, summary, ranking and audit counts remain unchanged, and the account remains unbound.
- The first focused attempt had a test-fixture error: `tokenFor()` returns the raw JWT and the new request omitted the `Bearer ` scheme, so the expected 200 saw 401. After correcting the Authorization header, the focused test passed 1/1. Full fresh Stage4 `Stage4AccountSecurityMySqlTest` passed **52 total / 51 passed / 1 opt-in skip / 0 failures / 0 errors** on `stu_stage4_test_unboundstudentgrades20261212`, MySQL 9.6/33385 and isolated Redis/16475, Flyway V1–V14.
- Exact schema dropped and task processes stopped; ports closed; shared services untouched. This covers the missing-binding self-grade case only; other profile lifecycle and error combinations remain open.

## ADM-01 weak password on manual account creation (2026-12-12)

- Added `Stage4AccountLifecycleMySqlTest#adminAccountCreationRejectsWeakPasswordWithoutCreatingIdentity`. ADMIN POST `/api/v1/admin/accounts` with a weak password returns 400 `INVALID_PASSWORD`; account and login-identifier counts/values remain unchanged and one `DOMAIN_CREATE` FAILURE audit records the same code.
- Fresh Stage4 complete `Stage4AccountLifecycleMySqlTest`: **19/19**, 0 failures/errors/skips, on `stu_stage4_test_weakpassword20261212`, MySQL 9.6/33380 and dedicated Redis/16470, Flyway V1–V14. Exact schema dropped and task services stopped; ports closed, shared services untouched.
- Closes the manual-create password-policy HTTP cell only; remaining account fields and concurrent combinations stay open.

## ADM-05 student-account generation anonymous and role denial (2026-12-12)

- Added `Stage4AccountLifecycleMySqlTest#anonymousAndNonAdministratorsCannotGenerateStudentAccounts`. A valid selected-profile payload sent anonymously returns 401 `UNAUTHORIZED`; TEACHER, COUNSELOR and STUDENT each receive 403 `FORBIDDEN`. Account rows, existing bindings, the two target profiles' bindings and audit count remain unchanged across all requests.
- Fresh Stage4 full `Stage4AccountLifecycleMySqlTest`: **16/16**, 0 failures/errors/skips, on `stu_stage4_test_studentaccountdeny20261212`, MySQL 9.6/33377 and isolated Redis/16467, Flyway V1–V14. Schema dropped and services stopped; ports closed; shared services untouched.
- Closes the anonymous and three non-admin denial samples for student-account generation; ADMIN validation/concurrency matrices remain open.

## ADM-05 concurrent student-account generation for overlapping profiles (2026-12-12)

- Added `Stage4AccountLifecycleMySqlTest#concurrentAdministratorsGenerateTheSameStudentAccountsExactlyOnce`. Two barrier-started ADMIN HTTP requests generate accounts for the same two unbound profiles. Both return 200; aggregate results are exactly two created and two skipped. Database assertions verify one STUDENT account per profile, reciprocal bindings, forced-change flags, and one SUCCESS audit per request.
- First Maven invocation failed during main-source compilation because `AiWriteExecutionTransaction` called `AiWriteDraftSupport.lockExecutionTarget` while the compiler reported that method absent. Inspection of the current source confirmed the method and matching signature were present; no AI source was edited. Re-running Maven compiled all 177 main sources and 61 test sources and the full fresh Stage4 `Stage4AccountLifecycleMySqlTest` passed **17/17**, 0 failures/errors/skips, on `stu_stage4_test_studentaccountrace20261212`, MySQL 9.6/33378, dedicated Redis/16468, Flyway V1–V14.
- Exact schema dropped and task-owned services stopped; ports closed, shared MySQL/Redis untouched. This closes only the same-target, two-request generation race; partial overlaps, >2 administrators and other request orders remain open.

## SYS-01 anonymous teaching-catalog mutation denial (2026-12-12)

- Added `TeachingCatalogAdminMySqlTest#anonymousCatalogCreateUpdateAndDeleteRoutesReturnUnauthorizedWithoutMutation`. Anonymous POST/PATCH/DELETE requests for departments, classes, courses and terms all return 401 `UNAUTHORIZED`. The test compares all four catalog row counts, audit count, and representative existing fields before/after.
- A first compile attempt revealed the new test needed `java.util.Map`; after adding that test import, fresh Stage3 full `TeachingCatalogAdminMySqlTest` passed **11/11**, 0 failures/errors/skips, on `stu_stage3_test_anoncatalog20261212`, MySQL 9.6/33376, dedicated Redis/16466 and Flyway V1–V14.
- Exact schema was dropped; task-owned services stopped and ports closed. Shared 3306/6379 untouched. This covers anonymous mutation denial only; non-ADMIN role × all resource/method combinations and other SYS-01 cells remain open.

## Concurrent account updates on independent fields (2026-12-12)

- Added `ScopedQueryMySqlTest#concurrentAccountUpdateDraftsOnDifferentFieldsNeverLoseAnUpdate`: two confirmed `ACCOUNT_UPDATE` drafts race on the same TEACHER, one changing `realName`, one setting `status=DISABLED`. Accepted serialized outcomes are both successful with both changes and exactly one authVersion increment, or one successful update plus a stale/invalidated loser that has no partial field write. Draft and confirmation terminal states are asserted for each outcome.
- First fresh run exposed an assertion setup error: expected authVersion 2, observed 1 while both field changes persisted. Inspection confirmed the fixture starts at 0, so the status change correctly increments to 1. The test now reads the baseline and verifies relative increment. Focused fresh-schema GREEN **1/1**; complete fresh `ScopedQueryMySqlTest` **57 total / 55 passed / 2 opt-in outage skips / 0 failures / 0 errors**.
- Fresh schemas dropped; dedicated MySQL 9.6/33386 and Redis 5.0.14/16536 stopped, no listeners. Shared services unused. This establishes independent-field concurrency behavior only; same-field overwrite semantics and other concurrent resource combinations remain open.

## Final AI DB regression after account-field concurrency test (2026-12-12)

- Fresh merged command `mvn '-Dtest=ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest,AiChatCredentialMutationMySqlTest' test` passed **62 total / 60 passed / 2 opt-in outage skips / 0 failures / 0 errors**. `ScopedQueryMySqlTest` was **57 total / 55 passed / 2 skipped**; ChatClient/SSE credential mutation 3/3, historical chart 1/1, derived rollback 1/1.
- Schema `stu_ai_test_stage2final20261212` used task-owned MySQL 9.6/33387 and Redis 5.0.14/16537, Flyway V1–V14. It was dropped and both services stopped; ports closed. Shared services untouched.

## Final AI DB regression after jti revocation and expiry routes (2026-12-12)

- Extended `AiChatCredentialMutationMySqlTest` with actual in-flight bearer jti revocation via `IdentityService.revoke` and a short-lived bearer expiry route. Both provider-blocked requests end FAILED with no assistant content; the expiry route does not mutate account authVersion. The route class now passes **5/5**.
- Final fresh merge command `mvn '-Dtest=ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest,AiChatCredentialMutationMySqlTest' test` passed **65 total / 63 passed / 2 opt-in outage skips / 0 failures / 0 errors**. `ScopedQueryMySqlTest` passed **58/56/2**; history and derived rollback each 1/1.
- Dedicated MySQL 9.6/33398 and Redis 5.0.14/16548 schema/services were deleted/stopped; ports verified closed. Shared services untouched.

## Same-field account draft stale conflict and target locks (2026-12-12)

- Added a deterministic two-confirmed-draft race for the same TEACHER and same `realName` field. A short-lived test-only MySQL trigger pauses the first update; performance_schema confirms the second execution is waiting on the confirmation/target lock. RED: both returned SUCCESS and the later update overwrote the earlier preview.
- Added execution-time target locking before final draft revalidation for administrative student/account targets. Account locks follow the established active-admin-set → target-account order used by status/delete service paths. The second execution now revalidates after the winner commits, returns `AI_WRITE_DRAFT_STALE`, and invalidates its draft and confirmation without a partial write. Missing student/account targets remain normalized to the existing safe unavailable code.
- Same-field and different-field account races passed **2/2** on a fresh schema. Final merged AI DB/routes command `mvn '-Dtest=ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest,AiChatCredentialMutationMySqlTest' test` on fresh MySQL 9.6/33396, Redis 5.0.14/16546 passed **64 total / 62 passed / 2 opt-in outage skips / 0 failures / 0 errors**; ScopedQuery **58/56/2**. The combined ChatClient/SSE in-flight identity mutation route suite was **4/4**, including jti revocation. Schema dropped and isolated services stopped; shared services untouched.

## ADM-09 single student create role denial (2026-12-12)

- Added `Stage4StudentAdminMaintenanceMySqlTest#nonAdminsCannotCreateStudentProfilesThroughSingleCreateRoute`. TEACHER, COUNSELOR and STUDENT each POST a valid synthetic profile to `/api/v1/admin/students`; all receive 403 `FORBIDDEN`. The test asserts profile total/target row, both class census values, and audit count stay unchanged.
- Final fresh Stage4 `Stage4StudentAdminMaintenanceMySqlTest`: **5/5**, 0 failures/errors/skips, on `stu_stage4_test_singlestudentdeny20261212`, MySQL 9.6/33372 and dedicated Redis/16462. Flyway V1–V14 applied. Schema dropped and task services stopped; ports closed, shared 3306/6379 untouched.
- Closes the three non-ADMIN single-create denial samples only. ADMIN creation field/error combinations and wider role/range matrix remain open.
- Follow-up added an anonymous POST to the same route fixture: HTTP 401 `UNAUTHORIZED`; profile/census/audit before/after assertions cover anonymous plus all three authenticated non-ADMIN callers. The complete fresh Stage4 maintenance class reran **5/5** on `stu_stage4_test_anonsinglestudent20261212`, MySQL 9.6/33374 and Redis/16464; schema dropped and services/ports closed. Shared services untouched.

## ADM-09 single student create validation failures (2026-12-12)

- Added `GradeConsistencyMySqlTest#adminSingleStudentCreateRejectsDepartmentMismatchAndDuplicateNumberWithoutMutation`. Real ADMIN POST `/api/v1/admin/students` with a mismatched department/class returns 400 `CLASS_DEPARTMENT_MISMATCH`; reusing an existing number returns 409 `STUDENT_NUMBER_EXISTS`. Neither request changes profile rows or either class census; both produce matching `DOMAIN_CREATE` failure audits.
- Fresh Stage3 full `GradeConsistencyMySqlTest`: **35/35**, 0 failures/errors/skips, on `stu_stage3_test_singlestudenterrors20261212`, MySQL 9.6/33373 and isolated Redis/16463, Flyway V1–V14. Exact schema dropped and task services stopped; ports closed, shared 3306/6379 untouched.
- Closes two ADMIN single-create error cases; other payload fields, DB fault and concurrency combinations remain open.

## ADM-09 student profile update department/class conflict (2026-12-12)

- Added `Stage4StudentAdminMaintenanceMySqlTest#adminProfileUpdateRejectsDepartmentClassMismatchWithoutMutation`. ADMIN PATCH of an existing unbound profile with a department that does not own its current class returns 400 `CLASS_DEPARTMENT_MISMATCH`; all selected profile fields and both class counts stay unchanged, and one matching `STUDENT_UPDATE` FAILURE audit is recorded.
- Fresh Stage4 full `Stage4StudentAdminMaintenanceMySqlTest`: **6/6**, 0 failures/errors/skips, on `stu_stage4_test_studentupdatemismatch20261212`, MySQL 9.6/33375 and isolated Redis/16465, Flyway V1–V14. Schema dropped, task services stopped and ports verified closed; shared MySQL/Redis untouched.
- Closes one ADMIN PATCH validation/atomicity cell. Other mutable fields, account-bound profile conflicts and concurrency remain open.

## AI course-scope replacement missing target (2026-12-12)

- Extended `ScopedQueryMySqlTest#staffAuthorizationReplacementShowsFullSetAndExecutesAtomically`: after a successful TEACHER course replacement to ID 22, preparing another `COURSE_SCOPE_REPLACE` with missing ID 999999 returns `AI_TARGET_UNAVAILABLE`; draft count does not increase and the existing course grant remains exactly 22.
- Focused fresh-schema test passed **1/1** on MySQL 9.6 `stu_ai_test_stage2courseguard20261212` and dedicated Redis 16536; Flyway V1–V14. The schema was dropped, task-owned services stopped, and ports closed. Shared services untouched.
- The same full-set test now also replaces a TEACHER's existing course grant to course 22 with an explicit empty collection. Preview has `grants=[]`, execution leaves zero `teacher_course_scope` rows, draft/confirmation are EXECUTED/CONSUMED; a subsequent missing course ID is rejected without adding a draft and the empty grant set remains unchanged. Focused fresh test 1/1; full latest `ScopedQueryMySqlTest` 58/56/2; final merged AI DB suite 64/62/2.

## AI student update draft after target deletion (2026-12-12)

- Added a case to `studentProfileUpdateAndDeleteReuseLifecycleValidation`: prepare and confirm an update for an unbound, grade-free synthetic profile, delete it through `StudentService`, then execute the old draft. Fresh-schema result: `AI_TARGET_UNAVAILABLE`, target absent, draft and confirmation INVALIDATED; focused 1/1 passed.
- The RED path showed missing student rows surfaced as `EmptyResultDataAccessException`, bypassing execute's rejection invalidation wrapper. `AiAdministrativeWriteSupport.revalidate` now maps this known missing-target condition to the stable target-unavailable API error.
- Complete fresh `ScopedQueryMySqlTest`: **56 total / 54 passed / 2 opt-in outage skips / 0 failures / 0 errors**. Both schemas used task-owned MySQL 9.6 on 33383 and Redis 5.0.14 on 16533, applied Flyway V1–V14, and were dropped; dedicated listeners stopped. Shared MySQL/Redis on 3306/6379 were untouched.

## AI account profile race and current AI regressions (2026-12-12)

- Added a concurrent `ACCOUNT_UPDATE(realName)` case: after password confirmation, `IdentityService.updateAdminAccountProfile` changes the target name; old AI draft returns `AI_WRITE_DRAFT_STALE`, keeps the concurrent value, and invalidates draft/confirmation. Focused method passed **1/1**; final fresh full `ScopedQueryMySqlTest` passed **56/54/2 opt-in outage skips**, 0 failures/errors.
- Current provider/tool/permission/race command `mvn '-Dtest=AiProviderStubTest,AiAdministrativeWriteToolTest,AiGradeWriteToolTest,AiPermissionExplanationServiceTest,DomainCreateServiceContactUniquenessTest' test` passed **42/42**, no failures/errors/skips (`AiProviderStubTest` 33/33).
- The final fresh schema for the account race was `stu_ai_test_stage2accountprofilefull20261212`; it was dropped. Dedicated MySQL/Redis stopped and ports 33383/16533 closed; shared 3306/6379 untouched.

## AI ChatClient/SSE credential mutation routes (2026-12-12)

- Expanded `AiChatCredentialMutationMySqlTest` to exercise the actual `/stream` route while the provider is blocked, then mutate the teacher through real identity services: password change, ADMIN disable, and ADMIN role change to COUNSELOR. All three ended FAILED with no answer/content event and reflected the new authVersion/status/role. Focused class: **3/3**.
- Final combined command `mvn '-Dtest=ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest,AiChatCredentialMutationMySqlTest' test` on fresh `stu_ai_test_stage2chatallfull20261212`: **61 total / 59 passed / 2 opt-in outage skips / 0 failures / 0 errors**. Schema dropped; task MySQL/Redis stopped and ports closed; shared 3306/6379 unchanged.

## AI write-draft event and local real-app browser acceptance (2026-12-12)

- RED focused `AiProviderStubTest#adminChatEmitsTheDraftPreparedByItsToolInTheTerminalSseFrames`: model tool callback created an ADMIN student draft, but terminal SSE lacked `write_draft_ready`. After sharing a live thread-safe draft ID collector between grade/admin tool sessions and `AiChatService`, focused GREEN passed **1/1**. Provider/tool/permission/race merged command passed **43/43** (`AiProviderStubTest` 34/34).
- ego-browser 2.2.1 exercised current Vite Vue and current-source Spring Boot API against fresh V14 schema `stu_ai_test_stage2realui20261212`, independent Redis, synthetic ADMIN account and local OpenAI-compatible provider stub. The actual UI prepared a student draft, accepted the administrator's required student number and current password, and executed successfully. DB assertions: student `SYN-UI-001` belongs to class 11, class headcount is 1, draft `EXECUTED`, confirmation `CONSUMED`. Evidence: `docs/evidence/stage2/real-ui/student-draft-executed-2026-12-12.png` (1440×1024).
- Provider was a local stub, not an external model; authentication used a synthetic signed bearer placed in the local browser storage, so login/CAPTCHA was not exercised. Frontend `node --test test/*.test.js`: **45/45**; `npm run build` succeeded with the existing AssistantChart 541.09 kB advisory. `git diff --check` exited 0.
- Final combined fresh AI DB/routes command `mvn '-Dtest=ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest,AiChatCredentialMutationMySqlTest' test` passed **59 total / 57 passed / 2 opt-in outage skips / 0 failures / 0 errors**. `AI_CHAT_DB_INFLIGHT_ACCEPTANCE=true` enabled the real ChatClient/SSE credential-mutation route case (1/1); historical chart and derived rollback tests passed 1/1 each. Schema `stu_ai_test_stage2aifull20261212` was dropped; dedicated services stopped and ports closed. Shared services untouched.
- Added actual Vue/API/DB ADMIN `ACCOUNT_UPDATE(realName)` browser slice on fresh V14 schema `stu_ai_test_stage2accountui20261212`: local provider stub called the registered account tool, real draft card showed before/after, current-password confirmation executed the update, and MySQL verified the changed teacher name plus `EXECUTED/CONSUMED` states. Evidence: `docs/evidence/stage2/real-ui/account-update-executed-2026-12-12.png`. Schema and dedicated services were removed/stopped afterward. Local stub only; not external model or login/CAPTCHA.
- Local provider stub + actual Vue/API/DB additionally exercised `COURSE_SCOPE_REPLACE` with explicit empty set: the teacher began with Course A and Course B, the draft/confirmation showed the complete set → empty, and after ADMIN password confirmation the grant table was empty with `EXECUTED/CONSUMED`. Fresh schema `stu_ai_test_stage2courseclearui20261212` V1–V14 and dedicated Redis 16543 were cleaned after the run. Screenshot and scope: `docs/evidence/stage2/real-ui/README.md` and `course-scope-clear-executed-2026-12-12.png`.
- Added actual ADMIN `CLASS_SCOPE_REPLACE` UI/API slice on fresh V14 schema `stu_ai_test_stage2classui20261212`: preview displayed the full Class A→Class B replacement, current-password confirmation executed it, and DB held only class ID 12 with draft/confirmation `EXECUTED/CONSUMED`. `staffAuthorizationReplacementShowsFullSetAndExecutesAtomically` separately passed 1/1 on fresh `stu_ai_test_stage2scopeguard20261212`. Screenshots and local-stub limits are in `docs/evidence/stage2/real-ui/README.md`; task schemas and dedicated MySQL/Redis/API/Vite/provider listeners were removed/stopped.

## AI account delete target nondisclosure (2026-12-12)

- Extended `ScopedQueryMySqlTest#staffAccountProfileStatusAndLogicalDeleteUseExistingAccountGuards` to attempt `ACCOUNT_DELETE` for both an absent account ID and an existing STUDENT account. The actual DB route now returns the identical `AI_TARGET_UNAVAILABLE` code/message; no draft is inserted and the student account remains intact.
- RED on task-owned MySQL reproduced `ACCOUNT_NOT_FOUND` for the absent ID versus generic unavailable for STUDENT role. `AiAdministrativeWriteSupport.requireStaffAccount` now normalizes only the known not-found domain response; infrastructure/state errors still propagate. Focused fresh-schema run passed 1/1; full `ScopedQueryMySqlTest` on a separate fresh schema passed **54 total / 52 passed / 2 opt-in outage skips**, 0 failures/errors.
- Both task-owned schemas dropped; MySQL/Redis stopped and ports 33378/16482 closed. Shared services were not used.

## AI account update and class-grant target nondisclosure (2026-12-12)

- Extended the same guarded DB route method to compare an absent account ID with an existing STUDENT account for both `ACCOUNT_UPDATE` and `CLASS_SCOPE_REPLACE`. Each pair returns identical `AI_TARGET_UNAVAILABLE`; draft count, target student status, TEACHER profile and class grant rows remain unchanged.
- RED on fresh MySQL found `ACCOUNT_UPDATE` exposed `ACCOUNT_NOT_FOUND` for the missing ID. Normalized only that known domain not-found in `AiAdministrativeWriteSupport.requireStaffAccount`, preserving other dependency exceptions. Focused case passed **1/1**; complete `ScopedQueryMySqlTest` on fresh `stu_ai_test_stage2accounttargetsfull20261212` passed **54/52/2 skipped**, 0 failures/errors.
- Schema dropped and isolated MySQL shut down. The Redis listener PID differed from the launcher PID; verified the listener command line pointed to this task's exact temporary `stage2-ai-accounttarget-20261212/redis.conf`, then stopped it. Ports 33378/16482 closed. No shared service touched.

## AI account disable invalidates the old bearer (2026-12-12)

- In `staffAccountProfileStatusAndLogicalDeleteUseExistingAccountGuards`, captured a synthetic teacher JWT before an AI `ACCOUNT_UPDATE` sets the account DISABLED. Asserted `auth_version` increments and the actual authenticated `GET /api/v1/me/profile` with that old bearer returns 401 `UNAUTHORIZED`.
- Focused fresh-schema run passed 1/1; complete fresh `ScopedQueryMySqlTest` passed **56 total / 54 passed / 2 opt-in outage skips / 0 failures / 0 errors**. Both task schemas dropped, isolated MySQL/Redis stopped, and ports 33378/16482 closed.

## AI profile draft conflicts with concurrent account disable (2026-12-12)

- Extended `administrativeDraftsRejectConcurrentProfileAccountAndGrantChanges`: after preparing and password-confirming a TEACHER realName update, disabled that target through the existing `IdentityService.changeStatus`, then attempted the AI draft execute. The old draft returned `AI_WRITE_DRAFT_STALE`, the concurrently stored realName and DISABLED status remained unchanged, and its draft/confirmation became INVALIDATED.
- Fresh schema `stu_ai_test_stage2accountstatusrace20261212`, MySQL 9.6:33378, isolated Redis:16482; complete `ScopedQueryMySqlTest` passed **56 total / 54 passed / 2 opt-in outage skips**, 0 failures/errors. Schema dropped; task-owned services stopped; ports closed.

## Concurrent AI account profile updates claiming the same email (2026-12-12)

- Added an isolated DB race test for two confirmed `ACCOUNT_UPDATE` drafts on different staff accounts setting the same email. RED observed one SUCCESS and one stable `EMAIL_TAKEN`, but the losing draft/confirmation remained `CONFIRMED/ACTIVE`.
- Cause: the five-argument `AiWriteDraftService.execute` wrapper had an outer transaction around a self-invoked six-argument overload. The execution transaction rolled back correctly on the unique conflict, but the outer catch's INVALIDATED updates joined the wrapper transaction and rolled back when the exception propagated. Removed the transaction annotation only from the wrapper; `AiWriteExecutionTransaction.execute` remains the business transaction. GREEN: focused test **1/1** on fresh schema; full fresh-schema `ScopedQueryMySqlTest` **55 total / 53 passed / 2 outage opt-in skips / 0 failures/errors**, including existing ACCOUNT_CREATE email/phone races. Four task-owned schemas dropped; MySQL/Redis stopped; 33379/16483 closed; no shared service touched.
- Added the same barrier-based race for phone updates: email and phone conflict cases passed **2/2** across fresh schemas. Final-source complete `ScopedQueryMySqlTest` passed **56 total / 54 passed / 2 outage opt-in skips / 0 failures / 0 errors** on a fresh schema; both ACCOUNT_CREATE and ACCOUNT_UPDATE contact race cases were included. The five exact task-owned schemas were dropped; isolated MySQL/Redis stopped and ports verified closed.

## ChartIntent planning provider outage (2026-12-12)

- `AiProviderStubTest#chartIntentProviderFailureReturnsSafeUnavailableWithoutCreatingOrRevalidatingChart` invokes the actual `AiChartPlanningService` and Spring AI OpenAI-compatible client against the controlled HTTP fixture, which returns 503. It verifies fixed safe unavailability, exactly one provider request, no chart creation/snapshot revalidation, and no class name, ID, or digest in provider input.
- Focused **1/1** passed; merged provider/tool/permission/race suite **41/41**, with 0 failures/errors/skips (`AiProviderStubTest` 32/32). No external model or database used.

### ChartIntent planning timeout

- `AiProviderStubTest#chartIntentProviderTimeoutFailsClosedWithoutCreatingChart` stalls the local provider beyond the planner's configured 8-second HTTP timeout. The real planner returns the fixed safe unavailable result; no ChartSpec/create/revalidation occurs, and the minimized prompt contains no class name, ID, or digest. Credential revalidation is asserted around the external call.
- Focused **1/1** and merged provider/tool/permission/race suite **41/41** passed (provider stub class 32/32), zero failures/errors/skips. No external model or database used.

### ChartIntent planning cancellation

- `AiProviderStubTest#cancellingWhileChartIntentPlanningStopsWorkAndEndsWithoutTextOrChart` blocks the request-scoped planner, calls the actual cancel route, then confirms the planner worker is interrupted, `chart_pending` is followed by one `message_end:cancelled`, no answer/chart/error events appear, and the message is CANCELLED.
- Focused **1/1** and merged provider/tool/permission/race suite **42/42** passed (provider stub class 33/33), with zero failures/errors/skips. The controlled provider fixture is local; no external model or database used.

## AI student profile invalid directory targets (2026-12-12)

- Extended `studentProfileCreateDraftLeavesStudentNumberForTheAdminToSupply` to prepare synthetic student drafts with a nonexistent class ID and a nonexistent department ID. Both return the generic `AI_TARGET_UNAVAILABLE`; student-profile and draft row counts remain unchanged.
- Fresh MySQL 9.6:33377, isolated Redis:16481, schema `stu_ai_test_stage2studentscopefix20261212`; complete `ScopedQueryMySqlTest` passed **54 total / 52 passed / 2 skipped / 0 failures / 0 errors**. The skips are the dedicated destructive outage cases, separately accepted earlier. Flyway applied V1–V14.
- Initial assertion expected the domain-specific `CLASS_DEPARTMENT_MISMATCH` for a missing class; observed behavior correctly generalized this directory target to `AI_TARGET_UNAVAILABLE`. Corrected the test expectation and reran the full class on another fresh schema. Both task-owned schemas were dropped and services stopped; 33377/16481 were verified closed. No shared service used.

## AI student-create duplicate number rejection (2026-12-12)

- Extended the same fresh-schema `ScopedQueryMySqlTest#studentProfileCreateDraftLeavesStudentNumberForTheAdminToSupply` route flow: supplying an already existing student number returns HTTP 409 `STUDENT_NUMBER_EXISTS`; the draft remains PREPARED and profile/draft row counts do not change. Supplying a new synthetic number to that same draft then succeeds through confirmation and execution.
- Fresh MySQL 9.6 schema `stu_ai_test_stage2studentdupcreate20261212`, dedicated Redis 16481. Complete `ScopedQueryMySqlTest` passed **54 total / 52 passed / 2 opt-in outage skips / 0 failures / 0 errors**. Schema dropped and both task-owned services stopped; 33377/16481 closed.

## AI student deletion reference-protection side effects (2026-12-12)

- Strengthened `ScopedQueryMySqlTest#studentProfileUpdateAndDeleteReuseLifecycleValidation`: deleting a student referenced by grades returns `STUDENT_HAS_GRADES` without changing draft/profile/grade counts; deleting a profile bound to an account returns `STUDENT_ACCOUNT_BOUND` without creating a draft or changing either side of the binding. The same fixture then explicitly unbinds and exercises the allowed delete.
- Fresh MySQL 9.6 schema `stu_ai_test_stage2studentdeleteguard20261212`, isolated Redis 16482; full `ScopedQueryMySqlTest` passed **56 total / 54 passed / 2 opt-in outage skips**, 0 failures/errors. Schema dropped, isolated services stopped, ports closed.

## AI staff account deletion removes full grants (2026-12-12)

- Extended `staffAccountProfileStatusAndLogicalDeleteUseExistingAccountGuards`: deleting a TEACHER draft previews its class and course grants by name; after confirmation the target is logically deleted and both `staff_class_scope` and `teacher_course_scope` rows are removed. Existing COUNSELOR delete assertions continue to cover class grant removal.
- Focused schema case passed 1/1; final full fresh-schema `ScopedQueryMySqlTest` passed **56 total / 54 passed / 2 opt-in outage skips / 0 failures/errors**. Both task-owned schemas dropped; MySQL/Redis shut down; ports 33378/16482 closed.

## AI student transfer invalidates an old draft (2026-12-12)

- Extended `administrativeDraftsRejectConcurrentProfileAccountAndGrantChanges`: prepare and confirm a student-name update, then use the actual `StudentService.updateStudent` to move the student from class 11 to class 12 before executing the AI draft. Execute returns `AI_WRITE_DRAFT_STALE`; the concurrent class and name remain intact and confirmation/draft states become INVALIDATED.
- Fresh MySQL 9.6 `stu_ai_test_stage2studenttransfer20261212` / 33377 and dedicated Redis 16481; full `ScopedQueryMySqlTest` passed **54 total / 52 passed / 2 opt-in outage skips**, 0 failures/errors. The first Maven startup/compile attempt exited before a Surefire result; `mvn -DskipTests test-compile` then succeeded and the complete class rerun was verified from Surefire XML. Exact schema dropped and isolated services stopped; ports closed.

## Chart chat provider failure route (2026-12-12)

- Added `AiProviderStubTest#chartProviderFailureEndsWithSafeErrorWithoutTextOrChartReady`: after chart planning returns a synthetic valid ChartSpec, the local OpenAI-compatible provider returns HTTP 503 during answer generation. The real chat route emits `message_start` then `chart_pending`, then terminates on one `error/AI_PROVIDER_UNAVAILABLE`; it emits no `content_delta`, `chart_ready`, or chart ID, and finishes the message as FAILED. Every event's owner/request IDs and sequence are validated.
- Focused test passed 1/1. Provider/tool/permission/race subset passed **39/39** (`AiProviderStubTest` 30/30), zero failures/errors/skips. No external model or database used.

## Local full-suite rerun (2026-12-11)

- The first `mvn test` run had 5 errors in `CaptchaServiceRedisTest`: Redis was unavailable on the suite's dedicated default port 16379. Started disposable Redis 5.0.14 on `127.0.0.1:16379` with persistence disabled and reran the same command.
- Final `mvn test`: **342 total / 179 passed / 163 skipped / 0 failures / 0 errors**. MySQL integration classes were skipped because no dedicated schema environment was configured. `ScopedQueryMySqlTest` skipped 54/54; `AiChatCredentialMutationMySqlTest` skipped 1/1 because its explicit in-flight acceptance opt-in and dedicated schema were absent. Live-model summary/chart acceptance each skipped 1/1. This run verifies the non-DB suite only; it does not refresh the prior isolated AI DB evidence.
- `node --test frontend/test/*.test.js`: **40/40 passed**. `npm run build` succeeded; Vite retained the existing 541.09 kB `AssistantChart` chunk advisory. `git diff --check` passed.
- The disposable Redis process created for this run was stopped; port 16379 was verified closed. Shared Redis 6379 and MySQL services were not used.

## AI fresh DB and chat route rerun (2026-12-11)

- Created fresh isolated MySQL 9.6 on 33376, Redis 5.0.14 on 16480, and three explicitly named `stu_ai_test_*` schemas. On `stu_ai_test_stage2matrixfinal20261211`, combined `AiChatCredentialMutationMySqlTest,ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest` passed **57 total / 55 passed / 2 skipped / 0 failures / 0 errors**. ScopedQuery was **54 total / 52 passed / 2 skipped** (the opt-in outage tests); the full ChatClient/SSE route with an in-flight real DB password change passed **1/1**. Migrations V1–V14 applied successfully.
- An initial combined run had a transient test class resource lookup failure and 54 context initialization errors in ScopedQuery. A fresh-schema targeted HTTP test passed 1/1; then the complete ScopedQuery class passed 54/54 with two intentional skips, and the combined fresh-schema run passed 57 with two intentional skips. The initialization errors were not reproduced.
- All three task-owned schemas were dropped. MySQL and Redis were stopped; 33376 and 16480 have no listeners. Shared services were not touched. The automatic safety review rejected recursive deletion of the task-owned temporary directory; its stopped server datadir and config/log files remain offline.

## Chart pending SSE state (2026-12-11)

- Added a red-first provider stub assertion for chart stream event order and public event fields. The old implementation failed because `chart_pending` was absent; after the service and UI update, `mvn '-Dtest=AiProviderStubTest#enabledChartIsEmittedAfterTheAssistantTextAsASeparateReadyBlock' test` passed 1/1.
- `node --test frontend/test/*.test.js` passed 42/42; `npm run build` succeeded with the existing 541.09 kB `AssistantChart` chunk advisory; `git diff --check` passed. An earlier invocation from the frontend directory matched zero test files and is excluded from these counts.

## Chat SSE frame and terminal lifecycle assertions (2026-12-11)

- `mvn '-Dtest=AiProviderStubTest' test` passed **28/28** with the local OpenAI-compatible HTTP stub. A shared assertion now validates the common conversation/message/request identifiers and contiguous sequence on each SSE frame, and requires exactly one terminal `message_end` or `error` as the final event.
- Applied to successful text, successful chart, unsafe-output rejection, cancellation, credential revocation, and credential expiry flows. No external provider was used.

## Interrupted AI stream recovery in the frontend (2026-12-11)

- ego-browser 2.2.1 used synthetic ADMIN data, Vite 5197 and API stub 8191 at 1440×900. The POST stream returned `message_start` and a partial `content_delta`, then closed without a terminal event. The Vue UI cleared the partial answer and busy indicator, showed an interruption alert and a “检查会话状态” action. Clicking it performed a read-only conversation GET; the UI restored a FAILED request status and an existing synthetic student-profile draft. The fixture summary showed only one stream POST and additional status GETs.
- Evidence: `docs/evidence/ai-chat/synthetic-stream-interrupted-recovery-2026-12-11.png` and `synthetic-stream-status-restored-2026-12-11.png`. The fixture has no real identities or business data; no MySQL, Redis or external model. Task-owned API/Vite services were stopped and 8191/5197 verified closed.
- `node --test frontend/test/*.test.js`: **43/43**. `npm run build` succeeded with the existing 541.09 kB AssistantChart warning. `git diff --check` passed. Browser EOF was exercised; a TCP reset/read rejection was not directly induced in the browser.

### TCP reset follow-up

- The first TCP reset attempt through Vite's dev proxy reached its upstream as `ECONNRESET` but did not close the browser-facing response, so that attempt was not a browser pass. Repeated with the built frontend served by the task-owned `frontend/qa/ai-stream-recovery-static-proxy.mjs`; its explicit upstream error handling destroyed the downstream response. Chromium then exercised the actual `reader.read()` rejection branch, cleared partial text and busy state, and offered GET-only status recovery that restored the FAILED message and existing synthetic draft. One stream POST was counted; recovery made status GETs only.
- Added `frontend/src/assistant-stream-recovery.js` and runtime tests for reader rejection cleanup and intentional AbortError preservation. Final `node --test frontend/test/*.test.js`: **45/45**. `npm run build` passed with the existing AssistantChart size advisory. Task-owned API/static server stopped; ports 8191 and 5197 were verified closed. No real API, account, database, Redis or model was used.

## Repeated chat request ID route behavior (2026-12-11)

- Added a route-level OpenAI-compatible stub test: the first request claims and completes its message; retrying the same `clientRequestId` and intent returns 409 `AI_REQUEST_CONFLICT`, does not make another provider request, and does not finish/claim a second message. The standalone MVC fixture uses the application's `ApiErrors` advice to assert the JSON envelope.
- Focused test passed 1/1 and full `AiProviderStubTest` passed **29/29**. Existing `AiConversationServiceTest` and isolated MySQL message-claim coverage verify same ID/same intent record reuse and different-content conflict; this route test verifies no duplicate model generation.
- Combined provider/tool/permission/race command `mvn '-Dtest=AiProviderStubTest,AiAdministrativeWriteToolTest,AiGradeWriteToolTest,AiPermissionExplanationServiceTest,DomainCreateServiceContactUniquenessTest' test` passed **38/38**, with 0 failures/errors/skips.

## Stage 1 account contact race follow-up (2026-12-11)

- Root cause: `DomainCreateService.insertAccount` attempted post-failure locking reads to classify email/phone collisions. Under concurrent insert triggers, those reads could deadlock across the V10 `iam_login_identifier` primary-index gap and V4 contact unique index. The test fixture also initially exceeded V1 `business_no` width; it now uses valid short synthetic identifiers.
- Fix: `JdbcIdentityRepository.insertAccount` recognizes only MySQL duplicate-key constraint names `uk_account_email` and `uk_account_phone` and emits a typed internal conflict. `DomainCreateService` maps those to stable HTTP `EMAIL_TAKEN`/`PHONE_TAKEN` without follow-up locking reads. Other duplicate constraints retain their existing login-identifier/current-read classification. Removed unused contact current-read repository methods.
- Final isolated verification on fresh schema `stu_stage4_test_contactfix20261211`, MySQL 9.6 loopback 33341 and dedicated Redis 16431: service unit tests `DomainCreateServiceContactUniquenessTest` **2/2**; email/phone contact races plus cross-field login-identifier HTTP race **2/2**; final-source full `Stage4AccountSecurityMySqlTest` **45 total, 44 passed, 1 opt-in skipped, 0 failures/errors**. The skip is the explicitly opt-in five-minute expiry acceptance case. `SHOW ENGINE INNODB STATUS` after the run had no latest-deadlock section. Exact schema dropped; task-owned MySQL/Redis shut down and both ports verified closed. No shared MySQL 3306 or Redis 6379 was used.
- Earlier `stu_stage4_test_contactraces20261211` runs include the original deadlock and a later 45 initialization-error attempt after that disposable server stopped; they are historical failures, superseded by the final fresh-schema verification above. The old c datadir was not reused or cleaned.

## Stage 1 audit-events parameter HTTP matrix (2026-12-11)

- Added `GradeConsistencyMySqlTest#auditEventsClampLimitsAndReturnOnlyRedactedMetadataNewestFirst`. It inserts 505 synthetic audit metadata rows into a fresh isolated schema and exercises the actual ADMIN HTTP route: default limit returns 100; `limit=0` clamps to 1; `limit=1` returns 1; limits 500 and 501 both return 500; malformed integer returns 400 `VALIDATION_ERROR`; newest-first IDs and the 500-row endpoint are asserted. Response assertions exclude password/hash/token/request_body/secret fields, and audit row count remains unchanged after GETs.
- Focused method passed **1/1**; full `GradeConsistencyMySqlTest` passed **28/28**, 0 failures/errors/skips, on MySQL 9.6 schema `stu_stage3_test_auditmatrix20261211` with dedicated Redis 16432. Schema was dropped and both task-owned services were shut down; ports 33342/16432 have no listeners. Shared MySQL/Redis were not used.
- This closes the audit list's tested limit, order, redaction, and read-side-effect cells. Dependency outage and complete AOP failure-route combinations remain open.

## Stage 1 account directory filters and ranking invalid targets (2026-12-11)

- Expanded `Stage4AccountLifecycleMySqlTest#accountDirectoryAppliesServerSideFiltersAndPagination` with an isolated DISABLED fixture. Real ADMIN HTTP requests cover all four role filters, ACTIVE/DISABLED, keyword+role+status composition, pagination, invalid role/status codes, malformed page code, and assertions that GET filters add neither account nor audit rows. Focused method passed **1/1**; full `Stage4AccountLifecycleMySqlTest` passed **15/15**, 0 failures/errors/skips, on fresh `stu_stage4_test_accountfilters20261211`, MySQL 9.6/33343 and dedicated Redis/16433.
- The latest `GradeConsistencyMySqlTest` full run was **28/28**, 0 failures/errors/skips, and its `authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging` method now asserts unknown class/term targets and malformed class/term query/path types for rankings (Admin unknown class returns empty, counselor/student unknown term on allowed class returns empty, parse failures return 400 `VALIDATION_ERROR`). Surefire XML confirms the method ran.
- Exact Stage4 schema dropped; task-owned MySQL/Redis shut down and ports 33343/16433 closed. Stage3 evidence from the prior run used and cleaned its own schema/ports 33342/16432. Shared services were untouched.

## Stage 1 four-role profile API fields (2026-12-11)

- Expanded `Stage4AccountSecurityMySqlTest#profileReturnsNoCredentialFieldsAndContactUpdatesNormalizeAndClear` to issue real `/api/v1/me/profile` requests as ADMIN, TEACHER, COUNSELOR, and STUDENT. Each response must match the bearer account's stable string ID and role, and omit password/hash, token/accessToken, and authVersion fields; the existing TEACHER contact normalization and explicit-null clearing assertions remain.
- Focused method passed **1/1**; complete final `Stage4AccountSecurityMySqlTest` passed **45 total / 44 passed / 1 opt-in skipped / 0 failures/errors** on fresh `stu_stage4_test_profilematrix20261211`, MySQL 9.6/33344 and dedicated Redis/16434. The single skip is the explicitly opt-in five-minute sensitive password expiry case. Exact schema dropped; services stopped and ports closed; shared database/cache were not used.
- This closes only the API profile identity/credential-field slice. Per-role error/expired UI states, disabled/revoked route states, and dependency failure paths remain open.

## Stage 1 concurrent contact update conflict codes (2026-12-11)

- RED reproduced `/me/contact` concurrent email conflict as generic `CONTACT_TAKEN`, although the documented API contract requires `EMAIL_TAKEN` or `PHONE_TAKEN`. Admin account profile PATCH shared the same unclassified index path.
- Added `Stage4AccountSecurityMySqlTest#concurrentProfileAndAdminContactUpdatesMapDuplicateIndexesToFieldSpecificConflicts`: a test-only MySQL `BEFORE UPDATE` trigger delays changed contact writes so both real HTTP requests complete preflight first; it then covers email/phone races for `/me/contact` and `/admin/accounts/{id}`. Each pair asserts one 200, one 409 with the expected field code, one final owner, and one success plus one field-coded failure audit.
- `JdbcIdentityRepository` identifies only the named `uk_account_email` / `uk_account_phone` duplicate indexes for contact update methods and throws the existing typed conflict. `IdentityService` maps it to the documented field-specific response for both routes. Unknown duplicate constraints retain their existing error handling.
- Earlier fresh `stu_stage4_test_contactupdate20261211`/33345/16435 runs verified the four HTTP field-code responses. Final assertions including paired audit counts were verified on fresh `stu_stage4_test_contactupdatefinal20261211`, MySQL 9.6/33346, dedicated Redis/16436: focused four-race test **1/1**, full final `Stage4AccountSecurityMySqlTest` **46 total / 45 passed / 1 opt-in skipped / 0 failures/errors**. MySQL log confirms normal shutdown, exact schema directory absent after DROP, Redis port closed; no other services used.

## Stage 1 teacher student-summary scope intersection (2026-12-12)

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging` using its existing teacher grant for class A/course A and an in-class student with grades in courses A and B. The real `GET /students/{id}/grade-summary` route returns only the granted course in records and summary counts; requesting ungranted course B returns empty records and summaries; requesting a student in ungranted class B returns 403 `SCOPE_DENIED`.
- Focused HTTP method and complete `GradeConsistencyMySqlTest` passed; the fresh Stage3 full class reported **28/28**, 0 failures/errors/skips. Surefire XML confirms the method ran. Schema `stu_stage3_test_summaryintersection20261212` was dropped; task-owned MySQL/Redis 33347/16437 were stopped and ports verified closed. Shared services were untouched.
- This covers one concrete teacher class∩course detail/summary slice. Other grant/course combinations, counselor authorization-change races and remaining SYS-01 role/filter/error intersections remain open.

## Stage 1 course catalog grant reference deletion (2026-12-12)

- Added `TeachingCatalogAdminMySqlTest#courseDeleteIsProtectedByTeacherGrantEvenWithoutGradeReferences`. With zero grade rows but one existing `teacher_course_scope` reference, a real ADMIN `DELETE /admin/courses/{id}` returns 409 `COURSE_IN_USE`; the course and grant both remain, account/course row counts are unchanged, and the latest `DOMAIN_DELETE` audit is FAILURE with `COURSE_IN_USE`.
- Focused test passed **1/1**; complete `TeachingCatalogAdminMySqlTest` passed **8/8**, 0 failures/errors/skips, against fresh MySQL 9.6 schema `stu_stage3_test_coursegrantdelete20261212` and dedicated Redis/16438. Exact schema dropped, task-owned services stopped, ports closed. Shared MySQL/Redis were untouched.
- This closes the course-delete guard's teacher-grant-only reference source. Other catalog resource × reference sources and delete races remain open.

## Stage 1 catalog delete versus scope replacement race (2026-12-12)

- Added `TeachingCatalogAdminMySqlTest#concurrentCourseDeleteAndTeacherScopeReplacementSerializeWithoutOrphanGrant`. It concurrently issues ADMIN course DELETE and teacher course-scope collection replacement including that course. Accepted outcomes are either scope replacement commits first and DELETE returns 409 `COURSE_IN_USE`, or DELETE commits first and scope replacement returns 400 `SCOPE_TARGET_NOT_FOUND`; assertions verify audit outcomes and no scope row may point to a missing course. A test-only delay on DELETE makes the row-lock overlap observable and is dropped in `finally`.
- Focused HTTP/DB race passed **1/1**; complete Stage3 `TeachingCatalogAdminMySqlTest` passed **9/9**, 0 failures/errors/skips, on fresh `stu_stage3_test_catalogscoperace20261212`, MySQL 9.6/33352 and isolated Redis/16442. Surefire XML confirms execution. Exact schema dropped, services normally stopped, ports closed.
- This verifies one catalog-resource delete × grant-set replacement race. Department/class/term reference races and other admin concurrency combinations remain open.

## Stage 1 department delete with course-only reference (2026-12-12)

- Added `TeachingCatalogAdminMySqlTest#departmentDeleteIsProtectedByItsOnlyCourseReference`. It separately constructs a department referenced only by an empty class and a department referenced only by a course (after removing its empty class), with no student/grade references. Both department DELETE requests return 409 `DEPARTMENT_IN_USE`, preserve the department and sole reference, and write matching FAILURE audits; explicitly deleting each class/course then permits department deletion.
- Focused test and full Stage3 `TeachingCatalogAdminMySqlTest` passed **10/10**, 0 failures/errors/skips, on fresh schema `stu_stage3_test_deptcourseref20261212`, MySQL 9.6/33354 and dedicated Redis/16444. Surefire confirms execution; schema dropped, task-owned services stopped and ports closed.
- This isolates the department→course reference branch. Other department references and class/term reference-source permutations remain open.

## Stage 1 class statistics malformed filters (2026-12-12)

- Added `GradeConsistencyMySqlTest#classStatisticsRejectsMalformedFiltersWithoutMutation`. With synthetic grade/projection data present, ADMIN HTTP requests using nonnumeric `departmentId` or `entryYear` return 400 `VALIDATION_ERROR`; before/after checks confirm no changes to grades, summaries, rankings, class census or audit rows.
- Focused test and full Stage3 `GradeConsistencyMySqlTest` passed **29/29**, 0 failures/errors/skips, on fresh MySQL 9.6 schema `stu_stage3_test_statfiltererrors20261212` and isolated Redis/16446. Surefire confirms the test executed. Schema dropped, task-owned services stopped; ports closed.
- This closes malformed-type query handling for the ADMIN class-statistics route only. Numeric boundary semantics, dependency failures and the complete role/filter matrix remain open.

## Stage 1 student batch ADMIN HTTP atomicity and census (2026-12-12)

- Added `GradeConsistencyMySqlTest#adminStudentBatchHttpIsAtomicAndSynchronizesClassCensus`. On the real ADMIN `/api/v1/admin/students/batch` route, a valid row 1 plus invalid row 2 (`CLASS_DEPARTMENT_MISMATCH`) returns 400 with row 2 context and no partial write. Empty payload returns `EMPTY_BATCH`; duplicate numbers in the submitted batch and a number already in the database return row-specific `STUDENT_NUMBER_EXISTS`; 1001 rows return `BATCH_TOO_LARGE`. Every rejected request preserves profile/census rows and writes its code-specific failure audit. A subsequent valid two-row batch spanning both classes succeeds and updates each census at commit.
- Focused HTTP test passed and the complete fresh Stage3 `GradeConsistencyMySqlTest` passed **30/30**, 0 failures/errors/skips on `stu_stage3_test_studentbatchhttp20261212`, MySQL 9.6/33357 and dedicated Redis/16447. Surefire XML confirms execution; exact schema dropped and task services stopped, ports closed.
- This closes the tested ADMIN HTTP success, empty, oversized, duplicate-number, and validation-rollback paths with census/audit checks. Additional field-error and concurrency combinations remain open.

## Stage 1 concurrent student batch number collision (2026-12-12)

- Added `GradeConsistencyMySqlTest#concurrentAdminStudentBatchCreatesSameNumberOnceAndAuditsLoser`. Two concurrent authenticated ADMIN POSTs submit one-row batches with the same student number and class. HTTP results are exactly one 200 and one 409 `STUDENT_NUMBER_EXISTS` with row context; final state has one profile, one class-headcount increment, one success audit and one matching failure audit.
- Focused test passed **1/1**; the final fresh Stage3 `GradeConsistencyMySqlTest` passed **32/32**, 0 failures/errors/skips, on `stu_stage3_test_studentbatchrace20261212`, MySQL 9.6/33361 and dedicated Redis/16451. Surefire confirms execution. Schema dropped and task-owned services stopped; ports closed.
- This verifies a same-number concurrent HTTP race. Different overlapping batches and broader uniqueness/lock-contention combinations remain open.

## Stage 1 single-create versus batch student number collision (2026-12-12)

- Added `GradeConsistencyMySqlTest#concurrentSingleAndBatchStudentCreateCannotPersistSameNumberTwice`. Two barrier-started ADMIN HTTP requests use different routes but the same student number/class: single `POST /admin/students` versus batch `POST /admin/students/batch`. Assertions require one 200, one 409 `STUDENT_NUMBER_EXISTS`, one final profile, exactly one class-headcount increment, and one success/one coded failure audit across `DOMAIN_CREATE` and `STUDENT_BATCH_CREATE`.
- Focused test passed **1/1**; final fresh Stage3 `GradeConsistencyMySqlTest` passed **32/32**, 0 failures/errors/skips, on `stu_stage3_test_studentbatchrace20261212`, MySQL 9.6/33361 and dedicated Redis/16451. Surefire XML confirms execution. Schema dropped and task-owned services stopped; ports closed.
- This verifies a cross-entry same-number race. Different overlapping batch payloads and multi-class lock contention remain open.

## Stage 1 census projection failure rollback (2026-12-12)

- `GradeConsistencyMySqlTest#censusFailureRollsBackAdminStudentBatchOverHttp` injects an `academic_class` update trigger failure during a valid cross-class ADMIN batch request. Actual HTTP returned 500 `INTERNAL_ERROR`; student profiles and both class counts rolled back, one FAILURE audit persisted, and no SUCCESS audit appeared.
- The same final full-class run includes added postconditions in `studentLifecycleHttpRoutesTransferBindUnbindAndDelete`: after moving a profile, binding/unbinding, and successfully deleting it, the profile is absent and both affected classes' census values equal their remaining profile counts.
- Focused test passed **1/1**; complete `GradeConsistencyMySqlTest` passed **34/34**, 0 failures/errors/skips, on fresh `stu_stage3_test_censusrollback20261212`, MySQL 9.6/33368 and isolated Redis/16458. Flyway applied V1–V14. Surefire XML confirms the focused method ran.
- The exact schema was dropped and task-owned MySQL/Redis stopped; 33368/16458 have no listeners. Shared MySQL 3306 and Redis 6379 were untouched. MySQL 9.6/Flyway compatibility and Mockito dynamic-agent warnings appeared as in prior isolated runs.
- The initialized disposable MySQL datadir and small Redis config/log files remain under `%TEMP%\stu-matrix-census-20261212`; the processes are stopped and the ports were verified closed, while local execution policy rejected recursive temp-directory cleanup.
- This closes only the census synchronization failure rollback slice. Other student deletion/import/batch variants, AOP branches and the Stage 1 route matrix remain open.

## ADM-13 administrator grade import success over HTTP (2026-12-12)

- Added `Stage4AccountSecurityMySqlTest#gradeImportAllowsAdminAndWritesFactAndDerivedRows`: ADMIN multipart POST `/api/v1/grades/import` returns 200 with one imported row; MySQL assertions verify score `88.5`, one term summary, one class ranking, and a SUCCESS `GRADE_IMPORT` audit.
- A first full-suite attempt exposed a test-only SQL column typo (`score` versus schema column `score_value`): 50 total / 49 passed / 1 opt-in skip / 0 assertion failures / 1 error. The assertion was corrected, and the complete suite was rerun on a new fresh schema.
- Final fresh `Stage4AccountSecurityMySqlTest`: **50 total / 49 passed / 1 opt-in skip / 0 failures / 0 errors**, on `stu_stage4_test_adminimportretry20261212`, MySQL 9.6/33370 and dedicated Redis/16460. Flyway applied V1–V14; Surefire confirms the new method executed.
- Exact schema dropped and task services stopped; 33370/16460 closed. Shared 3306/6379 untouched. The opt-in slow sensitive-password expiration test remained skipped. Other grade import boundaries, role matrices and file-workflow cases remain open.

## ADM-13 grade import derived-write failure rollback (2026-12-12)

- Added `Stage4AccountSecurityMySqlTest#gradeImportDerivedFailureRollsBackFactsAndRecordsFailureAudits`. A ranking INSERT trigger fails during real ADMIN multipart import; HTTP returns 503 `DATA_UNAVAILABLE`, no grade/summary/ranking rows remain, outer `GRADE_IMPORT` audit records `FAILURE/DATA_UNAVAILABLE`, and inner `GRADE_BATCH_CREATE` audit records failure.
- Focused fresh-schema case **1/1**; final full `Stage4AccountSecurityMySqlTest` **51 total / 50 passed / 1 opt-in skip / 0 failures / 0 errors** on `stu_stage4_test_importrollback20261212`, MySQL 9.6/33371 and dedicated Redis/16461. Surefire confirms the new failure test and ADMIN import success test ran; Flyway V1–V14 applied.
- The schema was dropped and task services stopped; 33371/16461 closed. Shared services remained untouched. The slow password-expiration opt-in test was skipped. This closes only the tested ADMIN import derived-write rollback branch; full ADM-13 and SYS-01 remain open.

## Stage 1 teacher mixed-grant grade batch atomic rejection (2026-12-12)

- Strengthened `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`. Existing teacher fixture has course A authorized and course B unauthorized. After an authorized one-row batch succeeds, the test sends one batch for a new student with row 1 using course A and row 2 using course B. HTTP returns 403 `SCOPE_DENIED` with row-2 context; grade, summary and ranking row counts remain unchanged, no grade exists for the target student, and the actor's `GRADE_BATCH_CREATE` failure audit count increments exactly once with the same code.
- Fresh Stage3 full `GradeConsistencyMySqlTest` passed **33/33**, 0 failures/errors/skips, on `stu_stage3_test_gradebatchscope20261212`, MySQL 9.6/33364 and dedicated Redis/16454. Surefire confirms the HTTP method ran; exact schema dropped and task-owned services stopped, ports closed.
- Closes one teacher multirow batch class∩course rollback cell. Other row orderings, counselor batches, duplicate/version interactions and dependency failures remain open.

## Stage 1 ADMIN student-directory HTTP filters (2026-12-12)

- Added `GradeConsistencyMySqlTest#adminStudentDirectoryHttpFiltersPaginatesAndDoesNotMutate`. Actual ADMIN GET requests validate keyword match, classId filter, page/pageSize envelope and ordering, unknown class empty result, pageSize 101 → 400 `INVALID_PAGE`, malformed classId → 400 `VALIDATION_ERROR`, and TEACHER/COUNSELOR/STUDENT → 403 `FORBIDDEN`. Student-row, both class headcounts and audit counts remain unchanged across reads/denials.
- The attempted focused selector used a wrong method name and ran **0 tests**; it is not counted as evidence. The subsequent complete `GradeConsistencyMySqlTest` passed **33/33**, 0 failures/errors/skips, on fresh `stu_stage3_test_studentbatchcrossentry20261212` / MySQL 9.6/33362 / isolated Redis/16452. Surefire XML confirms `adminStudentDirectoryHttpFiltersPaginatesAndDoesNotMutate` ran. Schema dropped, task services stopped and ports closed.
- Closes the ADMIN directory filter slice and direct TEACHER/COUNSELOR/STUDENT denial sample. More page/filter combinations and role matrices for student mutation routes remain open.

## Stage 1 single scope assignment missing-target matrix (2026-12-12)

- RED reproduced `/api/v1/admin/accounts/{id}/course/{targetId}` returning HTTP 200 for a nonexistent course: MySQL `INSERT IGNORE` suppressed the FK failure and the service emitted a success audit although no grant row existed.
- `TeachingAdminService.assign` now locks the account role, validates the role/target pairing, then locks and checks the requested course/class target before writing. The existing `allCoursesExist`/`allClassesExist` helpers now use distinct ascending-ID `SELECT ... FOR UPDATE`, also protecting collection replacement from a target disappearing between validation and grant writes. Invalid targets return 400 `SCOPE_TARGET_NOT_FOUND`; duplicate existing assignment remains idempotent through `INSERT IGNORE`.
- `Stage4AccountSecurityMySqlTest#individualScopeAssignmentRejectsMissingCourseAndClassTargetsWithoutMutation` verifies missing course and class targets return 400, preserve existing grant counts, and write two matching FAILURE audit rows. RED failed at the old 200; GREEN passed focused **1/1**. Final full Stage4 Security suite passed **47 total / 46 passed / 1 opt-in skipped / 0 failures/errors** on fresh schema `stu_stage4_test_scopetarget20261212`, MySQL 9.6/33349 and dedicated Redis/16439. Schema dropped, services stopped, ports closed.
- This closes single-target existence/status handling for course/class assignment and serializes the checked target with concurrent deletion. Broader assignment × role × role-change race combinations and other ADM/SYS/AOP gaps remain open.

## Stage 1 scope assignment versus account role change race (2026-12-12)

- Added `Stage4AccountSecurityMySqlTest#concurrentSingleCourseGrantAndRoleChangeNeverLeavesGrantOnCounselor`. Two ADMIN HTTP requests start together: assign a course to a TEACHER and change that account to COUNSELOR. Either serialized outcome is valid (grant succeeds first and role change removes it, or role change wins and the grant returns `INVALID_SCOPE`); assertions require final COUNSELOR role, no teacher-course grants, one successful role-change audit, and one scope-assignment audit matching the serialized result.
- Focused race passed **1/1**; complete fresh Stage4 `Stage4AccountSecurityMySqlTest` passed **48 total / 47 passed / 1 opt-in skipped / 0 failures/errors** on `stu_stage4_test_scoperace20261212`, MySQL 9.6/33350 and dedicated Redis/16440. Surefire XML confirms execution. Exact schema dropped; services stopped and ports closed; shared services untouched.
- This closes one course-grant × TEACHER-to-COUNSELOR race. Class grants, other role changes, replacement sets and catalog-delete cross-races remain open.

## Stage 1 scope replacement invalid-ID atomicity (2026-12-12)

- Expanded `Stage4AccountSecurityMySqlTest#scopeReplacementRejectsInvalidTargetsRolesAndNonAdminWithoutChangingExistingGrants`. Course replacement containing the existing valid grant plus `Long.MAX_VALUE` returns 400 `SCOPE_TARGET_NOT_FOUND` and preserves the old set; course ID 0 returns 400 `INVALID_SCOPE`. Counselor class replacement containing the existing valid class plus `Long.MAX_VALUE` returns `SCOPE_TARGET_NOT_FOUND`; class ID -1 returns `INVALID_SCOPE`. All failures preserve the exact preexisting grant rows; the course-side failed replacement audit count increments by two with no partial write.
- The full fresh Stage4 Security class, which includes these HTTP/DB assertions, passed **49 total / 48 passed / 1 opt-in skipped / 0 failures/errors** on `stu_stage4_test_scopesetatomic20261212`, MySQL 9.6/33353 and dedicated Redis/16443. Exact schema was dropped, task-owned services stopped and ports closed.
- This closes representative course/class replacement atomicity for mixed nonexistent IDs and nonpositive IDs. Other malformed JSON, full role cross-product, and overlapping concurrent replace/assign races remain open.

## Stage 1 class grant versus counselor promotion race (2026-12-12)

- Added `Stage4AccountSecurityMySqlTest#concurrentSingleClassGrantAndRoleChangeNeverLeavesGrantOnAdministrator`. It races an ADMIN single-class grant to a COUNSELOR against promoting the same account to ADMIN. Either serial order is accepted: promotion clears an earlier grant, or a later grant attempt returns `INVALID_SCOPE`. The test asserts final ADMIN role, zero `staff_class_scope` rows, one successful role-change audit and one scope-assignment audit whose status/code matches the observed serialized result.
- Focused race passed **1/1**. The final complete fresh Stage4 Security suite passed **49 total / 48 passed / 1 opt-in skipped / 0 failures/errors** on `stu_stage4_test_classscoperace20261212`, MySQL 9.6/33351 and dedicated Redis/16441. Surefire XML confirms both course and class role-race methods ran. Exact schema dropped; task-owned services stopped and ports closed; shared services untouched.
- This closes class-grant × COUNSELOR-to-ADMIN and course-grant × TEACHER-to-COUNSELOR samples. Other class-role changes, set replacement and overlapping concurrent grants remain open.

## Stage 1 concurrent profile contact conflict codes (2026-12-12)

- TDD RED reproduced a real concurrent `/api/v1/me/contact` email collision returning generic 409 `CONTACT_TAKEN`, contrary to the field-specific `EMAIL_TAKEN` / `PHONE_TAKEN` API contract. Existing admin profile PATCH used the same persistence writes and could also leak raw duplicate-index errors.
- Added one fresh Stage4 HTTP/DB regression covering four synchronized races: `/me/contact` email, `/me/contact` phone, `/admin/accounts/{id}` email and phone. A test-only MySQL BEFORE UPDATE trigger delays only contact-field updates so both requests complete duplicate preflight before competing at the database unique index; the test drops the trigger in `finally`. Each race asserts one 200, one 409 with the expected field code, and exactly one account owns the value.
- `JdbcIdentityRepository.updateContact` and `updateAdminProfile` now translate only the named `uk_account_email` / `uk_account_phone` duplicate keys to the existing typed conflict. `IdentityService` maps that type to `EMAIL_TAKEN` / `PHONE_TAKEN` on profile and admin account PATCH paths; unknown duplicates preserve generic handling. This aligns concurrent database collision responses with the documented field contract.
- Fresh schema `stu_stage4_test_contactupdate20261211`, MySQL 9.6/33345 and dedicated Redis/16435: focused four-race HTTP case passed **1/1**; full final `Stage4AccountSecurityMySqlTest` passed **46 total / 45 passed / 1 opt-in skipped / 0 failures/errors**. The one skip is the explicit five-minute expiry test. Schema dropped and task-owned services stopped; ports closed; shared services untouched.

## AI Stage 2 matrix continuation (2026-12-11)

- Latest fresh AI DB group `stu_ai_test_stage2final14` + Redis 16453: `ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest` **55 total, 53 passed, 2 skipped, 0 failures/errors**. `ScopedQueryMySqlTest` reports **53 total, 51 passed, 2 skipped**; skips are the explicitly opt-in Redis/MySQL outage cases, each run separately and passed below. Cross-ADMIN owner isolation, role/authVersion races, in-flight password change, bound-profile deletion protection, student profile grade-transfer headcount/ranking update, concurrent email/phone account drafts, missing scope target refusal and repeated grant-ID de-duplication are covered. Chart/history tests use synthetic admin IDs and per-request synthetic addresses to isolate product rate-limit buckets while retaining the configured limiter. Exact schema dropped; MySQL 33363 and Redis 16453 stopped.
- Concurrent contact-claim coverage used two separately password-confirmed AI `ACCOUNT_CREATE` drafts with unique businessNo/username and one shared email or phone. Each fresh-schema race had one successful insert and one stable `EMAIL_TAKEN` or `PHONE_TAKEN`, one EXECUTED/CONSUMED draft-confirmation pair, one INVALIDATED pair, and no orphan account. The AI DB suite above includes both races.
- Added opt-in `ScopedQueryMySqlTest#chartAndSummaryExplanationFailClosedWhenDedicatedRedisStops`: latest rerun on fresh `stu_ai_test_stage2-20261212-redisfull`/Redis 16461 passed **1/1** after extending the actual HTTP matrix. With snapshot and owned conversation ready, the test stops the disposable Redis process; `/stream` returns 503 `RATE_LIMIT_UNAVAILABLE` without creating an `ai_message`, and summary explanation/chart also fail closed without payload. Earlier standalone pass was 1/1, 134.7 seconds. Requires `AI_REDIS_OUTAGE_ACCEPTANCE=true`, shuts down its configured Redis and must use a disposable non-6379 instance. Schema/service stopped; loopback ports closed.
- Added opt-in `ScopedQueryMySqlTest#assistantChartEndpointFailsClosedWhenDedicatedMysqlStops`: after snapshot and conversation creation, test-shutdown of a dedicated fresh MySQL caused both authenticated chart and `/stream` POST requests to return 503 `AUTH_STATE_UNAVAILABLE` before any chart facts/message rows. Latest focused test passed **1/1** on its dedicated schema and Redis; cleanup restarted only that disposable instance to drop the exact schema, then stopped it. Requires `AI_MYSQL_OUTAGE_ACCEPTANCE=true`; only use a disposable dedicated `stu_ai_test_*` schema/instance.
- Expanded `ScopedQueryMySqlTest#passwordChangeDuringBoundedAiWorkStopsWorkerBeforeReturningItsResult`: with a fresh committed real MySQL account and credential-bound worker held pending, actual `IdentityService.changePassword`, ADMIN `changeStatus(DISABLED)`, and `changeRole(TEACHER→COUNSELOR)` each invalidated the old reference. Every future completed `INVALID_CREDENTIALS`, the worker observed interruption, no synthetic answer was returned, and final DB state showed the new role/status. Focused fresh AI MySQL test passed **1/1**; full AI suite reran with the expanded case included.
- Provider/tool/permission, directory-tool selection and race-focused unit regressions: latest `mvn '-Dtest=DomainCreateServiceContactUniquenessTest,AiProviderStubTest,AiGradeWriteToolTest,AiPermissionExplanationServiceTest,AiAdministrativeWriteToolTest' test` **37/37**. Final frontend `node --test frontend/test/*.test.js` passed **40/40**; `npm run build` passed with the existing AssistantChart 541.09 kB chunk advisory; `git diff --check` passed.
- Extended `AiAdministrativeWriteToolTest#duplicateOrUnknownVisibleNameCannotPrepareAdministrativeDraft` to check ambiguous departments and unknown departments, classes, and staff names through the actual tool callback; all return a uniform safe failure and do not call draft preparation. Focused `mvn '-Dtest=AiAdministrativeWriteToolTest' test` passed **1/1** after extension.
- Added provider/tool-choice coverage `AiProviderStubTest#adminChatExecutesVisibleDirectoryToolAndReturnsOnlySafeNamesToModel`. The controlled OpenAI-compatible server returned a function call to `list_visible_admin_options`; Spring AI executed the ADMIN scoped tool and the follow-up provider request included only the allowed synthetic name, excluding IDs, student number, username, email and phone. Focused passed **1/1**; `AiProviderStubTest` now **28/28** and the provider/tool/race subset is **37/37**. This is controlled SDK HTTP stub evidence, not live DeepSeek tool-choice evidence.
- Added real SDK HTTP stub tool-call flow `AiProviderStubTest#adminChatExecutesVisibleDirectoryToolAndReturnsOnlySafeNamesToModel`: ADMIN provider returns a `list_visible_admin_options` function call, the actual scoped tool callback runs, and its result is sent to the next model request. Assertion confirms only the synthetic visible name returns and no ID/student number/username/email/phone leaks. Focused **1/1**; combined provider/tool suite **37/37**.
- Synthetic chart UI follow-up: added `frontend/test/assistant-chart-focus.test.js`, which failed before adding the chart action-specific `:focus-visible` CSS and passed **1/1** afterward. ego-browser reviewed ADMIN/TEACHER/COUNSELOR/STUDENT history placeholders, synthetic service failure alert, retry recovery, ECharts/data table render, and keyboard focus on chart refresh in all four roles. Each role retained the correct scope label; viewport/document 1348×663 with no horizontal overflow. Evidence index is `docs/evidence/ai-chat/README.md`. Final frontend suite after this CSS/test addition passed **40/40**, Vite build passed with the existing 541.09 kB warning; synthetic API/Vite stopped and 8188/5199 verified closed. This is synthetic UI evidence, not live model or real account/API integration.
- After the full AI database group, expanded `studentProfileUpdateAndDeleteReuseLifecycleValidation` to verify AI delete denies a bound profile with no grades (`STUDENT_ACCOUNT_BOUND`) and preserves its account/profile link; the same case covers grades (`STUDENT_HAS_GRADES`) and successful deletion after explicit unbind. It ran in the latest 54-test AI group.
- Added `AiAdministrativeWriteToolTest#duplicateOrUnknownVisibleNameCannotPrepareAdministrativeDraft`: duplicate and missing visible department names produce the same generic tool response without names/IDs and never call draft preparation. Focused `mvn '-Dtest=AiAdministrativeWriteToolTest' test` passed **1/1**.
- Combined isolated regression after contact-uniqueness fix: fresh MySQL 9.6 schemas `stu_stage4_test_aiwritecontacts` and `stu_ai_test_aiwritecontacts` on 33335; Stage4 `Stage4AccountSecurityMySqlTest` **43/43** plus AI group **48/48** (ScopedQuery 46, HistoricalChart 1, rollback 1), total **91/91**, 0 failures/errors/skips. This run preceded the later test-only role-race assertion and opt-in outage test. All schemas migrated V1–V14 and were dropped; task-owned services stopped, shared MySQL 3306/Redis 6379 untouched.
- Added `ScopedQueryMySqlTest#staffAccountDraftsRejectDuplicateEmailAndPhoneWithoutMutation`. RED reproduced email conflict as generic `AI_REQUEST_CONFLICT`; after adding normalized email/phone prechecks and duplicate-index race mapping in `DomainCreateService`, fresh focused test passed **1/1**. Duplicate email/phone on ACCOUNT_CREATE and contact collision on ACCOUNT_UPDATE return stable `EMAIL_TAKEN`/`PHONE_TAKEN`, preserve existing account data, create no account, and invalidate draft/confirmation.
- Earlier complete AI DB run: fresh `stu_ai_test_stage2chartlimit` + isolated Redis 16423; `ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest` **47/47**, including `ScopedQueryMySqlTest` **45/45**. The expanded read-only role check denies COUNSELOR/STUDENT at all grade-draft phases without changing grade/draft/confirmation state. The chart intent HTTP matrix covers representative role combinations, group/student GPA rejection, student CLASS rejection, and no empty chart after teacher course authorization removal.
- Added `ScopedQueryMySqlTest#chartRefreshRejectsChangedFactsInsteadOfReturningThePriorDataset`: create a distribution ChartSpec, change a source grade through the isolated DB, then GET its chartId. The route returned 409 `AI_SNAPSHOT_STALE` without a ChartSpec payload.
- Added `ScopedQueryMySqlTest#classChartHttpRejectsMoreThanEightVisibleClassesWithoutTruncation`: nine extra synthetic authorized classes plus fixture classes exceed the documented 8-class limit; `POST /charts` returns `AI_LIMIT_EXCEEDED` and no partial dataset.
- Added `ScopedQueryMySqlTest#concurrentStaffAccountDraftsCannotClaimTheSameEmail`: two independently confirmed ACCOUNT_CREATE drafts with distinct business numbers/usernames and the same email race through actual MySQL service transactions. Exactly one account was created, the loser received `EMAIL_TAKEN`, no duplicate/orphan account was present, and draft/confirmation states were EXECUTED/CONSUMED vs INVALIDATED. The committed fixture cleanup deletes only test-schema synthetic records before subsequent methods.
- Added `ScopedQueryMySqlTest#administrativeDraftRoutesDenyEveryNonAdminWithoutMutation`. On a fresh MySQL 9.6 `stu_ai_test_stage2matrix` schema and isolated Redis 16414, the focused test passed **1/1**. TEACHER, COUNSELOR and both STUDENT fixtures attempted management draft prepare/read/details/confirm/execute; the test asserted denial/unavailable outcomes, no student/draft/confirmation mutation, and no sensitive-password failure counter side effect.
- Added `ScopedQueryMySqlTest#administrativeDraftsRejectConcurrentProfileAccountAndGrantChanges`. Fresh `stu_ai_test_stage2race2` + Redis 16418 full AI DB group `ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest` passed **44/44**. Profile, staff account/authVersion and class-grant changes after confirmation each caused `AI_WRITE_DRAFT_STALE`; the concurrent value was preserved and draft/confirmation were invalidated.
- Added `ScopedQueryMySqlTest#chartIntentHttpMatrixEnforcesRoleCombinationScopeAndEmptyData`. On fresh `stu_ai_test_stage2chart2` + Redis 16420, complete AI DB group passed **45/45** (`ScopedQueryMySqlTest` 43/43). Authenticated `/summary` snapshots were followed by actual `POST /charts`: ADMIN/TEACHER/COUNSELOR class comparisons returned scoped category labels and matching record denominators; STUDENT single-person TERM_GPA was accepted; ADMIN aggregate TERM_GPA and STUDENT CLASS were rejected; clearing teacher course authorization produced `AI_CHART_INSUFFICIENT_DATA` with no chart body. The first run failed only because the counselor fixture expectation omitted the second course's record; corrected the expected visible count to 3 and reran the full fresh-schema group successfully.
- Added opt-in `AiWriteLockExpiryMySqlAcceptanceTest#threeFailuresLockForFiveMinutesThenCorrectPasswordWorksAfterExpiry`. Fresh `stu_ai_test_stage2lock` + Redis 16416 passed **1/1** in **312.2 seconds**: three wrong passwords created a lock with near-five-minute Redis TTL, automatic expiry occurred, then the correct password succeeded. This is an explicit opt-in case so the ordinary Maven suite does not silently wait five minutes.
- Earlier same-session fresh AI DB runs passed 43/43, 44/44, 45/45 and 46/46 as the role, race and chart cases were added. The latest authoritative combined result is 47/47 including stale-fact, class-cap and read-only-role cases. The lock-expiry case is a separate isolated run.
- Exact disposable schemas were dropped; task-owned MySQL/Redis instances were stopped and ports 33323/16414, 33324/16415, 33325/16416, 33326/16417, 33327/16418, 33329/16420, 33330/16421, 33331/16422 and 33332/16423 were verified closed. Shared MySQL 3306/Redis 6379 were left untouched. Flyway warned that installed MySQL 9.6 exceeds its verified 8.1 version.
- `mvn '-Dtest=AiProviderStubTest,AiGradeWriteToolTest,AiPermissionExplanationServiceTest' test`: **33/33**; final `node --test frontend/test/*.test.js`: **39/39**; `npm run build` in `frontend/` succeeded with the existing 541.09 kB AssistantChart advisory. The live-model variables `AI_REAL_*` were absent; no external model request or real authenticated account browser/API workflow was run. Full AI-QA remains open.

## Stage 1 isolated rerun (2026-12-11, 13:23–13:30 Asia/Shanghai)

- Created a fresh temporary MySQL 9.6 instance on loopback 33321 and non-persistent Redis on loopback 16412. Used separate empty schemas `stu_stage3_test_matrix20261211` and `stu_stage4_test_matrix20261211`; both migrated V1–V14. No local application configuration or shared service credentials were read.
- Stage 3: `mvn '-Dtest=GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest' test` passed **34/34**. Stage 4: `mvn '-Dtest=Stage4AccountSecurityMySqlTest,Stage4AccountLifecycleMySqlTest,Stage4StudentAdminMaintenanceMySqlTest,AuthCaptchaLoginMySqlTest' test` passed **62/62**.
- Added direct database assertions that non-admin 403 responses for ADMIN class statistics, audit events, and derived-data rebuild leave summary rows, ranking rows, total class headcount, and audit row count unchanged. The focused `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging` passed **1/1**.
- Extended `Stage4AccountSecurityMySqlTest#avatarUploadReadAndRemovalAreBoundToAuthenticatedOwner`: a 2 MiB+1 multipart upload returns 400 `AVATAR_TOO_LARGE`, keeps the prior avatar object key and sole owner asset, and writes the expected failure audit code. Focused rerun on fresh `stu_stage4_test_avatarbound20261211` passed **1/1**.
- Initial Maven test compilation was blocked by a missing AssertJ static import in the current `ScopedQueryMySqlTest` change. Added `assertThatThrownBy` import; no production code changed. The initial command then reached and passed the focused Stage 1 test.
- Dropped only the two test schemas, shut down the temporary services, and verified ports 33321/16412 had no listeners. Recursive deletion of the three task-created `%TEMP%\stu-system-stage1-20261211-{a,b,c}` datadirs was rejected by the automatic safety policy; these disposable directories remain with no running service attached. Flyway warned MySQL 9.6 exceeds its verified version 8.1; Mockito dynamic-agent warnings were also emitted. This run does not close the remaining Stage 1 route/role/range/error/time/concurrency matrix.
- Final fresh-schema rerun after adding the avatar assertion: Stage3 `GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest` **34/34**, Stage4 `Stage4AccountSecurityMySqlTest` **43/43** (the existing avatar test method now contains the oversized-upload case). `target/surefire-reports/TEST-edu.stusystem.service.Stage4AccountSecurityMySqlTest.xml` confirms the avatar method ran. The focused new avatar HTTP scenario separately passed **1/1**.

## Stage 1 read-route authentication and filter errors (2026-12-11)

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging` with real HTTP assertions on fresh `stu_stage3_test_anonymous20261211` / MySQL 9.6 / isolated Redis 16412.
- For ADMIN, TEACHER, COUNSELOR, and STUDENT, `/api/v1/grades?pageSize=101` and `/api/v1/students?pageSize=101` return 400 `INVALID_PAGE`; grade `scoreMin=90&scoreMax=10` returns 400 `INVALID_SCORE_RANGE`. Before/after checks confirm grade facts, student summaries, class rankings, and audit row counts remain unchanged.
- Anonymous GETs to `/grades`, `/students`, `/scope/options`, `/analytics/overview`, `/classes/{classId}/rankings`, `/admin/classes/statistics`, and `/admin/audit-events` each return 401 `UNAUTHORIZED`. Full `GradeConsistencyMySqlTest` passed **27/27**, 0 failures/errors/skips.
- Repeated the complete class after adding the `/students` invalid-page cells on fresh `stu_stage3_test_directoryfilters20261211`: **27/27**, 0 failures/errors/skips. Dropped the exact schema and stopped this run's MySQL/Redis; ports 33321/16412 were closed. This fills only the listed anonymous and invalid-filter read cells; other Stage 1 routes and filter combinations remain open.

## SYS-01 teacher empty-grant HTTP matrix (2026-12-11)

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: after removing all teacher class/course grants, real HTTP `/students`, `/grades`, `/analytics/overview`, and `/scope/options` return empty scope; `/students/{id}/grade-summary` and single/batch grade writes are denied with `SCOPE_DENIED`; export returns header-only XLSX.
- Failure auditing is asserted for single and batch writes. Grade facts, term summaries, and class rankings are unchanged across denied writes. The complete Stage3 class passed **27/27** on fresh `stu_stage3_test_emptyteacheraudit20261211`.
- Exact schema was dropped; isolated MySQL and Redis stopped; ports 33321/16412 closed. This closes the teacher empty-grant slice listed above only.

## SYS-01 counselor empty-grant filter matrix (2026-12-11)

- Expanded `Stage4AccountSecurityMySqlTest#counselorWithNoClassGrantsCannotReadOrWriteOutsideScope`: with zero class grants, default and explicit `classId`/`courseId` requests to students, grades, and analytics remain empty; scope options have no classes. Student summary/rankings return `SCOPE_DENIED`; export returns `ROLE_REQUIRED`; single/batch grade writes return `SCOPE_DENIED`.
- Before/after database assertions verify no grade facts, summaries, rankings, or counselor class grants were added. Full Stage4 Security suite passed **44 total, 43 passed, 1 opt-in skip, 0 failures/errors** on fresh `stu_stage4_test_counselorempty20261211`.
- Exact schema dropped; isolated MySQL/Redis stopped and ports 33321/16412 closed. This covers COUNSELOR empty-grant cells listed above, not all parameter combinations or races.

## SYS-01 class ranking scope and parameter HTTP cells (2026-12-11)

- Enhanced `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: STUDENT requests for another class's term and all-term ranking, and COUNSELOR requests after that class grant is revoked, both return 403 `SCOPE_DENIED`.
- ADMIN, COUNSELOR, and STUDENT requests to term-ranking without required `termId` each return 400 `VALIDATION_ERROR`. Existing TEACHER ranking denial remains 403 `ROLE_REQUIRED`.
- Full Stage3 class passed **27/27** on fresh `stu_stage3_test_rankingsparams20261211`; exact schema dropped and dedicated services stopped, ports 33321/16412 closed. Other invalid IDs/parameters and full ranking role combinations remain open.

## ADM-01 account deletion protection and audit (2026-12-11)

- `Stage4AccountLifecycleMySqlTest#deletingLastActiveAdministratorIsRejected` verifies actual DELETE HTTP returns 409 `LAST_ACTIVE_ADMIN`, retains the only active administrator, writes a FAILURE `ACCOUNT_DELETE` audit row, and adds no SUCCESS delete audit.
- `#deletingAccountBoundToStudentProfileRequiresExplicitUnbind` verifies 409 `STUDENT_ACCOUNT_BOUND`, retains account and both sides of the student binding, writes the corresponding FAILURE audit, and adds no SUCCESS delete audit.
- Extended the same bound-account case: after explicit `PUT /api/v1/admin/students/{id}/account` unlink succeeds, both relationship columns clear and `auth_version` increments; the old bearer returns 401. Subsequent `DELETE /api/v1/admin/accounts/{id}` succeeds, sets `deleted_at`/DISABLED, increments version again, and writes one SUCCESS deletion audit.
- Full lifecycle class passed **12/12** on fresh `stu_stage4_test_unbinddelete20261211`. Schema dropped; task-owned MySQL/Redis stopped and ports 33321/16412 closed.

## ADM-01 concurrent last-admin delete deadlock regression (2026-12-11)

- A new two-thread MockMvc test deleting the two active ADMIN accounts simultaneously first reproduced HTTP 200 + 500 `INTERNAL_ERROR`. The isolated MySQL `SHOW ENGINE INNODB STATUS` deadlock section showed transaction A holding one admin primary row and waiting on B's; transaction B held the other row and waited on A's inside `lockActiveAdministratorIds()`.
- Fixed lock ordering in `IdentityService.changeRole`, `changeStatus`, and `deleteAdminAccount`: acquire the active administrator set in sorted ID order before locking the target account; final-admin checks reuse that locked set. This preserves protection while removing the reverse-order cycle.
- Focused concurrent delete returns one 200 and one 409 `LAST_ACTIVE_ADMIN`, leaving one active administrator and exactly one success plus one failure audit. Fresh lifecycle suite passed **13/13**. Existing concurrent admin-demotion test passed **1/1**. Combined lifecycle/security rerun passed **57 total, 56 passed, 1 opt-in skip, 0 failures/errors**.
- Added a parallel HTTP status-route case: two ADMIN bearers concurrently `PUT /api/v1/admin/accounts/{id}/status` with DISABLED. One succeeds, one returns 409 `LAST_ACTIVE_ADMIN`; exactly one target is DISABLED, one remains ACTIVE, and SUCCESS/FAILURE `ACCOUNT_STATUS_CHANGE` audit counts are one each. Focused status-route test passed **1/1** on an isolated schema.
- Final lifecycle full suite after adding the HTTP status concurrency case passed **14/14** on fresh `stu_stage4_test_accountparallelfinal20261211`; this includes both concurrent delete and concurrent status requests. Schema dropped and task-owned services stopped; ports closed.
- Added a mixed-operation HTTP race: one ADMIN deletes the other while the second concurrently disables the first. The deterministic outcome is one 200 and one 409 `LAST_ACTIVE_ADMIN`; final state has one active and one disabled/deleted target, and cross-action success/failure audit totals are each one. The complete lifecycle class passed **15/15** on fresh `stu_stage4_test_accountcrossrace20261211`.
- A later combined run initially exposed a pre-existing test isolation leak: `fifthFailureAcrossUsernameAndBusinessNumberAliasesLocksAccount` reused stale Redis login failure/lock keys, so its 15-minute TTL assertion observed 641 seconds. The test now deletes only its exact account failure/lock keys before and finally after assertions. This is test-fixture cleanup, not a production policy change.
- After that cleanup, the final forked lifecycle+security rerun passed **59 total, 58 passed, 1 opt-in skip, 0 failures/errors** on fresh `stu_stage4_test_accountcrossfinal20261211`.
- Combined lifecycle + security after the new cross-operation case: **59 total, 58 passed, 1 opt-in skip, 0 failures/errors** on fresh `stu_stage4_test_accountcrossfinal20261211`.
- The first combined attempt hit a missing `TeachingAdminService` argument in the current `AiProviderStubTest.ChatRouteAssertion` test-only lambda call. Passed the existing `teaching` stub into the callback; Maven recompiled all 60 test sources and the combined Stage4 run passed.
- Schemas `stu_stage4_test_accountdeletefix20261211`, `stu_stage4_test_admindemoterace20261211`, `stu_stage4_test_adminstatushttp20261211`, `stu_stage4_test_accountadminrace20261211`, `stu_stage4_test_accountparallelfinal20261211`, and the subsequent `stu_stage4_test_accountcrossrace20261211` / `stu_stage4_test_accountcrossfinal20261211` were dropped; task-owned MySQL/Redis stopped; ports 33321/16412 closed.

## ADM-02 concurrent account identifier HTTP race (2026-12-11)

- Strengthened `Stage4AccountSecurityMySqlTest#concurrentManualAccountCreationMapsIdentifierRaceToOneSuccessAndOneConflict` to capture both HTTP responses for concurrent cross-field claims (`businessNo` in one request equals `username` in the other).
- Asserts exactly one 200 and one 409 with `LOGIN_IDENTIFIER_TAKEN`; one final account, one normalized `iam_login_identifier` entry, and one successful plus one failure `DOMAIN_CREATE` audit for the actor.
- Focused test passed **1/1** on fresh `stu_stage4_test_identifierhttp20261211`. The complete Stage4 Security class in final fresh combined schema `stu_stage4_test_accountcrossfinal20261211` reported **44 total, 43 passed, 1 opt-in skip, 0 failures/errors**.

## ADM-02 concurrent cross-field account identifier HTTP race (2026-12-11)

- Strengthened `Stage4AccountSecurityMySqlTest#concurrentManualAccountCreationMapsIdentifierRaceToOneSuccessAndOneConflict`. Two concurrent ADMIN HTTP requests claim crossing identifiers (`left.businessNo == right.username`) through `/api/v1/admin/accounts`.
- Asserted exactly one 200 and one 409 `LOGIN_IDENTIFIER_TAKEN`; exactly one matching account and one `iam_login_identifier` registry row; exactly one successful and one failure `DOMAIN_CREATE` audit for the ADMIN actor.
- Focused run passed **1/1**; full Stage4 Security passed **44 total, 43 passed, 1 opt-in skip** on fresh `stu_stage4_test_identifierhttp20261211`.
- In the same-session final lifecycle/security run, a test compile failure in `AiProviderStubTest` was traced to a newly required `TeachingAdminService` argument omitted from `ChatRouteAssertion.run`; the existing stub is now passed through. `mvn -DskipTests test-compile` succeeded (60 test sources), then the complete lifecycle/security run passed **59 total, 58 passed, 1 opt-in skip, 0 failures/errors** on fresh `stu_stage4_test_accountcrossfinal20261211` using Surefire fork mode with `-Djdk.net.URLClassPath.disableClassPathURLCheck=true` (the default fork manifest path triggered Windows `'other' has different root`).
- Extended grade-export role verification in the same HTTP test: ADMIN and TEACHER return XLSX MIME with SUCCESS audit; COUNSELOR and STUDENT receive 403 `ROLE_REQUIRED` with per-actor FAILURE audit rows. Complete `GradeConsistencyMySqlTest` on fresh `stu_stage3_test_exportroles20261211` passed **27/27**, 0 failures/errors/skips. Exact schema dropped; temporary services stopped; 33321/16412 closed.

## ADM-14 grade export safety boundaries (2026-12-11)

- `Stage4AccountSecurityMySqlTest#gradeExportUsesScopedFullFilterAndDoesNotRequirePageParameters` now generates 9,975 additional in-scope student/grade facts alongside the existing 25. With exactly 10,000 matching grades, real HTTP export returns XLSX and POI confirms 10,000 data rows. One student name is `=HYPERLINK("https://invalid.example","open")`; the actual output cell remains type `STRING` with literal text.
- The test then inserts one more authorized grade. The 10,001-row export returns 400 `EXPORT_TOO_MANY_ROWS` and the `GRADE_EXPORT` audit row records FAILURE with the same code. ADMIN and TEACHER both pass the 10,000-row XLSX/string-cell assertions and both receive the 10,001-row rejection.
- Added scope sentinels: one grade in an unassigned class but assigned course, and one in the assigned class but unassigned course. TEACHER full export remained at 25 rows with both excluded; ADMIN export returned 27 rows with both included. A combined student/term/class/course/score-range/keyword filter returned the exact target row, and filtering the teacher to a student in the outside class returned a header-only workbook.
- The final complete Stage4 Security class after these additions passed **43/43** on fresh `stu_stage4_test_exportmatrix20261211`, 0 failures/errors/skips. The exact schema was dropped; temporary MySQL/Redis were stopped and ports 33321/16412 closed.
- The isolated export case now also asserts filters one at a time: studentId 1 row; termId/classId/courseId 25 rows; scoreMin 80 gives 15; scoreMax 75 gives 6; keyword `stage4-export-24` gives 1; score range 0..100 gives 25; out-of-scope student/class/course filters return a header-only sheet. Focused case passed **1/1** on fresh `stu_stage4_test_exportfilters20261211`; its schema and temporary services were removed.
- Exact schema was dropped; temporary MySQL/Redis were stopped and ports 33321/16412 closed.

## PRO-07 avatar pixel dimensions (2026-12-11)

- Extended `Stage4AccountSecurityMySqlTest#avatarUploadReadAndRemovalAreBoundToAuthenticatedOwner` with a real multipart request containing a small PNG whose IHDR declares 5,000×5,000 pixels and whose IHDR CRC is valid. The pixel count exceeds the validator's 20,000,000-pixel limit while the upload stays far below 2 MiB.
- The endpoint returned 400 `AVATAR_DIMENSIONS_INVALID`; the prior avatar asset/object key remained unchanged and the failure audit recorded the same code. In the same multipart test, a valid 1-bit PNG of exactly 5,000×4,000 = 20,000,000 pixels was accepted and stored with the exact uploaded byte size. Focused test passed **1/1** on fresh `stu_stage4_test_avatarpixelboundary20261211`.
- After adding the exact-pixel acceptance case, the full `Stage4AccountSecurityMySqlTest` passed **43/43** on fresh `stu_stage4_test_avatarfinal20261211`, 0 failures/errors/skips.
- Exact schema was dropped and temporary MySQL/Redis were stopped; 33321/16412 were closed. This verifies the exact pixel-count boundary for PNG and early rejection above the limit; other supported formats remain open.

## PRO-07 avatar byte-size boundary (2026-12-11)

- The avatar HTTP test inserts a valid CRC `raNd` ancillary PNG chunk to construct a valid small PNG of exactly `AvatarImageValidator.MAX_BYTES` (2 MiB). The real multipart route accepted it and `avatar_asset.size_bytes` equals the exact upload size. The same test verifies 2 MiB+1 returns `AVATAR_TOO_LARGE` and keeps the previously accepted avatar object key/asset.
- Focused `Stage4AccountSecurityMySqlTest#avatarUploadReadAndRemovalAreBoundToAuthenticatedOwner` passed **1/1** on fresh `stu_stage4_test_avatarbyteboundary20261211`; schema dropped, temporary MySQL/Redis stopped, ports 33321/16412 closed.

## PRO-07 supported avatar formats and spoofed content over HTTP (2026-12-11)

- The same real multipart avatar test uploads PNG, JPEG, GIF, and WebP and checks stored content type; final authenticated GET serves the current WebP MIME.
- A valid PNG declared as `image/jpeg` returns 400 `AVATAR_TYPE_INVALID`; a RIFF/WEBP-marked payload that cannot decode returns 400 `AVATAR_CONTENT_INVALID`. Both keep the prior WebP object key/asset and write the matching failure audit code.
- An empty PNG multipart returns 400 `AVATAR_EMPTY`; a nonempty SVG upload returns 400 `AVATAR_TYPE_INVALID`. Both preserve the current WebP object and write matching failure audit rows.
- Focused test passed **1/1** on fresh `stu_stage4_test_avatarmimehttp20261211`. The complete Stage4 Security suite, including all avatar format, byte/pixel boundary, and failure-path additions, passed **43/43** on fresh `stu_stage4_test_avatarformatsfinal20261211`. Exact schemas were dropped and temporary MySQL/Redis stopped; ports 33321/16412 closed.
- After adding empty/SVG denial cases, final full Stage4 Security run passed **43/43** on fresh `stu_stage4_test_avatarfinalmatrix20261211`; schema dropped and task-owned services stopped.

## PRO-04 five-minute sensitive password lock over HTTP (2026-12-11)

- `Stage4AccountSecurityMySqlTest#sensitivePasswordFailuresLockAccountForFurtherAttempts` now checks three wrong HTTP attempts create failure count 3 and a 240–300 second lock TTL. A correct password while locked still returns 429 `SENSITIVE_VERIFICATION_LOCKED`; the failure counter and password hash are unchanged and the lock TTL is not extended.
- Added opt-in `#sensitivePasswordVerificationUnlocksAfterFiveMinutesOverHttp`, gated by `SENSITIVE_PASSWORD_LOCK_EXPIRY_ACCEPTANCE=true`. On fresh `stu_stage4_test_sensitiveexpiryhttp20261211` plus dedicated Redis 16412, three invalid password requests created the lock; an in-lock correct request remained 429. The test waited **311.2 seconds** for Redis expiration, then the real HTTP route accepted the correct password and cleared both keys. Focused result **1/1**.
- Exact schema dropped; temporary MySQL/Redis stopped; 33321/16412 closed. The timed test is opt-in so regular Stage4 suites do not wait five minutes unless explicitly requested.
- Verified regular-suite behavior without the opt-in variable: fresh `stu_stage4_test_sensitiveregular20261211` full `Stage4AccountSecurityMySqlTest` completed **44 total, 43 passed, 1 skipped, 0 failures/errors**; the sole skip is the five-minute HTTP expiry test. Schema dropped and task-owned services stopped; ports closed.

## QA-22 ADMIN profile error and keyboard recovery (2026-12-11)

- Fixed the profile route's non-401 load failure handling: it now persists `pageLoadError` instead of only showing a transient toast. The profile view renders a `role=alert` retry control and a polite loading announcement; retry focus has a 2px outline.
- ego-browser 2.2.1 exercised the actual Vue page as a synthetic ADMIN against loopback Vite 5198 and stub API 8189. The profile endpoint returned 503 on the controlled request, then a keyboard Tab reached Retry and Enter recovered the profile. Viewport was 1348×663, document width 1333. The recovered profile showed synthetic email/phone data. No real identity, API, MySQL, Redis, or business write was involved.
- Screenshots: `docs/evidence/stage5/role-state/qa22-admin-profile-populated-2026-12-11.png`, `qa22-admin-profile-failure-2026-12-11.png`, `qa22-admin-profile-retry-keyboard-2026-12-11.png`, `qa22-admin-profile-recovered-2026-12-11.png`.
- `node --test frontend/test/*.test.js`: **39/39**; `npm run build` succeeded with the existing AssistantChart 541.09 kB chunk warning; `git diff --check` passed. Maven was not run because this change is frontend-only. This is one synthetic role/page slice and does not close QA-22.

## QA-22 four-role dashboard trend states (2026-12-11)

- ego-browser 2.2.1 exercised the actual Vue dashboard once for each ADMIN, TEACHER, COUNSELOR, and STUDENT synthetic identity against loopback Vite 5198 and `qa22-dashboard-roles-api.mjs` on 8189. For every role the browser asserted the role scope label, role-appropriate scope filter controls, ordered two-term data, empty summary semantics, and the failure/retry sequence. COUNSELOR retains the course filter control but receives an empty course option list; STUDENT sees only the term filter.
- Each role's populated, 1.3-second delayed loading, successful empty result, 503 failure, keyboard-focused retry, and recovered populated view was captured. During loading/failure old summary metrics and trend rows were absent. Empty response showed record count 0, undefined metrics as em dashes, and the empty trend message. Actual Tab traversal reached Retry; computed focus was `rgb(160, 207, 255) solid 2px` with 1px offset; Enter recovered the view. Viewport 1348×663; document width 1333 (less than viewport).
- Screenshots are indexed by role and state in `docs/evidence/stage5/role-state/README.md`; the 24 files are named `qa22-{admin|teacher|counselor|student}-dashboard-trend-{populated|loading|empty|failure|retry-keyboard|recovered}-2026-12-11.png`. All data and labels were synthetic; no real account/API, DB/Redis, or writes were used.
- This closes only the tested dashboard trend states. It does not verify the real API in the browser, summary-model behavior, filter races, or the full QA-22 matrix. No product code changed in this browser-only slice; no tests/build were rerun for it.

## QA-22 COUNSELOR profile states and stale-contact clearing (2026-12-11)

- Browser review found that a failed profile refresh showed an alert but retained the previous email/phone. `RoleWorkspace.vue` now clears cached contact/date/availability and avatar-preview state when a profile load begins; a non-401 failure remains visible with Retry. This avoids showing prior contacts as current after a failed refresh.
- ego-browser 2.2.1 exercised the COUNSELOR workspace against loopback Vite 5198 and the synthetic API fixture on 8189. Verified populated profile; delayed request with `role=status` and old email/phone cleared; 503 persistent alert with empty contact fields; actual Tab traversal to Retry with a visible 2px outline and Enter recovery; contact PATCH 400 preserving entered email and showing server text; password verification 429 lock notice while token remains and password input is cleared. Viewport 1336×651. No real account/API, DB/Redis, or business write was used.
- Screenshots: `docs/evidence/stage5/role-state/qa22-counselor-profile-{populated,loading,failure,retry-keyboard,recovered,contact-error,password-lock}-2026-12-11.png`.
- `node --test frontend/test/*.test.js`: **40/40**; `npm run build` succeeded with the existing AssistantChart 541.09 kB chunk warning; `git diff --check` passed. Maven was not run for this frontend-only change. This closes only the listed COUNSELOR profile slice; avatar failure, 401 expiry and full QA-22 remain open.

## QA-22 TEACHER grade-list states and fixed-column overlap (2026-12-11)

- Synthetic TEACHER ego-browser covered a populated authorized-scope row, 1.3-second delayed refresh, successful empty result, 503 alert, keyboard Tab to Retry, and Enter recovery. During loading/failure the old grade row/count did not remain. No grade was submitted. Viewport was 1336×651; document width 1321.
- Visual review found that at the 981px grade-table viewport, 1110px of declared columns caused the fixed-right operation column to cover part of Score and all of GPA. `RoleWorkspace.vue` now uses 930px combined stable column widths and overflow tooltips for long identifier/name/course/term fields. Replayed browser DOM geometry confirmed `scrollWidth=clientWidth=981`, GPA right edge equals operation left edge at 1153px, and the screenshot shows every value/action fully visible.
- Screenshots: `docs/evidence/stage5/role-state/qa22-teacher-grades-{populated,loading,empty,failure,retry-keyboard,recovered}-2026-12-11.png`. Fixture is local synthetic only; no real API/account/database/Redis or writes.
- Full `node --test frontend/test/*.test.js`: **41/41**; `npm run build` passed with the existing AssistantChart 541.09 kB chunk warning; `git diff --check` passed. Maven was not run. The evidence does not cover real API browser loading/failure or teacher grade submission/import flows.

## QA-22 synthetic login submission and four roles (2026-12-11)

- ego-browser 2.2.1 exercised the actual Vue login form at `http://localhost:5200` against the synthetic-only fixture on `127.0.0.1:8189`. Invalid credentials produced the generic message, retained the identifier, cleared password/CAPTCHA answer, loaded a distinct new challenge image, and left token unset. Keyboard Tab order was username → password → CAPTCHA → refresh → submit.
- The same form then submitted a synthetic valid challenge for ADMIN, TEACHER, COUNSELOR, and STUDENT in turn. Each login mounted the actual RoleWorkspace; local synthetic token/user role matched the expected navigation. The script logged out through the UI between roles and ended on the unauthenticated form. No real identity, credential, CAPTCHA service, DB, Redis or external API was used. CAPTCHA pixels were blurred in login screenshots and no answer was recorded in browser output.
- Evidence: `docs/evidence/stage5/role-state/qa22-login-keyboard-submit-order-2026-12-11.png`, `qa22-login-invalid-credentials-recovery-2026-12-11.png`, and `qa22-{admin,teacher,counselor,student}-login-success-synthetic-2026-12-11.png`.
- This verifies frontend login submission/recovery against a deterministic synthetic challenge only. It does not replace real HTTP authentication, captcha expiry/reuse/limit or Redis outage tests.

## QA-22 TEACHER grade-entry required-fields rejection (2026-12-11)

- ego-browser opened the actual synthetic TEACHER grade-entry page. Starting at the student selector, Tab reached Save with a visible Element Plus focus ring; Enter submitted the empty form to the synthetic API and received 400 `SYNTHETIC_GRADE_REQUIRED`. The readable error toast appeared, the entry panel remained mounted, and the pre-existing synthetic grade row count stayed at one. No grade was created or modified.
- Screenshots: `docs/evidence/stage5/role-state/qa22-teacher-grade-write-keyboard-save-2026-12-11.png`, `qa22-teacher-grade-write-required-fields-2026-12-11.png`. Synthetic API/Vite only; valid grade create, conflict, batch and workbook UI paths remain open.

## QA-22 ADMIN grade-entry required-fields rejection (2026-12-11)

- Synthetic ADMIN browser opened the actual grade-entry page, traversed by Tab from the student selector to Save, and pressed Enter with required values missing. The loopback API returned synthetic 400; the user-facing required-fields toast appeared, the form remained mounted, and the existing synthetic row count stayed at one. No grade write occurred. Focus was visible at `rgb(160, 207, 255) solid 2px` with 1px offset.
- Screenshots: `docs/evidence/stage5/role-state/qa22-admin-grade-write-keyboard-save-2026-12-11.png`, `qa22-admin-grade-write-required-fields-2026-12-11.png`. This complements the TEACHER slice; successful writes and conflict/batch/import UI states remain open.

## QA-22 TEACHER populated grade conflict feedback (2026-12-11)

- ego-browser exercised the actual TEACHER grade-entry controls: selected a synthetic authorized student, course, term, entered score 88 and credit snapshot 3, then submitted. The synthetic endpoint returned 409 with a conflict message; the toast was shown, selected IDs and numeric inputs remained populated, and the original one-row grade list did not change. No grade write occurred.
- Screenshot: `docs/evidence/stage5/role-state/qa22-teacher-grade-write-conflict-2026-12-11.png`. This validates synthetic conflict presentation/preservation only, not a real optimistic-lock conflict or successful write.

## QA-22 ADMIN teaching catalog loading and retry (2026-12-12)

- Actual Vue ADMIN page was exercised with four populated synthetic directories. On a 1.3-second delayed course request, all four old tables cleared, a polite loading status appeared, and counts became unknown. On 503, a persistent alert replaced the transient-only behavior; old rows stayed cleared and empty-text distinguished unavailable data from a successful empty directory. Tab reached Retry with `2px solid rgb(127, 36, 27)`/2px offset; Enter reloaded and restored one row in each directory.
- This fixes a demonstrated QA-22 gap: directory fetch errors previously used only a short toast while retaining prior rows/counts with no retry control. The global catalog error/retry is shared across the atomic four-resource `Promise.all`; only a successful complete load mounts directory tables. Individual resource partial success is deliberately not shown as current data.
- Screenshots `qa22-admin-catalog-{populated,loading,failure,retry-keyboard,recovered}-2026-12-12.png` are indexed in the role-state README. Loopback synthetic API/Vite only; no real account/API, DB/Redis or catalog writes.
- Full `node --test frontend/test/*.test.js`: **45/45**; `npm run build` succeeded with the existing AssistantChart 541.09 kB warning; `git diff --check` passed. No new source-regex test was added. Directory CRUD validation and other ADMIN catalog states remain open.

## QA-22 ADMIN teaching catalog detail failure, validation and Escape

- ego-browser 2.2.1 exercised the actual ADMIN catalog UI against synthetic GET/PATCH routes. A one-shot detail GET 503 closed the incomplete dialog, displayed the service error, kept the catalog page usable and restored focus to the row trigger. A subsequent GET loaded the department detail; empty-name PATCH 400 kept the dialog and draft visible with the API validation message. Escape then closed the dialog and returned focus to the originating row button with a visible outline.
- Screenshots: `docs/evidence/stage5/role-state/qa22-admin-catalog-detail-{failure,loaded,validation,escape}-2026-12-12.png`. No real API/account, DB/Redis or catalog mutations were used.
- This browser-only slice changed no product code and did not rerun the test suite; the same-session frontend full-suite/build results are recorded in the catalog list-recovery entry. Real API optimistic concurrency and resource-specific forms remain open.

## QA-22 ADMIN teaching catalog add-form validation and keyboard

- ego-browser opened the actual ADMIN add-department/class/course/term forms and submitted each with the required identifier absent. Each synthetic API 400 showed its matching error, kept the dialog open, and left the four existing directory rows unchanged.
- The add-department keyboard path Tabbed to Save with visible focus, stayed in the dialog through a further Tab/Shift+Tab cycle, and Escape returned focus to the opening button. Screenshots are indexed in the role-state README.
- Synthetic API/Vite only; no create request succeeded. No product source or automated test changed. Real API valid-create/conflict/concurrency paths and other create-form keyboard states remain open.

## QA-22 four-role profile 401 recovery (2026-12-11)

- The synthetic API returned 401 for the profile route after each ADMIN, TEACHER, COUNSELOR, and STUDENT workspace was mounted. The actual Vue app returned to login, cleared token/user, retained that role's identifier, cleared password and CAPTCHA answer, and loaded a fresh challenge image (`naturalWidth > 0`). All four cases were asserted in ego-browser; CAPTCHA pixels were blurred in screenshots.
- Screenshots: `docs/evidence/stage5/role-state/qa22-{admin,teacher,counselor,student}-profile-session-expired-2026-12-11.png`. Synthetic loopback only; real authVersion mutation, Redis revocation and outage cases remain outside this browser slice.

## QA-22 forced first password change rejection and keyboard (2026-12-12)

- ego-browser 2.2.1 exercised the actual forced-change Vue route at 1348×663 with a synthetic TEACHER marked `mustChangePassword` against loopback API/Vite fixtures.
- Verified route gating replaces the workspace; Tab order traverses current password, new password, confirmation, and submit, with visible submit focus. Enter on mismatched new passwords shows client validation, preserves the new values, and sends no request. A matching new password with synthetic current-password rejection shows the error while preserving all three values and the session on the forced-change page.
- A subsequent valid synthetic change succeeded. The actual Vue app cleared token/user, displayed the re-login prompt, and returned to login. The fixture accepted the new synthetic password for a second login; the TEACHER workspace then mounted with the forced-change gate cleared and populated trend data. Screenshots `qa22-forced-password-success-logout-2026-12-12.png` and `qa22-forced-password-relogin-new-password-2026-12-12.png` show these states; CAPTCHA is blurred in the login capture.
- Browser run used ego-browser 2.2.1 at 1348×663, document width 1333 after dashboard load. Fixture keeps the changed synthetic password in process memory only; no real account/password/API/DB/Redis was used and no credential was captured in screenshots. This verifies UI flow only, not actual server password persistence, authVersion/token mutation, or rate-limit timing. QA-22 remains open.
- A later artifact audit confirmed all 36 explicit PNG filenames in the QA-22 matrix exist and visually inspected the four 2026-12-12 forced-change screenshots: fields are masked, visible errors/focus are legible, and no form clipping was observed. This is screenshot review, not a new browser interaction or a broader visual/accessibility pass.

## QA-22 frontend regression checkpoint (2026-12-12)

- `node --test test/*.test.js`: **45/45 passed**, 0 failures or skips.
- `npm run build`: succeeded with Vite 5.4.21; `AssistantChart` output is 541.09 kB (gzip 185.55 kB), retaining the >500 kB advisory.
- No browser interaction was run in this checkpoint: the current session lacks an ego-browser TaskSpace API and the visible desktop Chrome is on an unrelated site. These frontend checks do not close any page/state cell; QA-22 remains open.

## QA-22 COUNSELOR grade-page session expiry (2026-12-12)

- ego-browser 2.2.1 loaded the actual COUNSELOR class-grades page with one synthetic assigned-class row at 1348×663. Replaced the browser storage bearer with a synthetic expired value and used the page filter to issue the real Vue `/grades` request; the loopback fixture returned 401.
- The app returned to login with “登录已过期，请重新登录”, cleared token/user, password and CAPTCHA answer, retained the canonical identifier `qa-counselor-trend` from `/me`, and loaded a new CAPTCHA image. CAPTCHA pixels are blurred in the expiry screenshot.
- Evidence `qa22-counselor-grades-{before-session-expiry,session-expired}-2026-12-12.png`. Synthetic only; this verifies frontend 401 recovery after a grade-page request, not real revocation/authVersion/Redis behavior. Broader QA-22 remains open.

## QA-22 STUDENT profile loading and failure layout (2026-12-12)

- ego-browser 2.2.1 loaded the actual STUDENT profile against the synthetic fixture at 1348×663. A 1.3 second `/me/profile` delay showed the polite loading status and cleared previously loaded email/phone. The first visual capture revealed the status element occupied one profile grid cell, moving the profile card and pushing the password card below it.
- Updated `role-workspace.css` so profile loading and error banners span the grid's two columns. Repeated browser assertions measured the loading status across the grid width and both cards aligned in one row. A synthetic 503 showed the full-width alert with empty old contact fields; clicking Retry restored the synthetic profile and cleared loading/error states.
- Screenshots are indexed in the role-state README. Frontend suite `node --test test/*.test.js`: **45/45 passed**, no skips/failures. `npm run build` succeeded; AssistantChart 541.09 kB warning remains. No real API/account/DB/Redis was used; only the STUDENT profile UI slice is closed.

## QA-22 ADMIN profile delayed load (2026-12-12)

- ego-browser 2.2.1 mounted a synthetic ADMIN profile at 1348×663, then revisited it with a 1.3 second `/me/profile` delay. The actual Vue page announced loading, cleared prior email/phone, and restored both when the request settled.
- DOM geometry confirmed the loading status spans the full 1050px profile grid and the profile/password cards keep matching top coordinates. This verifies the shared two-column layout fix with ADMIN as a second role. Screenshots are indexed in role-state README.
- Synthetic API/Vite only; no product code changed and no tests/build rerun this browser-only pass. Other ADMIN profile states remain open.

## QA-22 ADMIN contact update rejection (2026-12-12)

- ego-browser 2.2.1 filled synthetic ADMIN profile email/phone values and submitted `/me/contact`; the loopback fixture returned 400. The actual Vue page showed the error and retained both entered values, profile form and ADMIN session.
- Screenshot `qa22-admin-profile-contact-error-2026-12-12.png` is indexed in role-state README; viewport 1348×663. Values were synthetic.
- This verifies UI error preservation only, not real contact validation/uniqueness or persistence. No source/test/build changes in this browser-only pass.

## QA-22 ADMIN username availability feedback (2026-12-12)

- The actual ADMIN profile page checked the current synthetic username and rendered “已占用”; after editing the field to a new synthetic name, the second check rendered “可用”. Each field value remained visible, and the ADMIN session stayed mounted. No username update/PATCH was sent.
- Screenshots are indexed in the role-state README. Availability response came from the loopback synthetic fixture; this is UI feedback evidence only, not real account-directory lookup, concurrent uniqueness or rename/login acceptance.

## QA-22 COUNSELOR AI session-list delayed loading (2026-12-12)

- Ego-browser delayed the synthetic AI conversation-list response by 3 seconds. Initial inspection showed the session sidebar blank: `v-loading` on the empty list had no visible spinner or text.
- Added an explicit polite `role=status` message while `historyBusy` and a minimum session-list height. Replayed the actual COUNSELOR AI workspace: during the request, “正在读取会话…” was visible with no false empty state; after response, the synthetic session and history chart placeholder rendered and the loading status cleared.
- Evidence `qa22-counselor-ai-sessions-{loading,recovered}-2026-12-12.png`. Fixture is loopback-only; no live model/account/API/DB/Redis. The fix changes `AssistantView.vue` and `role-workspace.css`; frontend suite/build verification is recorded in the current session entry below.
- After the UI fix, `node --test test/*.test.js` passed **45/45** with 0 failures/skips; `npm run build` succeeded. Vite retains the AssistantChart 541.09 kB chunk warning (185.55 kB gzip).

## QA-22 STUDENT AI session-list delayed loading (2026-12-12)

- Replayed the same delayed-list scenario as synthetic STUDENT. During 2.5s delay the actual AI page showed the polite loading status, no session row, and no false empty state. After response a synthetic owned conversation/history placeholder appeared and the loading message cleared; restored permission text retained STUDENT self-only scope.
- Screenshots are indexed in the role-state README. This verifies the shared UI under a second read-only role; no model/real API/account/database/Redis was used.

## QA-22 COUNSELOR AI session-list failure and keyboard recovery (2026-12-12)

- RED in the actual Vue page with a synthetic 503: an Element toast appeared, then the session sidebar also rendered “暂无会话”, incorrectly presenting a failed request as a successful empty list.
- Added persistent `sessionsLoadError` handling and a retry button in the session sidebar; the empty state is suppressed while the error exists. Replayed 503 in Ego: the alert stayed visible. Real Tab traversal from page start reached Retry with `:focus-visible` and a 2px solid outline; Enter cleared the error, exposed the loading status for a delayed retry, then restored the synthetic session/history. No false empty state remained.
- Screenshots `qa22-counselor-ai-session-list-{failure,retry-loading,recovered}-2026-12-12.png`. The fix changes `AssistantView.vue` and `role-workspace.css`; full frontend suite/build results for this source change are recorded in TASKS below. Synthetic loopback only; no real model/account/API/DB/Redis.

## QA-22 STUDENT AI session-list failure recovery (2026-12-12)

- Replayed the same synthetic 503/Retry flow as STUDENT. The session sidebar retained the error alert without rendering a false empty state and preserved the self-only permission description.
- Actual Tab traversal from page start reached Retry with `:focus-visible` and a 2px outline. Enter produced the polite loading status; after the delayed success response, the owned session and historical chart placeholder returned and both error/loading states cleared.
- Screenshots indexed in role-state README. This confirms the shared failure/retry behavior in a second role using synthetic loopback only; no live model or real API/account/database/Redis was used.

## QA-22 ADMIN AI session-list failure recovery (2026-12-12)

- Replayed the synthetic session-list 503 in the actual ADMIN AI page. The persistent alert appeared without an empty-state false positive; ADMIN permission text and composer remained mounted.
- Tab from page start reached Retry with a visible 2px outline. Enter showed loading status and restored the owned synthetic session/history; the error and empty states cleared.
- Screenshots are indexed in role-state README. Loopback synthetic only; no model/real account/API/DB/Redis was used.

## QA-22 TEACHER AI session-list failure recovery (2026-12-12)

- Replayed the synthetic session-list 503 in a TEACHER workspace. The session sidebar retained a visible error alert without a false empty state, while teacher class/course-intersection scope text and the composer remained available.
- Keyboard Tab reached Retry with a visible 2px ring. Enter showed the loading status and restored the synthetic owned session/history; the error and empty states cleared.
- Screenshots are indexed in the role-state README. Synthetic loopback only; no live model or real API/account/database/Redis was used.

## QA-22 ADMIN grade-list session expiry (2026-12-12)

- ego-browser 2.2.1 loaded the synthetic ADMIN grade list, armed a one-time 401 for `/grades`, and clicked the page filter. The actual Vue app returned to login with the expiry message, removed token/user, cleared password and CAPTCHA answer, retained canonical identifier `qa-admin-trend`, and loaded a new CAPTCHA image.
- Screenshots `qa22-admin-grades-{before-session-expiry,session-expired}-2026-12-12.png`; CAPTCHA pixels are blurred in the expiry capture. Synthetic loopback only; this does not validate real authVersion revocation, Redis failure or credential mutation timing.

## QA-22 COUNSELOR avatar read failure recovery (2026-12-12)

- The synthetic COUNSELOR profile returned a non-null avatar marker; the actual Vue page then received 503 from `/me/avatar`. It showed the default avatar and “头像暂时无法读取，已显示默认头像” warning while keeping identity, email, phone and session active; no generic profile failure or logout occurred.
- Screenshot `qa22-counselor-profile-avatar-read-failure-2026-12-12.png` indexed in role-state README. Synthetic loopback only; no actual avatar storage/API/account/database/Redis was used. Upload/replacement/removal failure paths remain separate.

## QA-22 COUNSELOR student-directory session expiry (2026-12-12)

- Loaded two synthetic assigned-class rows in the actual Counselor student directory, armed a one-time 401 for `/students`, and used the page Filter control to issue the request. The app returned to login, displayed the expiry message, cleared token/user, password and CAPTCHA answer, retained canonical identifier `qa-counselor-trend`, and loaded a new CAPTCHA.
- Screenshots `qa22-counselor-students-{before-session-expiry,session-expired}-2026-12-12.png`; CAPTCHA pixels are blurred in the expiry capture. Loopback synthetic only; no real authVersion/revocation/Redis behavior was tested.

## QA-22 TEACHER profile delayed load (2026-12-12)

- ego-browser 2.2.1 loaded a synthetic TEACHER profile, revisited it with a 1.3 second `/me/profile` delay, and observed the polite loading state, cleared stale email/phone, and restored profile fields after the response.
- DOM geometry confirmed the full-width loading banner and side-by-side profile/password panels (both 1050px grid width; aligned panel tops). Screenshots are indexed in role-state README; viewport 1348×663.
- Synthetic API/Vite only, no product code changed, and no tests/build rerun during this browser-only check. This closes only the TEACHER profile delayed-load slice.

## QA-22 ADMIN teaching catalog term conflict (2026-12-12)

- ego-browser 2.2.1 submitted a fully populated synthetic term form in the actual ADMIN Vue page. The loopback fixture returned 409 `SYNTHETIC_CATALOG_CONFLICT`; the alert appeared, dialog stayed open, all four entered values were retained, and all four catalog directories remained byte-for-byte equivalent in their visible row text/counts.
- Screenshot `qa22-admin-catalog-term-conflict-2026-12-12.png` is indexed in role-state README. Synthetic only; this verifies UI handling of a conflict response, not a real uniqueness constraint or successful create. No product code/test/build changes in this browser-only pass.

## QA-22 ADMIN single grade create success (2026-12-12)

- ego-browser 2.2.1 exercised the actual ADMIN grade form: selected synthetic student/course/term, submitted 91 points and 3 credits, observed the success toast, cleared form, and list refresh to two rows including the new second-term record.
- Screenshots `qa22-admin-grade-write-success-{form,rows}-2026-12-12.png`. Fixture success mode is explicit and stores only a synthetic row in memory; default conflict behavior remains unchanged. No real API/database/Redis write was used.
- This closes the ADMIN UI single-create success slice only. Persistent API success, TEACHER success, duplicate/version conflict, batch and import remain open. No product source changed; this browser-only pass did not rerun tests/build.

## QA-22 ADMIN complete grade-form conflict (2026-12-12)

- Submitted a fully populated synthetic ADMIN single-grade form (student, course, second term, score 93, credits 3). The loopback fixture returned 409; the actual Vue page displayed “合成成绩冲突，未保存”, retained all selections/values, and kept the baseline grade list at one row.
- Screenshot `qa22-admin-grade-conflict-preserved-2026-12-12.png`. Synthetic UI path only; this is not evidence of real duplicate/version conflict handling or database side effects. No source/test/build changes in this browser-only pass.

## QA-22 TEACHER single grade create success (2026-12-12)

- ego-browser 2.2.1 mounted the synthetic TEACHER grade-entry page and selected its one authorized student/course option and the second synthetic term. Submitting 92 points/3 credits showed “成绩已保存”, reset the form and refreshed the list from one row to two with the new second-term record.
- Screenshots `qa22-teacher-grade-write-success-{form,rows}-2026-12-12.png`. The QA fixture stores the successful row in process memory only; no real API/database/Redis or product write was used.
- This closes only the TEACHER UI single-create success slice. Server-side authorization/persistence, batch and import remain separate. No product code changed and tests/build were not rerun this browser-only pass.

## QA-22 TEACHER two-row grade batch success (2026-12-12)

- ego-browser 2.2.1 filled two batch rows for two synthetic students in the same authorized class/course intersection, with distinct terms and scores (84 and 96; 3 credits each). The pre-submit screenshot confirms both complete rows with dropdowns closed.
- Batch submission showed “成绩批次已保存”, closed the dialog and cleared batch rows. The visible grade list refreshed from one row to three, showing both new term/student/score combinations.
- Screenshots `qa22-teacher-grade-batch-{filled,success-rows}-2026-12-12.png`. QA fixture keeps the new rows in process memory only; no real server/database write or atomicity claim. ADMIN batch, API persistence, import, and batch failure/rollback remain open.

## QA-22 TEACHER incomplete grade batch rejection (2026-12-12)

- Submitted a two-row TEACHER batch with the first row's score blank and the second row complete. The synthetic fixture returned 400 and the page showed its batch-completeness error. The dialog remained open with both rows/selections/values preserved; the original one-row grade list remained unchanged.
- Screenshots `qa22-teacher-grade-batch-{invalid-row,rejected-preserved}-2026-12-12.png`. This browser slice verifies UI error retention and no synthetic list mutation. It does not prove actual server/DB rollback or batch atomicity; those remain in the HTTP/DB acceptance matrix.

## QA-22 ADMIN two-row grade batch success (2026-12-12)

- ego-browser 2.2.1 submitted two synthetic ADMIN batch rows for separate students and terms. The page showed the batch-success message, closed the dialog, left the single-entry form reset, and refreshed the grade list from one to three rows with both submitted records.
- Screenshots are indexed in the role-state README. The test fixture stores rows in process memory; this verifies ADMIN UI handling only, not the real server batch endpoint, transaction atomicity or Excel import. No product-source code changed and tests/build were not rerun in this browser-only slice.

## QA-22 forced password change pending state (2026-12-12)

- ego-browser 2.2.1 used a 1.3 second synthetic `/me/password` response delay on the forced-change TEACHER route. During saving, the update button showed loading/disabled, logout was disabled, all three masked inputs remained populated, the workspace stayed gated, and no error appeared.
- Pressing Enter again in the confirmation field during the pending request left the fixture request count at one. On success, token/user were cleared and the UI returned to login with the password-updated prompt and a fresh CAPTCHA; screenshot CAPTCHA pixels are blurred.
- Evidence is indexed in role-state README. Synthetic loopback only; no real credential/API/DB/Redis. This checks the pending UI and browser duplicate-submit guard, not server-side concurrency/rate-limits or persistent password state.

## QA-22 local administrator recovery browser applicability

- The administrator recovery path is the local-profile `recover-admin` startup command documented in `README.md` and guarded in `StudentSystemApplication`; it is not exposed as a RoleWorkspace page. Browser state/keyboard cells are N/A by design. Password requirements, local-profile enforcement, single-active-admin guard, `authVersion` invalidation, and any automated recovery test remain a Stage 1/local-command verification concern, separate from QA-22. Recovery input or output secrets must not be captured.

## Full local regression (2026-12-11)

- Runtime: Java 23.0.1, Maven 3.9.13, Node frontend dependencies from the checked-in lockfile.
- Frontend: `node --test frontend/test/*.test.js` passed **37/37**; `npm run build` passed. Vite reports the existing `AssistantChart` chunk above 500 kB.
- Backend: the first `mvn test` attempt had five CAPTCHA Redis errors because its dedicated endpoint on 16379 was not running. Started an isolated Redis process bound only to `127.0.0.1:16379` (no persistence), then reran the complete suite: **317 tests, 0 failures, 0 errors, 142 skipped**. CAPTCHA Redis lifecycle tests passed 6/6 and Redis rate-limit tests ran against that disposable instance.
- Database integration was not configured for this run: no `MYSQL_TEST_*`/`AI_MYSQL_TEST_*` variables were supplied, so Stage 3/4 and AI MySQL tests were skipped by their schema guards (including `ScopedQueryMySqlTest`, 40 skipped). No credentials were read from local configuration, and shared MySQL 3306/Redis 6379 were not used for test writes.
- This run establishes full unit/provider-stub/frontend regression only. It does not close the remaining isolated MySQL role matrix, real-model AI tool selection, or full role/page browser acceptance documented in `TASKS.md` and `REMAINING-WORK.md`.

## Isolated MySQL integration continuation (2026-12-11)

- Started a fresh MySQL 9.6 instance with a new temporary datadir, bound only to `127.0.0.1:33317`, and a disposable Redis instance bound only to `127.0.0.1:16410`. No local application config or shared service credentials were read. Three fresh schemas applied Flyway V1–V14.
- Stage 3: `GradeConsistencyMySqlTest` **27/27** and `TeachingCatalogAdminMySqlTest` **7/7** passed on `stu_stage3_test_cont20261211`.
- Stage 4: `Stage4AccountSecurityMySqlTest` **43/43**, `Stage4AccountLifecycleMySqlTest` **12/12**, `Stage4StudentAdminMaintenanceMySqlTest` **4/4**, and `AuthCaptchaLoginMySqlTest` **3/3** passed on `stu_stage4_test_cont20261211`.
- AI: `ScopedQueryMySqlTest`, `HistoricalChartFactsMySqlTest`, and `AiGradeWriteRollbackMySqlTest` passed **42/42** on `stu_ai_test_cont20261211`.
- One initial combined Stage 4 command included `TeachingCatalogAdminMySqlTest`, which correctly skipped 7 cases because it requires the Stage 3 schema prefix. Reran that class with the Stage 3 fixture; all 7 passed. Do not count the skipped attempt as coverage.
- Cleanup dropped only the three named disposable schemas and gracefully stopped the two task-owned loopback services. Ports 33317 and 16410 were verified closed. Shared MySQL 3306 and Redis 6379 were not used for writes or stopped. MySQL 9.6 produced the documented Flyway verified-version warning (8.1).
- These isolated integration suites close the listed test runs only. Full SYS-01 endpoint/role combinations, AI real-model and real-account browser flows, and QA-22 remaining pages/states remain open.

## AI-WRITE three resource groups and full regression (2026-12-11)

- Final fresh MySQL 9.6 schema `stu_ai_test_aiwritefinal4` on 33317 and isolated Redis 16410 applied Flyway V1–V14. The AI `ScopedQueryMySqlTest` Surefire class result in the complete `mvn test` run was **40/40**, 0 failures/errors/skips. This includes existing grade draft security/idempotency cases and new profile CRUD/guard including student-number update, staff account create/status/delete/transient-password, scope-set replacement, and AI tool schema coverage.
- Provider/tool-focused `mvn '-Dtest=AiProviderStubTest,AiGradeWriteToolTest,AiPermissionExplanationServiceTest' test`: **33/33**. ADMIN OpenAI-compatible request includes eight profile/account/scope draft tools; input schema excludes student/account identifiers, contacts, current/temporary passwords, and confirmation token.
- Frontend `node --test frontend/test/*.test.js`: **37/37**. `npm run build` succeeded; existing AssistantChart 541 kB chunk warning remains.
- Full `mvn test` on the same fresh AI schema and isolated Redis: **317 tests, 0 failures, 0 errors, 100 skipped**. Stage3/Stage4 database suites and opt-in real-model/disconnect cases remain skipped by their guards; the AI MySQL suite ran. Build emitted existing Spring AI deprecation, Mockito agent, and Flyway MySQL 9.6 vs verified 8.1 warnings.
- ego-browser 2.2.1 checked the local ADMIN workspace at 1348×663 with a synthetic API/Vite fixture: student ID supplementation saves before confirmation; the confirmation summary contains the supplemented profile; staff identifier controls are distinct from the temporary-password confirmation field; keyboard focus has a visible 2px outline. Captures: `evidence/ai-write/admin-drafts-incomplete-viewport.png`, `student-confirmation-dialog.png`, `account-temporary-password-dialog.png`. This is synthetic UI evidence only, not real API/browser integration. Dedicated MySQL/Redis/Vite/API processes were stopped, the browser space was finished, and ports 33317/16410/5199/8189 were verified closed.
- Full feature coverage and remaining real-model/role-matrix boundaries are documented in [AI-WRITE-TESTING.md](AI-WRITE-TESTING.md).

## AI continuous credential checks and full Maven regression (2026-12-10)

- `AiChatService` runs chart planning, ChatClient/tool work, and title generation through `AiCredentialBoundedExecutor`. Provider-wait revocation and expiry route tests assert `message_end(status=failed)`, no `error` or `content_delta`, and persisted FAILED message state. Existing user cancellation still produces CANCELLED.
- Focused expiry/revocation/cancellation route checks passed. Full `mvn test` passed **310 tests, 0 failures, 0 errors, 136 skipped** with disposable Redis on 16409; MySQL guarded suites were skipped because no disposable MySQL fixture was configured. Redis 16409 was stopped; shared MySQL 3306/Redis 6379 were untouched.
- This is full Maven suite execution, not full database integration coverage. The in-flight revocation route uses stub IdentityService; real MySQL mutation during an in-flight model call remains unverified.

## Full non-database Maven regression (2026-12-10)

- Updated `AccountImportServiceTest` to stub/verify the current `DomainCreateService.createTemporaryAccount` contract; valid rows use the temporary-password path and invalid rows do not invoke it. Focused class passed 2/2.
- Full `mvn test`: **306 tests, 0 failures, 0 errors, 135 skipped**. `MYSQL_TEST_URL` was unset so guarded Stage3/Stage4/AI DB suites skipped. Spring datasource was pinned to unavailable local port 33320; Redis tests used isolated disposable Redis/16408. Dedicated Redis stopped after the run, 33320/16408 closed, and shared 3306/6379 remained running.
- This is the non-database regression only; it does not replace the separately recorded disposable MySQL/Redis suite results.

## AOP-04 audit persistence failure degradation (2026-12-10)

- Added `AuditPersistenceFailureTest` using `AspectJProxyFactory` to exercise the active `AuditAspect` proxy while mocked audit persistence throws `DataAccessResourceFailureException`.
- `mvn '-Dtest=AuditPersistenceFailureTest' test` passed **2/2**. A successful business return remains successful; an original business `ApiException` remains the propagated exception. Captured logs contain only the action/outcome/exception simple class name and exclude the exception message/throwable and synthetic password/token sentinels.
- This adds focused degradation and redaction evidence without production-code changes. Other AI write types and remaining audit denial/edge branches remain open; this does not close AOP-04 overall.

## Frontend regression after QA-22 loading-state fixes (2026-12-10)

- The first whole frontend run exposed two actual UI gaps: account refresh kept stale rows/count while loading, and overview loading lacked a polite live status. After clearing account rows/options/count at request start and rendering “正在读取概览” with `role=status`/`aria-live=polite`, focused account/overview/semester-trend/empty-summary tests passed 9/9.
- `node --test test/*.test.js` passed **30/30**. `npm run build` succeeded; Vite retained the existing AssistantChart 541.09 kB chunk-size warning. ego-browser 2.2.1 with synthetic ADMIN API delayed summary response by 1.5s: captured polite `正在读取概览` status during the request, then confirmed it disappeared and two trend rows loaded. Screenshots: `qa22-admin-overview-loading-2026-12-10.png` and `qa22-admin-overview-settled-2026-12-10.png`.
- The same synthetic browser fixture first loaded two ADMIN accounts, switched to Overview and back, then delayed the second account response by 1.5s. During refresh, the prior rows were absent, count read “正在读取…”, and the live status plus table empty text both reported loading; after response, two rows and count returned. Screenshots: `qa22-admin-accounts-refresh-loading-2026-12-10.png` and `qa22-admin-accounts-refresh-settled-2026-12-10.png`.

## QA-22 STUDENT personal center avatar failure (2026-12-10)

- Reproduction with synthetic STUDENT identity: `/me` returned 200 while `/me/avatar` returned 503; old mount code treated the optional avatar read error as identity failure, removed token/user and returned to login. Root cause: both reads shared one session-level catch.
- `RoleWorkspace.vue` now isolates avatar reads. A failed avatar request clears only the image preview, shows the default icon and a once-per-failure-episode warning; identity and workspace remain active. Re-entering Profile also handles the optional image failure without replacing profile details with a generic data error.
- Added `student-profile-avatar-recovery.test.js` regressions for startup and profile refresh. Focused profile + session expiry tests passed 5/5; full `node --test test/*.test.js` passed **32/32**. `npm run build` succeeded; existing AssistantChart 541.09 kB chunk warning remains.
- ego-browser 2.2.1 synthetic STUDENT at 1348×663: token remained present after 503, Profile loaded the synthetic identity and blank contacts, default avatar showed with one warning. A synthetic contact PATCH 400 kept both entered fields and showed the server error. Password verification 429 showed the lock message while keeping the session. Tab order across contact controls reached Save; visible focus was observed on the button. Screenshots are indexed in `docs/evidence/stage5/role-state/README.md`. No real user or DB/Redis was used.

## QA-22 ADMIN grade page status and keyboard review (2026-12-10)

- Synthetic ADMIN ego-browser session against loopback API 18189/Vite 5193 at 1348×663: initial grade request showed loading status/count and one returned row. A later request returned 503; the page showed alert/retry, unknown count and unavailable empty state with no stale rows. Retry returned an empty success and the page displayed zero rows and its normal empty-result message.
- Tab from grade search traversed term/course/class/min/max/filter; visible focus outline was observed on Filter. The batch-entry dialog auto-focused the first student control; Tab reached all fields and footer actions through the close button with visible focus, and Escape closed it and returned focus to the batch-entry trigger. No grade was submitted.
- Screenshots are in the role-state README. Fixture contained synthetic student/course/term/grade rows only; no DB/Redis/real user. Document width matched the 1348px viewport. Synthetic API/Vite stopped after capture.

## ADM-15 semester trend dashboard view (2026-12-10)

- The server-provided `terms` trend was already present in the summary metrics but omitted from the shared role workspace. Added a semester table showing term, average score, GPA, pass rate, record count, and distinct students with grades.
- `node --test test/overview-term-trend.test.js test/overview-empty-summary.test.js` passed 4/4. `npm run build` succeeded; the existing AssistantChart 541.09 kB chunk warning remains. The first broader exploratory frontend run exposed a missing overview loading announcement; it was subsequently repaired under QA-22, after which the complete frontend suite passed 30/30.
- ego-browser 2.2.1 used a loopback synthetic API/Vite fixture. The overview rendered two ordered terms and all six fields at 1348×663 (document width 1348, height 972). Keyboard Tab from Refresh overview reached the brand link with visible focus. Screenshot: `evidence/stage5/role-state/qa22-admin-semester-trend-synthetic-2026-12-10.png`.
- This is synthetic ADMIN UI evidence only; no DB/Redis or real API was used, and other role/page states remain open. LeiBox searches for Vue semester-trend/dashboard-table components returned no candidates; the existing Element Plus table is used (see `docs/COMPONENT_SOURCES.md`). Local stub/Vite processes on 8189/5192 were stopped; pre-existing Vite 5191 and shared services were left running.
- Real API/DB coverage: `GradeConsistencyMySqlTest#analyticsOverviewReturnsOrderedTermMetricsOverHttp` asserts an ADMIN response with two terms ordered by academic year/order: term averages/GPA/pass rates 59/0/0% and 90/4/100%, each with recordCount=1/studentCount=1, and overall recordCount=2/studentCount=1. Focused test 1/1 and complete Stage3 test class 27/27 passed on disposable MySQL 9.6 `stu_stage3_test_adm15api20261210`/33319 and isolated Redis/16407. Exact schema dropped; dedicated services stopped; shared 3306/6379 untouched. Other roles remain covered by existing scope tests but this table's per-role visual states are not browser-verified.
- Per-role HTTP extension in the Stage3 scope fixture asserts TEACHER's authorized class/course term row is 2 records/2 students average 85, COUNSELOR's assigned-class aggregation is 4 records/3 students average 78.8, and STUDENT's filtered row remains self-only at 1 record/1 student average 70 even with a foreign classId. The targeted method passed 1/1 and full Stage3 class 27/27 on a separate disposable schema `stu_stage3_test_adm15scope20261210`/33318 + Redis/16406. Real API data aggregation is verified for these fixtures; per-role browser visual states remain open.

## QA-22 login and CAPTCHA states (2026-12-10)

- ego-browser 2.2.1 inspected the actual Vue login page. With API unavailable, the page showed the CAPTCHA-unavailable alert; the retry control was actionable, but the endpoint remained unavailable. After bringing up the local test API backed by disposable MySQL 9.6 `stu_stage4_test_qa22login20261210`/33318 and isolated Redis/16406, a full page reload displayed the CAPTCHA image and removed the alert. The retry-click itself was not verified to recover once service returned.
- Captures at actual browser size 1348×663: `qa22-login-captcha-error-keyboard-2026-12-10.png`, `qa22-login-captcha-retry-2026-12-10.png`, `qa22-login-captcha-loaded-2026-12-10.png`, `qa22-login-keyboard-flow-2026-12-10.png` in `docs/evidence/stage5/role-state/`. Tab order observed username → password → CAPTCHA → refresh CAPTCHA → submit. Element Plus focus border changed visibly; computed native outline/box-shadow were none.
- No login submission was exercised in this first login-page pass. This is a single login-page slice, not full QA-22. The disposable schema and local services were dropped/stopped; 33318/16406/8080/5191 are closed; shared 3306/6379 remain running. 401 recovery was verified in the follow-up below.
- A follow-up used the actual local Spring API with a deliberately invalid synthetic Bearer and fresh disposable schema `stu_stage4_test_qa22authrecover20261210`/33318 plus Redis/16406. The browser received 401, removed token and user from localStorage, retained the identifier, kept the password empty, showed “登录已过期，请重新登录”, and loaded a real CAPTCHA image (`naturalWidth > 0`). Screenshot: `qa22-expired-session-recovery-2026-12-10.png`. No login was submitted; no real account was used. The exact schema and isolated services were removed after capture.

## AI-WRITE confirmation expiry rejection (2026-12-10)

- Added `ScopedQueryMySqlTest#expiredGradeDraftConfirmationIsInvalidatedAndAuditedWithoutWritingGrade`. It expires a password-bound confirmation in the disposable database, then verifies execution returns `AI_CONFIRMATION_CONSUMED`, no grade is written, confirmation and draft become `INVALIDATED`, the `AI_WRITE_EXECUTE` failure audit records the stable error code, and audit fields do not contain the raw token.
- `mvn '-Dtest=ScopedQueryMySqlTest#expiredGradeDraftConfirmationIsInvalidatedAndAuditedWithoutWritingGrade' test`: 1/1 passed on MySQL 9.6 schema `stu_ai_test_expconf20261210`/33319 with isolated Redis/16407. Flyway's verified MySQL version is 8.1; Mockito dynamic-agent warnings appeared.
- The exact schema was dropped and dedicated services stopped. Ports 33319/16407 are closed; shared 3306/6379 remain running. This does not cover tampering or concurrency cases.

## AI-WRITE draft digest tampering (2026-12-10)

- Added `ScopedQueryMySqlTest#tamperedGradeDraftDigestInvalidatesConfirmationAndAuditsWithoutWritingGrade`: after a password-bound confirmation, tamper the stored draft digest and execute with the original token. The endpoint returns `AI_WRITE_DRAFT_STALE`; grade, term-summary and class-ranking rows remain unchanged; confirmation and draft become `INVALIDATED`; failure audit contains the stable error code and no raw token.
- Focused case passed 1/1 and complete `mvn '-Dtest=ScopedQueryMySqlTest' test` passed **30/30** on disposable MySQL 9.6 `stu_ai_test_drafttamper20261210`/33317 with isolated Redis/16405. The first class run exposed a stale test name/count expecting 10 migrations while the repository is at V13; the assertion was updated to 13 and the complete class passed. MySQL 9.6 vs Flyway verified 8.1 and Mockito dynamic-agent warnings appeared.
- Exact schema dropped and isolated services stopped; 33317/16405 closed, shared 3306/6379 remain active. Direct token mutation and concurrent execution remain open.

## AI-WRITE confirmation token tampering (2026-12-10)

- Added `ScopedQueryMySqlTest#tamperedConfirmationTokenIsRejectedWithoutInvalidatingValidConfirmation`. Mutating one character of the returned token yields `AI_WRITE_DRAFT_UNAVAILABLE`; no grade/term summary/class ranking writes occur, the valid confirmation remains `ACTIVE`, draft stays `CONFIRMED`, and failure audit includes neither original nor mutated token.
- Focused case passed 1/1 and the full `ScopedQueryMySqlTest` passed **31/31** on disposable MySQL 9.6 `stu_ai_test_tokenmutation20261210`/33317 and isolated Redis/16405. Flyway's verified MySQL version 8.1 warning and Mockito dynamic-agent warnings appeared. Exact schema dropped and isolated services shut down; shared 3306/6379 untouched.
- Different-requestId reuse, failed-password attempts, and full AI role matrix remain unverified. Same-requestId concurrency has a separate passing test below.

## AI-WRITE same-request concurrency (2026-12-10)

- Added `ScopedQueryMySqlTest#concurrentSameRequestIdConfirmationExecutesBusinessWriteOnce`: commits setup, locks the confirmation row, starts two workers behind a latch, and polls MySQL `performance_schema.data_lock_waits` until both are contending before release. Both calls use the same token and requestId.
- Both callers receive the same successful result; one grade row is written, confirmation is `CONSUMED`, draft is `EXECUTED`, summaries/rankings reflect one business write, and success audit events are present for both calls. The ranking delta is +2 because the service recomputes the entire class/term set.
- Focused case passed 1/1 and full `ScopedQueryMySqlTest` passed **32/32** on disposable MySQL 9.6 `stu_ai_test_sameidconcurrency20261210` and isolated Redis/16405. Exact schema and services were removed; shared 3306/6379 were not touched. The first focused assertion expected +1 ranking row; execution evidence showed +2 for full recomputation, then the case and class reran green.
- Same-request idempotency is verified here; different requestId reuse and confirmation-password failure/lock behavior are covered by the dedicated cases below.

## AI-WRITE different-request replay concurrency (2026-12-10)

- Added `ScopedQueryMySqlTest#concurrentDifferentRequestIdsCannotReuseConfirmation`: two requests contend for one confirmation row lock using the same token and different request IDs. Exactly one succeeds; the other receives `AI_CONFIRMATION_CONSUMED`. Only one grade is inserted, summaries/rankings reflect one write, confirmation records the winning request ID and is consumed, the draft is executed, and one success plus one matching failure audit are present.
- Focused case passed 1/1 and the full `ScopedQueryMySqlTest` passed **32/32** on disposable MySQL 9.6 `stu_ai_test_differentreq20261210`/33317 with isolated Redis/16405. Exact schema dropped and dedicated services stopped; shared 3306/6379 untouched. Flyway verified-8.1 and Mockito dynamic-agent warnings appeared.
- This closes same-token concurrent use with same and different request IDs for the tested grade-create operation. The confirmation password failure/lock path has separate evidence below; other AI write operations remain open.

## AI-WRITE confirmation password failure and lock (2026-12-10)

- Added `ScopedQueryMySqlTest#passwordConfirmationFailuresKeepDraftUnconfirmedAndLockFurtherAttempts`. Three wrong current-password attempts return `CURRENT_PASSWORD_INVALID`, populate the failure counter and activate the sensitive verification lock. A fourth attempt with the correct password returns `SENSITIVE_VERIFICATION_LOCKED`.
- Draft remains `PREPARED`, no confirmation is created, and grade/summary/ranking rows remain unchanged. Audit events record three failures and one lock result without containing the submitted wrong or correct password. The test removes its Redis lock/counter keys in `finally`.
- Focused test passed 1/1; full `ScopedQueryMySqlTest` passed **34/34** on disposable MySQL 9.6 `stu_ai_test_passwordfail20261210`/33317 with isolated Redis/16405. Exact schema and services removed; shared 3306/6379 untouched. This does not wait the full five-minute lock duration or exercise other AI write operation types.

## ADM-01 account lifecycle route role denials (2026-12-10)

- Added `Stage4AccountLifecycleMySqlTest#nonAdministratorsCannotReadPatchOrDeleteAccountDetails`: TEACHER, COUNSELOR, STUDENT each call GET `/admin/accounts`, and GET/PATCH/DELETE `/admin/accounts/{id}`; all 12 calls return 403/FORBIDDEN. Target account profile/role/status/authVersion/deleted_at, active row count, scope-grant counts and successful profile-update/delete audits remain unchanged. The companion security test covers non-admin POST account create plus role/status/password and scope/grant routes.
- Focused case passed 1/1, complete lifecycle class 12/12, and final `mvn '-Dtest=Stage4AccountLifecycleMySqlTest,Stage4AccountSecurityMySqlTest' test` passed **55/55** on fresh disposable MySQL 9.6 `stu_stage4_test_admroutefinal20261210`/33318 with isolated Redis/16406. Flyway 9.6/verified-8.1 and Mockito warnings appeared. Exact schema dropped and services shut down; shared 3306/6379 untouched.

## ADM-10 administrator account privilege/scope route denials (2026-12-10)

- Added `Stage4AccountSecurityMySqlTest#nonAdministratorsCannotChangeAccountPrivilegesCredentialsOrScopes`: TEACHER, COUNSELOR, STUDENT each attempt account list/create, role/status/password change, course/class scope reads/replacement, plus individual course/class assignments (33 HTTP requests total); each receives 403/FORBIDDEN.
- The target teacher's role/status/password_hash/auth_version/must_change_password, all grant counts, and successful audits for account role/status/password, scope replacement and scope assignment remain unchanged.
- Focused test passed 1/1 and complete `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test` passed **43/43** on disposable MySQL 9.6 `stu_stage4_test_admpriv20261210`/33318; final combined lifecycle/security suite passed **55/55** with the list/create route extensions. Flyway 9.6/verified 8.1 and Mockito dynamic-agent warnings appeared. Exact schemas and dedicated services were removed; shared 3306/6379 were untouched.

## ADM-04 account workbook HTTP matrix (2026-12-10)

- Added Stage4 security assertions that TEACHER, COUNSELOR, and STUDENT receive 403/FORBIDDEN from account template, export, and multipart import routes, with no account-count change or successful import/export audit event.
- Added an ADMIN HTTP workbook import success/retry case checking created/skipped/failed results, forced password-change state, and unchanged password hash on duplicate import.
- The first full run found the ADMIN fixture used internal status `ACTIVE` instead of the workbook's accepted label `启用`; after correction, the focused ADMIN import/retry case passed 1/1 and the complete `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test` passed **42/42**, 0 failures/errors/skips. This includes the three-role denial/no-side-effect matrix and successful ADMIN import/retry checks.
- Ran against disposable MySQL 9.6 schema `stu_stage4_test_adm04files20261210` on 33318 and isolated Redis on 16406. Flyway warned MySQL 9.6 is newer than its verified 8.1 version; Mockito dynamic-agent warnings also appeared. The exact schema was dropped and both isolated services were shut down; 33318/16406 are closed and shared MySQL 3306/Redis 6379 remain running.

## AUTH-03 account lock TTL (2026-12-10)

- Enhanced `Stage4AccountSecurityMySqlTest#fifthFailureAcrossUsernameAndBusinessNumberAliasesLocksAccount` to assert alias-shared failure count reaches five, a lock key is set, and both failure-counter TTL and lock TTL are in the 840–900 second window.
- Focused test passed 1/1; complete `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test` passed **42/42** on disposable MySQL 9.6 `stu_stage4_test_auth03ttl20261210`/33317 and isolated Redis/16405. Flyway MySQL 9.6 vs verified 8.1 and Mockito dynamic-agent warnings appeared. Schema dropped and services stopped; shared 3306/6379 untouched.
- This verifies TTL assignment and the lock at the fifth failure. The test does not wait 15 minutes to observe automatic unlock timing.

## SYS-01 analytics role/scope matrix extension (2026-12-10)

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: TEACHER filtering analytics to an unauthorized class returns 200 with zero records/students; COUNSELOR filtering to an assigned class returns only that class's one record/one student. Existing STUDENT assertions submit a foreign classId alongside an own term/course filter and confirm the result still contains only the student's own matching record.
- Focused matrix test passed 1/1 and complete Stage3 class passed **27/27** on disposable MySQL 9.6 `stu_stage3_test_sys01analytics20261210`/33318 with isolated Redis/16406. Flyway's MySQL 9.6 vs verified 8.1 and Mockito warnings appeared. Exact schema dropped and dedicated services stopped; shared services were untouched.
- Follow-up assertions verify unauthenticated GET `/api/v1/analytics/overview` and POST `/api/v1/me/password-verifications` both return 401/`UNAUTHORIZED`; the focused test passed 1/1 on a disposable Stage3 schema, which was dropped with its services afterward. These assertions do not test expired or malformed bearer variants.

## Identity contract restoration and Stage4 account regression (2026-12-10)

- The current source tree initially failed Java compilation because `IdentityRepository` omitted methods still implemented by `JdbcIdentityRepository`, `IdentityService` lacked the bearer filter's revoked-logout wrapper, and `AdminAccountController` lacked lifecycle detail/PATCH/DELETE routes expected by the existing Stage4 tests.
- Restored the repository/service/controller contract, retaining ADMIN authorization, safe detail fields, PATCH allowlisting and normalization, last-active-ADMIN and bound-STUDENT delete guards, grant removal, soft deletion and authVersion invalidation. Java 23 `mvn -DskipTests compile` passed with 174 main sources.
- `mvn '-Dtest=Stage4AccountLifecycleMySqlTest,Stage4AccountSecurityMySqlTest' test` passed **52/52**, zero failures/errors/skips (lifecycle 11, security 41) on disposable MySQL 9.6 schema `stu_stage4_test_adm09editreplace20261210`/33318 and isolated Redis/16406. Flyway MySQL 9.6/verified-8.1 and Mockito dynamic-agent warnings appeared.

## ADM-09 Profile edit and replacement binding real API browser (2026-12-10)

- ego-browser 2.2.1 used the real Vue page and Spring Boot test profile with disposable MySQL 9.6 schema `stu_stage4_test_adm09editreplace20261210`/33318, isolated Redis/16406, and fictional `EDIT-*` records.
- The UI changed student number, name, major, and class. MySQL confirmed linked account business number/display name synchronization, authVersion 0→1, and census Class A=0/Class B=1.
- The UI replaced the bound account with another unbound STUDENT account. MySQL confirmed the profile relation, old-account unlink/version 1→2, and new-account link/version 0→1. Bearers with both pre-replacement versions returned HTTP 401 from `/api/v1/me/profile`.
- Screenshots and scope are indexed in `docs/evidence/stage5/role-state/README.md`. This verifies one ADMIN browser fixture, not all ADM-09 conflict/concurrency paths. The schema and isolated services were removed; shared services were not used.

## Identity contract restoration and Stage4 regression (2026-12-10)

- The current tree initially failed Java compilation because `IdentityRepository` omitted methods still implemented by `JdbcIdentityRepository`, `IdentityService` lacked the bearer filter's revoked-logout wrapper, and `AdminAccountController` lacked lifecycle detail/PATCH/DELETE routes required by the existing Stage4 contract tests.
- Restored the repository/service/controller contract, retaining ADMIN authorization, safe detail fields, PATCH allowlisting and normalization, last-active-ADMIN and bound-STUDENT delete guards, grant removal, soft deletion, and authVersion invalidation. Java 23 `mvn -DskipTests compile` succeeded with 174 main sources.
- `mvn '-Dtest=Stage4AccountLifecycleMySqlTest,Stage4AccountSecurityMySqlTest' test` passed **52/52** with 0 failures/errors/skips (lifecycle 11, security 41) on disposable MySQL 9.6 schema `stu_stage4_test_adm09editreplace20261210`/33318 and isolated Redis/16406. This includes account detail/PATCH/soft delete, reference guards and revoked-token idempotent logout regression. Flyway 9.6 vs verified 8.1 and Mockito dynamic-agent warnings appeared.

## ADM-09 Profile edit and replacement binding real API browser (2026-12-10)

- ego-browser 2.2.1 used the real Vue page against Spring Boot test profile and disposable schema `stu_stage4_test_adm09editreplace20261210`/33318 with isolated Redis/16406. The fixture used synthetic `EDIT-*` records and a locally signed ADMIN bearer.
- UI edits changed student number, name, major, and class. MySQL verified profile fields, linked account business number/display name synchronization, authVersion 0→1, and class census Class A=0/Class B=1.
- UI replacement binding linked an alternate unbound STUDENT account. MySQL confirmed both relationship sides, old account unlink/version 1→2, and replacement link/version 0→1. Both old-version bearers returned 401 from `/api/v1/me/profile`.
- Screenshots and scope are indexed in `docs/evidence/stage5/role-state/README.md`. This is one real ADMIN browser/API fixture, not full ADM-09 conflict/concurrency, SYS-01, or QA-22 closure. The schema and dedicated services were dropped/stopped; shared services were untouched.

## Identity contract repair and Stage4 account regression (2026-12-10)

- Current tree initially failed main-source compilation because `IdentityRepository` no longer declared methods still implemented in `JdbcIdentityRepository`, `IdentityService` lacked the revoked-logout wrapper, and `AdminAccountController` lacked account detail/PATCH/DELETE routes expected by `Stage4AccountLifecycleMySqlTest`.
- Restored those contracts/routes, retaining field allowlisting, contact normalization/uniqueness, last-active-ADMIN protection, bound-STUDENT deletion protection, authorization grant removal, soft deletion and authVersion invalidation. `mvn -DskipTests compile` passed; 174 production sources compiled under Java 23.
- `mvn '-Dtest=Stage4AccountLifecycleMySqlTest,Stage4AccountSecurityMySqlTest' test` passed **52/52**, zero failures/errors/skips (lifecycle 11, security 41) on disposable MySQL 9.6 schema `stu_stage4_test_adm09editreplace20261210`/33318 and isolated Redis/16406. Includes account details, profile allowlist PATCH, soft delete, last-admin and bound-student guards, and token revocation/idempotent logout regressions. Flyway MySQL 9.6/verified-8.1 and Mockito dynamic-agent warnings appeared.
- Exact disposable schema was dropped and the isolated services were stopped after tests; shared ports 3306/6379 were untouched.

## ADM-09 Profile edit and replacement binding real API browser (2026-12-10)

- ego-browser 2.2.1 exercised the actual RoleWorkspace on Vite 5191 against Spring Boot test profile and disposable MySQL 9.6 schema `stu_stage4_test_adm09editreplace20261210`/33318 with isolated Redis/16406. Fixture used fictional `EDIT-*` records and a locally signed synthetic ADMIN bearer.
- The UI changed student number, name, major and class (Class A→Class B). MySQL confirmed the profile values, linked account business number/display name synchronization, authVersion 0→1, and census Class A=0/Class B=1.
- The UI replaced the linked STUDENT account with another unbound STUDENT account. MySQL confirmed the profile now points to the replacement, old account `student_id` is NULL and version advances 1→2, new account points back to the profile and version advances 0→1. Requests with the old account version 1 token and replacement's pre-bind version 0 token both returned HTTP 401.
- Screenshots: `qa22-admin-student-edit-realapi-before-save-2026-12-10.png`, `qa22-admin-student-replacement-realapi-selected-2026-12-10.png`, and `qa22-admin-student-replacement-realapi-success-2026-12-10.png` in the role-state evidence folder. This closes the listed ADMIN write path only; other ADM routes/roles and QA-22 remain open.

## AOP-02 All-terms summary projection (2026-12-09)

- V13 replaces the per-student/term summary key with `(student_id, scope_key)`, preserves existing term rows under their academic-term codes, and backfills an `ALL` row from grade facts. Grade mutations refresh the affected term projections and each affected student's `ALL` projection in the same transaction; rebuild reconstructs both.
- `GradeConsistencyMySqlTest` passed **26/26** on disposable MySQL 9.6 schema `stu_stage3_test_continue`/33318 with isolated Redis/16406. Coverage includes cross-term weighted metrics, update/delete/rebuild, empty-student cleanup, reserved `ALL` term rejection, and student-delete preservation. MySQL trigger SQLSTATE 45000 translates to Spring `DataAccessException`; the assertion uses this stable parent type.
- Flyway warned MySQL 9.6 exceeds its verified 8.1 baseline; Mockito dynamic-agent warnings appeared. The exact schema was dropped and the dedicated MySQL/Redis listeners stopped; shared 3306/6379 remained untouched.

## ADM-05 Student account generation and forced first password change (2026-12-09)

- On disposable MySQL 9.6 schema `stu_stage4_test_forcebatch20261209`/33318 and isolated Redis/16406, `mvn '-Dtest=Stage4AccountLifecycleMySqlTest,Stage4AccountSecurityMySqlTest,AuthCaptchaLoginMySqlTest' test` passed **58/58**, zero failures/errors/skips (lifecycle 11, security 44, CAPTCHA/login 3). V12 applied the previously missing `must_change_password` column with default false.
- After adding explicit AOP-04 success and post-rollback failure audit assertions for `STUDENT_ACCOUNT_GENERATE`, and coverage for duplicate and missing selected IDs, `mvn '-Dtest=Stage4AccountLifecycleMySqlTest' test` was rerun on fresh disposable schema `stu_stage4_test_forcebatchfinal20261209`: **11/11** passed, zero failures/errors/skips. The test environment was dropped/stopped afterward; shared DB/cache ports remained untouched.
- Audit proxy review found per-account `REQUIRES_NEW` success events could be persisted before the outer batch transaction committed. The nested row-level audit was removed; the batch service records one final outcome after transaction commit/rollback. After this correction, the full three-class command was rerun on disposable schema `stu_stage4_test_forcebatchaudit20261209`: **58/58** passed, zero failures/errors/skips. Exact schema dropped and dedicated MySQL/Redis stopped; shared 3306/6379 not used for writes.
- HTTP/DB coverage verifies selected-ID and all-unbound generation; stable student/profile-account linkage; forced flag; rerun skip preserving the password hash; non-admin 403; per-row preflight failure creates no accounts; a database trigger failure after the first attempted insert rolls back all accounts and bindings. Forced accounts can read only their own profile, receive 403 `PASSWORD_CHANGE_REQUIRED` on ordinary routes, and clear the guard only through successful self-password change; the old authVersion is rejected and a new token regains normal access. Admin reset also activates the guard. CAPTCHA login returns the flag for normal and temporary accounts. Account XLSX import marks credentials temporary and does not replace an existing hash on re-import.
- `node --test test/*.test.js`: **25/25**. `npm run build` passed; the existing AssistantChart chunk warning at 541.09 kB remains.
- ego-browser 2.2.1 synthetic loopback UI review covered the forced-password form, successful submit/re-login handoff, batch generation in selected and all-unbound modes, and result counts/rows without echoing the temporary password. Keyboard review first found focus remained behind the batch dialog and Tab escaped; after focusing the first range radio on Element Plus `opened`, 12 consecutive Tab presses remained inside, Escape closed the dialog and returned focus to the trigger with a visible 2px outline. Screenshots are indexed in `evidence/stage5/role-state/README.md`. This is frontend fixture evidence only, not database/API browser integration.
- Flyway warns MySQL 9.6 is newer than the verified 8.1 baseline; Mockito dynamic-agent warnings appeared. Exact schema dropped and dedicated MySQL/Redis listeners stopped; shared 3306/6379 were not used for writes.

## ADM-09 Student profile maintenance HTTP tests (2026-12-09)

- Initial `Stage4StudentAdminMaintenanceMySqlTest` passed **3/3** on disposable MySQL 9.6 schema `stu_stage4_test_admin_pages_continue`/33318 and isolated Redis/16406. After adding `POST /api/v1/admin/students/batch` role-denial/no-write coverage for TEACHER, COUNSELOR, and STUDENT, the complete class passed **4/4** on `stu_stage4_test_studentadminroles20261209`/33318 with isolated Redis/16406. Coverage includes profile edit/transfer, class census and ranking movement, linked-account identity/authVersion updates, bind/replace/unbind invalidation, all three non-admin denials on profile maintenance and batch creation, and bound/grade-reference delete protection.
- The first run found an outdated class-count expectation after deleting a free profile (expected 4, actual 3); corrected to 3 and reran successfully. A prior attempt detected a V13 checksum mismatch in a reused temporary schema; that exact disposable schema was recreated empty before the passing run.
- `AdminStudentBatchPanel` is integrated into RoleWorkspace. This session did not rerun frontend tests/build; the synthetic browser findings are recorded below. Flyway 9.6/verified-8.1 and Mockito dynamic-agent warnings appeared.

## ADM-09 Student bind/unbind real API browser writes (2026-12-09)

- ego-browser 2.2.1 used the real student-maintenance page against Spring Boot `test` and disposable MySQL 9.6 schema `stu_stage4_test_adm09bind20261209`/33318 with isolated Redis/16406. Fixture used fictional `ADM09B-*` rows and a locally signed synthetic ADMIN bearer.
- The page bound `ADM09B-FREE` to the unbound `adm09b-unbound` account. SQL confirmed both relation columns pointed to each other and account `auth_version` increased 0→1. After reload, the page displayed the bound account; clearing the selector and submitting Unbind cleared both relations and advanced `auth_version` 1→2.
- A bearer signed with pre-bind version 0 returned 401 from `/api/v1/me/profile`. Screenshots are indexed in `docs/evidence/stage5/role-state/README.md`. This verifies one real bind/unbind UI write path; profile field edit and replacement binding browser writes remain open.
- The exact disposable schema was dropped and the MySQL instance shut down; isolated Redis was stopped. Shared 3306/6379 were untouched.

## QA-22 ADMIN management pages synthetic browser review (2026-12-09)

- ego-browser 2.2.1 reviewed the actual Vue/Vite account, teaching-catalog, and student-maintenance pages using a local loopback mock API at an actual viewport of 1348×663. No database, Redis, real account, or business write was used.
- Account directory displayed 26 synthetic rows with 20 on page 1 and 6 on page 2; keyword filtering returned the matching single row. Account detail dialog contained fixture values, eight Tab presses stayed inside, and Escape closed it and restored focus to its trigger.
- Teaching catalog displayed four resource tables; keyword filtering returned matching fixture rows. College detail/edit dialog Tab traversal stayed inside and Escape restored focus. Delete confirmation named the college and described association checks; Escape canceled and left the four directories unchanged.
- Student maintenance dialog showed profile, binding, and deletion controls; eight Tab presses stayed inside and Escape restored focus to its trigger. Batch profile rows could be added/removed; empty submit showed a `role=alert` validation message without calling the submit API.
- Screenshots and exact scope are indexed in `docs/evidence/stage5/role-state/README.md`. This synthetic UI run is not real-API browser integration and does not close other SYS-01/QA-22 roles, pages, or states. Window-size variation is not a blocker per user clarification.

## ADMIN management pages real API browser integration (2026-12-09)

- ego-browser 2.2.1 used the real Vue/Vite frontend on 5191, proxying to Spring Boot 8080 with a fresh `test` profile, disposable MySQL 9.6 `stu_stage4_test_realapiui20261209` on 33318, and isolated Redis on 16406. A locally signed synthetic ADMIN bearer authenticated requests; records were synthetic `UI-REALAPI-*`. Shared MySQL 3306 and Redis 6379 were not used.
- Account API/UI: response total 26, page 1 has 20 and page 2 has 6; keyword search returns one admin row. Account details show fields from the real API. Eight Tab presses remain inside the dialog and Escape returns focus to the trigger.
- Teaching catalog API/UI: all four directories load from MySQL-backed endpoints; keyword search, college detail, keyboard loop/focus return, and delete-confirm cancel pass. Cancellation leaves the four records unchanged.
- Student API/UI: bound profile and account appear from real data. Confirmed delete returns the real `STUDENT_ACCOUNT_BOUND` refusal; the profile remains and the dialog shows the server message. The batch form submits one valid profile, displays success, and MySQL confirms the row plus class headcount increasing from 1 to 2.
- Screenshots and scope are in `docs/evidence/stage5/role-state/README.md`. This covers the listed ADMIN flows only. No test suite or build was run in this browser session; this does not complete other roles, all ADM routes, or QA-22.

## SYS-01 / QA-22 TEACHER, COUNSELOR, STUDENT real API browser scope (2026-12-09)

- Same disposable MySQL 9.6 schema `stu_stage4_test_realapiui20261209`/33318, isolated Redis/16406, Spring Boot `test` profile and Vite 5191. A local synthetic bearer authenticated each role; no shared MySQL/Redis data was used.
- Fixture grants: TEACHER assigned Class A and Course A; COUNSELOR assigned Class A only. Three grades were created through real `POST /api/v1/grades/batch`: Class A/Course A, Class A/Course B, and Class B/Course A. The UI and HTTP confirmed the teacher sees only the one class/course intersection row; teacher options contain one class and one course. The counselor sees both Class A grades and only its assigned class option, with no grade-entry panel. The student UI shows only the two grades belonging to its linked profile and exposes no mutation controls; the Class B student's grade does not appear.
- HTTP denials: teacher single-term and all-terms ranking routes return 403 `ROLE_REQUIRED`; teacher ADMIN account directory returns 403 `FORBIDDEN`. Counselor assigned-class ranking returns 200; unassigned Class B ranking returns 403 `SCOPE_DENIED`; counselor grade import template returns 403 `FORBIDDEN`. Student `/me/grades` returns exactly its two own rows; ADMIN student directory and grade import template return 403 `FORBIDDEN`.
- Keyboard: starting at the document and pressing Tab through the grade page reached the Filter button with a visible 2px focus ring for TEACHER, COUNSELOR, and STUDENT. Screenshots and viewport are indexed in the role-state README.
- Added teacher rank-route denial and ADMIN/TEACHER import-template success assertions to `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`. Full isolated `GradeConsistencyMySqlTest` passed **26/26**, zero failures/errors/skips, on `stu_stage3_test_realapiroles20261209`/33318 and isolated Redis/16406.
- This is one role/scope fixture, not the complete SYS-01 endpoint × role or QA-22 page/state matrix. MySQL 9.6 exceeds Flyway's verified 8.1 baseline; Mockito dynamic-agent warnings appeared. Both disposable schemas and dedicated services are removed after the run; shared 3306/6379 were untouched.

## ADM-01/02 Account lifecycle slice (2026-12-09)

- `mvn '-Dtest=Stage4AccountLifecycleMySqlTest,Stage4AccountSecurityMySqlTest' test`: 49/49 passed, 0 failures/errors/skips on disposable MySQL schema `stu_stage4_test_accountclosure20261208233732` (33318) and isolated Redis (16406). Coverage includes safe account detail, editable field allowlist, soft-delete login/current-credential invalidation and directory/export hiding, retained identifier, last-admin and bound-student conflict protection. Exact schema and dedicated services were removed after the run; shared 3306/6379 were not used for test writes.
- `node --test test/*.test.js`: 22/22 passed. `npm run build` passed; existing AssistantChart 541.09 kB chunk-size warning remains.
- ego-browser synthetic ADMIN review covered detail, contact/name edit, role/status update, password reset feedback and deletion/list disappearance. Evidence is linked in `evidence/stage5/role-state/README.md`. The fixture is loopback-only and in-memory; this is not a real API/database browser acceptance.

## ADM-06..08/11 Teaching catalog API (2026-12-09)

- `mvn '-Dtest=TeachingCatalogAdminMySqlTest' test`: 5/5 passed, 0 failures/errors/skips on disposable MySQL 9.6 schema `stu_stage3_test_catalog20261209`/33319 and isolated Redis/16407. The authenticated HTTP fixture verifies ADMIN detail/update/delete, non-admin denial, term-code stability, validation and duplicate conflicts, class/department consistency, referenced-row protection, unreferenced deletes, and audit events.
- Flyway warned that MySQL 9.6 exceeds the verified 8.1 baseline and the optional V10 cleanup procedure was absent; Mockito dynamic-agent warnings appeared. Exact schema was dropped and dedicated listeners stopped; shared MySQL/Redis ports 3306/6379 were not used for writes.
- `TeachingCatalogAdminMySqlTest` now passes **6/6** on disposable MySQL 9.6 schema `stu_stage3_test_continue`/33318 and isolated Redis/16406, including server-side pagination/filtering, details, updates, deletion/reference protection, and audit. The first run exposed a JsonPath generic inference cast from String to char[] in the new paging assertion; switched to `parse(...).read(..., String.class)`, test-compiled, then reran all 6 successfully. The matching frontend regression remains 4/4 from `catalog-admin-ui.test.js`; ego-browser and keyboard/error-state review remain open. Flyway 9.6/verified-8.1 and Mockito dynamic-agent warnings appeared.

## ADM-01 Server-side account directory pagination (2026-12-09)

- Added `Stage4AccountLifecycleMySqlTest#accountDirectoryAppliesServerSideFiltersAndPagination` and ran `mvn '-Dtest=Stage4AccountLifecycleMySqlTest#accountDirectoryAppliesServerSideFiltersAndPagination' test`: 1/1 passed. Then the complete `mvn '-Dtest=Stage4AccountLifecycleMySqlTest' test` passed 6/6, zero failures/errors/skips, against disposable MySQL schema `stu_stage4_test_accountpage20261209`/33318 and isolated Redis/16406.
- HTTP assertions cover total, page 1/page 2 boundaries, combined STUDENT role + keyword filter, `student_id` returned for bound accounts, and pageSize 101 rejected as `VALIDATION_ERROR`. Exact schema dropped and dedicated services stopped; shared DB/cache ports were untouched.
- ego-browser pagination/filter interactions remain open.

## ADM-09 Student profile with grades cannot be deleted (2026-12-08)

- Added GradeConsistencyMySqlTest#studentDeleteHttpRouteProtectsProfileReferencedByGrades: ADMIN DELETE /api/v1/admin/students/{id} returns 409 STUDENT_HAS_GRADES when the profile has a grade. Assertions confirm profile, grade, term summary, and class ranking remain, and the STUDENT_DELETE audit records FAILURE with the same stable error code.
- mvn -Dtest=GradeConsistencyMySqlTest#studentDeleteHttpRouteProtectsProfileReferencedByGrades test passed 1/1 with zero failures/errors/skips against disposable MySQL 9.6 schema stu_stage3_test_studentdeletegrades20261208215657/33319 and isolated Redis/16407. Exact schema dropped and test listeners stopped; shared MySQL/Redis were not used for test writes. Flyway 9.6/verified-8.1, optional V10 procedure cleanup, and Mockito/JDK agent warnings appeared.

## ADM-09 Student profile delete route is ADMIN-only (2026-12-08)

- GradeConsistencyMySqlTest#studentLifecycleHttpRoutesTransferBindUnbindAndDelete now verifies TEACHER, COUNSELOR, and STUDENT receive 403 FORBIDDEN when calling DELETE /api/v1/admin/students/{id}. The profile remains present and no STUDENT_DELETE audit is written for those denials. The same HTTP test then verifies ADMIN transfer, bound-account reference protection, explicit unbind, and successful delete/audit.
- mvn -Dtest=GradeConsistencyMySqlTest#studentLifecycleHttpRoutesTransferBindUnbindAndDelete test passed 1/1 with zero failures/errors/skips against disposable MySQL 9.6 schema stu_stage3_test_studentdeleteauth20261208215205/33319 and isolated Redis/16407. Exact schema dropped and dedicated listeners stopped; shared 3306/6379 untouched. Flyway 9.6/verified-8.1, optional V10 procedure cleanup, and Mockito/JDK agent warnings appeared.

## QA-22 Overview snapshot loading announcement and recovery (2026-12-08)

- Synthetic ADMIN ego-browser route exercised delayed snapshot loading, 503 failure, keyboard retry, and successful recovery. Loading now exposes role=status / aria-live=polite text “正在读取概览…”, which disappears when the request settles. Failure retained an alert/retry, showed unknown metrics as em dashes, and had no stale metrics or course rows. Tab reached Retry with a visible 2px outline; Enter restored the synthetic metrics/course row and cleared the alert.
- Regression test was added to frontend/test/overview-filter-race.test.js: RED before adding the live status, then GREEN. Full frontend node --test test/*.test.js: 22/22. npm run build passed; Vite still warns that AssistantChart is 541.09 kB. Evidence screenshots are indexed in docs/evidence/stage5/role-state/README.md. Synthetic loopback only, no DB/Redis or real account.

## ADM-13 Teacher grade import success and scope failure over HTTP (2026-12-08)

- Historical 2026-12-08 evidence used direct `GradeImportService` calls for the allowed row and mixed-scope rollback; it verified the service result, success/failure audit, and grade/summary/ranking effects. It did not prove the multipart controller response or HTTP error status/message. Those HTTP assertions were added and run on 2026-12-10 below.

### HTTP route follow-up (2026-12-10)

- `Stage4AccountSecurityMySqlTest#gradeImportUsesTheTransactionalBatchPathAndRefreshesDerivedRows` now submits the workbook through MockMvc multipart POST and checks HTTP 200, created/rows/batch counts, success audit, and the persisted grade/term summary/class ranking. `#gradeImportScopeFailureRollsBackEveryRow` now uses the HTTP route and checks 403 `GRADE_IMPORT_REJECTED`, source row 3 in the message, failure audit, and no partial grade or summary writes.
- Full isolated `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test`: **43/43**, zero failures/errors/skips, on MySQL 9.6 `stu_stage4_test_gradeimporthttp20261210`/33319 and independent Redis/16407. Exact schema dropped and dedicated processes stopped; shared 3306/6379 were left running. Flyway warned MySQL 9.6 exceeds verified 8.1; Mockito dynamic-agent warnings appeared.

## SYS-01 Counselor grade import and template denial (2026-12-08)

- The Stage 3 full HTTP scope case now explicitly verifies a COUNSELOR with an assigned class receives 403 FORBIDDEN for both GET /api/v1/grades/import-template and multipart POST /api/v1/grades/import. Existing STUDENT denial assertions remain.
- mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test passed 1/1 with zero failures/errors/skips against disposable MySQL 9.6 schema stu_stage3_test_counselorimport20261208210922 on 33319 and isolated Redis on 16407. Exact schema dropped and dedicated listeners stopped; shared 3306/6379 untouched. Flyway 9.6/verified-8.1, optional V10 procedure cleanup, and Mockito/JDK dynamic-agent warnings appeared.

## ADM-14 Grade export applies teacher class/course intersection (2026-12-08)

- mvn '-Dtest=Stage4AccountSecurityMySqlTest#gradeExportUsesScopedFullFilterAndDoesNotRequirePageParameters' test passed 1/1 (zero failures/errors/skips) against disposable MySQL 9.6 schema stu_stage4_test_gradescope20261208210527 on port 33319 and isolated Redis on 16407.
- The test inserted two out-of-scope sentinel grades: one in the teacher's class for an ungranted course, one for a student outside the teacher's assigned class in the granted course. The teacher XLSX contained exactly 25 authorized rows and neither sentinel; ADMIN's same-term export contained all 27. Existing no-pagination, invalid score-range, audit, and student-denial assertions also ran.
- Exact schema dropped; temporary service listeners stopped and 33319/16407 verified closed. Shared 3306/6379 were not used for test writes. Flyway reported MySQL 9.6 newer than verified 8.1 and the optional V10 cleanup procedure absent; Mockito/JDK dynamic-agent warnings appeared.

## QA-22 Admin account refresh loading, failure, recovery, and keyboard focus (2026-12-08)

- Synthetic ADMIN via ego-browser: after loading three synthetic account rows, a delayed reload showed an accessible loading status and cleared the old rows. The next response returned 503; the page showed a persistent alert, unknown account count, unavailable-data empty state, and retry. Retry returned three rows and cleared the alert.
- Tab reached the role filter, whose focused Element Plus wrapper had a visible blue inset focus ring. Screenshots: docs/evidence/stage5/role-state/qa22-admin-accounts-retry-loading-2026-12-08.png, qa22-admin-accounts-retry-failure-2026-12-08.png, qa22-admin-accounts-retry-recovered-2026-12-08.png, and qa22-admin-accounts-retry-keyboard-2026-12-08.png. Loopback synthetic API/Vite only; no DB, Redis, or real accounts.
- The browser finding led to a regression test and fix: node --test test/account-load-error.test.js passed 3/3; full frontend node --test test/*.test.js passed 21/21; npm run build passed with the existing 541.09 kB AssistantChart chunk warning. This evidence covers this ADMIN account-list path only.

## SYS-01 Admin audit and rebuild role denial assertions (2026-12-08)

- Added assertions to `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: TEACHER, COUNSELOR, and STUDENT must receive 403 `FORBIDDEN` from `GET /api/v1/admin/audit-events` and `POST /api/v1/admin/derived-data/rebuild`; the existing ADMIN success assertions remain.
- `mvn -DskipTests test-compile` passed and compiled all 53 test sources with Java release 23. Then `mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test` passed 1/1 (zero failures/errors/skips) against disposable MySQL 9.6 schema `stu_stage3_test_authroutes20261208203058` on 33319 and isolated Redis on 16407. This exercises the full HTTP/security/DB fixture, including ADMIN success and all three non-admin roles denied on both routes. The exact schema was dropped and both dedicated listeners stopped; shared 3306/6379 remained untouched. Flyway noted MySQL 9.6 exceeds verified 8.1 and reported its optional cleanup procedure absent during V10; Mockito/JDK dynamic-agent warnings appeared.

## ADM-10 Scope replacement routes reject all non-admin roles (2026-12-08)

- `mvn '-Dtest=Stage4AccountSecurityMySqlTest#scopeReplacementRejectsInvalidTargetsRolesAndNonAdminWithoutChangingExistingGrants' test` passed 1/1 (zero failures/errors/skips) against disposable MySQL 9.6 schema `stu_stage4_test_adminscope20261208203438` on 33319 and isolated Redis on 16407. Teacher, counselor, and student scope reads were denied; teacher/counselor grant replacement was denied; post-request DB assertions confirmed existing teacher grants were preserved and no counselor grant was added. Exact schema dropped and test listeners stopped; shared 3306/6379 untouched. Flyway 9.6/verified-8.1 and optional V10 procedure cleanup warnings, plus Mockito/JDK dynamic-agent warnings, appeared.

## AUTH-04 Expired signed bearer logout response (2026-12-08)

- RED full Stage 4 HTTP test showed valid-signature expired JWT `POST /auth/logout` returned 401. The active `edu.stusystem.filter.BearerTokenFilter` now has a route-scoped branch only for `ExpiredJwtException` on exact logout POST: clears SecurityContext and returns `{revoked:true,alreadyExpired:true}` without authenticating a principal or inserting a revocation row. It writes an anonymous `AUTH_LOGOUT/SUCCESS` audit event with no actor, target, JTI, or token claims; audit failure does not change the response and logs only the exception type. Protected `/me` remains 401; a tampered signature on logout remains 401.
- Focused `mvn '-Dtest=Stage4AccountSecurityMySqlTest#expiredSignedBearerLogoutReturnsAlreadyInvalidWithoutCreatingIdentity' test`: 1/1 after fix, plus the existing same-token retry path; full `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test`: 44/44, zero failures/errors/skips. Isolated schema `stu_stage4_test_expiredlogout20261208` on MySQL 33319 and Redis 16407, dropped/stopped afterward; shared 3306/6379 untouched. Flyway MySQL 9.6 newer-than-verified-8.1 and Mockito warnings appeared.

## AUTH-04 Idempotent logout retry for the same revoked bearer (2026-12-07)

- RED full Stage 4 HTTP test found second logout with the same token returned 401. The active filter now allows a narrowly scoped retry only for exact POST `/api/v1/auth/logout` when the signed token JTI and account match an existing durable revocation row and the account remains active. The controller reuses `INSERT IGNORE`, so the retry succeeds without adding a second revocation row; other protected requests remain unauthorized.
- Focused `mvn '-Dtest=Stage4AccountSecurityMySqlTest#logoutCanBeRepeatedWithTheSameRevokedBearerWithoutRestoringAccess' test`: 1/1; full isolated `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test`: 43/43; after adding assertions for two successful logout audit events plus `/me` still 401, focused test again 1/1. Disposable schema `stu_stage4_test_logoutidempotency20261207`/MySQL 33319, isolated Redis/16407; schema and services removed afterward, shared 3306/6379 untouched. Flyway/Mockito warnings appeared.
- Expired-token logout and other AUTH/route combinations remain outside this focused case and need separate verification.

## AUTH-06/SYS-01 Reject forged JWT role and authVersion claims (2026-12-07)

- Added a full Stage 4 secured-route test using correctly signed tokens whose claims disagree with the active database account: teacher account claiming ADMIN against `/admin/accounts`, and teacher token with a future authVersion against `/me`. Both returned 401 `UNAUTHORIZED`; DB role/version remained unchanged.
- `mvn '-Dtest=Stage4AccountSecurityMySqlTest#bearerFilterRejectsRoleAndAuthVersionClaimsThatDifferFromDatabase' test`: 1/1 on disposable MySQL 9.6 schema `stu_stage4_test_claimguards20261207`/33319 and isolated Redis 5.0/16407. Schema dropped, test services stopped; shared MySQL/Redis untouched. Flyway and Mockito warnings appeared. This verifies these claim checks only, not the whole auth/API matrix.

## SYS-01 Teacher course intersection for grade list and analytics (2026-12-07)

- TEACHER queried authorized class A with ungranted course B: `/api/v1/grades` returned total/items zero, and `/api/v1/analytics/overview` returned zero records/students. The existing authorized class A + course A aggregate remained 2 records. This confirms grade facts from course B do not leak through either route family.
- `mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test`: 1/1 using disposable MySQL 9.6 schema `stu_stage3_test_teacherfiltermatrix20261207`/33319 and isolated Redis/16407. Schema dropped, temporary services stopped; shared 3306/6379 untouched. Flyway/Mockito warnings appeared.

## Full Maven non-database regression (2026-12-07)

- `mvn test`: 271 tests, 0 failures, 0 errors, 100 skipped; 171 executed tests passed. Skipped suites: `AiRealChartAcceptanceTest` 1, `AiRealSummaryAcceptanceTest` 1, `AuthCaptchaLoginMySqlTest` 2, `AiGradeWriteRollbackMySqlTest` 1, `HistoricalChartFactsMySqlTest` 1, `ScopedQueryMySqlTest` 28, `GradeConsistencyMySqlTest` 23, `LoginIdentifierMigrationConflictMySqlTest` 1, `RedisServiceDisconnectAcceptanceTest` 1, and `Stage4AccountSecurityMySqlTest` 41. These are opt-in real-model/Redis-disconnect or guarded database fixtures, not passed database coverage.
- Destructive DB URLs were unset. Spring datasource was explicitly pointed at unused loopback port 33320; disposable Redis 5.0 at 16408 was used for Redis unit cases and stopped after the suite. Verified 33320/16408 have no listeners; shared 3306/6379 remain running and were not destructively used. Existing Mockito dynamic-agent and compiler deprecation/unchecked warnings appeared.
- Stage 3/4/AI integration suites require their dedicated schemas and are not replaced by this run; see the dated isolated-run entries in `TASKS.md`. Product-wide SYS-01 and QA-22 remain open.

## SYS-01 Counselor grant removal affects lists, grades and options (2026-12-07)

- After removing counselor class B grant in the full authenticated Stage 3 test, `/students?classId=B` and `/grades?classId=B` each returned 200 with zero total/items; `/scope/options` retained only class A. Existing assertions cover 403 for B rankings/detail and zero B analytics, giving same-state evidence across route families.
- `mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test`: 1/1 against disposable MySQL schema `stu_stage3_test_counselorrevokequeries20261207`/33319 and isolated Redis/16407. Exact schema dropped and services stopped; shared DB/Redis untouched. Flyway and Mockito warnings appeared.

## SYS-01 Unsupported request Content-Type (2026-12-07)

- A MockMvc request sending `text/plain` to a JSON-only endpoint initially reached the generic handler and returned 500. `ApiErrors` now maps the unsupported media-type exception to fixed HTTP 415 / `UNSUPPORTED_MEDIA_TYPE`.
- `mvn '-Dtest=ApiErrorsTest,AuthControllerCaptchaTest' test`: 15/15, zero failures/errors/skips. This MVC error-boundary run requires no database or Redis; Mockito dynamic-agent warning appeared. Other endpoint-specific status mappings remain open.

## SYS-01 Student analytics ignores spoofed class scope (2026-12-07)

- STUDENT bearer called `/api/v1/analytics/overview` with own term/course plus another classId. Actual HTTP returned the caller's own course fact only: recordCount=1, studentCount=1, totalScore=70. The class filter did not expand or override the bearer-bound self scope; the valid term/course filter remained within own facts.
- `mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test`: 1/1 on isolated MySQL schema `stu_stage3_test_studentanalyticsfilter20261207`/33319 and Redis 16407. Exact schema dropped, temporary services stopped, shared 3306/6379 untouched. Flyway/Mockito warnings noted. Other route/resource cells remain open.

## QA-22 Student own-grades expired session (2026-12-07)

- Synthetic STUDENT `/me/grades` returned 401. ego-browser confirmed return to login, token/user cleared, identifier `qa-student-expired` retained, password/CAPTCHA answer cleared, expiry alert shown, and CAPTCHA image loaded.
- Screenshot: `evidence/stage5/role-state/qa22-student-own-grades-session-expired-2026-12-07.png`. Loopback synthetic only, actual viewport 888×640; no DB/Redis or real credentials. No code changes or automated tests in this browser inspection; other expiry/page states remain open.

## SYS-01 Shared student grade query ignores spoofed identity and class (2026-12-07)

- A STUDENT bearer requested `/api/v1/grades` with another student's `studentId` and another class's `classId`. The full application HTTP response still contained only the authenticated student's two grade rows; both row owners matched the bound student ID.
- `mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test`: 1/1. Disposable MySQL schema `stu_stage3_test_sharedgradespoof20261207` on 127.0.0.1:33319, isolated Redis on 16407. Schema and services removed/stopped; shared 3306/6379 untouched. This adds one shared-query self-scope case, not the entire role matrix.

## SYS-01 Student self-grade routes ignore spoofed studentId (2026-12-07)

- Added actual bearer-authenticated MockMvc checks that append another student's `studentId` to both `/api/v1/me/grades` and `/api/v1/me/grade-summary`. Each route still returned only the authenticated student's two records, proving identity comes from the bound account.
- `mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test`: 1/1. Disposable MySQL 9.6 schema `stu_stage3_test_studentselfparams20261207` on 33319 and isolated Redis 5.0 on 16407; exact schema dropped and services stopped, shared 3306/6379 untouched. Flyway/Mockito warnings appeared. Remaining role/resource matrix stays open.

## QA-22 Student own-grades Tab sequence and read-only scope (2026-12-07)

- On a synthetic STUDENT page with one own grade/summary, Tab from term filter reached Filter then the table scroll region. Filter showed a clear 2px focus outline and the scroll region a visible focus border. Inspection also confirmed student view exposes only term filter and own summary/grade rows; no teacher keyword/course/class/score filters or grade mutation/export actions.
- Screenshots: `evidence/stage5/role-state/qa22-student-own-grades-keyboard-filter-focus-2026-12-07.png` and `qa22-student-own-grades-keyboard-table-end-2026-12-07.png`. Loopback synthetic only, 888×640, no DB/Redis/writes. This is one STUDENT view and does not close QA-22.

## QA-22 STUDENT directory entry applicability correction (2026-12-14)

- Visually rechecked `qa22-student-grades-realapi-self-scope-2026-12-09.png`: the real-API STUDENT workspace navigation contains Overview, My Grades, AI Assistant and the account area; there is no separate Student Directory page. The current app uses internal `active` view state and role-derived menus, not URL route navigation.
- `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging` confirms the direct shared `GET /api/v1/students` API returns exactly the bound student's own profile row; it does not return other profiles. Separate `/api/v1/admin/students` profile maintenance is ADMIN-only and has real 403 coverage.
- QA-22 matrix now marks STUDENT Student Directory as N/A, cites the actual own-grades page and API self-scope evidence, and separates `/students` self-data behavior from `/admin/students` denial. The existing screenshot was visually reviewed; no new browser request or capture was made this continuation.

## QA-22 Student own-grades loading/failure/retry/empty (2026-12-07)

- Synthetic STUDENT first loaded one self grade and summary; a subsequent filter request showed loading/unknown total while clearing stale row/summary; 503 displayed alert/retry/unavailable state without stale data; retry returned 200 empty results, removed error and showed the successful empty state/zero count.
- Screenshots: `evidence/stage5/role-state/qa22-student-own-grades-loading-2026-12-07.png`, `qa22-student-own-grades-failure-2026-12-07.png`, `qa22-student-own-grades-recovered-empty-2026-12-07.png`. Loopback synthetic only, 888×640, no DB/Redis/real account or writes. Reuses the previously regression-tested student load-state implementation; no code or automated test changes this pass.

## SYS-01 Admin class-statistics filters and role denial (2026-12-07)

- Expanded the real authenticated Stage 3 matrix for `/api/v1/admin/classes/statistics`: ADMIN departmentId filter returned the two expected class IDs/dept IDs, entryYear=2099 returned the two matching classes, and an unmatched department returned an empty array. TEACHER, COUNSELOR, and STUDENT each received 403 `FORBIDDEN`.
- `mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test`: 1/1. Disposable MySQL 9.6 schema `stu_stage3_test_classstatsmatrix20261207` on 33319 and isolated Redis 5.0 on 16407; exact schema dropped and services stopped, shared 3306/6379 untouched. Flyway MySQL 9.6 newer-than-verified-8.1 and Mockito agent warnings appeared.

## QA-22 Admin student-row primary-link focus contrast (2026-12-07)

- RED test found `.new-shell .el-button--primary` forced white text onto transparent primary links; the focused admin “成绩详情” action became unreadable against the white table. The white text/fill rule is now scoped to non-link filled buttons; links use explicit dark colors and disabled links retain transparent backgrounds.
- ego-browser computed focused link text `rgb(29, 95, 191)` on the white panel, 6.10:1 contrast, with a visible 2px focus outline. Screenshot: `evidence/stage5/role-state/qa22-admin-students-detail-button-focus-contrast-fixed-2026-12-07.png`.
- `node --test test/*.test.js`: 20/20; `npm run build`: passed with existing AssistantChart 541.09 kB warning. Browser scenario used local synthetic admin data only; no DB/Redis.

## QA-22 Admin student directory loading/failure/retry (2026-12-07)

- Verified ADMIN's distinct `/admin/students` route with the shared student-page state UI: delayed first request exposed loading/unknown count; 503 discarded rows and showed persistent alert/retry/unavailable state; retry returned one synthetic student and restored count/data.
- Screenshots: `evidence/stage5/role-state/qa22-admin-students-loading-2026-12-07.png`, `qa22-admin-students-failure-2026-12-07.png`, `qa22-admin-students-recovered-2026-12-07.png`. Loopback synthetic only, no DB/Redis/real account or writes. No new code/tests this pass; previous shared UI regression is `student-load-error.test.js`.

## QA-22 Counselor student directory loading/failure/recovery (2026-12-07)

- Reused the student directory status UI with synthetic COUNSELOR scope: delayed initial request showed loading/unknown count; 503 showed persistent service alert/retry and unavailable-data state with no rows; retry returned 200 containing one assigned-class synthetic student and restored a one-row list.
- Screenshots: `evidence/stage5/role-state/qa22-counselor-students-loading-2026-12-07.png`, `qa22-counselor-students-failure-2026-12-07.png`, `qa22-counselor-students-recovered-2026-12-07.png`. Loopback synthetic API/Vite only, 888×640, no DB/Redis. No code/test changes this turn; this adds counselor browser evidence for the shared UI.

## QA-22 Teacher student directory expired session (2026-12-07)

- Synthetic TEACHER `/students` returned 401. ego-browser confirmed return to login, token/user cleared, identifier retained, password/CAPTCHA answer cleared, expiry alert shown and fresh CAPTCHA loaded.
- Screenshot `evidence/stage5/role-state/qa22-teacher-students-session-expired-2026-12-07.png`. Loopback synthetic only, viewport 888×640, no DB/Redis or real credentials. No implementation change or automated test in this inspection; other role/page expiry states remain open.

## QA-22 Teacher student directory loading/failure/retry/empty states (2026-12-07)

- Added student directory states after RED test found it only surfaced failures through a toast and retained no explicit retry/unknown-count state. The view now clears stale rows/count at request start, shows an accessible loading status, and keeps a persistent error alert/retry with unknown count and unavailable-data table message.
- Synthetic ego-browser TEACHER flow: delayed first `/students` request visibly showed loading; 503 produced persistent error/unknown count/no stale rows; Retry returned 200 with an empty set and switched to zero count plus successful empty message. Tab from search to class selector to Filter showed visible focus. Screenshots: `evidence/stage5/role-state/qa22-teacher-students-loading-2026-12-07.png`, `qa22-teacher-students-failure-2026-12-07.png`, `qa22-teacher-students-recovered-empty-2026-12-07.png`, `qa22-teacher-students-filter-keyboard-focus-2026-12-07.png`. Loopback synthetic only, viewport 888×640, no DB/Redis.
- `node --test test/student-load-error.test.js`: 1/1; full frontend `node --test test/*.test.js`: 19/19. `npm run build` passed with the existing 541.09 kB AssistantChart warning. Other role/page states remain open.

## QA-22 Administrator foundation dialog keyboard flow (2026-12-07)

- ego-browser synthetic ADMIN opened “新增学院”. The dialog initially received focus at its container; Tab proceeded to close, field, Cancel, Save, then cycled inside the dialog. Escape from Save closed it and returned focus to the invoking “新增学院” action with a visible outline.
- Screenshots: `evidence/stage5/role-state/qa22-admin-foundation-dialog-open-2026-12-07.png`, `qa22-admin-foundation-dialog-tab-cycle-2026-12-07.png`, `qa22-admin-foundation-dialog-escape-return-2026-12-07.png`. Loopback synthetic-only, 888×640; no DB/Redis or real account. Form was not saved. No code change or automated test was needed for this observed path; other dialog/page keyboard flows remain open.

## QA-22 Admin account import template expired session (2026-12-07)

- From synthetic ADMIN Accounts, the shared binary `downloadFile` handler requested `/admin/accounts/import-template`; the stub returned 401. Browser confirmed return to login, cleared token/user, retained `qa-admin-template`, cleared password and CAPTCHA answer, expiry alert, and fresh CAPTCHA challenge request.
- Screenshot: `evidence/stage5/role-state/qa22-admin-account-template-session-expired-2026-12-07.png`. Loopback synthetic only; no DB/Redis or real account. The shared Blob parser/401 recovery regression is `frontend/test/download-error-recovery.test.js`; latest full frontend run was 18/18 and build passed with the known AssistantChart chunk warning.
- A separate synthetic 400 `INVALID_TEMPLATE_FILTER` response kept the account directory and row visible, showed the server-provided template error message, and retained the token; screenshot `evidence/stage5/role-state/qa22-admin-account-template-invalid-request-2026-12-07.png`. This checks frontend error presentation only and does not claim that production emits this template-specific 400.

## QA-22 Administrator account export Blob errors (2026-12-07)

- Shared `downloadFile` was exercised from synthetic ADMIN Accounts: 400 `INVALID_ROLE` rendered “账户角色筛选无效” while the account page/row remained; the following 401 cleared token/user, retained the identifier, cleared password/CAPTCHA, displayed expiry and loaded a fresh challenge image.
- Screenshots: `evidence/stage5/role-state/qa22-admin-account-export-invalid-filter-fixed-2026-12-07.png`, `qa22-admin-account-export-session-expired-fixed-2026-12-07.png`. Synthetic loopback only. Frontend `node --test test/*.test.js` 18/18 and `npm run build` passed with the existing AssistantChart chunk warning. This verifies shared download error handling for account export, not every export/template route.

## QA-22 Teacher grade export Blob errors (2026-12-07)

- Browser RED observation: Axios `responseType:'blob'` wrapped JSON 400/401 error envelopes as Blob, so the existing catch showed generic “下载失败”; 401 also left the local session active. Added async parsing for Blob/string payloads, stable server message display for non-401, and the existing expired-session logout path for 401.
- Synthetic ego-browser final run: first 400 displayed `成绩范围必须位于0到100且最小值不大于最大值` while retaining the teacher grade page and its row; next 401 cleared token/user, retained `qa-teacher-export`, cleared password/CAPTCHA answer, displayed expiry notice, and loaded a fresh CAPTCHA image (`naturalWidth=1`). Screenshots: `evidence/stage5/role-state/qa22-teacher-grade-export-invalid-filter-fixed-2026-12-07.png` and `qa22-teacher-grade-export-session-expired-fixed-2026-12-07.png`. The local stub supplied the ordered 400/401 responses; no DB/Redis or real credentials.
- `frontend/test/download-error-recovery.test.js` captured the regression. Full `node --test test/*.test.js`: 18/18. `npm run build`: passed with existing 541.09 kB AssistantChart warning. Local services stopped after browser review; this only covers the teacher export error path.

## QA-22 Teacher grade page expired-session recovery (2026-12-07)

- In ego-browser, the synthetic TEACHER `成绩录入` view received 401 from `/grades`. The app returned to login, cleared token/user storage, retained identifier `qa-teacher-expired`, cleared password and CAPTCHA answer, showed “登录已过期，请重新登录”, and fetched a fresh CAPTCHA challenge/image.
- Screenshot: `evidence/stage5/role-state/qa22-teacher-grades-session-expired-2026-12-07.png`. DOM confirmed these values; actual viewport 888×640 and document width 888. Loopback synthetic API/Vite only; no real account or DB/Redis. No code changes or automated tests in this inspection. Other page/role expiry states remain open.

## QA-22 Teacher batch grade dialog keyboard focus (2026-12-07)

- RED browser observation: the synthetic TEACHER batch-entry dialog opened with focus on the dialog DIV, not the first required student selector. Calling the Element Plus component's `.focus()` did not move focus to its internal input. The open-complete handler now focuses the first selector's native input through its component ref.
- GREEN browser check: active element became the first student combobox input; pressing Escape closed the dialog and returned focus to “批量录入” with a visible outline. No rows were submitted. Screenshots: `evidence/stage5/role-state/qa22-teacher-batch-dialog-student-focused-2026-12-07.png` and `qa22-teacher-batch-dialog-focus-return-2026-12-07.png`. Synthetic loopback only, 888×640; no DB/Redis or real account.
- Frontend regression `node --test test/*.test.js`: 17/17; `npm run build`: passed with the existing 541.09 kB AssistantChart warning. No dedicated automated focus test was added; this keyboard behavior was verified in ego-browser.
- Full synthetic keyboard sequence: Tab traversed student/course/term/assessment/score/credits controls, row action, footer actions, and dialog close control, then stayed inside the modal; Shift+Tab from the first field reached the close control and Tab returned to the first field. With the student options popup open, Escape closed the popup first and kept the dialog; a second Escape closed the dialog and restored the trigger focus. With no popup open, Escape closed the dialog directly. Screenshots: `evidence/stage5/role-state/qa22-teacher-batch-dialog-tab-sequence-2026-12-07.png`, `qa22-teacher-batch-dialog-shift-tab-wrap-2026-12-07.png`, `qa22-teacher-batch-student-dropdown-open-2026-12-07.png`.

## QA-22 Counselor student grade detail dialog Escape (2026-12-07)

- ego-browser opened the synthetic counselor's student detail dialog from the “成绩详情” row action and observed the summary and grade tables. The dialog initially held focus as a modal container; focusing its close control and pressing Escape closed it and restored focus to the invoking row action, with a visible outline.
- Evidence: `evidence/stage5/role-state/qa22-counselor-student-detail-dialog-open-2026-12-07.png` and `qa22-counselor-student-detail-dialog-escape-2026-12-07.png`. Loopback synthetic API/Vite only, actual viewport 888×640, no DB/Redis or real account. No code change or automated test in this inspection; other role/modal paths remain open.

## QA-22 AI grade confirmation keyboard focus (2026-12-07)

- Before the fix, ego-browser showed the synthetic TEACHER confirmation dialog left focus on its container DIV instead of the current-password input. The view now focuses the input on Element Plus `opened`, after the transition finishes.
- Post-fix browser check: active element was `#ai-write-current-password`; pressing Escape closed the visible dialog and restored focus to the invoking “检查并确认” button. Password remained empty; confirmation/execute APIs were not called. Screenshots: `evidence/stage5/role-state/qa22-teacher-write-confirm-password-focused-2026-12-07.png` and `qa22-teacher-write-confirm-focus-return-fixed-2026-12-07.png`. Synthetic loopback-only state, 888×640 actual viewport; no DB/Redis or real credentials.
- Full frontend `node --test test/*.test.js`: 17/17; `npm run build`: passed with the existing 541.09 kB AssistantChart chunk warning. Synthetic API 18093 and Vite 5181 were stopped afterward. This closes the focus transition for this one dialog, not other modal keyboard flows.

## SYS-01 Exact class/course option sets by staff role (2026-12-07)

- Strengthened the real `/api/v1/scope/options` assertions: COUNSELOR class IDs exactly match assigned class A/B and courses are empty; TEACHER receives only class A and course A, matching the grant intersection IDs. This verifies returned resource identity as well as counts.
- `mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test`: 1/1. Disposable MySQL 9.6 schema `stu_stage3_test_teacheroptions20261207` at 127.0.0.1:33319 and isolated Redis 5.0 at 127.0.0.1:16407. The schema was dropped and the test listeners were stopped; shared 3306/6379 untouched. Flyway/Mockito warnings noted.

## SYS-01 Student all-term ranking is self-only (2026-12-07)

- Added a full Spring Boot HTTP assertion for STUDENT `/api/v1/classes/{ownClassId}/rankings/all-terms`: it returns only the authenticated student's row. Existing adjacent checks retain 403 for another student's class and verify the single-term ranking also contains only the caller. The endpoint derives identity from the bearer; no client-supplied student ID is used.
- `mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test`: 1/1. Disposable MySQL 9.6 schema `stu_stage3_test_studentrankallterms20261207` on 127.0.0.1:33319 and isolated Redis 5.0 on 127.0.0.1:16407. Schema dropped, both listeners stopped and ports verified closed; shared 3306/6379 untouched. Flyway newer-than-verified and Mockito dynamic-agent warnings appeared.

## SYS-01 Request binding and body parse errors (2026-12-07)

- RED: three MockMvc cases for missing required query parameter, path parameter type mismatch, and malformed JSON each produced 500 through the generic handler instead of the specified 400 parameter-error semantics.
- `ApiErrors` now returns HTTP 400 / `VALIDATION_ERROR` with a fixed prompt for those Spring MVC binding/conversion/body parse exceptions; existing bean validation shares the same response helper. The unknown-exception redaction and 413 upload handler remain covered.
- `mvn '-Dtest=ApiErrorsTest,AuthControllerCaptchaTest' test`: 12/12, zero failures/errors/skips. This local controller test needs no DB/Redis. Mockito dynamic-agent warning appeared. Other endpoint-specific error mappings remain to be audited.

## SYS-01 Unmatched resource and unsupported method responses (2026-12-07)

- RED: MockMvc dispatch of `NoResourceFoundException` and POST to a GET-only route both produced 500 under the generic handler.
- `ApiErrors` now maps resource absence to fixed 404 / `NOT_FOUND` and unsupported methods to fixed 405 / `METHOD_NOT_ALLOWED`, without reflecting request paths or framework details.
- `mvn '-Dtest=ApiErrorsTest,AuthControllerCaptchaTest' test`: 14/14, zero failures/errors/skips. This is local MVC verification without DB/Redis; full endpoint state-code parity remains open.
- Full application verification was then added to `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: authenticated GET `/api/v1/no-such-route` returned 404/`NOT_FOUND`; POST `/api/v1/auth/captcha` returned 405/`METHOD_NOT_ALLOWED`. `mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test` passed 1/1 against disposable MySQL schema `stu_stage3_test_errordispatch20261207` on 33319 and Redis 16407. The exact schema was dropped; only the disposable listeners were stopped; shared 3306/6379 remain untouched.

## SYS-01 Teacher authorized grade batch write (2026-12-07)

- Extended the existing authenticated four-role Stage 3 route matrix with a positive teacher batch request in the teacher's class/course grant intersection. `/api/v1/grades/batch` returned `created=1` and persisted exactly the authorized student/course row. The same test retains the mixed authorized/unauthorized-course batch rejection with zero partial rows and the unauthorized cross-class update rejection.
- `mvn '-Dtest=GradeConsistencyMySqlTest' test`: 23/23, zero failures/errors/skips. Disposable MySQL 9.6 loopback 127.0.0.1:33319 schema `stu_stage3_test_teacherbatch20261207`; isolated Redis 5.0 loopback 127.0.0.1:16407. Flyway warned MySQL 9.6 is newer than its verified 8.1 version; Mockito dynamic-agent warning appeared. Exact schema dropped and service processes stopped; shared MySQL 3306 and Redis 6379 untouched.

## SYS-01 Counselor assigned-class revocation HTTP boundary (2026-12-07)

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: after deleting counselor class B grant, grade-summary for that class's student returns 403; analytics overview filtered to that class returns 200 with both `studentCount` and `recordCount` equal to zero. An initial expectation of 403 for analytics was disproved by the integration run; the service's contract is scoped empty aggregation, and the test now verifies non-disclosure rather than assuming a denial status.
- Isolated command `mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test`: 1/1. Full `mvn '-Dtest=GradeConsistencyMySqlTest' test`: 23/23, zero failures/errors/skips. Disposable MySQL 9.6 on 127.0.0.1:33319, schema `stu_stage3_test_counselordetail20261207`; disposable Redis 5.0 on 127.0.0.1:16407. Flyway notes MySQL 9.6 exceeds verified 8.1; Mockito dynamic-agent warning appeared.
- Stage 3 fixture now requires explicit `REDIS_TEST_PORT`, rejects 6379 and invalid port range, and wires its Redis endpoint into Spring. The exact disposable schema was dropped; both test listeners were stopped and ports verified closed. Shared MySQL 3306 and Redis 6379 were untouched. This covers this counselor scope edge, not the full SYS-01 endpoint/role matrix.

## QA-22 Counselor grade empty and failure states (2026-12-07)

- ego-browser exercised the counselor grade page against a loopback synthetic API: successful empty response and HTTP 503 failure. The failure state retained an alert and retry action, cleared rows, displayed an unknown total and unavailable-data message. Tab traversal covered search, term, course, class, minimum/maximum score, and filter; the filter control showed a visible focus outline. Screenshots: `evidence/stage5/role-state/qa22-counselor-grades-empty-2026-12-07.png` and `qa22-counselor-grades-failure-fixed-2026-12-07.png`.
- After finding low contrast on the retry link over the pale error banner, `node --test test/grade-load-error.test.js` first failed the new contrast rule, then passed 2/2 after CSS specified dark normal/hover colors. `npm run build` passed; AssistantChart remains 541.09 kB with Vite's chunk-size warning.
- After the CSS fix, ego-browser measured retry text `rgb(127, 36, 27)` against banner background `rgb(255, 244, 242)`, a 8.97:1 contrast ratio; fixed-color failure screenshot: `evidence/stage5/role-state/qa22-counselor-grades-failure-contrast-fixed-2026-12-07.png`. Clicking Retry cleared the alert and restored the successful zero-record empty state; screenshot: `qa22-counselor-grades-retry-recovered-2026-12-07.png`. This proves the 503-to-200 empty recovery path, not recovery with populated rows.
- The original synthetic stub returned 503 indefinitely after its first empty response, so it could not exercise retry recovery. The local-only stub was changed to allow a later successful response and restarted for this browser pass. Loopback Vite/API were stopped afterward; no DB/Redis was used. Remaining roles/pages and modal keyboard behavior remain open.
- Full frontend regression after the final CSS change: `cd frontend && node --test test/*.test.js` passed **17/17**, 0 failures/errors/skips.

## QA-22 Administrator account empty/loading/expired states (2026-12-07)

- The ADMIN account page was exercised with a local synthetic API and Vite. A successful unmatched filter showed the zero count and “没有匹配的账户”. The delayed third account request kept `loading=true`; the page rendered an accessible `role=status` / `aria-live=polite` “正在读取账户…” message, “正在读取…” count, and a table loading empty-text. The screenshot was captured during the 8-second pending response: `evidence/stage5/role-state/qa22-admin-accounts-loading-2026-12-07.png`. Successful empty screenshot: `qa22-admin-accounts-empty-2026-12-07.png`.
- The same page's 401 recovery is documented in the previous QA-22 section: it retains username, clears password/CAPTCHA input, alerts that login expired, fetches a fresh challenge, and provides visible Tab focus. Screenshot: `evidence/stage5/role-state/qa22-admin-accounts-session-expired-fixed-2026-12-07.png`.
- Frontend `node --test test/*.test.js`: 15/15; `npm run build` passed with the existing 541.09 kB AssistantChart chunk warning. Browser viewport for this pass was 888×640 with no document-width overflow. Vite and synthetic API used loopback ports 5178 and 18085 and were stopped after capture; no database or real credentials.
- Evidence covers three states for one ADMIN page only; remaining roles/pages, permission-denied states, modal focus, and full QA-22 remain open. Window-size variation is not a blocker by user clarification.

## QA-22 Administrator account successful-empty result (2026-12-07)

- ego-browser against the local page and synthetic-only API stub searched an unmatched keyword from the ADMIN Accounts view. The successful empty response displayed “没有匹配的账户” and a zero count; the table kept its local horizontal scroller. Actual viewport 888×640; document width matched. Screenshot: `evidence/stage5/role-state/qa22-admin-accounts-empty-2026-12-07.png`.
- Loading-state capture was attempted but the saved screenshot showed the prior empty result, not an observable loading indicator. Do not count `qa22-admin-accounts-loading-2026-12-07.png` as accepted evidence. Automatic approval review rejected deleting that generated file, so it remains unaccepted in the evidence folder. The request timing/duplicate query path needs a further focused review.
- This verifies only the ADMIN account page's successful empty state. It does not close SYS-02 or QA-22.

## QA-22 Administrator account expired-session recovery (2026-12-07)

- ego-browser followed a real local page flow backed only by synthetic API responses: load ADMIN workspace and one account, search to trigger 401, then observe the returned login screen. The user-approved behavior keeps the username, clears password and prior CAPTCHA answer, exposes an alert “登录已过期，请重新登录”, and requests a new CAPTCHA without a page reload.
- Browser state after the transition: local token and user values were removed; username `qa-admin` remained; password and CAPTCHA input were empty; CAPTCHA image loaded; Tab from username moved to password with a visible computed focus outline. Actual viewport was 888×640, document width 888. Screenshot: `evidence/stage5/role-state/qa22-admin-accounts-session-expired-fixed-2026-12-07.png`.
- Synthetic backend on 127.0.0.1:18083 and Vite on 127.0.0.1:5177 used no database or real credentials. `node --test test/*.test.js`: 14/14; `npm run build` passed with existing 541.09 kB AssistantChart chunk warning. Both local listeners were stopped after capture.
- This is one ADMIN page/state transition; other role/page states, modal/focus-return paths, and full QA-22 remain open. Window-size variation is not treated as a blocker by user clarification.

## AOP-04 Logout, avatar, and AI write audit (2026-12-07)

- First full Stage4 run after adding logout assertions found no actor-associated `AUTH_LOGOUT` row. `IdentityService.revoke` accepted only a numeric account ID, so `AuditAspect` could not capture the authenticated principal. The service now accepts `CurrentUser`; target-ID resolution maps that actor argument to the account ID. Controller and the direct integration caller were updated.
- After that fix, `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test` passed **41/41**, 0 failures/errors/skips on disposable schema `stu_stage4_test_logoutavatarrecheck20261207`, MySQL 9.6 loopback 33318, Redis 5.0 loopback 16406. This includes logout after application restart and assertions for AUTH_LOGOUT actor/target. The avatar workflow asserts AVATAR_REPLACE success, forged PNG type failure with `AVATAR_TYPE_INVALID`, and AVATAR_REMOVE success.
- `mvn '-Dtest=AiGradeWriteRollbackMySqlTest' test` passed 1/1 on separate schema `stu_ai_test_writeaudit20261207` in the same isolated MySQL/Redis. It verifies AI_WRITE_DRAFT_PREPARE/CONFIRM success; AI_WRITE_EXECUTE failure audit survives the derived-ranking transaction rollback; grade and confirmation remain retryable; retry succeeds and consumes confirmation; the persisted confirm event does not contain the confirmation token.
- An initial failing run's MockMvc diagnostic displayed its synthetic Authorization header in the test console; the assertion was changed to count-based checks, so failures no longer dump request details. A scan of local Surefire reports found no serialized JWT marker. Both schemas were dropped; MySQL 33318 and Redis 16406 stopped with no listeners. Shared 3306/6379 untouched. Temporary MySQL datadir remains at `%TEMP%\stu-session-avatar-audit-20261207-34f7a911`. Flyway MySQL 9.6/verified 8.1 and Mockito dynamic-agent warnings appeared.
- Follow-up full non-database `mvn test`: 264 tests, 0 failures/errors, 100 guarded/opt-in skips. MySQL URLs were unset and Spring datasource was pinned to unused loopback 33319; isolated Redis 16407 was stopped afterward.

## AOP-04 Grade mutations and account/grade import audit (2026-12-07)

- `GradeConsistencyMySqlTest`: complete Stage3 suite **23/23**, with audit assertions for successful grade create/update/delete and target IDs, successful/failed grade batches and stable failure code, plus existing projection rollback audit behavior. Ran against disposable schema `stu_stage3_test_gradeaudit20261207`.
- The first Stage3 run was 22/23 because the new batch-audit assertion expected `INVALID_SCORE_RANGE`; the actual stable batch/API code is `INVALID_SCORE`. Correcting the assertion yielded the 23/23 result; production behavior was not changed.
- `Stage4AccountSecurityMySqlTest`: complete Stage4 suite **41/41**, with account import success/repeated-skip audit, invalid XLSX `FILE_CONTENT_INVALID` failure audit, grade import success and scope-rejection `GRADE_IMPORT_REJECTED` failure audit. Existing secret assertions verify account-import audit fields do not contain the temporary password.
- Both suites used separate schemas on disposable MySQL 9.6 loopback port 33317 and Redis 5.0 on 16405. Schemas were dropped; MySQL and Redis were stopped and listener checks were empty. Shared 3306/6379 were untouched. Temporary datadir remains at `%TEMP%\stu-grade-audit-20261207-921a7f4c`. Flyway MySQL 9.6/verified 8.1 and Mockito dynamic-agent warnings appeared.
- Logout, avatar, and the grade-write AI draft lifecycle are now covered by the adjacent section above. Other AI write operation types, remaining denial/edge branches, and audit persistence failure degradation are still outside this evidence; do not infer full AOP-04 completion.

## AOP-04 Account, grant, domain, and student audit coverage (2026-12-07)

- Stage4 `Stage4AccountSecurityMySqlTest`: 40/40, 0 failures/errors/skips on disposable MySQL 9.6 schema `stu_stage4_test_accountaudit20261207` (127.0.0.1:33315) and isolated Redis 5.0 (127.0.0.1:16403). Assertions cover account role/status/password-reset success, last-active-admin role/status rejection codes, individual scope assignment, course/class scope replacement success and rejection, and foundation department creation success plus unknown-kind failure. The scope/domain focused subset passed 4/4.
- Stage3 student audit cases: 2/2 for `studentLifecycleHttpRoutesTransferBindUnbindAndDelete` and `studentBatchIsAtomicAndRecountsEachAffectedClass` on disposable MySQL schema `stu_stage3_test_studentaudit20261207` (127.0.0.1:33316) and isolated Redis 5.0 (127.0.0.1:16404). They assert audit outcomes and error codes for class transfer, binding/unbinding, rejected/successful delete, and batch create success/failure.
- Both dedicated schemas were dropped. MySQL ports 33315/33316 and Redis ports 16403/16404 were stopped; listener checks were empty. Shared 3306/6379 were not used for test writes. Task-owned datadirs remain in `%TEMP%\stu-account-audit-20261207-b537d1a4` and `%TEMP%\stu-student-audit-20261207-cab54df1`. Flyway MySQL 9.6/verified 8.1 and existing Mockito dynamic-agent warnings were emitted.
- These cases extend AOP-04 evidence but do not cover every audited operation. Grade CRUD/batch/import, account import, logout, avatar, and AI write audit outcomes remain open.

## AOP-04 Login audit success, failure, and secret redaction (2026-12-07)

- The first isolated run with new database assertions failed as expected: four wrong-password requests for a known synthetic account returned 401 but produced zero `AUTH_LOGIN/FAILURE` events. The generic aspect could not identify the account after the method threw before returning `CurrentUser`.
- `IdentityService.authenticate` now records audit outcomes explicitly after resolving at most one account candidate. Known accounts receive actor snapshots; unknown identifiers stay anonymous and are not copied into audit fields. `AuthController` records CAPTCHA verification failures as anonymous `AUTH_LOGIN/FAILURE` with only the stable code. Password, challenge answer, submitted identifier, and JWT are excluded from event fields. Existing AOP annotations remain on the other identity write operations.
- `mvn '-Dtest=AuthCaptchaLoginMySqlTest,AuthControllerCaptchaTest' test`: 7/7 on dedicated schema `stu_stage4_test_authaudit20261207`, MySQL 9.6 loopback 33313, Redis 5.0 loopback 16402. Coverage includes known-account success, unknown identifier, wrong password, lockout rejection, CAPTCHA rejection, actor attribution, stable error codes, and persisted audit-field checks against the synthetic password and issued JWT. `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test`: 38/38, 0 failures/errors/skips on the same isolated endpoints/schema.
- No shared MySQL 3306 or Redis 6379 writes. The dedicated schema was dropped, MySQL 33313 and Redis 16402 were stopped, and neither port has a listener. The temporary datadir remains under `%TEMP%\stu-auth-audit-20261207-6f28b3d7`. Flyway emitted its MySQL 9.6 vs verified 8.1 compatibility warning, and Mockito emitted the existing dynamic-agent warning.
- A subsequent full non-database `mvn test` passed 260 tests, 0 failures/errors, 96 guarded/opt-in skips; MySQL test URLs were unset and Spring datasource was pinned to unused loopback 33314.

## AOP-04 Account and grade workbook export audit (2026-12-06)

- `ExportAuditTest` exercises the actual account and grade controller objects through `AuditAspect`: both full workbook generation and returned `ResponseEntity` are inside the audited boundary. Before adding the controller annotations, `mvn '-Dtest=ExportAuditTest' test` ran 2 tests and both failed the explicit event-count assertion (expected 1, actual 0); after adding `ACCOUNT_EXPORT` and `GRADE_EXPORT`, the final command passed 2/2.
- Added HTTP/database assertions to the existing Stage 4 integration fixture: successful account/grade XLSX downloads record `SUCCESS`; invalid account role and out-of-range grade filter return their stable 400 codes and record `FAILURE` with the same codes. `mvn '-Dtest=Stage4AccountSecurityMySqlTest#accountTemplateAndFilteredExportAreXlsxAndExcludeCredentialColumns+gradeExportUsesScopedFullFilterAndDoesNotRequirePageParameters' test` passed 2/2; complete `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test` passed 38/38, 0 failures/errors/skips.
- Integration ran on a newly initialized disposable MySQL 9.6 instance bound to 127.0.0.1:33311, dedicated schema `stu_stage4_test_exportaudit20261206`, and disposable Redis 5.0 bound to 127.0.0.1:16401. The only schema created for the run was dropped, MySQL was shut down, and Redis was stopped afterward; 33311, 16401, 5177, and 18082 had no listeners. Shared MySQL 3306 and Redis 6379 were not used for writes or outage checks. The temporary MySQL datadir remains under `%TEMP%\stu-audit-export-20261206-e97e2b2d` because automatic review rejected its recursive removal. Flyway warned that MySQL 9.6 is newer than its verified 8.1 version; Mockito dynamic-agent warnings also appeared.
- Follow-up full non-database `mvn test`: 260 tests, 0 failures/errors, 96 guarded/opt-in skips. MySQL test URLs and `DB_URL` were removed from the process environment and Spring datasource was pinned to unused loopback port 33312; disposable Redis 16401 was stopped after the run. This full suite does not replace isolated database suites.
- This verifies the two export operations only. Other AOP-04 audit categories remain open.

## SYS-02 管理员账户目录失败与重试浏览器验收（2026-12-06）

- 使用 ego-browser 检查本地 Vite 5177，代理明确指向本轮 synthetic API stub 18082；stub 的账户 GET 交替返回成功和 503。没有连接 MySQL、Redis 或真实账户数据。
- 页面实际显示 503 提示、持久错误 `role=alert`、重试按钮、“账户数未知”和“账户数据无法读取”；先前行已清空。点击重试后显示 3 个合成账户。截图见 `evidence/stage5/role-state/admin-account-refresh-error-current-2026-12-06.png` 与 `admin-account-refresh-recovered-current-2026-12-06.png`。
- 浏览器实测窗口为 888×1024，document 宽度 888；表格滚动容器 clientWidth 580、scrollWidth 980，横向内容保留在账户表容器中。此记录限于该管理员账户页及此 synthetic failure/recovery 流程；窗口尺寸不作为本轮阻塞条件，不外推到其他页面或角色。
- 前端回归 `node --test test/*.test.js` 12/12；`npm run build` 通过，AssistantChart chunk 541.09 kB 并保留 Vite 大 chunk warning。未执行后端测试。

## SYS-01 未知异常 HTTP 脱敏边界（2026-12-06）

- `mvn '-Dtest=ApiErrorsTest' test`: 3/3。`edu.stusystem.common.ApiErrorsTest#unexpectedHttpFailureReturnsStableRedactedResponse` 通过真实 MockMvc 请求一个 synthetic controller；控制器抛出包含标记字符串 `password_hash=synthetic-secret`、`private_table` 的 `IllegalStateException`。断言最终响应为 HTTP 500、`INTERNAL_ERROR`、固定中文提示，并且 JSON 不包含异常敏感文本。对现有 handler 的验证确认它返回固定 payload，未改变或记录异常 throwable。
- 该边界测试不证明各个业务 endpoint 的错误码/页面反馈都正确；逐端点 status matrix 和 role-specific UI errors 仍未验收。
- Full `mvn test` at the time this SYS-01 entry was recorded, including this regression: 258 tests, 0 failures/errors, 96 skips through documented DB/Redis/real-model opt-in guards. The later AOP-04 follow-up ran 260/0 failures/96 skips, recorded at the top of this file. Dedicated Redis 16401 stopped afterward; shared 6379 remained untouched.

## V10 登录标识跨字段唯一性（2026-12-06）

- 新增 Flyway V10 registry/trigger 后，在全新 `stu_stage4_test_loginconflict20261206` 上完整运行 `mvn '-Dtest=Stage4AccountSecurityMySqlTest,AuthCaptchaLoginMySqlTest' test`：37/37，0 failures/errors/skips；V1–V10 从空库应用。覆盖 manual account HTTP 409、直接 SQL 旁路唯一键拒绝、direct DB 并发恰好一胜一负、两个并发 API 创建恰好一条 HTTP 200 一条 409、学生号改名与账户同步一同拒绝/回滚、cross-field 导入跳过、用户名冲突、管理员初始化冲突，以及原 Stage4/CAPTCHA 回归。
- 独立 migration safety 测试：`mvn '-Dtest=LoginIdentifierMigrationConflictMySqlTest' test`，1/1，专用 `stu_stage4_test_migration_conflict20261206`。从空 schema 用 Flyway target V9 后插入两个旧账号交叉重复；V10 SIGNAL 失败且没有永久 `iam_login_identifier` 表。手动解决该专用 fixture 的冲突记录，执行 `Flyway.repair()` 后重试，V10 成功回填正确 owner，并清除失败遗留的辅助 procedure。
- 同一 V10 代码下重新运行 Stage 3 `GradeConsistencyMySqlTest` 22/22 与 AI `ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest` 30/30，分别在 fresh `stu_stage3_test_loginconflict20261206`、`stu_ai_test_loginconflict20261206` + Redis 16401。迁移与测试仅绑定本地 MySQL 33311/Redis 16401；MySQL 9.6 高于 Flyway verified 8.1，保留该提示。
- 上述 V10 专项 Stage4 记录为 PRO-02/05/06 新用例加入前的 37/37；后续 Stage4/CAPTCHA suite 更新为 40/40，完整 Maven 先更新为 257/0 failures/errors/96 guarded skips，再加入 SYS-01 未知异常用例后最新为 258/0 failures/errors/96 guarded skips，见下方对应验收段落。

## V10 登录标识全局唯一性（2026-12-06）

- 首轮 Stage 4 隔离 RED 复现跨字段冲突：账户 A 的 `business_no=stage4-teacher`，账户 B 创建 `username=stage4-teacher` 原先 API 返回 200；直接 SQL 也成功；并发交叉占用两条均提交。实现后 Stage 4 目标用例通过：新账号冲突 409、直接 SQL 被 registry 主键拒绝、并发 DB 写恰好一条成功、并发 API 创建是一条 200 加一条 409、绑定学生号改成他人 username 后 409 且 profile/business number 都回滚、用户导入把交叉冲突列为 skipped、用户名更新和初始化管理员冲突返回稳定错误。
- 新增 `LoginIdentifierMigrationConflictMySqlTest` 1/1：在专用空 schema 先应用 Flyway V1–V9，再写入两条跨字段冲突的历史账户；V10 按指定错误 fail-closed，且永久 registry 表未创建。模拟管理员解决碰撞后执行 `flyway.repair()` 并重试，V10 成功，registry 正确回填，失败留下的辅助 procedure 已清理。此用例不连接共享 `stu_system`。
- Stage 4 + CAPTCHA 完整刷新：`mvn '-Dtest=Stage4AccountSecurityMySqlTest,AuthCaptchaLoginMySqlTest' test` 37/37（Stage4 类 35、CAPTCHA login 2），专用 schema `stu_stage4_test_loginconflict20261206` / Redis 16401；覆盖 V1–V10 空库迁移和现有资料、安全、导入、权限、撤销回归。Stage 3 22/22，AI scope/chart/write rollback 30/30 在其他本轮 `stu_*_test_loginconflict20261206` schema / Redis 16401 各自通过。
- `mvn '-Dtest=LoginIdentifierMigrationConflictMySqlTest' test` 1/1：在独立 `stu_stage4_test_migration_conflict20261206` 验证 legacy cross-account collision 令 V10 明确失败且不创建 registry；删除其中一个冲突账户、Flyway repair 后重试成功并清除失败留下的临时 procedure。MySQL 9.6 高于 Flyway 已验证的 8.1 版本，出现已知 compatibility warning；Redis/MySQL 都仅绑定 127.0.0.1。
- V10 首轮且 PRO profile API boundary additions 之前的 full Maven snapshot：254 tests、0 failures/errors、93 skipped（DB guards、migration-conflict opt-in、Redis outage opt-in、real-model opt-in）。PRO-02/05/06 后续新增三条 Stage4 HTTP 集成方法；latest full suite 257/0 failures/96 guarded skips 见下方 profile API boundary section。前端 Node 11/11、build 通过；AssistantChart 541.09 kB 的 Vite warning 仍在。
- Cleanup: dropped only `stu_stage3_test_loginconflict20261206`, `stu_stage4_test_loginconflict20261206`, `stu_ai_test_loginconflict20261206`, and `stu_stage4_test_migration_conflict20261206`; stopped only MySQL loopback 33311 and disposable Redis 16401. Verified these ports and prior UI/API stub ports have no listeners; shared MySQL 3306 and Redis 6379 remain listening and were not changed. The task-owned MySQL datadir remains under `%TEMP%`.
- Final `git diff --check` passed; Git printed only existing CRLF normalization notices for modified Markdown files.

## JWT 期限规格对齐与回归（2026-12-06）

- 开发规格 §7.1 要求 bearer JWT 默认有效 7 天、且可配置。新增 `JwtServiceTest` 先失败，发现当前签发器固定 3600 秒；登录控制器另固定返回 `expiresIn=3600`。实现后期限来自 `security.jwt.expiration-seconds`（base 默认 `604800` 秒，可由 `JWT_EXPIRATION_SECONDS` 覆盖），登录响应 `expiresIn` 与签名 token 的 exp/iat 差值一致。
- 定向回归：`mvn '-Dtest=JwtServiceTest,AuthControllerCaptchaTest' test` 7/7；覆盖默认 7 天、Spring 自定义 90 秒属性、响应 `expiresIn` 与 token 期限一致、原 CAPTCHA 验证次序。
- 隔离集成刷新实际加载当前 Spring 配置：`GradeConsistencyMySqlTest` 22/22（`stu_stage3_test_jwt20261206`）；`Stage4AccountSecurityMySqlTest,AuthCaptchaLoginMySqlTest` 29/29（`stu_stage4_test_jwt20261206`）；`ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest` 30/30（`stu_ai_test_jwt20261206` + Redis 16401）。Stage3/4 使用 Redis endpoint 16401，AI fixture 使用其专属 `AI_REDIS_TEST_PORT=16401`；三类 schema 均为本轮专用 MySQL 9.6 / loopback 33311。
- 完整 `mvn test` 运行时所有 MySQL URL 未设置、测试 Redis 指向 16401：243 tests、0 failures/errors、84 skipped（受 fixture guards 的 Stage 3/4/AI DB、Redis outage opt-in、真实模型 opt-in）。数据库验证项目已单独在上文三组运行。
- 配置来源覆核只检查了本机 `application-local.yml` 是否定义 expiry key（仅输出存在/不存在，不读取值），以及运行进程是否有 `JWT_EXPIRATION_SECONDS` override；两处均未设置。本次未运行浏览器；前端不读取 `expiresIn`，本改动不改变其 UI。
- 本地隔离设施的 datadir、schema 删除和端口关闭状态记录于 `TASKS.md` 对应交接；共享 MySQL/Redis 未使用。

## PRO-03 密码策略边界（2026-12-06）

- `mvn '-Dtest=PasswordPolicyTest' test` passed 2/2. Real `PasswordPolicy.validate` is checked for accepted 8/20-character values, valid combinations of three character classes, rejection of 7/21 characters, insufficient classes, null password, and case-insensitive username reuse. No mocks or production changes were involved.
- This snapshot predates the later PRO and SYS test additions. At that time the latest suite was 258 tests, 0 failures/errors, 96 guarded skips; see the newer AOP-04 section above for the current 260-test run.

## PRO-02/05/06 profile API boundary update (2026-12-06)

- Added three Stage4 MySQL/MockMvc cases for real authenticated profile endpoints: username 2/31 characters rejected and 3/30 accepted; invalid email/phone and duplicate values return stable 400/409 while leaving profile fields unchanged; availability checks self, other account, email case/space normalization, phone occupancy, and invalid field.
- Target command `mvn '-Dtest=Stage4AccountSecurityMySqlTest#usernameUpdateEnforcesThreeAndThirtyCharacterBounds+contactUpdateRejectsMalformedAndOtherAccountsValuesWithoutChangingProfile+availabilityChecksUsernameEmailAndPhoneForSelfAndOtherAccounts' test`: 3/3. Full `mvn '-Dtest=Stage4AccountSecurityMySqlTest,AuthCaptchaLoginMySqlTest' test` on a fresh isolated V1–V10 Stage4 schema: 40/40. The first full-suite run after these tests had 257 cases; the later SYS-01 test brought that day's `mvn test` to 258 tests, 0 failures/errors, 96 guarded skips. A later run after AOP-04 export auditing passed 260/0 failures/96 skips. No frontend files changed during these API subsets; no new browser visual claim. Dedicated profile schema and task-owned MySQL33311/Redis16401 were cleaned; shared 3306/6379 remained untouched.

## AI 写草稿与全套回归刷新（2026-12-06）

- 修复后最新前端 `node --test test/*.test.js` 11/11；`npm run build` 通过，AssistantChart chunk 541.09 kB，Vite 仍报告大于 500 kB。
- 最新定向 AI 套件 `mvn -DskipTests test-compile`、`mvn '-Dtest=AiGradeWriteToolTest,AiPermissionExplanationServiceTest,AiProviderStubTest' test` 通过。隔离 Stage 3 `GradeConsistencyMySqlTest` 22/22；Stage 4 + CAPTCHA `Stage4AccountSecurityMySqlTest,AuthCaptchaLoginMySqlTest` 29/29；AI `ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest,AiGradeWriteRollbackMySqlTest` 30/30。全部使用本轮创建的独立 schema `stu_stage3_test_closure20261206`、`stu_stage4_test_closure20261206`、`stu_ai_test_closure20261206`，MySQL 9.6 仅监听 `127.0.0.1:33311`；隔离 Redis 仅监听 `127.0.0.1:16401`。AI fixture 要求 `AI_MYSQL_TEST_USERNAME/PASSWORD` 和 `AI_REDIS_TEST_PORT`，首次漏设后 context 在业务测试前失败；补齐环境后重跑通过。
- 完整 `mvn test`（所有 DB URL unset，临时 Redis 16401）：240 tests，0 failures/errors，84 skipped。跳过项均为其数据库 schema 守卫、显式 Redis outage opt-in 或真实模型 opt-in；相关 Stage 3/4/AI 数据库 suite 已如上分别执行。
- 本地运行 Spring Boot 连接 `stu_ai_test_closure20261206` 和 Redis 16401，`GET /v3/api-docs` 返回 OpenAPI 3.1.0 / 56 paths；AI permissions 与 write-draft GET、confirmations POST、execute POST 均在文档中。服务只监听 loopback 18189。
- ego-browser 合成页面确认窗口三视口/焦点/Escape 行为及截图见 `evidence/ai-write/README.md`；不连接真实 API/DB/Redis/模型。
- 该轮证据不构成完整 AUTH/ADM/PRO/SYS/AOP/QA 逐项或全页面 QA-22 验收；这些范围继续见 `TASKS.md` 与 `REMAINING-WORK.md`。

### CAPTCHA is mandatory in all profiles

The login controller always consumes and validates a challenge before password authentication. No profile property or Vite environment variable can bypass it. The controller suite verifies missing/invalid challenge rejection before identity authentication; Redis and disposable-MySQL suites cover one-time consumption, issuance limiting, failure closure, successful login, and preservation of password lockout. The 2026-12-03 bypass removal run passed controller 4/4, context 1/1, and Redis 6/6; the two MySQL login cases were skipped because no guarded disposable Stage 4 schema was configured. Ego-browser confirmed controls at 1693x800, but the API was not running, so challenge image loading and login submission were not browser-verified.

## Isolated full local regression refresh (2026-12-03)

- The shared local MySQL credential could not authenticate, so no schema was created in shared MySQL. A fresh disposable MySQL 9.6 server was initialized under a temporary datadir, bound only to `127.0.0.1:33306`; tests used a blank-password root only inside this isolated server and separate Redis instances on ports 16393–16397.
- Stage 3: `mvn '-Dtest=GradeConsistencyMySqlTest' test` passed 21/21 on fresh `stu_stage3_test_20261203`; Flyway applied V1–V8.
- Stage 4 + successful CAPTCHA login: `mvn '-Dtest=Stage4AccountSecurityMySqlTest,AuthCaptchaLoginMySqlTest' test` passed 29/29 on fresh `stu_stage4_test_20261203`.
- AI scope and historical facts: `mvn '-Dtest=ScopedQueryMySqlTest,HistoricalChartFactsMySqlTest' test` passed 25/25 on fresh `stu_ai_test_20261203`; AI provider was disabled, so no real-model call occurred.
- Combined full suite with Stage 3 schema and isolated Redis: `mvn test` passed 224 tests, 0 failures/errors, 56 skipped. The Stage 4 and AI destructive suites skipped under their different schema guards and passed separately above. The opt-in Redis outage case and real-model case remain excluded from this combined run; isolated Redis outage acceptance passed separately on 2026-12-03 as recorded in `TASKS.md`.
- `mvn '-DskipTests' package` passed. With the isolated Stage 3 database, runtime `/actuator/health` returned `UP`; `/v3/api-docs` returned OpenAPI 3.1.0 with 53 paths and the checked login, grade, self-summary, and admin-account paths. This was an HTTP contract smoke, not authenticated workflow acceptance. The health request also performed a read-only health check against shared Redis 6379; it did not write keys or alter the service.
- All three test schemas were dropped and verified absent; disposable MySQL shut down and port 33306 closed; isolated Redis processes were stopped. Automatic command review rejected recursive deletion of the exact temporary datadir, so empty disposable MySQL data files/logs remain under `%TEMP%\stu-system-e2e-mysql-20261203`. No destructive cleanup command was retried through another mechanism.
- No ego-browser review or authenticated role workflow ran in this refresh. The prior frontend build result is recorded in `TASKS.md`; current remaining scope includes page-specific QA-22 and real-model opt-in.

## Stage 3 grade consistency integration refresh (2026-12-02)

- `mvn '-Dtest=GradeConsistencyMySqlTest' test`: 21 tests, 0 failures/errors/skips against disposable schema `stu_stage3_test_c65f76dc` and temporary Redis `127.0.0.1:16488`; Flyway applied V1–V8 from empty schema. MySQL 9.6 reports that it exceeds Flyway's verified 8.1 version; Mockito dynamic-agent warnings remain.
- Coverage includes student transfer/census and rankings, atomic grade batches, concurrent same-class writes and duplicate creates, teacher class/course scope, authenticated HTTP role boundaries, grade version conflicts, GPA/census aspects, all-term rankings, old/new ownership updates/deletes, empty/zero-credit behavior, student account binding lifecycle, derived-data rebuild, and transaction rollback after projection failure.
- An initial attempt used a schema name with more suffix segments than the test fixture allows; the fixture failed its explicit target guard before business tests. It was not counted. The retry used the documented one-suffix schema form and all 21 tests executed. The disposable schema was dropped and Redis 16488 stopped; shared `stu_system` and Redis 6379 were not used. Local application ports 8080/5173 remained running.
- This is a focused Stage 3 integration suite, not the full Maven suite, all-role UI review, or full QA-22 acceptance.

## Stage 4 account and security integration refresh (2026-12-02)

- `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test`: 27 tests, 0 failures/errors/skips against disposable schema `stu_stage4_test_027c1836` and temporary Redis `127.0.0.1:16489`; Flyway validated V1–V8 and the schema was current. MySQL 9.6 exceeds Flyway's verified 8.1 version; Mockito dynamic-agent warnings remain.
- Coverage includes teacher/counselor grant replacement and rejection, counselor empty-scope denials, account and grade XLSX import/export bounds and authorization, audit redaction, profile/contact/password updates, credential invalidation after role/status changes and process restart, password failure limits, avatar ownership/retry cleanup, bound-student role protection, final-active-admin protection, and Redis lock visibility across context restart and a separate JVM.
- Cleanup confirmed the disposable schema was absent and Redis 16489 stopped; shared `stu_system` and Redis 6379 were not used. Local app ports 8080/5173 remained running. This is a focused Stage 4 suite, not a full product or browser acceptance pass.

## AI 图表对话气泡（2026-11-30）

- 命令：`mvn '-Dtest=AiProviderStubTest' test`；16 tests、0 failures/errors/skips。新增覆盖图表开关开启时文字 SSE 后发送 `chart_ready`、ChartSpec ID 回传，以及图表不足时回答带原因且没有 `chart_ready`。其余用例覆盖现有安全缓冲、调用工具、取消与凭据失效。使用本地合成 HTTP provider stub，不连接真实模型、MySQL 或 Redis。
- 前端命令：`npm run build`；构建通过。输出 chunks：index JS 291.71 kB，RoleWorkspace JS 334.85 kB，懒加载 AssistantChart JS 540.46 kB；Vite 对大于 500 kB 的 AssistantChart chunk 发出提示。图表及 ECharts 仅在懒加载组件中，不进入首次工作区 chunk。
- 未验证：真实 ChartIntent 选择、教师/辅导员/学生真实页面流程、数据变化后的历史重查、所有键盘路径和完整 QA-22。四角色范围/撤权/过期/历史级联已由隔离数据库集成覆盖；单个 ADMIN 的真实图表页面视口复核另见 2026-12-01 条目。

## AI ChartSpec 图表边界单测（2026-12-01）

- `mvn '-Dtest=AiChartServiceTest' test`：5 tests、0 failures/errors/skips。覆盖单学生 GPA 趋势类别和值/分母数组对齐、成绩区间顺序及记录数/去重人数独立分母、单学期趋势/单课程比较不足拒绝，以及 CLASS 尚不支持时拒绝。
- 测试使用合成快照和 mock 快照服务，仅验证 ChartSpec 组装/组合校验；不替代真实 SQL 数据范围或历史图表 API 集成验收。

## CLASS 受限 SQL 聚合和图表（2026-12-02）

- `mvn '-Dtest=AiChartServiceTest' test`：7 tests、0 failures/errors/skips。覆盖 CLASS 白名单柱状图、名称/均分/记录数/人数数组对齐、学生拒绝、单班级数据不足及超过 8 个班级时拒绝（不截断）；使用合成快照验证服务端 ChartSpec 组装。
- 使用专用 MySQL 9.6 schema `stu_ai_test_20261202class` 与临时 Redis `127.0.0.1:16486` 执行 `mvn '-Dtest=ScopedQueryMySqlTest' test`：24 tests、0 failures/errors/skips。新增 SQL 聚合用例比较 ADMIN/TEACHER/COUNSELOR/STUDENT 可见结果；教师获准两个班级但只获准一门课程时，班级平均分和记录数排除未授权课程成绩。新增历史图表 API 用例检查管理员、教师、辅导员的组别和均分/记录分母，且学生 CLASS 返回 `AI_CHART_UNSUPPORTED`。
- 当前 SQL 聚合复用成绩读取的 GradeFilter，故范围仍在数据库 WHERE/EXISTS 内执行；每个 snapshot 事实摘要含受限班级聚合，过期历史意图刷新按当前 scope 重建。最多 8 个班级，查询最多取 9 组以检测超限并拒绝，不静默截断。
- 验收后专用 schema 已删除、Redis 16486 已关闭；共享 `stu_system` schema 与 Redis 6379 未用于破坏性测试。MySQL 9.6 高于 Flyway verified 8.1，以及 Mockito/JDK 动态 agent、Spring AI 弃用提示仍存在。未验证真实模型的 CLASS 意图选择和真实角色 UI/浏览器表现。

## CLASS 意图选择与模型输入边界（2026-12-02）

- `mvn '-Dtest=AiProviderStubTest#chartPlannerSelectsClassComparisonUsingOnlyVisibleClassCount' test`：1/1 通过；`mvn '-Dtest=AiProviderStubTest' test`：17/17 通过。
- 使用真实 Spring AI/OpenAI SDK 与本机合成 HTTP completion stub，实际调用 `AiChartPlanningService`。stub 返回 `BAR + ARITHMETIC_AVERAGE + CLASS` 时，TEACHER 生成 CLASS 图表；发送给模型的 user prompt 包含 `classCount=2`，不包含合成班名或班级 ID。相同 stub 选择用于 STUDENT 时，经真实 `AiChartService` 白名单校验拒绝，不产生 ChartSpec。
- 这验证 prompt 组装与服务端角色拒绝，不证明真实 DeepSeek 会正确选择班级对比，也不覆盖真实 UI。没有连接外部模型、数据库或 Redis。

单班级数据不足的边界追加于 2026-12-02：`mvn '-Dtest=AiProviderStubTest#chartPlannerFailsClosedWhenModelSelectsClassButOnlyOneIsVisible' test` 1/1 通过；新增后完整 `mvn '-Dtest=AiProviderStubTest' test` 18/18 通过。即使模型 stub 错选 CLASS，当前仅有一个可见班级时服务端仍返回固定数据不足提示，不生成 ChartSpec；prompt 仍仅包含可见班级数，不含班名或 ID。本机当时没有 Vite/Spring Boot 页面监听，因此未进行真实 UI 验收。

## CLASS 真实模型合成数据验收（2026-12-02）

- 在 opt-in 测试 `AiRealChartAcceptanceTest` 中，以真实 DeepSeek ChatModel、实际 `AiChartPlanningService`/`AiChartService` 和两组纯合成班级聚合事实执行一次意图选择。命令 `mvn '-Dtest=AiRealChartAcceptanceTest' test`：1 test、0 failures/errors/skips。模型选择 `BAR + ARITHMETIC_AVERAGE + CLASS`；返回 ChartSpec 类别、均分和记录/人数分母均匹配合成输入。
- 测试只连接 DeepSeek API，不连接 MySQL、Redis 或本地应用。key 从未跟踪本机配置安全注入进程环境，未出现在命令行、代码或日志；执行后清除环境变量。该单次真实调用不代表持续可靠性或真实角色 UI 验收。
- 实页检查未执行：本机没有 Vite/Spring Boot 监听，故未登录或打开 ego-browser。

## Dashboard 摘要真实模型合成数据验收（2026-12-04）

- 新增 opt-in `AiRealSummaryAcceptanceTest`，用真实 `AiSummarySnapshotService`、真实 DeepSeek ChatModel 与仅包含合成教师身份/聚合成绩的 mock 范围查询，检查真实模型输出通过服务端敏感信息、项目符号、长度与数字来源校验。运行 `mvn '-Dtest=AiRealSummaryAcceptanceTest' test`，最近一次 1/1 通过；key 仅从根目录本机 `application-local.yml` 在进程内注入测试环境，未打印或写入仓库/测试报告。测试断言只报告布尔校验和输出长度，不在失败消息写入模型回答。
- 首次真实调用被数字来源校验拒绝。脱敏诊断表明长度、格式、敏感内容检查通过，只有数字白名单失败；模型复述了服务端固定分数区间边界（例如 90、89、60、79），这些数字原本仅在区间字符串中，不在 JSON 数字节点中。现将 `scoreDistribution[].range` 的数字边界加入白名单，stub 回归及真实调用通过。没有保存或输出真实模型回答正文。
- 2026-12-06 将同一 synthetic teacher 快照上的真实 provider 调用重复为 3 次，以 `mvn '-Dtest=AiRealSummaryAcceptanceTest' test` 复跑：1 JUnit test 通过，内部 3 次 DeepSeek 响应均通过长度、项目符号、敏感内容和数字来源校验。该小样本只表示这三次通过，不代表长期稳定性。重新检查 Surefire TXT/XML 报告，未发现 key、合成课程标识或回答正文。
- 后续配置/摘要回归 `mvn '-Dtest=AiModelConfigurationTest,AiSummarySnapshotServiceTest,AiProviderStubTest#summaryExplanation*,AiProviderStubTest#emptySummaryDoesNotCallModelOrInventZeroMetrics' test` 通过 13/13。Mockito 动态 agent 与 Spring AI 既有弃用提示仍存在。
- 该真实调用不连接 MySQL/Redis，也不证明真实登录账户、四角色模型行为、浏览器页面或长期输出稳定性；此前 stub 浏览器证据仍见 `docs/evidence/ai-summary/README.md`。

## AI 图表真实页面与多视口复核（2026-12-01）

- ego-browser 2.2.1、登录后的 ADMIN、真实本地应用（Vite 5173 / Spring Boot 8080）及当前授权数据。启用“绘制图表”后请求当前授权范围成绩分布；回答后真实显示独立 ECharts 图表气泡，含 5 个分数段记录/人数表；“刷新数据”重新请求成功且无卡片错误。
- 检查 1440×900、1280×800、768×1024。三个 viewport 下 document 宽度均等于 viewport；768px 时发现区间标签碰撞，修复窄绘图区旋转并自动避让标签，范围说明单行省略；表格横向滚动限定在卡片内。
- Tab 可到刷新按钮、数据表、图表开关和消息框；刷新按钮显示 2px focus outline。此为单个 ADMIN 图表流程的实际检查，不代表四角色、所有键盘路径或完整 QA-22 通过。
- 截图：`docs/evidence/ai-chat/ai-chart-1440x900-2026-12-01.png`、`ai-chart-1280x800-2026-12-01.png`、`ai-chart-768x1024-2026-12-01.png`、`ai-chart-table-768x1024-2026-12-01.png`。前端 `npm run build` 通过；懒加载 AssistantChart chunk 541.09 kB，Vite >500 kB 警告仍在。

## AI 非数据库定向回归（2026-12-01）

- 定向运行全部 AI 非数据库测试类（含 provider HTTP stub、撤销/取消、会话/范围服务、图表与快照单测）：65 tests、0 failures/errors/skips。
- 首轮回归发现 `AiProviderStubTest.revocationDuringProviderWaitStopsTheReplyBeforeAnyContentDelta` 仍要求撤销后发送 `INVALID_CREDENTIALS` SSE error。当前 fail-closed 契约要求原凭据撤销后直接关闭流、不发送错误或业务事实；更新断言后单项复跑 1/1 通过，随后完整定向回归 65/65 通过。
- 此套件不包含 `ScopedQueryMySqlTest` 破坏性 fixture；四角色历史图表范围/撤权集成仍需独立 `stu_ai_test_*` schema 和临时 Redis，尚未执行。ego-browser 图表真实页面验收也尚未执行。

## V8 图表意图历史集成（2026-11-30）

- 使用专用 MySQL schema `stu_ai_test_chart_20261130` 和临时 Redis `127.0.0.1:16482`。命令 `mvn '-Dtest=ScopedQueryMySqlTest' test` 通过 20/20；Flyway 从空 schema 验证并应用 V1–V8，完整上下文断言八个迁移版本。
- 新增 `historicalChartIntentIsOwnerBoundRequeriedAndCascadesOnConversationDelete`，单独运行 `mvn '-Dtest=ScopedQueryMySqlTest#historicalChartIntentIsOwnerBoundRequeriedAndCascadesOnConversationDelete' test`，1/1 通过。覆盖 owner-only 历史 block 读取、异主体 404、历史重查返回新的 chartId/datasetId，以及删除会话后 ai_chart_block 外键级联清除。
- 测试输出包含 MySQL 9.6 高于 Flyway 已验证版本 8.1 的警告，以及 Mockito/JDK 动态 agent 提示。两次运行共覆盖 21 次测试执行，不代表完整 Maven 回归或四角色图表验收。
- 清理后确认专用 schema 不存在，临时 Redis 16482 已停止；未使用 `stu_system` 或 Redis 6379。未执行真实模型或 ego-browser 验收。

## 历史图表四角色范围与撤权集成（2026-12-01）

- `ScopedQueryMySqlTest#historicalChartRefreshUsesEachRolesCurrentScopeAndStopsAfterTeacherGrantRevocation` 为 ADMIN、TEACHER、COUNSELOR、STUDENT 分别保存并重查成绩分布意图，校验返回记录数分母符合合成夹具的可见范围（3、1、2、2）；之后移除教师课程授权，要求同一历史意图重查返回 `AI_CHART_INSUFFICIENT_DATA`，不重放旧聚合事实。
- 使用专用空 schema `stu_ai_test_roles_20261201b` 和临时 Redis `127.0.0.1:16483`，`mvn '-Dtest=ScopedQueryMySqlTest#historicalChartRefreshUsesEachRolesCurrentScopeAndStopsAfterTeacherGrantRevocation' test` 1/1 通过；完整 `mvn '-Dtest=ScopedQueryMySqlTest' test` 22/22 通过。完整套件同时覆盖历史意图 owner 隔离/404、重查生成新 chartId/datasetId、会话过期返回 410 和删除级联。
- 验收后确认专用 schema 已删除、Redis 16483 已优雅关闭且端口关闭、PID 标记和临时日志已移除。未使用共享 `stu_system` schema 或 Redis 6379。测试期间发现撤权用例误发新 bearer，因会话绑定原凭据正确返回 404；改为复用该会话原 token 后通过。MySQL/Flyway 和 Mockito/JDK 的既有兼容/agent 警告仍会出现。

## 历史图表事实变化重查（2026-12-02）

- 使用 MySQL 9.6 专用空 schema `stu_ai_test_20261202facts` 和临时 Redis `127.0.0.1:16485`；`mvn '-Dtest=HistoricalChartFactsMySqlTest' test` 1/1 通过。测试以独立非事务方式创建唯一合成账户、成绩、会话与历史图表意图；第一次 API 查询得到 80 分位于 `[80,90)`，提交成绩改为 75 后第二次 API 查询把记录移入 `[70,80)`，总记录数保持 1 且 chartId 改变。 finally 清理测试创建的关系数据。
- 同一隔离环境执行 `mvn '-Dtest=ScopedQueryMySqlTest' test` 22/22 通过，Flyway 从空 schema 应用 V1–V8；MySQL 9.6 高于 Flyway verified 8.1 的兼容提示存在。
- 清理后确认专用 schema 已删除、Redis 16485 已停止；默认 MySQL 3306 和共享 Redis 6379 未停止或改动。此项验证真实历史重查与成绩事实变更，不覆盖模型选择、其他角色真实 UI 或 CLASS 图表分组。

## AI 受限汇总工具回归（2026-11-29）

- AI 定向最新独立命令：24 tests、0 failures/errors/skips；AI + 隔离 MySQL 合并回归：62 tests、0 failures/errors/skips。覆盖 synthetic function-call 两轮请求、SSE、查询意图识别、唯一范围匹配/越界拒绝、别名 DTO、未调用工具拒答、脱敏及限次。
- 全套 Maven 最终复跑：`REDIS_TEST_HOST=127.0.0.1 REDIS_TEST_PORT=16480 mvn test`。198 tests，0 failures/errors，70 skipped；跳过项由 MySQL fixture 守卫与显式故障 opt-in 触发，验证码 Redis 用例在专用 Redis 16480 实际执行。
- 隔离应用集成：`ScopedQueryMySqlTest` 指向专用 `stu_ai_test_fix20261129` 与 Redis 16480，19/19 通过。Flyway 从空 schema 应用 V1–V6；覆盖全上下文、真实 bearer、范围工具查询及 DTO 名称脱敏。
- 前端：`npm run build` 通过。真实账号浏览器 GPA 问答与授权汇总查询已实际完成，见下方 SSE 验收证据。

## AI SSE 浏览器验收与异步安全回归（2026-11-29）

- 真实浏览器中，管理员使用真实 DeepSeek 完成 GPA 规则问答及当前范围汇总查询。两条 SSE 都自然完成，无需点击停止；消息在当前会话中显示，最终汇总渲染成指标定义项和分布表格。证据截图及口径见 [ai-chat evidence](evidence/ai-chat/README.md)。
- 发现第一次 SSE 卡在“正在生成”：后端日志为 servlet async redispatch 的 `AuthorizationDeniedException`。全应用 `ScopedQueryMySqlTest#servletAsyncRedispatchCanCompleteAnAlreadyAuthorizedSseRequest` 在修复前 401 失败，修复后 400 `AI_CONSENT_REQUIRED` 到达 controller。只放行 `DispatcherType.ASYNC`，初始 REQUEST 仍需认证；真实浏览器在新代码下自然结束。
- `AiMessageSafetyGuardTest` 覆盖模型输出的 Markdown 换行和 tab 保留；前端通过 `npm run build` 并在浏览器检查真实问答/表格呈现。前端渲染只创建 Vue 原生节点，不使用 `v-html`。
- 清理：仅本轮创建的 Stage3、Stage4、AI disposable schema 已删除并确认不存在；专用 Redis 16480、后端和前端服务已停止。共享 Redis 6379/16479 保持运行。

## AI-SCOPE / AI-PERM 本轮验证（2026-11-29）

- `ScopedQueryMySqlTest`：15/15，专用 `stu_ai_test_scope20261129_f31d4015` + 临时 Redis 14264。覆盖完整应用无 AI key 启动/V1–V5、四角色详情/概览/目录/选项/排名、空授权、首次成绩学生发现、未知/越界同形、实时授权/调班/版本/禁用、字面关键词与业务学期顺序、排名 SQL 限额，以及权限解释的真实 bearer/伪造参数/撤销/匿名/空授权。
- `Stage4AccountSecurityMySqlTest`：27/27，独立 `stu_stage4_test_aiscope20261129_f3a32175` + 临时 Redis 3941；在范围/扫描/排名变更后重跑，包含既有空范围辅导员用例。
- 最终 selected Maven package：56 tests、0 failures/errors/skips，含 provider、范围、权限说明、SQL 限额及认证/错误/成绩/AOP/导入/敏感密码回归。不是全套测试；未执行的其他套件不计为 skip。
- 两个最终专用数据库均已删除，所属 Redis 进程已停止。没有使用 stu_system 或共享 Redis。原 MySQL 9.6/Flyway verified8.1、Mockito/JDK 与弃用/unchecked warning 仍保留。

精确命令、脱敏分组汇总、环境清理状态及未覆盖项见 [证据](evidence/ai-scope/README.md)。没有真实 DeepSeek、助手会话长连接、写确认、前端构建或浏览器证据；内部读取边界不能代替模型工具的最终数据最小化与持续原凭据校验。

## AI 助手验证计划与 CORE 局部证据

2026-11-29 会话管理实现后，`AiConversationServiceTest`、`AiCredentialReferenceTest` 与 bearer 过滤器测试共 12 项通过。随后在专用 `stu_ai_test_chat20261129b` 和 Redis 16479 上运行 `mvn -q '-Dtest=ScopedQueryMySqlTest' test`，16/16 通过、0 failures/errors/skips；Flyway 从空库应用 V1–V6，完整上下文及真实 bearer 会话创建/列表/删除/跨账户统一404通过。首次集成运行发现多构造器导致 Spring 无法注入 `AiConversationService`，显式标记生产构造器后复跑通过。自动执行策略拒绝清理命令，故该 schema 与临时 Redis 16479 仍保留；未使用 `stu_system` 或 Redis 6379。幂等登记并发、异步流撤销仍未覆盖。

2026-11-29 新增 `AiCredentialBoundedExecutorTest`、`AiActiveStreamRegistryTest` 与 `AiRateLimitServiceTest`。合并定向测试21项通过，覆盖运行中撤销取消、任务完成前复核、身份状态故障、超时、队列饱和、单账户并发、取消归属、账户/IP/会话限流及 Redis 故障拒绝。当时执行器尚未接入 ChatClient/SSE；当前接入及路由级撤销/过期用例见本文件顶部 2026-12-10 记录。隔离 `ScopedQueryMySqlTest` 当时运行16/16通过，完整上下文包含这些 Bean。

2026-11-29 新增受限聊天 SSE 后，`AiProviderStubTest` 11/11 通过，覆盖真实 Spring AI HTTP stub 的通用回答、完整文本审核、敏感输出不发送 delta、请求取消中断 provider、受控凭据在 provider 等待期间失效后停止输出。凭据失效使用 IdentityService stub，尚非 MySQL 改密/撤销集成。`AiMessageSafetyGuardTest` 5/5（含伪造个人成绩断言拒绝）与 `AiConversationServiceTest` 8/8 通过。隔离 `ScopedQueryMySqlTest` 最新运行18/18通过，覆盖真实 bearer consent/AI关闭/成绩查询拒绝、V6消息 CAS/幂等重放和完整上下文。未连接真实 DeepSeek。

验收入口为 [AI-CONTRACT 第 6 节](AI-CONTRACT.md#6-验证门槛与开发入口) 和设计稿第 16.5 节，分别覆盖技术门槛与体验子项。先验证固定依赖候选的隔离 POM 解析/Java 23 编译、关闭功能无密钥启动、ChatClient stub 和 MVC SSE 取消；POM 可下载不等于运行兼容。

以可控模型 stub、专用 `stu_ai_test*` 空库和临时 Redis 验证四角色边界、空授权、未知/越界一致、注入、在途撤销/改密/授权变更、历史重查、限流/故障拒绝、请求去重/取消/晚到、摘要筛选竞态和图表分母。写操作另测密码共享限流、草稿篡改、确认重放/过期、并发版本和派生事务回滚；未验收操作保持关闭。新 fixture 必须有独立 schema 前缀守卫，不复用 Stage 3/4 库。

最后以合成数据进行真实 DeepSeek 与 ego-browser 验收，覆盖 1440×900、1280×800、768×1024、四角色 Dashboard、内嵌图表、密码窗口及键盘/失败状态，保存脱敏证据。以上业务安全与 UI 验证是计划。2026-11-29 已执行 provider 基础部分：配置上下文 5 项、实际 SDK 合成 HTTP/SSE 7 项，加相关回归的 selected Maven package 共 37 项，0 failures/errors/skips；精确命令及限制见 [AI-CORE 证据](evidence/ai-core/README.md)。该 CORE 记录当时未覆盖完整应用与数据库；本轮 AI-SCOPE 已补完整无密钥上下文和隔离 MySQL/Redis 证据。助手长连接鉴权与真实模型仍未执行，不将测试专用 MVC harness 当作实际助手接口。

The source specification's QA-01 through QA-24 in section 11.2 are the acceptance baseline. Prioritize real MySQL/Redis behavior, Spring proxy and transaction behavior, and API authorization; mocks alone cannot establish these guarantees.

Record each executed command, environment prerequisites, result, and uncovered behavior in `docs/TASKS.md` or a dated evidence document. The isolated integration suite requires `MYSQL_TEST_URL`, `MYSQL_TEST_USERNAME`, and `MYSQL_TEST_PASSWORD`, and must target only a database whose name begins with `stu_stage3_test`. Never point its destructive fixture setup at `stu_system`.

## Unified Regression Plan (2026-11-28)

This plan covers the service package reorganization (`admin`, `teacher`, `counselor`, `student`, and `common`) and the new `CounselorService` controller dispatch. It was executed on 2026-11-28; command results, fixture isolation, browser review, and remaining gaps are recorded in `docs/TASKS.md`.

## CAPTCHA Focused Verification

`AuthCaptchaLoginMySqlTest` is a dedicated Stage 4 schema integration fixture for real login-controller authentication, CAPTCHA-before-password behavior, and preservation of account-scoped password throttling. It is guarded by `MYSQL_TEST_URL` matching `stu_stage4_test*`, uses the configured isolated Redis host/port, inserts and removes a unique synthetic account, and deletes only challenge and login throttle keys it creates. Its deterministic CAPTCHA answer exists only in a test `@Primary` bean; production answer generation remains random. On 2026-11-28, the focused command `mvn '-Dtest=AuthCaptchaLoginMySqlTest' test` passed 2/2 against disposable schema `stu_stage4_test_captcha_20261128` and Redis `127.0.0.1:16379`; the schema was removed afterward. The run covered successful login, incorrect CAPTCHA not consuming password-failure quota, five incorrect passwords locking the account, and correct-password rejection while locked. No shared `stu_system` schema or Redis 6379 was used.

`CaptchaServiceRedisTest` requires a disposable Redis endpoint and defaults to port `16379`; it rejects configuration of the shared `6379` port. Run it with `REDIS_TEST_HOST=127.0.0.1` and `REDIS_TEST_PORT=16379`. It verifies stored salted digests, PNG output, 120-second expiry metadata, correct one-time use, wrong-answer consumption, replay, concurrent single consumption, the 10-per-60-second issuance cap, and Redis fail-closed behavior. `CaptchaServiceContextTest` verifies Spring constructor injection; `AuthControllerCaptchaTest` verifies the public issue response, invalid CAPTCHA short-circuit, and valid CAPTCHA delegation order. It does not replace successful authentication against a disposable account.

Real isolated login verification on 2026-12-03: `mvn '-Dtest=AuthCaptchaLoginMySqlTest,Stage4AccountSecurityMySqlTest,AuthControllerCaptchaTest,CaptchaServiceContextTest,CaptchaServiceRedisTest' test` passed 40/40 with a fresh MySQL 9.6 schema `stu_stage4_test_captcha20261203` and disposable Redis `127.0.0.1:16379`. This includes Spring MVC successful login, wrong CAPTCHA/password-counter behavior, lockout, Redis lifecycle and Stage 4 account security. The isolated schema and services were removed afterward.

Browser login then passed in ego-browser 0.6.4.28 on 2026-12-03 using a separate temporary MySQL/Redis/API/Vite stack and synthetic administrator. The user manually entered the random CAPTCHA; after user confirmation the same TaskSpace showed the login form gone, seven workspace navigation items, and an authenticated session marker, with no visible error. At 1681x800 the document width matched the viewport. Screenshot: `docs/evidence/captcha/browser-login-success-2026-12-03.png`. The CAPTCHA answer is neither recorded nor visible in the screenshot. This verifies one real browser login at the actual viewport, not the broader three-viewport QA-22 matrix.

| Pass | Command or setup | Required checks |
|---|---|---|
| Compile | `mvn -DskipTests test-compile` | Compile all main/test sources after package moves. This does not start Spring or execute tests; bean construction is checked in the integration passes below. |
| Non-database suite | `mvn test` with `MYSQL_TEST_URL` unset and `REDIS_TEST_HOST`/`REDIS_TEST_PORT` targeting a disposable Redis process | Run unit and non-MySQL tests; confirm the Stage 3 and Stage 4 MySQL fixtures skip through their guards. Never use the shared Redis endpoint for destructive or outage checks. |
| Stage 3 integration | Set `MYSQL_TEST_URL` to a dedicated `stu_stage3_test*` schema, credentials in `MYSQL_TEST_USERNAME` and `MYSQL_TEST_PASSWORD`; run `mvn '-Dtest=GradeConsistencyMySqlTest' test` | Verify grade/student transactions, derived summaries and rankings, server authorization scopes, and controller dispatch. Include counselor assigned-class reads, rejection outside assigned classes, details/statistics/rankings scope, and denial of write/export routes. |
| Stage 4 integration | Set `MYSQL_TEST_URL` to a separate dedicated `stu_stage4_test*` schema and use the disposable Redis endpoint; run `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test` | Verify account/profile/security workflows, audit behavior, imports, role/grant updates, and regression behavior after service relocation. Do not point this pass at the Stage 3 schema. |
| Opt-in Redis disconnect | Use a disposable Redis process and its PID; run `RedisServiceDisconnectAcceptanceTest` only with `REDIS_DISCONNECT_ACCEPTANCE=true` and `REDIS_TEST_SERVER_PID` set to that process | Confirm rate limiting fails closed with the stable unavailable response. Never stop or disconnect a shared Redis process. |

Run the database passes separately because `MYSQL_TEST_URL` must satisfy each fixture's distinct schema-prefix guard. Supply database passwords only through process environment variables; do not put credentials in commands, tracked files, reports, or screenshots.

### Counselor Acceptance Checklist

- A COUNSELOR can read only students and grades in assigned classes; empty assignments return no data.
- Student detail, grade pages, analytics, options, and class/term rankings preserve the assigned-class boundary, including caller-supplied student and class identifiers.
- A COUNSELOR cannot create, update, delete, batch-write, import, or export grades through any route.
- ADMIN, TEACHER, and STUDENT behavior remains unchanged: teacher class/course intersection, student self-only scope, and existing admin workflows still apply.
- Controller dispatch reaches the counselor-specific service entry point, while shared grade/student query services remain responsible for the underlying scope predicates.

### Account Scope Management Acceptance

`Stage4AccountSecurityMySqlTest` covers ADMIN-only scope reads and replacement for teacher courses and teacher/counselor classes, duplicate-ID deduplication, empty-array clearing, invalid-target preservation of existing grants, and rejection of role-mismatched scope types. These cases use the dedicated `stu_stage4_test*` schema guard and the configured isolated Redis endpoint. Do not run against `stu_system`.

Executed on 2026-11-28: `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test` passed 26/26 against disposable schema `stu_stage4_test_scope20261128` and Redis `127.0.0.1:16389`. This includes the grant-scope cases listed above. The schema was dropped and the temporary Redis process stopped after the run; neither shared `stu_system` nor Redis 6379 was touched.

Record each pass's exact command, schema prefix, Redis isolation, counts, result, and uncovered cases in `docs/TASKS.md`. Until these passes are executed, the service/package and counselor wiring are not behaviorally verified.

Stage 3 tests cover documented GPA thresholds, weighting and zero-weight semantics, ranking tie/order rules, isolated MySQL transactions/concurrency and authenticated route scopes. Keep user and Excel import subcases of QA-15 deferred to later file/import work; no import coverage is claimed.

Stage 4 security integration coverage uses a separate disposable schema whose name begins with `stu_stage4_test` and isolated Redis keys. Do not broaden or reuse the Stage 3 destructive fixture guard. Coverage includes Redis failure-window/lock expiry, alias counter sharing, refused Redis connection failure-closed behavior, account `auth_version` invalidation, current-role token matching, role/grant transitions, bound-student protection, concurrent and final-active-admin protection, and database failure at the bearer filter boundary.

Stage 4 verification on 2026-11-22:

- `mvn -q '-Dtest=AtomicRateLimitServiceRedisTest,Stage4AccountSecurityMySqlTest,BearerTokenFilterTest' test`: exit 0; 14 tests passed against live local Redis and schema `stu_stage4_test_20261122` where applicable.
- `mvn -q test` with `MYSQL_TEST_URL` targeting `stu_stage3_test_20261120`: exit 0; 34 tests passed, 0 failures/errors, and the 8 Stage 4 MySQL tests were skipped by their exact schema guard. This preserves the Stage 3 destructive fixture boundary.
- Redis and MySQL connection failures were checked against isolated refused TCP port 1; the shared services were not stopped. A closed/restarted Spring application context confirmed Redis lock state survives context recreation. An OS-process restart and a shared Redis service disconnect were not run.
- Flyway validated and applied the three current migrations to the new Stage 4 schema; it reported MySQL 9.6 is newer than its verified version 8.1.

Visual review uses ego-browser on the running application at 1440x900, 1280x800, and 768x1024. Mobile viewport review was removed from scope by the user's 2026-11-28 clarification. The four-role overview and primary workflow review was performed on 2026-11-28; see `docs/evidence/stage4/README.md` and `docs/TASKS.md` for screenshots and remaining page-state gaps.

Stage 4 user clarification (2026-11-22): this development excludes the mobile client. Desktop ego-browser evidence at 1440x900 and 1280x800 is in `docs/evidence/stage4/ego/`. Authenticated workflow screenshots use a browser-session-only static API fixture; they are visual evidence only, not API/authorization acceptance. The 2026-11-28 clarification removes mobile viewport checks from acceptance.

Unit tests cover upload size/type/signature validation, genuine OOXML parsing, formula rejection, source-row and leading-zero preservation, row caps, formula-safe string exports, framework upload-size errors, account row results, duplicate skipping, grade stable-ID resolution, sensitive-password limit decisions, image MIME/content/size validation including WebP decoding, local storage path safety, and avatar replacement/cleanup failure behavior. `Stage4AccountSecurityMySqlTest` covers account import persistence/idempotent skip and concurrent uniqueness, admin-only template/import/export, credential-field-free account workbook, grade derivation and all 25 matching records in non-page-limited export, teacher scope and student denial, unauthorized batch rollback, profile/contact normalization and clearing, username/password token invalidation, three-failure password lock, avatar owner/read/remove and persistent cleanup retry, separate-JVM Redis lock visibility, and OpenAPI operations. On 2026-11-22, `mvn -q '-Dtest=Stage4AccountSecurityMySqlTest' test` passed 22/22 against isolated schema `stu_stage4_test_20261122`; Flyway validated five migrations and applied V4/V5 there. The full Maven suite was also run with the Stage 3 isolated schema: 82 tests, 0 failures/errors, with the 22 Stage 4 MySQL tests skipped by their guard. Across the isolated runs, all 82 distinct tests present at that point passed. ZIP-bomb fixtures, Redis service disconnect, OS-process restart, and a live real-API ego-browser flow remain unverified. Writer row-cap unit coverage rejects exports beyond the configured 10,000 row boundary.

Stage 4 XLSX resource-abuse update on 2026-11-23: `SpreadsheetUploadPolicy` sets Apache POI's ZIP entry count limit to 256 in addition to the existing 1% inflate-ratio and 10 MiB per-entry/text limits. `SpreadsheetUploadPolicyTest` now constructs an OOXML workbook with more than 256 ZIP entries and a highly compressible workbook entry; both are rejected as `FILE_CONTENT_INVALID`. The focused command `mvn '-Dtest=SpreadsheetUploadPolicyTest,XlsxWorkbookReaderTest,XlsxWorkbookWriterTest,AccountImportServiceTest,GradeImportServiceTest' test` passed 15 tests with 0 failures/errors/skips. This verifies ratio and entry-count rejection, not a package-wide aggregate decompressed-byte budget.

The full Maven suite was rerun on 2026-11-23 with no MySQL test URL configured: `mvn test` passed 84 tests with 0 failures/errors and 43 skipped. The 21 Stage 3 and 22 Stage 4 destructive MySQL cases skipped by their schema guards; all Redis and remaining unit tests executed. The JVM emitted the existing Mockito dynamic-agent warnings. This run does not replace the isolated MySQL acceptance runs recorded above.

After adjusting the ZIP entry fixture to exceed the 256-entry maximum by one entry, `mvn '-Dtest=SpreadsheetUploadPolicyTest' test` passed 6 tests with 0 failures/errors/skips.

Stage 4 combined XLSX expansion budget update on 2026-11-23: the shared upload path now streams every ZIP member before POI parsing, rejects an individual expanded member above 10 MiB, and rejects cumulative actual expansion above 64 MiB using `FILE_EXPANDED_TOO_LARGE`. A generated OOXML package with eight 8.5 MiB parts is under the 10 MiB upload limit, each member is below 10 MiB and above the configured minimum compression ratio, but combined expansion exceeds 64 MiB. The test first failed because the package was accepted. After the preflight was added, `mvn '-Dtest=SpreadsheetUploadPolicyTest,XlsxWorkbookReaderTest' test` passed 10 tests, and `mvn '-Dtest=SpreadsheetUploadPolicyTest,XlsxWorkbookReaderTest,XlsxWorkbookWriterTest,AccountImportServiceTest,GradeImportServiceTest' test` passed 16 tests, 0 failures/errors/skips. Existing Mockito dynamic-agent warnings appeared in the import unit tests. No MySQL integration or browser test was run in this update.

The full suite was rerun after the expansion-budget change: `mvn test` passed 85 tests with 0 failures/errors and 43 skipped. All 21 Stage 3 and 22 Stage 4 MySQL integration cases skipped because no `MYSQL_TEST_*` values were configured; Redis and all non-DB tests ran. Existing Mockito dynamic-agent warnings appeared. This does not substitute for the isolated MySQL acceptance runs or the outstanding live-service outage and browser checks.

## Stage 4 Final Acceptance (2026-11-23)

- Isolated schema: `stu_stage4_test_20261123codex`, MySQL 9.6. Flyway validated all five migrations and applied V1-V5, ending at schema version 5. The schema was dropped after verification; `stu_system` was not used by destructive tests.
- Isolated Redis: temporary process on `127.0.0.1:16379`; the shared Redis on 6379 was not stopped or modified.
- Final `mvn -q test`: 92 tests, 0 failures, 0 errors, 22 skipped. All 24 `Stage4AccountSecurityMySqlTest` cases executed against the dedicated schema. The 21 Stage 3 MySQL cases skipped their separate schema guard; the one explicitly gated Redis outage acceptance test was run separately and passed. Existing Mockito/JDK dynamic-agent warnings appeared.
- Stage 4 integration coverage now includes V4/V5 migration validation, workbook routes, scope, profile/contact/password, avatar ownership/cleanup, audit success/failure and credential redaction, plus a full application OS-process restart proving a revoked token remains rejected in a new process.
- `RedisServiceDisconnectAcceptanceTest` was run with `REDIS_DISCONNECT_ACCEPTANCE=true` and the isolated server PID. It terminated that temporary Redis process and verified `503 RATE_LIMIT_UNAVAILABLE`; the service remained fail-closed.
- `BrowserAcceptanceWorkbookFixtureTest` generated disposable XLSX inputs under `target/browser-acceptance-fixtures/` for authenticated browser acceptance.
- ego-browser 2.2.1 used a separate local API on 8189, temporary Redis on 16379, and Vite on 5175 with `STU_SYSTEM_API_PROXY_TARGET`. Real API workflows succeeded for login, account import/export, grade import/export, username/contact changes, avatar upload/removal, current-password verification/change, and new-password re-login. Exports were downloaded and deleted after checking the browser download event.
- Stable authenticated workspace evidence is in `docs/evidence/stage4/ego/final-real-api-*.png` at 1440x900 and 1280x800. The profile avatar URL duplicated the Axios `/api/v1` base path; `DashboardView.vue` now requests the owner avatar through `/me/avatar`, and the real API page confirmed the image loads without an error banner.
- Separate `mvn -q -DskipTests package` and final `npm run build` passed. Vite output: login JS 284.21 kB (104.97 kB gzip), workbench JS 264.34 kB (86.52 kB gzip), CSS 371.47 kB (50.59 kB gzip), no chunk warning. `git diff --check` passed.
- The temporary Stage 4 schema and service processes were removed after evidence capture. The shared services and pre-existing Vite server on 5174 were left untouched.
- After removing the repeated workspace subtitle and adding profile/password input names, ego-browser verified the subtitles are absent outside Overview, all six profile/password inputs are named, and Tab focus is visible on the next action. Code-matched screenshots: `docs/evidence/stage4/ego/final-copy-real-api-accounts-1440x900.png` and `final-copy-real-api-profile-1280x800.png`.

Stage 4 is accepted within its clarified desktop-only scope. CAPTCHA, complete four-role requirement parity, and the broader QA-22 viewport set remain separate product work; no full-system completion claim is made.

## SYS-01 teaching catalog route role denial matrix (2026-12-10)

- `TeachingCatalogAdminMySqlTest#catalogManagementRoutesDenyEveryNonAdminRoleWithoutMutation` verifies TEACHER, COUNSELOR, STUDENT receive 403/FORBIDDEN from teaching-catalog list, detail, create, update, and delete operations, with no catalog row changes or domain mutation audit events.
- The focused case passed 1/1 and the full isolated class passed 7/7 on disposable `stu_stage3_test_sys01catalogroles20261210`/33319 with independent Redis/16407. The schema was dropped and both isolated services stopped; shared 3306/6379 were left running. Flyway MySQL 9.6/verified-8.1 and Mockito warnings appeared.
- This is one resource family and does not close the complete SYS-01 role/endpoint matrix.

2026-12-10 SYS-01 follow-up: audit confirmed those three ADMIN-only routes already have TEACHER/COUNSELOR/STUDENT 403 assertions in `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`; duplicate assertions briefly added to the catalog fixture were removed. The audit found `/api/v1/me/grade-summary` lacked the explicit STUDENT role gate present on `/api/v1/me/grades`. Added ADMIN/TEACHER/COUNSELOR HTTP assertions. RED run returned 400 `STUDENT_REQUIRED`; after the controller guard, the focused case passed 1/1 and the complete `GradeConsistencyMySqlTest` passed 27/27 against disposable `stu_stage3_test_sys01routes20261210` on MySQL 9.6/33319 and independent Redis/16407. Exact schema dropped and dedicated services stopped; shared 3306/6379 were left running. MySQL 9.6 exceeds Flyway's verified 8.1 version and Mockito dynamic-agent warnings appeared. This closes only the non-student access cells for `/me/grade-summary`.

## QA-22 TEACHER profile browser slice (2026-12-10)

- ego-browser 2.2.1 exercised the actual Vue workbench at 1348×663 against a synthetic loopback API on 18190 and Vite on 5194. `GET /me/profile` and `/me` succeeded while `GET /me/avatar` returned 503; the personal center retained teacher identity/token and displayed the default avatar. `PATCH /me/contact` returned 400 while preserving both entered values and showing the API error. Password verification returned 429 with the lock message while the session remained active.
- Keyboard Tab from email proceeded through phone, “检查邮箱”, “检查手机号”, and “保存联系方式”; each action button showed a visible 2px solid focus outline. No form was successfully submitted to a real service; all values and responses were synthetic.
- Evidence: `qa22-teacher-profile-avatar-recovery-2026-12-10.png`, `qa22-teacher-profile-contact-save-failure-2026-12-10.png`, `qa22-teacher-profile-keyboard-save-focus-2026-12-10.png`, and `qa22-teacher-profile-password-lock-2026-12-10.png` under `docs/evidence/stage5/role-state/`. Temporary API/Vite stopped and ports confirmed closed; shared MySQL/Redis were untouched. This is a TEACHER profile slice, not full QA-22 closure.

## SYS-01 ADMIN detail and options positive cells (2026-12-10)

- `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging` now checks ADMIN access to `/students/{id}/grade-summary` with termId/courseId filters (one matching grade and summary) and `/scope/options` (all two fixture classes, two courses and the term).
- Full isolated `GradeConsistencyMySqlTest` passed 27/27 on `stu_stage3_test_adminread20261210`, MySQL 9.6/33319 and independent Redis/16407. Exact schema dropped; dedicated services stopped; shared 3306/6379 untouched. This fills two ADMIN positive cells only; the full SYS-01 matrix remains open.

## QA-22 COUNSELOR grade page state and keyboard (2026-12-10)

- ego-browser 2.2.1 reviewed the Vue workbench at 1348×663 with synthetic COUNSELOR identity and loopback API/Vite (18191/5195). The first `/grades` response showed one synthetic assigned-scope row; navigating away and back produced a 1.6-second loading state with a status announcement and old rows cleared; the next request returned 503 with error/retry and unavailable empty text; keyboard focus reached Retry and Enter recovered to a successful zero-row state.
- From grade search, Tab proceeded through term, course, class, minimum score, maximum score and Filter. Filter had a visible 2px focus outline. There are no counselor grade-row actions/detail dialogs to exercise Escape on this page; the counselor student-detail dialog Escape path is separately evidenced.
- Screenshots are indexed in `docs/evidence/stage5/role-state/README.md`. No real API, account, database or Redis was used. Temporary API/Vite stopped; 18191/5195 closed and shared MySQL/Redis untouched. This closes one COUNSELOR page slice only.

## QA-22 STUDENT own-grades page state and keyboard (2026-12-10)

- ego-browser 2.2.1 reviewed at 1348×663 with synthetic STUDENT identity and loopback API/Vite (18192/5196). Populated `/me/grades` and summary appeared; delayed refresh showed `role=status` loading, cleared stale grade/summary rows, then restored them; a following 503 showed the error/retry action and unknown count with no stale rows; keyboard focus reached Retry and Enter restored a successful empty result with an empty summary list.
- Tab from the term selector moved to Filter, which showed a visible 2px focus outline. No modal exists on this read-only page. Evidence is indexed in `docs/evidence/stage5/role-state/README.md`; no real account, API, DB or Redis was used. Temporary listeners stopped and shared services were untouched. This is one STUDENT page slice, not full QA-22 closure.

## Local acceptance checkpoint (2026-12-10)

- Final non-database `mvn test` passed 309 tests with 0 failures/errors and 136 guarded skips; `MYSQL_TEST_URL` and MySQL credentials were unset, and Redis tests used independent 16408. Stage 3/4 isolated results are recorded separately above and in `TASKS.md`.
- Frontend `node --test test/*.test.js`: 33/33 passed. `npm run build` succeeded; Vite reported the existing `AssistantChart` chunk at 541.09 kB (>500 kB advisory).
- All temporary listeners created for this acceptance pass were stopped; 16408 is closed. Shared MySQL 3306/Redis 6379 remain running and were not used for test writes. This checkpoint supports continuing later feature development; detailed SYS-01/QA-22 cells remain explicitly listed as follow-up acceptance work.

## QA-22 STUDENT AI 会话列表 401 恢复（2026-12-12）

- `AssistantView.loadSessions()` 收到 401 时向工作区发出 logout；`RoleWorkspace` 使用已有过期会话清理流程清除 token/user、密码和验证码答案，保留登录名并刷新 CAPTCHA。
- ego-browser 2.2.1 synthetic 回归脚本 `frontend/qa/qa22-student-ai-session-expiry-after-fix.mjs` 在 1348×663 检查了回到登录页、session storage 清除、字段状态、提示文案和 CAPTCHA 图片加载；证据见 `docs/evidence/stage5/role-state/qa22-student-ai-session-expired-after-fix-2026-12-12.png`。API/Vite 为 loopback synthetic fixture（8188/5199），不证明真实 API/模型/数据库路径。
- 本切片未运行前端单测或 build；整体 QA-22 与阶段三保持开放。

## AUTH-02 CAPTCHA issue HTTP rate limit (2026-12-13)

- Added `AuthCaptchaLoginMySqlTest#captchaHttpIssueLimitReturnsStable429WithoutCreatingAnEleventhChallenge`. With a fixed synthetic remote address, ten real `GET /api/v1/auth/captcha` requests return 200/no-store and distinct challenge IDs. The eleventh returns 429 `CAPTCHA_RATE_LIMITED` with no challenge response; Redis retains exactly ten rate members and ten challenge values, and the MySQL audit row count is unchanged.
- A first Maven attempt failed before test execution because Surefire could not load a nested test configuration class from incremental `target` output. Inspected the compiled class and reran after `mvn clean`; no test assertion failed in the initial attempt. The clean fresh-schema run passed the complete `AuthCaptchaLoginMySqlTest`: **4/4**, 0 failures/errors/skips.
- Fresh `stu_stage4_test_captchahttplimit20261213`, MySQL 9.6/33405, dedicated Redis/16495, Flyway V1–V14. Schema dropped, both services stopped, and ports verified closed; shared 3306/6379 were untouched. Flyway MySQL 9.6/verified-8.1 and Mockito dynamic-agent warnings appeared.
- Follow-up extended the same real HTTP test: after address A reaches ten challenges and its eleventh request is 429, address B independently obtains a challenge. Redis ZSET sizes are A=10/B=1, all eleven challenges exist, and the DB audit count is unchanged. Fresh Stage4 `AuthCaptchaLoginMySqlTest` **5 total / 4 passed / 1 opt-in outage skipped / 0 failures/errors** on `stu_stage4_test_captchaipmatrix20261213`, MySQL 9.6/33413 + dedicated Redis/16503, Flyway V1–V14. Schema dropped, services stopped, ports closed; shared 3306/6379 untouched. The Redis outage opt-in was not part of this class run and retains separate focused **1/1** evidence below.

## AUTH-02 CAPTCHA HTTP Redis outage (2026-12-13)

- Added opt-in `AuthCaptchaLoginMySqlTest#captchaHttpFailsClosedWhenDedicatedRedisStops`. On a fresh Stage4 schema, it terminates only the PID explicitly supplied as `REDIS_TEST_SERVER_PID`, then verifies the actual CAPTCHA GET returns 503 `RATE_LIMIT_UNAVAILABLE` with the fixed safe message and leaves the DB audit count unchanged. Focused command `mvn '-Dtest=AuthCaptchaLoginMySqlTest#captchaHttpFailsClosedWhenDedicatedRedisStops' test`: **1/1**.
- The first attempt ran the opt-in method with the ordinary class tests; terminating Redis made a normal test's Redis cleanup time out after 120 seconds. This was a test-isolation error, not a product assertion failure. The acceptance now exits teardown without accessing Redis after it has stopped and is documented to run by focused method only; isolated rerun passed.
- Fresh `stu_stage4_test_captchahttpoutage20261213`, MySQL 9.6/33407 and dedicated Redis/16497, Flyway V1–V14. Schema dropped, Redis stopped by the test, task MySQL shut down, both task ports verified closed, and shared 3306/6379 left running and untouched. The single-method run is required because this acceptance intentionally terminates Redis.

## ADM-06 department deletion with a student-only reference (2026-12-13)

- Added `TeachingCatalogAdminMySqlTest#departmentDeleteIsProtectedByStudentProfileReferenceWithoutClassOrCourseRows`: the fixture has one department, its required class and a student profile referencing both, with no course row. Actual ADMIN DELETE returns 409 `DEPARTMENT_IN_USE`; department, class and student remain; total row counts do not move; one matching `DOMAIN_DELETE` failure audit is recorded.
- Initial fresh run correctly exposed that `student_profile.class_id` is non-nullable, so a proposed no-class profile fixture failed before HTTP. The fixture was corrected to the valid one-class/no-course relationship; the final fresh complete catalog class passed **12/12**, with zero failures/errors/skips.
- Final schema `stu_stage3_test_deptstudentref20261213`, MySQL 9.6/33409 and dedicated Redis/16499, Flyway V1–V14; dropped and stopped, ports verified closed. Shared 3306/6379 untouched. Academic-term reference deletion remains open.

## ADM-06/07 academic term PATCH error and uniqueness boundaries (2026-12-13)

- Added `TeachingCatalogAdminMySqlTest#termPatchRejectsInvalidYearOrderAndDuplicateYearOrderWithoutMutation`. Actual ADMIN PATCH requests verify malformed academic year → 400 `INVALID_ACADEMIC_YEAR`, termOrder 4 → 400 `INVALID_TERM_ORDER`, and another term's occupied `(academic_year, term_order)` → 409 `TERM_ORDER_TAKEN`. The complete target term snapshot is unchanged; each request has a matching `DOMAIN_UPDATE` failure audit.
- Fresh `stu_stage3_test_termpatcherrors20261213`, MySQL 9.6/33410, dedicated Redis/16500, Flyway V1–V14. Full `TeachingCatalogAdminMySqlTest`: **13/13**, 0 failures/errors/skips. Schema dropped and services stopped; dedicated ports verified closed; shared 3306/6379 untouched. Flyway 9.6/verified-8.1 and Mockito dynamic-agent warnings appeared.
- Closes these three term PATCH error cases only; term deletion references, remaining field boundaries, full role matrix and concurrency remain open.

## ADM-06/AOP-02 reserved `ALL` academic term creation (2026-12-13)

- Added `TeachingCatalogAdminMySqlTest#adminCannotCreateReservedAllTermCode`. Actual ADMIN `POST /api/v1/admin/terms` with code `ALL` returns 400 `TERM_CODE_RESERVED`; academic_term row count remains unchanged, no `ALL` term exists, and a matching `DOMAIN_CREATE` FAILURE audit is present.
- Fresh `stu_stage3_test_reservedall20261213`, MySQL 9.6/33414, dedicated Redis/16504, Flyway V1–V14. Full `TeachingCatalogAdminMySqlTest`: **14/14**, zero failures/errors/skips. Schema dropped, services stopped and ports verified closed; shared 3306/6379 untouched.
- This validates only ADMIN creation refusal for reserved code `ALL`; other term-create inputs and the full catalog route matrix remain open.

## ADM-06/07 academic term creation validation and stable conflicts (2026-12-13)

- The full Stage3 catalog test now covers invalid `academicYear` → 400 `INVALID_ACADEMIC_YEAR`, `termOrder=4` → 400 `INVALID_TERM_ORDER`, duplicate `(academicYear,termOrder)` → 409 `TERM_ORDER_TAKEN`, and duplicate term code → 409 `TERM_CODE_TAKEN`. Each attempt leaves the academic_term row count unchanged and writes a matching `DOMAIN_CREATE` failure audit; all candidate rows are absent and the pre-existing duplicate-code term remains unique.
- Closed the implementation gap by validating academic year format and integer order 1–3 in `DomainCreateService.createTerm`, checking duplicate code/order before insert, and classifying unique-index races to a field-specific stable conflict. This aligns create behavior with existing term PATCH validation and the documented unique term code/year-order invariants; no core business rule changed.
- Initial compile stopped before tests because the new test used `List` without importing it. Added the test-only import and reran the complete class on fresh `stu_stage3_test_termcreatefinal20261213`, MySQL 9.6/33416, dedicated Redis/16506, Flyway V1–V14: **15/15**, 0 failures/errors/skips. Schema dropped, services stopped and task ports verified closed; shared 3306/6379 untouched. Flyway 9.6/verified-8.1 and Mockito warnings appeared.
- Other term-create fields/role combinations, broader catalog concurrency, and the full Stage 1 matrix remain open.

Follow-up concurrency verification used a dedicated MySQL 9.6 instance and trigger-synchronized pairs for each academic_term unique key. The `(academic_year,term_order)` race returned one 200 and one 409 `TERM_ORDER_TAKEN`; the same-code/different-year race returned one 200 and one 409 `TERM_CODE_TAKEN`. Both created exactly one row and matching success/failure audits. Final complete Stage3 `TeachingCatalogAdminMySqlTest`: **19/19** on `stu_stage3_test_termraces20261213`, MySQL 9.6/33425, Redis/16515; V1–V14. Schema/services removed and ports closed; shared services untouched.

## ADM-06/08 class and course creation validation (2026-12-13)

- Added `TeachingCatalogAdminMySqlTest#adminClassAndCourseCreateRejectInvalidReferencesAndCoreFieldsWithoutMutation`. Actual ADMIN POST requests verify class entryYear 1899 → 400 `INVALID_ENTRY_YEAR`, missing department on class/course → 400 `DEPARTMENT_NOT_FOUND`, and negative course credits → 400 `INVALID_CREDITS`. No class/course rows are added; four `DOMAIN_CREATE` failure audits match their expected codes.
- `DomainCreateService` now validates class years against the same 1900–2200 bound used by updates, confirms department existence for class/course writes, and validates course credits against the existing 0–999.99 / two-decimal contract. FK deletion races are normalized to `DEPARTMENT_NOT_FOUND` after rechecking the parent. These changes enforce existing constraints; no rule changed.
- Fresh `stu_stage3_test_classcoursecreate20261213`, MySQL 9.6/33417 and dedicated Redis/16507, Flyway V1–V14. Complete `TeachingCatalogAdminMySqlTest`: **16/16**, zero failures/errors/skips. Schema dropped, services stopped, task ports closed; shared 3306/6379 untouched. Flyway/Mockito warnings appeared.
- Class/course additional field boundaries, all-role matrix, and most catalog create races remain open.

Checkpoint before the class-create race test: duplicate-name stable mappings were added for ADMIN catalog POST, and the fresh catalog class passed 16/16. A later concurrency run exposed that loser reclassification still returned 500 in the unique-index race; correction and final 17/17 evidence are below, superseding this checkpoint.

## ADM-06 concurrent duplicate catalog name HTTP races (2026-12-13)

- Added `TeachingCatalogAdminMySqlTest#concurrentAdminClassCreatesWithTheSameNameReturnOneSuccessAndOneStableConflict`, using a disposable MySQL trigger to hold both real ADMIN HTTP inserts after the duplicate precheck. RED reproduced one 200 and one 500 `DuplicateKeyException`; the failing transaction had not committed a duplicate row, but the loser escaped the stable conflict contract.
- Cause: the duplicate-key loser rechecked name existence with a consistent read in its earlier REPEATABLE READ snapshot, so it could not see the competing committed insert. Fixed class/course/department create paths to classify insert-time `DuplicateKeyException` directly to their table-specific 409 (`CLASS_NAME_TAKEN`, `COURSE_NAME_TAKEN`, `DEPARTMENT_NAME_TAKEN`); non-duplicate FK errors retain the missing-department check. Existing prechecks still provide fast errors for already-present names.
- GREEN: exact concurrent class POST race returned one 200 and one 409 `CLASS_NAME_TAKEN`, one class row, one SUCCESS and one FAILURE audit. Complete fresh Stage3 `TeachingCatalogAdminMySqlTest`: **17/17**, zero failures/errors/skips, `stu_stage3_test_classcreaterace20261213`, MySQL 9.6/33420, dedicated Redis/16510, Flyway V1–V14. Schema dropped and services stopped; ports closed; shared 3306/6379 untouched.
- Extended the same synchronized test to departments and courses. Each separate pair of actual ADMIN requests returns one 200 and one field-specific 409 (`DEPARTMENT_NAME_TAKEN`, `COURSE_NAME_TAKEN`), with one row per name and paired success/failure audits. Final fresh full catalog suite: **18/18**, 0 failures/errors/skips, `stu_stage3_test_catalograces20261213`, MySQL 9.6/33422, dedicated Redis/16512, Flyway V1–V14; schema/services/ports cleaned up. The earlier fresh 17/17 class-race suite is superseded by this final broader run.
- This changes only conflict classification on the already-documented unique-name invariants. Remaining catalog fields, other roles, and unrelated concurrency combinations remain open.

## ADM-01 explicit-null account profile contacts (2026-12-13)

- Added `Stage4AccountLifecycleMySqlTest#adminAccountProfilePatchClearsExplicitNullContactsAndPreservesOmittedFields`. The test seeds valid teacher email/phone, then actual ADMIN PATCH sends both fields as JSON `null`; DB contacts become SQL NULL, omitted realName is retained, role/password hash/authVersion/status/forced-change flag remain identical, login identifier rows are unchanged, and one `ACCOUNT_PROFILE_UPDATE` SUCCESS audit is recorded.
- An initial fresh full-class run had one test SQL error because the test assumed `iam_login_identifier` had an `id` column. `SHOW COLUMNS` on the fresh V10 schema confirmed its composite primary key is `(identifier, account_id)`; the test snapshot query was corrected accordingly. Final fresh `stu_stage4_test_adminprofilenull20261213`, MySQL 9.6/33412, dedicated Redis/16502, Flyway V1–V14: full `Stage4AccountLifecycleMySqlTest` **26/26**, 0 failures/errors/skips.
- Schema dropped, MySQL/Redis shut down, task ports verified closed; shared 3306/6379 untouched. This closes explicit-null ADMIN contact clearing and omitted-name preservation only; broader account route/role/concurrency combinations remain open.

## QA-22 AI session-list expiry multi-role attempt (2026-12-13)

- Fixed the synthetic CAPTCHA fixture's expired fixed timestamp by returning a five-minute expiry from request time. Direct HTTP inspection confirmed the dynamic expiry response.
- Added a browser script for ADMIN, TEACHER, and COUNSELOR session-list 401 recovery, but the Ego Browser run timed out before the navigation/workspace mounted. No passing browser result is claimed; these matrix cells remain open. Frontend tests/build were not run.

## QA-22 AI session-list 401 expiry across ADMIN / TEACHER / COUNSELOR (2026-12-13)

- Root cause of the earlier browser attempts: Vite on 5199 had fallen back to its default API target `localhost:8080`, so `/me` failed and App cleared the seeded synthetic token before mounting the role workspace. Starting Vite with `STU_SYSTEM_API_PROXY_TARGET=http://127.0.0.1:8188` corrected the fixture routing. A separate script selector ambiguity was also removed by targeting accessible button names.
- ego-browser 2.2.1 then passed the expiry scenario for ADMIN, TEACHER, and COUNSELOR. Each 401 returned to login; token/user, password, and CAPTCHA answer were cleared; username was retained; CAPTCHA image loaded. Evidence is listed in `docs/evidence/stage5/role-state/README.md` and the QA-22 matrix.
- Evidence is synthetic loopback only at the browser-reported 900×490 viewport. Real API/model, broader states, and overall Stage 3 remain open.

## QA-22 四角色 Dashboard overview 401 recovery (2026-12-13)

- Synthetic API `qa22-dashboard-roles-api.mjs` now supports one-shot `unauthorized` for the overview summary request and returns CAPTCHA expiry at request time + five minutes (the previous fixed timestamp had expired).
- ego-browser 2.2.1 verified ADMIN, TEACHER, COUNSELOR, and STUDENT each return to login after the overview 401, clear token/user/password/CAPTCHA answer, retain their canonical login identifier, and load the CAPTCHA image. Vite 5198 explicitly proxied to API 8189; viewport 900×490. Screenshots are listed in the role-state README.
- This is synthetic UI behavior for one 401 path only; actual API/database and broader Stage 3 coverage remain open.

## QA-22 ADMIN teaching-catalog list 401 recovery (2026-12-13)

- Extended the synthetic catalog fixture with a one-shot 401 on the next course-directory list read. Browser first confirmed four directory sections and four populated rows, then triggered Filter and verified the shared session-expiry path: login returned, token/user/password/CAPTCHA answer cleared, username retained, CAPTCHA loaded.
- ego-browser 2.2.1, Vite 5198 → synthetic API 8189, 900×490. Screenshot: `docs/evidence/stage5/role-state/qa22-admin-catalog-session-expired-2026-12-13.png`. Other resource endpoints and real API expiry remain open.

## Stage 3 frontend regression baseline refresh (2026-12-13)

- `node --test test/*.test.js`: **45/45 passed**, 0 failed/skipped.
- `npm run build`: succeeded with 2249 modules transformed. The existing `AssistantChart` output chunk is 541.09 kB and Vite reports its >500 kB advisory.
- This validates frontend regression/build gates only; it does not replace QA-22 browser state/role/keyboard coverage or close Stage 3.

## QA-22 COUNSELOR / STUDENT grade page read-only controls (2026-12-13)

- ego-browser 2.2.1 showed one synthetic grade for each role and verified absence of the entry panel, import panel, batch-entry action, and row-level update/delete controls. Evidence: `qa22-counselor-grades-read-only-2026-12-13.png`, `qa22-student-grades-read-only-2026-12-13.png` in the role-state directory; Vite 5198 proxied to synthetic API 8189 at 900×490.
- A first attempt could not provide STUDENT `/me/grades`, so it did not pass; the fixture was extended with one own-grade row and the second run passed both roles. These browser rows are synthetic. Existing server-side write-denial tests are separate evidence; real API UI and broader QA-22 remain open.

## QA-22 TEACHER / COUNSELOR student grade-detail dialog keyboard (2026-12-13)

- ego-browser 2.2.1 exercised the student directory for TEACHER and COUNSELOR. Enter on the first grade-detail trigger opened a dialog showing synthetic student identity, a term summary, and a grade record. Escape closed the dialog and restored focus to the trigger with `:focus-visible` and a 2px solid outline for both roles.
- Evidence: role-state README lists open and focus-return screenshots. Vite 5198 used synthetic API 8189 at 900×490; the fixture's details are not real API or authorization-scope evidence.

## 2026-12-13 22:00 QA-22 completion focus

- User-set target: complete Stage 3 by 2026-12-13 22:00 Asia/Shanghai. At the recorded checkpoint around 14:00, roughly eight hours remained. This is a target, not evidence of completion.
- Current priority: complete high-impact role/page groups (admin grade/catalog/account workflows, four-role AI authorization/expiry/write confirmation, remaining profile states, QA22-C visual/keyboard review), record explicit N/A/open boundaries, then perform the final build and requirement-by-requirement matrix audit.

## QA-22 ADMIN grade-entry delayed loading and recovery (2026-12-13)

- Browser began with one synthetic grade, armed a 1.3-second list delay, and triggered Filter. During loading, `role=status` announced “正在读取成绩” and the stale row count was zero. After response, the loading state cleared and the grade row returned.
- ego-browser 2.2.1, Vite 5198 → synthetic API 8189 at 900×490. Screenshots: `qa22-admin-grade-entry-{populated,loading,recovered}-2026-12-13.png` under role-state evidence. Real API behavior remains unverified.

## QA-22 ADMIN student-directory 401 recovery (2026-12-13)

- With two synthetic student rows and archive-maintenance controls visible, the next student-directory filter request returned 401. ego-browser verified return to login, token/user/password/CAPTCHA-answer clearing, identifier retention, and CAPTCHA image refresh.
- Vite 5198 → synthetic API 8189, viewport 900×490. Screenshots are indexed in the role-state README; this does not establish real API behavior.

## QA-22 ADMIN student grade-detail dialog keyboard (2026-12-13)

- ADMIN student directory detail trigger was focused and activated with Enter. The dialog displayed synthetic student identity and grade records. Escape closed it and returned visible `:focus-visible` with a 2px solid outline to the original trigger.
- ego-browser 2.2.1, Vite 5198 → synthetic API 8189 at 900×490. Screenshots are indexed in the role-state README; real API authorization scope remains separate.

## QA-22 ADMIN grade-write 401 session recovery (2026-12-13)

- Red reproduction: a valid synthetic ADMIN grade-create form received 401; the page stayed in the workspace, token/user remained in localStorage, and only a regular error toast appeared. Root cause was `RoleWorkspace.run()` not routing write-action 401 through expired-session logout.
- Fixed `run()` to call the existing logout recovery on 401. Ego-browser repeated the same grade-create request and confirmed return to login, token/user/password/CAPTCHA answer cleared, username retained, and CAPTCHA loaded. Evidence: `qa22-admin-grade-write-session-expired-2026-12-13.png`; Vite 5198 → synthetic API 8189 at 900×490.
- Added a frontend unit assertion for 401 handling in `run()`. This synthetic browser run does not cover the independent grade-import path or real API.

### TEACHER grade-write expiry regression

- The same complete authorized TEACHER grade-create form received a synthetic 401 and verified login recovery, local session/credential clearing, username retention, and CAPTCHA reload. Screenshot: `qa22-teacher-grade-write-session-expired-2026-12-13.png`; browser-reported viewport 888×478. This verifies shared client handling only; server scope is separate.

### Frontend regression after 401 fix

- Focused `node --test test/session-expiry-login-recovery.test.js`: **2/2 passed**.
- Focused related UI suite `node --test test/assistant-write-draft.test.js test/session-expiry-login-recovery.test.js`: **13/13 passed**.
- First parallel full-suite invocation had one failure in the account-deletion copy assertion; without changing that copy, the related focused suite then passed and the final full `node --test test/*.test.js` passed **46/46**. Treat the initial mismatch as transient/unexplained; no root cause is claimed.
- `npm run build` succeeded; existing AssistantChart 541.09 kB advisory remains.

## QA-22 ADMIN grade XLSX import UI and 401 recovery (2026-12-13)

- `BrowserAcceptanceWorkbookFixtureTest` generated a valid OOXML grade workbook under `target/browser-acceptance-fixtures/`. ego-browser selected it in the actual RoleWorkspace grade page and confirmed the import report (one new row) and refreshed visible 88.25 row against the synthetic API.
- Root cause found during the first browser attempt: `importFile()` chose `/admin/accounts/import` based only on ADMIN role, even when active view was grades. Updated route selection to use the Accounts view and added import 401 handling through the shared logout flow.
- Reusing the valid file, synthetic API 401 now returns to login, clears session and password/CAPTCHA answer, retains username, and refreshes CAPTCHA. Screenshots listed in role-state README, browser-reported viewport 888×478.
- This is real workbook bytes and real UI with a synthetic import response; no backend parsing/DB persistence was exercised.

### Follow-up verification for QA-22 ADMIN XLSX import (2026-12-13)

- Added a unit assertion that the active Accounts view alone selects `/admin/accounts/import`; ADMIN grade view selects `/grades/import`; import 401 invokes shared expired-session logout.
- Focused `node --test test/session-expiry-login-recovery.test.js`: **3/3**. Full frontend `node --test test/*.test.js`: **47/47**, 0 failures/skips. `npm run build`: success; existing AssistantChart chunk is 541.09 kB with Vite advisory.
- Real valid workbook bytes passed through the UI to a synthetic API; no actual backend import parser or DB was exercised. A preceding full-suite attempt had a single account-deletion copy assertion failure, but focused related tests and the subsequent full suite passed without copy changes; cause remains unknown.

## QA-22 COUNSELOR profile full keyboard sequence (2026-12-13)

- Actual Tab traversal from username reached availability check, username update, email, phone, email/phone checks, contact save, current password, password verification, new password, and enabled password-update control. All five action buttons reported `:focus-visible` and 2px solid outline; focused email input wrapper had a blue inset ring.
- A one-shot synthetic password-verification success enabled the update control; a masked synthetic current/new value was entered but no contact save or password update was submitted, and both values were cleared before completion. Screenshots and limitations are indexed in the role-state README.
- Ego-browser 2.2.1, Vite 5198 → synthetic API 8189, viewport 888×478. This closes the COUNSELOR profile tab-order slice only.

## ADM-10 concurrent class grant and TEACHER→COUNSELOR role change (2026-12-13)

- Added `Stage4AccountSecurityMySqlTest#concurrentSingleClassGrantAndTeacherToCounselorChangeLeavesOnlyAValidSerializedGrant`. Two barrier-synchronized ADMIN HTTP calls add a class grant to a TEACHER and change the same account to COUNSELOR. Both return 200. Either serial outcome is accepted: the grant may be cleared by the later role change or remain as a valid COUNSELOR grant. Final role, at-most-one class grant, zero teacher-course grants, and both SUCCESS audits are checked.
- Surefire XML confirms the new method executed. Fresh full `Stage4AccountSecurityMySqlTest`: **53 total / 52 passed / 1 opt-in outage skipped / 0 failures/errors** on `stu_stage4_test_classgrantrace20261213`, MySQL 9.6/33419, dedicated Redis/16509, Flyway V1–V14. Schema dropped, services stopped and ports verified closed; shared 3306/6379 untouched. Existing slow verification expiry outage case remained the one opt-in skip.
- This closes the TEACHER class-grant×TEACHER→COUNSELOR race sample. More overlapping scope replacement/deletion orders and dependency failures remain open.

## ADM-09 student account binding target validation (2026-12-13)

- Added maintenance HTTP/DB coverage for three binding target classes: nonexistent account→404 `ACCOUNT_NOT_FOUND`; TEACHER account→409 `ACCOUNT_ROLE_MISMATCH`; STUDENT account already linked to a different profile→409 `ACCOUNT_ALREADY_BOUND`. The tests compare profile and target account snapshots including authVersion/binding, row counts, and one field-specific `STUDENT_ACCOUNT_BINDING` failure audit per rejection.
- Fresh `stu_stage4_test_studentbindrefs20261213`, MySQL 9.6/33427, isolated Redis/16517, Flyway V1–V14. Full `Stage4StudentAdminMaintenanceMySqlTest`: **8/8**, zero failures/errors/skips. Schema dropped, services stopped, ports verified closed; shared 3306/6379 untouched.
- Non-admin denial and success bind/rebind/unbind were already covered; disabled target and binding concurrency remain open.

### Concurrent STUDENT account binding to two profiles

- Added `Stage4StudentAdminMaintenanceMySqlTest#concurrentBindingOfOneStudentAccountToTwoProfilesHasOneWinner`. Barrier-synchronized ADMIN HTTP PUTs bind the same unbound STUDENT account to different profiles. The loser returns 409 `ACCOUNT_ALREADY_BOUND`; only one profile has the account and the account points back to that profile, authVersion increments once, and exactly one binding SUCCESS plus one matching FAILURE audit are recorded.
- Fresh Stage4 full `Stage4StudentAdminMaintenanceMySqlTest`: **9/9**, 0 failures/errors/skips, `stu_stage4_test_studentbindrace20261213`, MySQL 9.6/33428, dedicated Redis/16518, Flyway V1–V14. Schema dropped and services stopped; ports closed; shared services untouched.
- This closes one account-to-multiple-profile contention order only. Disabled targets, overlapping bind/unbind/rebind orders and broader lifecycle concurrency remain open.

### Partially overlapping student-account generation sets

- Added `Stage4AccountLifecycleMySqlTest#concurrentAdministratorsGeneratePartiallyOverlappingStudentSetsExactlyOnce`. Two barrier-synchronized ADMIN HTTP requests select `{profile1,profile2}` and `{profile2,profile3}`. Both return 200; aggregate created=3/skipped=1; each profile has exactly one STUDENT account and reciprocal binding; both generation audits are SUCCESS.
- Fresh Stage4 complete `Stage4AccountLifecycleMySqlTest`: **27/27**, zero failures/errors/skips, `stu_stage4_test_studentoverlap20261213`, MySQL 9.6/33435, dedicated Redis/16525, Flyway V1–V14. Schema dropped, services stopped, and ports closed; shared services untouched.
- This closes one partial-overlap two-request case only. Larger concurrent fan-in and all-unbound vs explicit-mode races remain open.

## SYS-01 ranking routes with a missing class target across roles (2026-12-13)

- Extended `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`: for a well-formed but absent classId, both `/api/v1/classes/{classId}/rankings?termId=` and `/all-terms` return ADMIN 200 with empty lists, TEACHER 403 `ROLE_REQUIRED`, and COUNSELOR/STUDENT 403 `SCOPE_DENIED`. The test checks no audit writes for these denials; existing grade/summary/ranking fact snapshots remain part of the same scenario.
- Initial full Stage3 run on schema `stu_stage3_test_missingrankingroles20261213`, MySQL 9.6/33423, dedicated Redis/16513 passed **36/36**. Cleanup inspection showed 33423 was an already-running AI-stage MySQL process; only the exact new Stage3 schema was dropped, and the AI-owned process/schema was not stopped or accessed. Since the MySQL instance was not this acceptance's isolated instance, repeated the complete test on a newly initialized task-owned MySQL 9.6/33424 and Redis/16514 with fresh schema `stu_stage3_test_missingrankingrolesfinal20261213`; **36/36**, 0 failures/errors/skips, Flyway V1–V14.
- Final repeat schema dropped and task-owned MySQL/Redis stopped; 33424/16514 verified closed. Shared 3306/6379 remained untouched; pre-existing AI-stage service on 33423 was left running.
- This closes missing-class target authorization behavior for the two ranking routes and four roles only. Other malformed IDs, dependency failures and the complete SYS-01 matrix remain open.

## AOP-03 single student create census rollback over HTTP (2026-12-13)

- Added `GradeConsistencyMySqlTest#censusFailureRollsBackAdminSingleStudentCreateOverHttp`. A disposable `BEFORE UPDATE ON academic_class` trigger injects a real census projection write failure during ADMIN `POST /api/v1/admin/students`. HTTP returns 500 `INTERNAL_ERROR`; transaction rollback leaves student profile count/target row and `student_count` unchanged; no `DOMAIN_CREATE` SUCCESS audit is written and one FAILURE audit with `OPERATION_FAILED` is retained.
- Fresh isolated Stage3 MySQL 9.6/33430 and Redis/16520, schema `stu_stage3_test_singlecensusrollback20261213`, Flyway V1–V14. Full `GradeConsistencyMySqlTest`: **37/37**, 0 failures/errors/skips. Exact schema dropped, task-owned services stopped, ports closed; shared 3306/6379 untouched. Flyway 9.6/verified-8.1 and Mockito agent warnings appeared.
- This covers the ADMIN single-create census transaction fault only. Other fields, concurrent binds/create paths and derived operation failures remain open.

## AOP-03 student transfer census rollback over HTTP (2026-12-13)

- Added `Stage4StudentAdminMaintenanceMySqlTest#censusFailureRollsBackAdminStudentTransferOverHttp`. A disposable class-update trigger fails the census projection during actual ADMIN PATCH moving an unbound student from class B to A. HTTP returns 500 `INTERNAL_ERROR`; full student profile remains unchanged, both class census counts remain unchanged, no `STUDENT_UPDATE` SUCCESS is written, and one FAILURE `OPERATION_FAILED` audit remains.
- Fresh Stage4 full `Stage4StudentAdminMaintenanceMySqlTest`: **10/10**, 0 failures/errors/skips, `stu_stage4_test_studenttransfercensus20261213`, MySQL 9.6/33431, Redis/16521, Flyway V1–V14. Exact schema dropped; task-owned services stopped and ports verified closed; shared services untouched.
- This verifies transaction rollback for a single profile transfer's census-projection failure. Other concurrent transfer/delete and ranking projection failure orders remain open.

## SYS-01 TEACHER single-grade class/course intersection denial (2026-12-13)

- Added `GradeConsistencyMySqlTest#teacherSingleGradeCreateRequiresBothClassAndCourseGrants`. A TEACHER with class A and course A grants attempts single-grade POST for (class A, course B) and (class B, course A). Both actual HTTP requests return 403 `SCOPE_DENIED`; grade facts, summaries, rankings and both class census values remain unchanged, with one matching `GRADE_CREATE` failure audit per request.
- Fresh dedicated Stage3 MySQL 9.6/33432 and Redis/16522, schema `stu_stage3_test_teachersinglescope20261213`, Flyway V1–V14. Full `GradeConsistencyMySqlTest`: **38/38**, 0 failures/errors/skips. Schema dropped, services stopped, ports verified closed; shared 3306/6379 untouched.
- This closes the two single-grade WRITE intersection denial cases only. Other roles, reads, updates/deletes and concurrent authorization changes remain open.

## SYS-01 anonymous derived-data rebuild denial (2026-12-13)

- Extended the real Stage3 scope HTTP case: anonymous `POST /api/v1/admin/derived-data/rebuild` returns 401 `UNAUTHORIZED`. Together with TEACHER/COUNSELOR/STUDENT 403 checks, the test compares summary/ranking counts, aggregate class headcount, and audit rows before/after all denials and confirms no state changes.
- Fresh Stage3 full `GradeConsistencyMySqlTest`: **40/40**, 0 failures/errors/skips, schema `stu_stage3_test_anonrebuild20261213`, MySQL 9.6/33441, dedicated Redis/16531, Flyway V1–V14. Schema dropped and services stopped; ports closed; shared services untouched.
- This closes anonymous rebuild rejection only; ADMIN fault behavior/results and the broader role/query matrix remain open.

## SYS-01 STUDENT scope-options privacy and no-audit read (2026-12-13)

- Extended the Stage3 scope HTTP case to assert STUDENT `/api/v1/scope/options` returns empty `classes`/`courses`, exactly the available `terms`, omits `departments`, and causes no audit row. This checks that the picker does not expose organization directories to student sessions while preserving the documented term selector.
- Fresh Stage3 full `GradeConsistencyMySqlTest` remains **40/40**, 0 failures/errors/skips on `stu_stage3_test_studentoptions20261213`, MySQL 9.6/33446 and dedicated Redis/16536, Flyway V1–V14. Schema dropped, services stopped and ports closed; shared services untouched.
- Closes this STUDENT options read slice only; complete options role/filter/authorization-race matrix remains open.

## AOP-01/02/04 single-grade summary projection failure rollback (2026-12-13)

- Added `GradeConsistencyMySqlTest#summaryFailureRollsBackAdminSingleGradeCreateOverHttp`. A disposable `BEFORE INSERT ON student_term_summary` trigger injects a derived-projection failure during actual ADMIN `POST /api/v1/grades`. HTTP returns 500 `INTERNAL_ERROR`; grade fact, summary, and ranking counts remain unchanged; no `GRADE_CREATE` SUCCESS audit is written, and the failure audit carries `OPERATION_FAILED`.
- Fresh isolated Stage3 MySQL 9.6/33433 and Redis/16523, schema `stu_stage3_test_gradesingleprojection20261213`, Flyway V1–V14. Complete `GradeConsistencyMySqlTest`: **39/39**, 0 failures/errors/skips. Exact schema dropped, services stopped and ports closed; shared 3306/6379 untouched.
- Covers the ADMIN single-grade summary-projection failure branch only. Other grades/operations, ranking-only faults, and broader audit failure combinations remain open.

## AOP-02/03/04 derived-data rebuild failure rollback over HTTP (2026-12-13)

- Added `GradeConsistencyMySqlTest#derivedDataRebuildFailureRollsBackExistingProjectionsOverHttp`. The fixture creates existing grade-derived rows and sets one class census to 99, then uses a disposable `BEFORE INSERT ON student_term_summary` trigger to fail ADMIN `/api/v1/admin/derived-data/rebuild` after the service starts deleting/rebuilding summaries. HTTP returns 500 `INTERNAL_ERROR`; exact summary/ranking row snapshots and census=99 are restored, no `DERIVED_DATA_REBUILD` SUCCESS occurs, and the failure audit carries `OPERATION_FAILED`.
- First run stopped before HTTP because the test snapshot selected columns removed by V13; inspection of the fresh table schema corrected it to current `weighted_average`, `gpa`, and ranking `weighted_total`. That initial attempt produced no product-path assertion. Final fresh Stage3 `GradeConsistencyMySqlTest`: **41/41**, 0 failures/errors/skips on `stu_stage3_test_rebuildrollbackfinal20261213`, MySQL 9.6/33448, Redis/16538, Flyway V1–V14.
- Exact schema dropped; task-owned services stopped and ports verified closed; shared 3306/6379 untouched. Summary INSERT fault branch only; rebuild faults during census/ranking phases and more damaged input shapes remain open.

## ADM-09 partial-overlap student batch concurrency and atomic rollback (2026-12-13)

- Added `GradeConsistencyMySqlTest#concurrentPartiallyOverlappingStudentBatchesRemainAtomic`. Two barrier-synchronized ADMIN `/students/batch` requests submit `{shared,firstOnly}` and `{secondOnly,shared}` against the same class. One returns 200 and one 409 `STUDENT_NUMBER_EXISTS`; exactly the winning request's two profile rows remain (the losing request's unique first row rolls back with the conflict), the shared number occurs once, census increases by two, and SUCCESS/FAILURE audits pair.
- Fresh isolated Stage3 MySQL 9.6/33437 and Redis/16527, schema `stu_stage3_test_batchoverlap20261213`, Flyway V1–V14. Full `GradeConsistencyMySqlTest`: **40/40**, 0 failures/errors/skips. Schema dropped, services stopped and ports closed; shared MySQL/Redis untouched.
- Closes one partially overlapping two-request batch interleaving. Larger fan-in, multiple classes/lock orderings and additional row-failure positions remain open.

## PRO-03 password policy rejection through actual HTTP (2026-12-13)

- Added `Stage4AccountSecurityMySqlTest#passwordChangeRejectsPolicyInvalidNewPasswordWithoutChangingCredentialOrInvalidatingBearer`. With the correct current password, `PUT /api/v1/me/password` and an 8-character new password missing required character categories returns 400 `INVALID_PASSWORD`. Hash/authVersion remain unchanged, the original bearer still reads `/me/profile`, sensitive-password failure/lock Redis keys remain absent, and one failure audit is recorded without either password.
- Fresh Stage4 full `Stage4AccountSecurityMySqlTest`: **54 total / 53 passed / 1 opt-in outage skipped / 0 failures/errors** on `stu_stage4_test_passwordpolicyhttp20261213`, MySQL 9.6/33429, dedicated Redis/16519, Flyway V1–V14. Schema dropped, services stopped and ports closed; shared 3306/6379 untouched.
- This covers one password-policy HTTP rejection slice. Other invalid forms, password reuse, DB/Redis outage and concurrent changes remain open.

### Current-password reuse refusal

- Added `Stage4AccountSecurityMySqlTest#passwordChangeRejectsReusingCurrentPasswordWithoutInvalidatingBearer`. With the correct current password supplied in both fields, real `PUT /api/v1/me/password` returns 400 `PASSWORD_REUSE`. Hash/authVersion stay unchanged, old bearer remains valid, and the matching failure audit is recorded.
- Final full fresh Stage4 Security suite after both password cases: **56 total / 54 passed / 2 opt-in skips / 0 failures/errors**. Surefire names both skips as the dedicated MySQL outage and five-minute sensitive-password lock-expiry opt-ins. Exact schema `stu_stage4_test_passwordreuse20261213` dropped and services stopped; ports verified closed.
- This closes current-password reuse refusal over HTTP; username-as-password and other invalid-input/API concurrency crosses remain open.

## AUTH-06 bearer filter fails closed on MySQL outage (2026-12-13)

- Added opt-in `Stage4AccountSecurityMySqlTest#profileBearerFailsClosedWhenDedicatedMysqlStops`. It issues a valid synthetic TEACHER bearer, stops the MySQL process reached by the dedicated test URL, confirms the endpoint is unreachable, then requests the ordinary authenticated `GET /api/v1/me/profile`. The real bearer filter returns 503 `AUTH_STATE_UNAVAILABLE` with the fixed auth-state message.
- Focused command `mvn '-Dtest=Stage4AccountSecurityMySqlTest#profileBearerFailsClosedWhenDedicatedMysqlStops' test`: **1/1**, fresh `stu_stage4_test_beareroutage20261213`, task-owned MySQL 9.6/33439 and Redis/16529, Flyway V1–V14. Because the test shuts down MySQL, it was run alone; after the test, only this MySQL instance was restarted to drop the exact schema, then MySQL/Redis were stopped and ports verified closed. Shared 3306/6379 untouched.
- This closes the ordinary profile GET bearer-state MySQL outage path only. Other protected-route outages and complete AUTH matrix remain open.

### Full Stage4 security regression after adding the outage case

- Ran `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test` against fresh `stu_stage4_test_securityfinal20261213`, MySQL 9.6/33440, dedicated Redis/16530, Flyway V1–V14: **55 total / 53 passed / 2 skipped / 0 failures/errors**.
- Surefire identifies the skips exactly: `profileBearerFailsClosedWhenDedicatedMysqlStops` (requires `AUTH_MYSQL_OUTAGE_ACCEPTANCE=true`; its focused dedicated-instance run passed 1/1 above) and `sensitivePasswordVerificationUnlocksAfterFiveMinutesOverHttp` (requires `SENSITIVE_PASSWORD_LOCK_EXPIRY_ACCEPTANCE=true`; separate earlier opt-in evidence is recorded above).
- Exact schema dropped, isolated services stopped, ports 33440/16530 closed; shared MySQL/Redis untouched. Flyway MySQL 9.6/verified-8.1 and Mockito/JDK dynamic-agent warnings appeared.

## QA-22 grade-entry required-field keyboard recovery (ADMIN / TEACHER, 2026-12-13)

- Reproduced both roles pressing Enter on Save with the empty form: the prior notification left focus on Save and exposed no field error association. Updated the form to render a persistent role=alert, mark each missing required control with `aria-invalid` and `aria-describedby`, and move focus to the first missing field. A watcher updates error text and invalid count when the user corrects a field.
- Ego-browser verified both roles focus the Student control after rejection, with all five required controls marked invalid and the Student input associated to `grade-form-error`. ADMIN selecting a student updates the message to the remaining four fields and clears that field's invalid state. Evidence and synthetic-only limits are listed in the role-state README.
- Added `grade-form-validation.test.js`; full frontend suite passed 48/48 and production build succeeded (existing AssistantChart 541.09 kB advisory). No server validation path is asserted by this browser test.

## QA-22 ADMIN complete single-grade keyboard path (2026-12-13)

- From Student, keyboard typed a remote query, ArrowDown/Enter selected a result, Enter opened the course and term lists, Tab advanced through assessment, score, credits and Save. Save had a visible 2px solid focus indicator. Enter submitted; the synthetic 91.00 row appeared and all form inputs reset.
- Ego-browser 2.2.1, Vite 5198 → synthetic API 8189 at 888×478. Screenshots and exact path are indexed in role-state README; no real backend write was made.

## QA-22 ADMIN / TEACHER single-grade full keyboard submit (2026-12-13)

- Both roles completed a valid single-grade form solely with keyboard: remote student search and option selection, course/term dropdown selection, score/credit entry, Tab to Save with visible 2px focus, then Enter. ADMIN synthetic 91.00 and TEACHER synthetic 92.00 appeared in their grade tables; forms reset and no inline required error remained.
- Ego-browser 2.2.1, Vite 5198 → synthetic API 8189 at 888×478. Screenshots are indexed in the role-state README. No real backend persistence was exercised.

## QA-22 TEACHER grade-entry delayed loading (2026-12-13)

- TEACHER grade-entry page began with one authorized synthetic row. A one-shot 1.3s delay showed the live “正在读取成绩” status and cleared the old row; after the response the row returned and status disappeared.
- Ego-browser 2.2.1, Vite 5198 → synthetic API 8189, viewport 888×478. Evidence indexed in the role-state README; real API remains separate.

## QA-22 COUNSELOR / STUDENT AI write controls are absent (2026-12-13)

- ego-browser 2.2.1 inspected both roles' AI Assistant pages. Each showed its role scope and the read-only/password-does-not-expand-permission notice, while retaining the normal query composer. DOM inspection found no write-draft cards, confirmation/execution buttons, or save-details action.
- Synthetic fixture only, Vite 5199 → API stub 8188 at 888×478. This documents frontend visibility and does not replace backend role denial, prompt-injection, or real-model tests.

## QA-22 TEACHER / STUDENT profile full keyboard traversal (2026-12-13)

- Both roles traversed username, availability/update actions, email, phone, contact checks/save, current password, verification, new password and enabled update-password control. All action buttons exposed visible 2px solid focus outlines.
- One-shot synthetic password verification enabled the final button. Masked synthetic current/new password values were used only for focus-state inspection, never submitted, and cleared before ending. Contact changes were not submitted.
- Ego-browser 2.2.1, Vite 5198 → synthetic API 8189, viewport 888×478; screenshots indexed in role-state README.

## QA-22-C four-role grade table long-text / overflow check (2026-12-13)

- With 1348×663 ego-browser viewport and synthetic long course/term labels, ADMIN/TEACHER/COUNSELOR/STUDENT grade pages had `documentElement.scrollWidth <= innerWidth`, and table scroll width stayed within table width. Long cells used ellipsis; hover tooltips exposed the full course and term labels.
- Four screenshots are indexed in the role-state README. STUDENT self-grade has no student-name column by design; this slice checked its course/term fields instead. No non-grade pages or long error-message layout are covered here.

## QA-22-C ADMIN teaching catalog long-text overflow fix (2026-12-13)

- Initial check used the browser default 1705px viewport and measured `documentElement.scrollWidth=1690`; auto table layout expanded the directory name column substantially. That run did not prove overflow at 1348px, so it is not recorded as a target-viewport RED result.
- Set the four directory tables to fixed layout and enabled overflow tooltips on resource names and class/course department affiliations. Ego-browser at 1348×663 measured root width 1333, each table/panel scrollWidth within client width, and verified hover tooltips returned complete long names for classes/courses/terms plus department affiliations. The department name fits its wider column in this fixture.
- Screenshot and fixture limits are recorded in the role-state README. This is synthetic ADMIN UI; other pages, zoom settings, real API, and long error-message surfaces remain open.

## QA-22-C ADMIN teaching-catalog long error text and retry focus (2026-12-13)

- Synthetic course-directory 503 returned a three-repeat long Chinese message. At 1348×663 the alert wrapped to three lines; measured text/client heights matched, Retry stayed inside the alert, and document width remained 1333px (within viewport).
- Keyboard Tab from page start reached Retry; `:focus-visible` was true and outline was 2px solid with 2px offset. Screenshot was visually reviewed for overlap; none observed. Evidence is indexed in the role-state README. Synthetic ADMIN catalog path only.

## QA-22-C forced-password long error layout and focus (2026-12-13)

- Synthetic TEACHER forced-password API returned a long policy-service error. At 1348×663, the alert wrapped; its bottom remained above the Update button, with no overlap, and page width was 1333px. Tab after error still reached enabled Update with visible 2px solid focus.
- Screenshot visually reviewed. Password values remained masked and synthetic; no update was submitted. Ego-browser 2.2.1, Vite 5198 → loopback stub 8189.

## QA-22-C ADMIN student-maintenance long error overlay fix (2026-12-13)

- Red browser evidence showed the long PATCH failure toast overlay covering the student-admin dialog fields. Changed `saveStudentAdminProfile()` to render the failure inline inside the profile form (`role=alert`, `overflow-wrap:anywhere`) and retain entered values/dialog state.
- At 1348×663 the inline error wrapped between fields and Save, no global toast was created, and no page overflow occurred. Dialog overlay vertical scroll measured 874px content / 663px client / 211px scroll range; after scrolling to bottom, Delete Profile was fully visible. Escape closed the dialog and returned visible 2px focus to the maintenance trigger.
- Screenshots are indexed in role-state README. ego-browser synthetic ADMIN only; no update request was accepted or persisted.

## ADM-05 all-unbound vs explicit student-account generation race (2026-12-13)

- Added `Stage4AccountLifecycleMySqlTest#concurrentAllUnboundAndExplicitStudentAccountGenerationKeepsOneBindingPerProfile`, racing `allUnbound:true` against an explicit selection overlapping one of two unbound profiles. Initial RED produced one HTTP 500 with MySQL `CannotAcquireLockException` because the requests mixed locks acquired from the `account_id` secondary-index scan and explicit primary-key rows.
- Fixed `JdbcStudentProfileRepository.findUnboundForUpdate` to read ordered candidate IDs without locks and acquire the rows through the same ascending primary-key `findByIdsForUpdate` query used by explicit requests. This aligns lock order while preserving the selection contract.
- GREEN full fresh Stage4 lifecycle suite **28/28**, 0 failures/errors/skips on `stu_stage4_test_studentallmode20261213`; focused race rerun on the same disposable schema **1/1**. MySQL 9.6/33436, isolated Redis/16526, Flyway V1–V14. Exact schema dropped, services stopped and ports closed; shared 3306/6379 untouched.
- Both requests return 200, exactly two unique student accounts are bound reciprocally to the two profiles, and each request has a SUCCESS audit. Aggregate skip count allows either valid serialized order. Larger fan-in remains open.

## ADM-05 student-account selection shape errors (2026-12-13)

- Added `Stage4AccountLifecycleMySqlTest#studentAccountBatchRejectsInvalidSelectionShapesWithoutMutation`. Actual ADMIN HTTP requests verify empty selection→400 `EMPTY_BATCH`, both selection modes→400 `INVALID_SELECTION`, malformed ID→400 `INVALID_STUDENT_ID`, and 1001 IDs→400 `BATCH_TOO_LARGE`. Account count and bidirectional binding counts remain unchanged; four failure audits match their codes.
- Fresh Stage4 complete lifecycle suite: **29/29**, zero failures/errors/skips, `stu_stage4_test_studentselectionerrors20261213`, MySQL 9.6/33444, dedicated Redis/16534, Flyway V1–V14. Schema dropped and services/ports cleaned; shared services untouched.
- Closes these four selection-shape/batch-size cases; other temporary-password and row-validation permutations remain open.

## QA-22 ADMIN AI authorization-confirm dialog keyboard loop (2026-12-13)

- Synthetic ADMIN authorization-replacement draft opened confirmation via the UI. Initial focus landed on current-password input; Tab stayed within the modal through Cancel, Execute, Close, and password input. Execute control showed visible 2px focus. Escape closed the dialog and returned focus to the invoking Review/Confirm button with visible outline.
- Browser event inspection found no confirmation or execution endpoint request. A synthetic-only current-password string was entered to enable the Execute button, stayed password-masked in screenshots, was never submitted, and was not a real credential.
- Ego-browser 2.2.1, Vite 5199 / local AI write stub, viewport 1693×882. Screenshots are indexed in the role-state README; real AI provider/confirmation execution is outside this UI-only run.

## QA-22 ADMIN profile full keyboard traversal (2026-12-13)

- ADMIN profile Tab traversal covered username, username check/update, email, phone, email/phone checks, contact save, current password, password verification, new password, and enabled update-password action. Actions showed visible 2px solid focus.
- A one-shot synthetic verification response enabled the last action. Masked synthetic password values were used for focus inspection only, never submitted, and cleared. No contact update was submitted. Screenshots indexed in the role-state README; Vite 5198 → synthetic API 8189 at 888×478.

## QA-22 STUDENT own-grades 401 recovery (2026-12-13)

- The STUDENT self-grade page began with one synthetic own row. Refreshing the list triggered a one-shot `/me/grades` 401; ego-browser confirmed return to login, session/password/CAPTCHA-answer clearing, canonical identifier retention, and CAPTCHA image reload.
- Evidence in role-state README. Ego-browser 2.2.1, Vite 5198 → synthetic API 8189, viewport 1348×663. This is synthetic client behavior, not actual API/authentication proof.

## QA-22 ADMIN grade import real API/browser/database acceptance (2026-12-13)

- Isolated services: MySQL 9.6/33453, schema `stu_stage4_test_qa22gradeui20261213r2`; Redis 16583; local Spring Boot 8192; Vite 5212 proxied to 8192. Existing active-task MySQL/Redis ports were left untouched. A short-lived test-secret HS256 bearer authenticated the seeded ADMIN in this schema; no real credentials were used.
- `BrowserAcceptanceWorkbookFixtureTest` passed 1/1 and produced a real OOXML workbook for distinct `Stage 4 Spring` term. Ego-browser on the actual ADMIN RoleWorkspace selected it and multipart-posted to Spring. UI reported one import and showed score 94.75.
- DB queries confirmed the imported grade fact (94.75, 3.00 credit snapshot, GPA 4.00), term summary (1 record, 94.75 weighted average, GPA 4.00), class rank 1, and `GRADE_IMPORT` SUCCESS audit. Separate server integration test `gradeImportAllowsAdminAndWritesFactAndDerivedRows` passed 1/1 on the same dedicated-schema family.
- Screenshots and details are indexed in the role-state README. This closes one ADMIN real UI/API/DB success sample only; role cross-product, malformed/duplicate workbooks, API failures, batch atomicity and all Stage 3 remain open.

- Cleanup for this QA-22 real import pass: Spring Boot 8192, Vite 5212, dedicated Redis 16583 and MySQL 33453 have no listeners. On final schema check, `stu_stage4_test_qa22gradeui20261213r2` was already absent; an exact DROP returned “database does not exist”, then the verified pass-owned MySQL process/datadir was stopped. Shared MySQL 3306/Redis 6379 and other active-task DB ports were not stopped or modified. Generated XLSX fixture remains under ignored build output `target/browser-acceptance-fixtures/`.

## QA-22-C ADMIN account directory long-text tooltip (2026-12-13)

- At 1348×663, synthetic long business number/real-name/username/email produced an internal account table scroller (1008px client / 1070px content) without expanding the document beyond the 1348px viewport. Long identifier/name fields wrapped within their cells.
- The initial full email tooltip reached 1377px, 29px outside the viewport. Added a 600px / viewport-minus-32px maximum width and wrapping for dark tooltips. Rerun confirmed complete email text in tooltip bounds x=437..1037. Screenshot was visually reviewed.
- Ego-browser synthetic ADMIN fixture only; see role-state README. Other data tables/long-error surfaces are separate QA-22-C items.

### QA-22-C ADMIN account tooltip viewport-bound follow-up (2026-12-13)

- `node --test test/account-load-error.test.js`: the tooltip regression assertion passed; final complete frontend suite passed **53/53**.
- `npm run build` succeeded; existing AssistantChart 541.09 kB advisory remains. `git diff --check` passed with repository CRLF normalization warnings.
- No real API/backend behavior was changed in this tooltip fix; the browser result is the evidence for the visual boundary.

## QA-22-C four-role AI long-history/title layout and overflow fix (2026-12-13)

- Long synthetic AI session titles, user-history messages, chart titles/scope labels, category names and series headers were rendered for ADMIN, TEACHER, COUNSELOR and STUDENT at 1348×663.
- Red browser measurements found the long thread title expanded to 1344px and pushed toolbar controls outside the 798px thread; chart heading/table wrapper expanded to 1284px while card width was 649px. Updated thread title ellipsis/flex sizing and chart card grid/heading/table wrapper minimum widths. The internal chart table retains horizontal scroll.
- Ego-browser rerun passed all roles: document/root width 1348 or less; layout/thread/article/chart card widths remain within their client containers; toolbar buttons remain visible; long data table remains locally scrollable. Four screenshots are listed in the role-state README and visually reviewed for ADMIN.
- Synthetic fixture only; live model/server API is not covered. Frontend unit test and build were run in this acceptance pass and results are recorded below.

- CSS regression tests `node --test test/assistant-long-title-layout.test.js test/assistant-chart-focus.test.js`: **3/3**; final full frontend suite: **56/56**. `npm run build` succeeded with the existing AssistantChart 541.09 kB advisory. Browser script/stub `node --check` and `git diff --check` passed.

- Follow-up hover checks verified full values for business number, real name, username, and email, each tooltip rectangle fully within viewport; horizontal scroll to the far edge exposed the account detail/edit and grant actions. Added unit guards requiring overflow tooltips on all five long-text account columns (including phone) and width-limited dark tooltip wrapping.

- After extending tooltip coverage to all long account columns, `node --test test/account-load-error.test.js` passed **4/4**; full frontend suite passed **56/56**; `npm run build` passed with the existing AssistantChart 541.09 kB advisory. Browser/script syntax checks and `git diff --check` passed.

## QA-22 ADMIN account-list 401 session recovery (2026-12-13)

- ADMIN account directory first loaded one synthetic row. Keyword search triggered a one-shot `/admin/accounts` 401; ego-browser confirmed login recovery, token/user/password/CAPTCHA answer removal, identifier retention, and CAPTCHA reload.
- Screenshots and limits are indexed in the role-state README. Ego-browser 2.2.1, Vite 5198 → synthetic API 8189 at 1348×663. The earlier run's wait timed out while the page was already on login; re-running in the same TaskSpace with the fixture reset completed and all assertions passed.

## QA-22-C ADMIN account-detail long text and vertical access (2026-12-13)

- At 1348×663, lifecycle detail dialog (720px width) displayed long business number, username, real name, and email in the view state without horizontal overflow. The dialog/overlay exceeded viewport height because of its admin-control sections; vertical scrolling remained available and reached the password-reset action fully within the viewport.
- Ego-browser screenshots are indexed in role-state README. No edit/delete/role/status/password action was executed; data and API response were synthetic.

- Frontend regression after the student-admin dialog fix: focused `node --test test/student-maintenance-error.test.js` **1/1**; full `node --test test/*.test.js` **51/51**; `npm run build` succeeded with existing AssistantChart 541.09 kB advisory; `git diff --check` passed. One earlier full run had a test-regex escaping mistake (test-only), fixed before this final pass.

## QA-22 non-admin ADMIN-only menu visibility (2026-12-13)

- Ego-browser mounted the actual RoleWorkspace as TEACHER, COUNSELOR, and STUDENT. For each, the navigation omitted Accounts and Teaching catalogs, and DOM inspection found no corresponding management headings/create/template/batch-account actions.
- Screenshots are indexed in the role-state README. This is synthetic browser UI evidence; route 403 behavior comes from separate Stage3/4 HTTP integration tests.
## 2026-12-14 登录验证码移除后当前状态

ADR 0005 已移除登录 CAPTCHA endpoint、DTO challenge 字段与前端交互。当前登录只接收 identifier/password；`LoginRequestRateLimitService` 使用 Redis 按 servlet peer 地址限制 60 次/60秒，超限为 429，Redis 故障 fail-closed。账号密码失败锁定保持不变。此前 CAPTCHA 专项测试和浏览器截图属于历史版本证据，不替代当前路径验证。

本轮实际执行：`AuthControllerLoginTest` 4/4；隔离 Redis `LoginRequestRateLimitServiceRedisTest` 2/2；前端完整 Node suite 64/64，`npm run build` 成功；Maven `-DskipTests test-compile` 成功。当前 schema 下真实 MySQL 登录集成与真实浏览器登录未执行。

追加验证：全量 `mvn test` 在 JUnit discovery 阶段因 `target/test-classes` 中遗留的旧 `CaptchaService*Test.class` / `AuthCaptchaLoginMySqlTest.class` 产物而失败（这些 class 引用了已删除的 `CaptchaService`）；未清理整个 `target`，避免触及其中既有 QA 证据。源码 test-compile 和聚焦认证测试均已通过；完整 Maven 回归需在确认构建产物清理范围后重试。
