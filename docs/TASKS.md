# Development Status

Updated: 2026-11-28

## Stage 5B Account Grant Management (2026-11-28)

- Added ADMIN-only GET and atomic whole-set PUT routes for teacher course scopes and teacher/counselor class scopes. IDs are deduplicated; an empty array clears grants; missing targets are validated before mutation; account role is locked during replacement; audit records the replacement action.
- Added account-table grant controls. Teachers can manage courses and classes separately; counselors can manage assigned classes. Saving is disabled until grants load successfully, and empty selections are an explicit clear operation.
- Added integration coverage for read/replace/clear, deduplication, invalid target preservation, role mismatch, and non-admin denial. RED evidence: before routes existed, the read test returned 500 `NoResourceFoundException` instead of 200.
- Verification: `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test` passed 26 tests, 0 failures/errors/skips against disposable schema `stu_stage4_test_scope20261128` and temporary Redis `127.0.0.1:16389`. Flyway applied V1-V5. MySQL 9.6 emitted the documented Flyway compatibility warning; Mockito/JDK emitted its dynamic-agent warning. Final `npm run build` passed (login JS 289.56 kB, RoleWorkspace JS 312.31 kB, CSS 379.91 kB). ego-browser 2.2.1 exercised teacher and counselor grant edits through the isolated API; selected scopes persisted after reopening. Screenshots and scripts are in `docs/evidence/stage5/account-scope/` at the available 1620x949 viewport. The disposable schema and Redis process were removed; synthetic accounts were contained in the dropped schema.
- Remaining: finish isolated four-role data-scope behavior and inspect the grant dialog at the 1440x900, 1280x800, and 768x1024 target viewports. The screenshot viewport was 1620x949 because ego-browser's current Page did not accept viewport emulation.
- Next: continue the remaining role/resource acceptance matrix and review this dialog at the required target viewports when browser viewport control is available.

## Stage 5B Role Workflow UI (2026-11-28)

- Added student grade-detail actions to the admin, teacher, and counselor student directories, reusing the existing server-scoped detail endpoint. Added term summaries and the authenticated student's own class rank to the student grade page.
- Connected teacher/admin grade update and delete actions plus manual atomic batch entry to the existing server endpoints. Updates send the record version; deletes send the expected version; batches are capped at 100 rows in the UI and still validated atomically by the server.
- Updated `docs/未实现功能盘点.md` to replace the obsolete CAPTCHA-not-implemented statement and record current route scope, UI progress, and remaining gaps.
- Verification performed: static review of role routes, controllers, services, SQL filters, and frontend API calls; `git diff --check` only. Per the user's instruction, no tests or build were run, and no browser/API behavior was exercised.
- Remaining: broader direct-request and empty-grant scope behavior across role-filtered resources; additional visual review at the required target viewports.
- Next: continue the isolated role/resource acceptance matrix.

## Stage 5B Teacher Student Picker Scope (2026-11-28)

- Static audit found teacher student-directory results additionally required a pre-existing grade in an authorized course. That hid students who needed their first grade entry, although the specification scopes the teacher student list by assigned class and applies the class/course intersection to grade facts and writes.
- Removed the existing-grade predicate from the teacher student list. Grade list/detail/analytics and grade writes continue to enforce the authorized class/course intersection in their own query and write paths. Updated the API contract to state that students receive only their own class-ranking row, matching the preceding scope fix.
- Verification performed: reviewed the specification, student query SQL, grade query/write services, and API contract; no tests, build, database run, or browser review were performed, as requested.
- Remaining: behavior-test first-grade student discovery and student self-only rankings, then continue counselor assigned-class and teacher class/course intersection coverage across options, detail, analytics, export, batch import, and writes.
- Next: proceed through the remaining Stage 5B role/data-scope paths without running tests.

## Stage 5B Student Ranking Scope (2026-11-28)

- Static source audit found that a student authorized for their class ranking route received every classmate's name, student number, and weighted average from the shared ranking mapper. The specification limits students to their own data.
- Updated `GradeQueryService` so both single-term and all-term ranking responses retain only the authenticated student's row. Admin and counselor ranking responses are unchanged; teachers remain denied the full class ranking route.
- Verification performed: source review and `git diff --check` only. No tests, build, database run, or browser review were performed.
- Remaining: add/execute isolated API coverage for student self-only ranking, teacher denial, counselor assigned-class bounds, and parity across detail/statistics/options/export; continue the Stage 5B route-by-route audit.
- Next: exercise role/data-scope cases against dedicated MySQL/Redis fixtures and continue QA-22 state review.

