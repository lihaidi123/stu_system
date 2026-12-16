# Next Stage Handoff: Authentication and Full Product Acceptance

Updated: 2026-12-06

## Purpose

Continue from accepted Stage 4 toward the full requirements in `docs/开发文档.md`. Stage 4 is complete for its clarified desktop-only scope. CAPTCHA lifecycle and isolated successful login/lockout are implemented and verified. JWT expiry follows the seven-day configurable specification. V10 enforces normalized username/business-number uniqueness across API, direct SQL, and concurrent writes; a legacy collision makes migration fail closed until records are resolved. Latest isolated suites passed Stage 4/CAPTCHA 40/40, Stage 3 22/22, AI 30/30, migration recovery 1/1, and the latest focused Stage 4 account suite 38/38; latest full non-database Maven passed 260 tests, 0 failures/errors, 96 guarded/opt-in skips. The product as a whole is not complete: full role/resource workflows, remaining administration requirements, AI write failure/replay matrix, and QA-22 page/state/keyboard review remain open. Window-size variation is not a blocking requirement per the 2026-12-06 user clarification. Exact scopes and cleanup are in `docs/TESTING.md` and the current entries at the top of `docs/TASKS.md`.

This document is a continuation handoff and stage proposal. It does not change the requirements baseline or claim the open IDs are complete.

## Verified Baseline

- Stage 3 grade consistency is complete for its defined scope; QA-15 user/account import subcases were deferred to file work and now have Stage 4 account import coverage.
- Stage 4 account and grade workbooks, profile/contact/username/password, avatar lifecycle, server scope, failure audit/redaction, Redis outage fail-closed behavior, and revoked-token rejection after a full OS-process restart passed isolated acceptance on 2026-11-23.
- Final Stage 4 suite: 92 total tests, 0 failures, 0 errors, 22 skipped. All 24 Stage 4 MySQL tests ran; 21 Stage 3 MySQL tests skipped because their separate schema was not configured. The opt-in Redis service-disconnect test ran separately and passed.
- Real-API ADMIN browser flows and screenshots at 1440x900 and 1280x800 are recorded in `docs/evidence/stage4/README.md` and `docs/evidence/stage4/ego/`.
- Java package and Vue production build passed. The authenticated workbench is lazy-loaded; final emitted chunks were 284.21 kB login JS, 264.34 kB workbench JS, and 371.47 kB CSS, with no Vite chunk warning.
- The disposable Stage 4 schema and temporary API/Redis/Vite processes were removed. Shared MySQL, shared Redis, and `stu_system` were not used for destructive tests.

## Open Requirement Groups

| Priority | Requirements | Current gap |
|---|---|---|
| 1 | AUTH-02, QA-02 | AUTH-02 challenge issuance, 120-second lifetime, atomic one-time consumption, bounded issuance, Redis failure closure, login UI refresh, isolated successful-login/password-lockout integration, and user-assisted successful browser login are evidenced. Broader QA-02 lifecycle acceptance remains open. |
| 2 | AUTH-01..06, QA-01..06, QA-12, QA-24 | Complete authenticated workflows and data-scope parity for ADMIN, TEACHER, COUNSELOR, and STUDENT. Existing UI menus cover some role routes, but counselor grade/detail workflows and broader role-specific states require a route-by-route audit. Server authorization remains authoritative. |
| 3 | ADM-01..15, PRO-01..07, SYS-01..02, AOP-01..04, QA-15..21, QA-23..24 | The matrix still groups unfinished administration, identity, error-state, audit, and data-scope requirements. Resolve each ID against current source and executable evidence before changing its status. |
| 4 | QA-22 | Historical evidence includes the viewport dimensions recorded in each review. Continue page/state and keyboard checks for loading, empty, failure, permission-denied, and expired-session behavior. Per the 2026-12-06 user clarification, window-size variation is not a blocking requirement. |

## Proposed Work Stages

### Stage 5A: One-Time CAPTCHA and Login Lifecycle

AUTH-02 challenge lifecycle, login-page integration, isolated synthetic-account successful-login/password-lockout integration, and user-assisted successful browser login at the actual 1681×800 viewport are evidenced; see `docs/TASKS.md` and `docs/TESTING.md`. Stage 5A's defined implementation and integration checks are complete. Broader QA-02 lifecycle checks and the QA-22 viewport matrix remain open.

Inspect and update, as needed:

