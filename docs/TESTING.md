# Testing and Acceptance

The source specification's QA-01 through QA-24 in section 11.2 are the acceptance baseline. Prioritize real MySQL/Redis behavior, Spring proxy and transaction behavior, and API authorization; mocks alone cannot establish these guarantees.

Record each executed command, environment prerequisites, result, and uncovered behavior in `docs/TASKS.md` or a dated evidence document. The isolated integration suite requires `MYSQL_TEST_URL`, `MYSQL_TEST_USERNAME`, and `MYSQL_TEST_PASSWORD`, and must target only a database whose name begins with `stu_stage3_test`. Never point its destructive fixture setup at `stu_system`.

## Unified Regression Plan (2026-11-28)

This plan covers the service package reorganization (`admin`, `teacher`, `counselor`, `student`, and `common`) and the new `CounselorService` controller dispatch. It was executed on 2026-11-28; command results, fixture isolation, browser review, and remaining gaps are recorded in `docs/TASKS.md`.

## CAPTCHA Focused Verification

`AuthCaptchaLoginMySqlTest` is a dedicated Stage 4 schema integration fixture for real login-controller authentication, CAPTCHA-before-password behavior, and preservation of account-scoped password throttling. It is guarded by `MYSQL_TEST_URL` matching `stu_stage4_test*`, uses the configured isolated Redis host/port, inserts and removes a unique synthetic account, and deletes only challenge and login throttle keys it creates. Its deterministic CAPTCHA answer exists only in a test `@Primary` bean; production answer generation remains random. On 2026-11-28, the focused command `mvn '-Dtest=AuthCaptchaLoginMySqlTest' test` passed 2/2 against disposable schema `stu_stage4_test_captcha_20261128` and Redis `127.0.0.1:16379`; the schema was removed afterward. The run covered successful login, incorrect CAPTCHA not consuming password-failure quota, five incorrect passwords locking the account, and correct-password rejection while locked. No shared `stu_system` schema or Redis 6379 was used.

`CaptchaServiceRedisTest` requires a disposable Redis endpoint and defaults to port `16379`; it rejects configuration of the shared `6379` port. Run it with `REDIS_TEST_HOST=127.0.0.1` and `REDIS_TEST_PORT=16379`. It verifies stored salted digests, PNG output, 120-second expiry metadata, correct one-time use, wrong-answer consumption, replay, concurrent single consumption, the 10-per-60-second issuance cap, and Redis fail-closed behavior. `CaptchaServiceContextTest` verifies Spring constructor injection; `AuthControllerCaptchaTest` verifies the public issue response, invalid CAPTCHA short-circuit, and valid CAPTCHA delegation order. It does not replace successful authentication against a disposable account.

Browser/API evidence and the remaining successful-login integration gap are recorded in `docs/evidence/captcha/README.md` and `docs/TASKS.md`. Browser screenshots redact the challenge image so the answer is not retained.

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