## AUTH-02 Synthetic Login Integration Fixture (2026-11-28)

- Added `AuthCaptchaLoginMySqlTest`, an isolated Stage 4 integration fixture for the real login controller, Redis-backed one-time CAPTCHA service, and MySQL-backed synthetic account. A test-only primary CAPTCHA bean supplies a deterministic answer while retaining the production Redis storage/consume path. The fixture deletes only its unique account and generated challenge keys.
- Coverage authored: valid CAPTCHA successful authentication; wrong CAPTCHA does not invoke/change password failure throttling; wrong passwords continue to the existing five-failure lock; valid CAPTCHA with a locked account remains rejected.
- Verification: `mvn -DskipTests test-compile` passed. `mvn '-Dtest=AuthCaptchaLoginMySqlTest' test` passed 2/2, 0 failures/errors/skips against empty dedicated schema `stu_stage4_test_captcha_20261128` and Redis `127.0.0.1:16379`. Flyway validated/applied V1-V5. The tests exercised successful valid-CAPTCHA authentication, incorrect CAPTCHA preserving the password-failure threshold, five incorrect passwords locking the account, and correct-password rejection while locked. The unique test schema was dropped afterward; the shared `stu_system` database and Redis 6379 were untouched. Flyway warned that MySQL 9.6 is newer than its verified version 8.1; Mockito emitted its existing dynamic-agent warning. `git diff --check` passed.
- Remaining: AUTH-02 successful-login and lockout integration gap is closed for this tested fixture. Broader AUTH/QA lifecycle, four-role route parity, and QA-22 state review remain open as listed below.
- Next: continue the Stage 5B role/data-scope audit.

## AUTH-02 CAPTCHA Implementation (2026-11-28)

- Implemented public `GET /api/v1/auth/captcha` and required login challenge fields. Challenges use a five-character non-ambiguous answer rendered to PNG in memory, a salted SHA-256 digest in Redis with a 120-second TTL, per-remote-address rolling issuance limit of 10 per 60 seconds, and no-cache response headers. Forwarding headers are not trusted.
- Login consumes each challenge atomically before answer comparison. Wrong, missing, malformed, expired, and reused challenges return the same `CAPTCHA_INVALID`; valid CAPTCHA calls the existing account/password authentication path. CAPTCHA failures do not increment or clear password failure counters. Redis failures remain fail-closed as `RATE_LIMIT_UNAVAILABLE`.
- Updated the login page to fetch/display and refresh the image, clear password and CAPTCHA input after failed login, retain the account identifier, and show safe failure feedback. LeiBox returned `otp-verification`, which was not integrated because it is a six-digit input treatment rather than the specified server-rendered image challenge; source rationale is in `docs/COMPONENT_SOURCES.md`.
- Verification: initial route test failed on the missing route (404); the first app startup exposed ambiguous constructor selection, then a Spring context test verified the corrected Redis constructor. Focused tests passed: `mvn '-Dtest=CaptchaServiceContextTest,AuthControllerCaptchaTest,CaptchaServiceRedisTest' test` (10 passed); final `mvn test` passed 102 tests, 0 failures/errors, 46 skipped (21 Stage 3 MySQL, 24 Stage 4 MySQL, 1 opt-in Redis outage). Redis tests used only `127.0.0.1:16379`; `MYSQL_TEST_URL` and related credentials were unset. `npm run build` passed. `git diff --check` passed.
- Live HTTP verification: Spring Boot started on 8189 with dedicated schema `stu_captcha_test_20261128`; Flyway applied V1-V5. `GET /auth/captcha` returned 200, PNG data URI, no answer field, and `no-store`; unknown challenge login returned 401 `CAPTCHA_INVALID`. No valid account/password login was attempted.
- Controller tests verify successful CAPTCHA verification precedes identity authentication; browser/API acceptance still lacks successful account authentication. ego-browser 2.2.1 verified initial image load, refresh, wrong-answer error, automatic new challenge, password/answer clearing, visible Tab focus through submit, and the 1440x900 login layout with no horizontal overflow. Mobile viewport checks are excluded from acceptance. Evidence and redacted screenshots: [captcha evidence](evidence/captcha/README.md). Challenge pixels were hidden during screenshot capture; natural width was verified as 180 before redaction.
- Remaining: run a successful valid-CAPTCHA login against a disposable synthetic account, and verify the CAPTCHA/password-failure counter interaction in an isolated API integration test. Stage 3/4 MySQL suites and opt-in Redis disconnect were skipped in the final full suite, so their previous evidence is not refreshed by this change.
- Next: complete the successful-login/lockout integration check when the isolated account fixture is available; then continue the next open requirement workstream. The local API, Vite, and dedicated Redis process remain running for manual review; the API uses only `stu_captcha_test_20261128`, not `stu_system`.