- Backend: `src/main/java/edu/stusystem/controller/AuthController.java`, `src/main/java/edu/stusystem/service/common/identity/IdentityService.java`, `src/main/java/edu/stusystem/service/common/identity/AtomicRateLimitService.java`, `src/main/java/edu/stusystem/service/common/identity/CaptchaService.java`, `src/main/java/edu/stusystem/config/SecurityConfig.java`.
- Frontend: `frontend/src/App.vue` and the authenticated entry flow in `frontend/src/RoleWorkspace.vue` only where the login contract requires it.
- Contracts and tests: `docs/API.md`, `docs/DATA_MODEL.md` if persistence changes, `docs/REQUIREMENTS.md`, `docs/TESTING.md`, focused unit/Redis/MySQL tests.

Required behavior:

- Issue a random challenge ID and image through the documented public endpoint; keep the expected answer server-side as a digest, not in the client response, source, browser storage, or logs.
- Enforce the documented 120-second default lifetime and atomically consume a challenge on verification. A challenge must not be reusable after a correct or incorrect attempt.
- Validate the challenge as part of login before password authentication. Return stable errors for missing, wrong, expired, and reused challenges without revealing account existence or credentials.
- Bound challenge issuance and preserve the existing login rate limit. Redis failure must fail closed with a stable service-unavailable response; it must never disable throttling or restore revoked credentials.
- Do not add a durable schema migration for ephemeral challenge state unless the implementation evidence requires one; Redis is the documented short-lived state store.

Acceptance evidence:

- Verify correct, wrong, missing, expired, reused, and concurrent same-challenge submissions.
- Verify login lockout remains account/alias scoped and CAPTCHA failures cannot bypass or reset the login limit.
- Verify Redis outage fails closed and no answer, password, token, or challenge secret appears in logs/responses.
- Exercise the login page against an isolated API with a synthetic account and record browser evidence. Never store the secret answer in an automation fixture or tracked file.

### Stage 5B: Four-Role Workflow and Requirement Parity

Build from the route-by-role matrix in sections 8 and 10 of `docs/开发文档.md`, not from visible navigation alone.

- ADMIN: organization, terms, students, accounts/grants, grades, statistics, and audit workflows required by ADM-01..15.
- TEACHER: only assigned class/course intersections for options, student records, grade details, create/update/delete, imports, exports, and summaries.
- COUNSELOR: assigned-class records, read-only grade/detail and class summary workflows; no grade mutation or cross-class discovery.
- STUDENT: own profile/grades/summaries only; never trust a client-supplied student ID.
- For every workflow, cover loading, empty, error, retry, permission-denied, validation, and expired-login states with accessible controls.
- Add or complete isolated MockMvc/MySQL tests for each role and each resource class before declaring a UI route accepted. The client must not implement scope as the security boundary.

### Stage 5C: QA-22 and Final Requirement Closure

- Review actual local pages for the four roles using ego-browser; record the dimensions actually available, without treating window-size variation as a blocker.
- Exercise keyboard Tab/Enter/Escape, modal focus, table overflow, long names, empty/loading/failure/permission/expired states, and visible focus on the reviewed pages.
- Search LeiBox for only the components relevant to a demonstrated workflow need and update `docs/COMPONENT_SOURCES.md` with source/license/dependency findings; do not add a component for catalog coverage alone.
- Update `docs/REQUIREMENTS.md` ID by ID from executed test and browser evidence; do not mark grouped rows complete because one role or viewport passed.
- Run the final Maven suite, frontend build, OpenAPI smoke, isolated database integration, and the applicable browser pass. Mobile viewport review is excluded from current acceptance.

## Execution Boundaries

- Use only Java 23/Maven and the existing Spring Boot 4/Vue 3 stack unless an evidence-backed compatibility ADR approves a change.
- Keep destructive MySQL tests on their dedicated `stu_stage3_test*` or `stu_stage4_test*` schemas. Use a separately isolated Redis process/port for service outage tests. Do not stop shared services.
- Keep credentials in session-only environment variables; do not record passwords, tokens, or challenge answers in files, screenshots, test output, or handoff logs.
- Preserve the server-side teacher class/course intersection, counselor class scope, student self scope, transaction boundaries, durable revocation, and rate limits.
- Production deployment and production server setup remain out of scope.

## Start Here

1. Re-read `AGENTS.md`, `docs/TASKS.md`, this handoff, and the relevant specification sections.
2. Continue Stage 5B with a route-by-route role/data-scope audit and focused isolated API acceptance. A fresh 2026-12-02 run of `ScopedQueryMySqlTest` passed all 24 cases on disposable MySQL/Redis; remaining role workflows and UI states are still open.
3. Update the task log and requirement matrix with executed evidence.