## AUTH-02 CAPTCHA Contract Design (2026-11-28)

- Added [CAPTCHA-DESIGN.md](CAPTCHA-DESIGN.md) with the proposed public challenge API, 120-second Redis lifecycle, atomic one-time consume semantics, issuance limit, error contract, front-end behavior, and focused verification matrix.
- Source review confirmed the current login DTO/controller/UI have no challenge flow and `IdentityService` owns existing account-scoped password-failure lockout. Design keeps CAPTCHA verification before password authentication and does not clear or bypass those counters.
- Verification performed: specification, API handoff, auth controller/service/DTO, security configuration, Redis rate-limit service, and existing Redis tests were read. No implementation, test, build, or browser run was performed.
- Remaining: design approval; then implement AUTH-02 and focused isolated Redis/API/UI verification. CAPTCHA and login-rate-limit behavior remain unchanged pending review.
- Next: review the rate of 10 challenge requests per client IP per 60 seconds, the five-character image, and uniform `CAPTCHA_INVALID` response; after approval update `docs/API.md` and implement.

## 未实现功能盘点（2026-11-28）

- 新增 [未实现功能盘点.md](未实现功能盘点.md)，区分源码确认缺失、已有部分实现但未形成角色闭环、以及仅缺端到端/视觉验收证据的工作。
- 静态核对确认登录 challenge/CAPTCHA API 与一次性消费流程未实现；其余开放组中包含已实现能力，需按需求编号核实，不能把整组一概标成未实现。
- 核验范围：阅读状态、需求、交接、API 文档以及认证控制器和登录页面，并搜索相关源码/文档标记。未运行构建、测试、服务或浏览器验证。
- 剩余：逐编号核对 AUTH、ADM、PRO、SYS、AOP、QA 与角色数据范围；按已记录顺序推进验证码设计、四角色闭环及 QA-22。
- 下一步：依 `docs/NEXT-STAGE-HANDOFF.md` 先完成 AUTH-02/QA-02 API 行为设计评审，再开展相应实现与隔离验收。

## Unified Regression Execution (2026-11-28)

- Completed the pending package and counselor regression plan from `docs/TESTING.md` after the user requested a full test run.
- Fixed two stale test package declarations: `GradeMetricsTest` and `GradeRankingTest` now run in `edu.stusystem.service.common.grade`, matching package-private production classes.
- Verification: `mvn -DskipTests test-compile` passed; `mvn test` with `MYSQL_TEST_URL` unset and temporary Redis at `127.0.0.1:16379` passed 92 tests with 0 failures/errors and 46 skipped (21 Stage 3 MySQL, 24 Stage 4 MySQL, 1 opt-in Redis outage case); `mvn '-Dtest=GradeConsistencyMySqlTest' test` passed 21/21 against dedicated schema prefix `stu_stage3_test`; `mvn '-Dtest=Stage4AccountSecurityMySqlTest' test` passed 24/24 against separate `stu_stage4_test` schema; `mvn '-Dtest=RedisServiceDisconnectAcceptanceTest' test` passed 1/1 and terminated only the temporary Redis process; `npm run build` passed.
- Both schemas were created empty for this run and removed after verification. No test used `stu_system` or the preconfigured `DB_URL`. MySQL 9.6 emitted the documented Flyway compatibility warning (Flyway verified through MySQL 8.1); test JVMs also emitted Mockito dynamic-agent warnings.
- Visual review: ego-browser 2.2.1 used a dedicated Stage 4 schema, temporary Redis, and four synthetic role accounts through the real local API. It retained 25 screens: each role overview at 1440x900, 1280x800, and 768x1024; each role's primary workflow pages and profile at 1440x900. No horizontal overflow or visible error banner was found in the captured views; Tab focus was visible for all four roles. Metrics and screenshots are in `docs/evidence/stage4/ego/unified-role-review-results.json` and `unified-*.png`.
- QA-22 is partially verified: overviews were checked at all three in-scope viewports; primary role pages and profiles were checked at 1440x900. Mobile viewports are excluded by the 2026-11-28 user clarification. Error, expired-session, and page-specific keyboard behavior still need review.
- Remaining: continue QA-22 at the retained desktop/tablet viewports for page-specific loading, empty, failure, permission, and expired-session states. The full-suite 46 skips were expected schema/opt-in guards; their behaviors were run separately as noted above.
- Next: continue outstanding product requirements listed below.

## Unified Testing Documentation (2026-11-28)

- Added a pending unified regression plan to `docs/TESTING.md` for service package wiring, Stage 3 and Stage 4 isolated integration runs, disposable Redis verification, and counselor assigned-class read-only acceptance.
- Verification performed: document/source review and `git diff --check` passed; no build or tests were run.
- Remaining: execute the documented passes only after the user authorizes the unified test stage; report exact environment isolation and results.
- Next: maintain AOCI once for the final stable documentation state, then leave test execution pending.

## Counselor Service Entry Points (2026-11-28)

- Added `service/counselor/CounselorService` for counselor options, assigned-class student/grade reads, analytics, and rankings. Controllers dispatch counselor requests through this role-specific entry point; shared query services continue enforcing database scope. Counselor writes and grade file exports remain unavailable.
- Updated architecture and development handoff descriptions.
- Verification: static source/import scan and `git diff --check` only; build and tests remain deferred until the unified test stage.
- Remaining: confirm controller wiring, role denial, assigned-class intersections, and read-only behavior in unified regression testing.
- Next: finish AOCI maintenance for this stable state, then notify the user that unified testing is ready.

## Service Role and Shared Package Layout (2026-11-28)

- Moved admin-owned workflows to `service/admin`, grade write/import workflows to `service/teacher`, student directory queries to `service/student`, and shared identity, grade, audit, avatar, and file capabilities to grouped `service/common` packages.
- Updated Java package declarations and references, including the application bootstrap lookup and GPA AOP pointcut. Updated architecture and development handoff docs.
- Verification performed: source/package reference scans and `git diff --check`; no build or tests run. Unified tests remain deferred until the structural work is complete, as requested.
- Remaining: compile-time wiring, Spring component discovery, AOP pointcut activation, authorization, and transaction regressions are not yet verified.
- Next: finish static reference checks, then notify the user that the unified test stage is ready; do not start tests before that notification.

## Controller Application-Service Boundaries (2026-11-28)

- Replaced controller dependencies on the cross-domain `DomainService` facade with focused application services for account administration, teaching administration, students, grades, and analytics. The facade remains for legacy integration callers.
- Updated `docs/ARCHITECTURE.md` to record the controller-to-use-case boundary.
- Verification: `git diff --check` passed; a source search found no `DomainService` references in controllers. Build and tests are deferred until structural work is complete, as requested.
- Remaining: inspect Spring wiring and run the unified regression suite, especially route authorization, audit proxy interception, and grade/student transaction behavior.
- Next: continue reviewing backend boundaries and consolidate verification once the refactor set is stable.

## Application Service Dependency Cleanup (2026-11-28)

- Changed account and grade import wiring to delegate writes directly to `DomainCreateService` and `GradeService`; removed constructors that created JDBC adapters inside services. Updated import unit fixtures to provide mapper and use-case mocks through the same explicit dependencies used by production.
- Updated `docs/ARCHITECTURE.md` to describe the application-service collaboration boundary.
- Verification performed: `mvn -DskipTests test-compile` passed, compiling 83 main and 20 test sources; `git diff --check` passed. Tests were not executed, so import behavior still needs focused regression verification.
- Remaining: behavior tests have not been run, so the import flow still needs focused regression verification.
- Next: run focused account/grade import tests and verify Spring context wiring in an isolated environment.

## Remove Obsolete Servlet Container References (2026-11-28)

- Removed the obsolete server-container ignore pattern and updated the specification to identify cloud servers as the future deployment target.
- Confirmed `pom.xml` uses the Spring Boot executable-JAR plugin and has no external servlet-container packaging configuration. No build or tests were run.
- The bundled third-party container distribution remains because the host's automatic review rejected its removal. Cloud production deployment design and setup are future work.

## Development Handoff (2026-11-28)

- Added [DEVELOPMENT-HANDOFF.md](DEVELOPMENT-HANDOFF.md) as the current-session entry for package layout, data/security/transaction invariants, local setup, prior verification evidence, and remaining requirements. Linked it from `README.md`.
- Corrected the README product summary and Redis dependency note to match current source and documented rate-limit behavior.
- Verification performed: checked all handoff links point to existing files; `git diff --check` passed. No builds or tests were run in this session.
- Current AOCI maintenance applied the README, task-log, and handoff candidates; its terminal proof reported aligned=true. It also emitted an informational size-scale warning for the 65-line handoff entry (machine expected E=T, submitted E=S); the terminal contract prohibits another formal maintenance/write in this cycle.
- Next: use the handoff as the start point for a fresh coding session and recheck current source before acting on any historical acceptance notes.

## Repository Directory Tree (2026-11-26)

- Moved the GPA aspect test under `aop`; confirmed API exception and bearer filter tests already reside under their declared `common` and `filter` packages. Other tests remain under `service`.
- Removed the accidentally staged `.idea` project settings from the initial Git index; IDE files remain ignored and local files were not deleted.
- Verification performed later in this session: `mvn -DskipTests test-compile` passed with 83 main and 20 test source files; `git diff --check` passed; no empty package directories or old package references remain.
- Remaining: package relocation behavior has not been re-tested; see [DEVELOPMENT-HANDOFF.md](DEVELOPMENT-HANDOFF.md) for next steps.

## Backend Package Layout (2026-11-26)

- Reorganized the Java package tree under `edu.stusystem`: `controller`, `dto`, `entity`, `mapper`, `service`, `aop`, `common`, `config`, and `filter`.
- Moved REST controllers, domain records, persistence interfaces/JDBC implementations, security configuration/filter, request identity, cross-cutting aspects, and transaction events into their corresponding layer packages. Updated imports and test package declarations.
- Added `dto.LoginRequest` and moved login request validation out of `AuthController`.
- Concrete Spring application services remain in `service`; no service interfaces were introduced solely to create an `impl` folder. Persistence contracts and implementations are separated under `mapper`.
- Updated `docs/ARCHITECTURE.md` and active package references in `docs/NEXT-STAGE-HANDOFF.md`.
- Verification performed: `mvn -DskipTests test-compile` passed; 83 main and 20 test source files compiled. `git diff --check` passed. Search found no old `api`, `domain`, `persistence`, `security`, or `service.events` package references in Java sources. Tests were not run.
- A previous command accidentally truncated this task log while changing its date. No repository copy was found; this file has been reconstructed from the remaining handoff/acceptance documents and the current session record. Historical wording may differ from the lost version.
- AOCI maintenance: all three machine-issued batches for the final package layout were applied; terminal proof returned `aligned=true` with no findings. No API or persistence contract changed.
- Remaining: run focused behavioral tests for the package relocation when requested.

## Backend Layering (2026-11-25)

- Split REST endpoints into `AnalyticsController`, `GradeController`, `StudentController`, `StudentAdminController`, `ProfileController`, `AdminAccountController`, and `TeachingAdminController`, preserving route paths and server-side authorization.
- Extracted application services for domain creation, student writes/queries, grade writes/queries/analytics, teaching administration, and derived-data maintenance. `DomainService` remains a compatibility facade. Transactional audit annotations remain on directly invoked Spring write services; derived projections remain in the originating `BEFORE_COMMIT` transaction.
- Added typed student/account/grade records and aggregate mapper/repository contracts for identity, students, grades, teaching administration, derived data, audit, avatars, creation, and import lookups. SQL is in JDBC mapper implementations; services retain use-case decisions and coordination. Compatibility constructors support existing direct-construction tests.
- Verification performed during that change: `mvn -DskipTests compile` passed with Java 23.0.1 and Maven 3.9.13; 82 source files compiled. Static controller route scan and `git diff --check` passed. Tests and browser review were not run.
- Remaining: focused behavioral regression testing of student/grade transactions, audit, authorization, imports, avatar cleanup, and derived-data updates. Mapper implementations use JDBC; adopting MyBatis-Plus implementations is separate work.

## Frontend Replacement (2026-11-25)

- Replaced the authenticated legacy dashboard route with the lazy-loaded role workspace; login, bearer-token lifecycle, and backend authorization remain the existing contracts. The isolated preview entry was removed.
- LeiBox was searched for Vue navigation candidates; no candidate fit the dense data workflows, so Element Plus remains in use. Sources and selection rationale are recorded in `docs/COMPONENT_SOURCES.md`.
- Verification recorded for the replacement: `npm run build` passed with 286.76 kB entry JS, 289.44 kB workspace JS, and 381.23 kB CSS; `git diff --check` passed. ego-browser opened the login page at 1440x900 and confirmed the heading, fields, and submit action. Screenshot: `docs/evidence/new-workspace/replacement-login-1440x900.png`.
- Limitation: no authenticated isolated API session was available for this frontend pass. Populated role workspaces, file/profile operations, all-role authorization, and full keyboard workflows were not revalidated here. Mobile-specific layout is not claimed.
- Next: exercise authenticated real-API workspaces with isolated accounts; review populated tables, profile actions, role workflows, and the broader QA-22 viewport/keyboard requirements.

## Accepted Stages and Open Scope

- Stage 3 grade and consistency work is complete for its defined scope. User/Excel import subcases were deferred to later file work; see `docs/STAGE-3-REMAINING-HANDOFF.md`.
- Stage 4 account/grade files, profile/password/contact, avatar lifecycle, security failure paths, audit redaction, and desktop workflows were accepted for the clarified desktop-only scope. Its final isolated verification and browser evidence are documented in `docs/STAGE-4-HANDOFF.md`, `docs/TESTING.md`, and `docs/evidence/stage4/README.md`.
- The broader product is partial. CAPTCHA lifecycle, complete four-role workflows, broader remaining AUTH/ADM/PRO/SYS/AOP/QA requirements, and page-specific QA-22 states at 1440x900, 1280x800, and 768x1024 remain open. Mobile viewport review is excluded by the 2026-11-28 clarification. The current continuation plan is `docs/NEXT-STAGE-HANDOFF.md`.
- Production deployment remains out of scope.

## Current Verification and Next Steps

- Latest backend verification: `mvn -DskipTests test-compile` passed after package relocation (83 main and 20 test sources). No tests were executed in this session.
- Latest source checks: `git diff --check` passed; old package references are absent from main/test Java sources.
- AOCI maintenance after package relocation completed with an aligned terminal proof and no findings.
- Next: use [DEVELOPMENT-HANDOFF.md](DEVELOPMENT-HANDOFF.md) as the new-session entry point and run focused behavior tests against isolated MySQL/Redis fixtures.

## Login Redesign and Legacy Frontend Cleanup (2026-11-26)

- Redesigned the unauthenticated page to use the authenticated workspace's light green-gray canvas, white surface, deep green identity, blue primary action, 12px controls, and 16px outer radius. Removed promotional copy and small-print notes; labels, password visibility, submit loading, and error state provide the needed interaction and feedback.
- Renamed `NewWorkspace.vue` to `RoleWorkspace.vue`, `new-workspace.css` to `role-workspace.css`, and `style.css` to `login.css`; updated lazy import and stylesheet references. Removed unreferenced legacy `DashboardView.vue` and `stage4.css`.
- LeiBox search returned `otp-verification`; not integrated because its verification requires a real challenge API, which the current backend does not provide. CAPTCHA remains open under AUTH-02; no front-end-only verification was added.
- Verification performed: `npm run build` passed after the rename (entry JS 287.28 kB, workspace chunk 289.45 kB, CSS 378.52 kB); `git diff --check` passed before the final visual-only refinement. ego-browser 2.2.1 confirmed the login title, labeled identifier/password fields, and submit control. Desktop screenshot: `docs/evidence/new-workspace/login-redesign-1440x900.png`. No credentials were entered; authentication and CAPTCHA flows were not tested.
- Remaining: rerun build and diff checks after final CSS refinement, update AOCI after final stable source state, and implement CAPTCHA only with the corresponding API contract. Existing four-role real-API verification limits remain as previously recorded.
- Next: run the final frontend build and legacy-reference check, then continue the CAPTCHA contract/design work when authorized by the requirements phase.
