# Student System Product Closure Plan

> **For agentic workers:** Execute inline task by task with review checkpoints. Track each checkbox in `docs/TASKS.md`; never infer completion from prior grouped claims.

**Goal:** Close all open requirements in the student grade system specification with implementation and evidence, while keeping all work local and excluding production deployment.

**Architecture:** Preserve the existing Spring Boot 4 domain/service/mapper boundaries and Vue role workspace. Reconcile requirements against source and current evidence, then close one role/resource or feature slice at a time through implementation, isolated backend verification, and actual browser review. Maintain server-side authorization as the source of truth and retain existing transaction, revocation, rate-limit, and derived-data invariants.

**Tech Stack:** Java 23, Maven, Spring Boot 4, Spring Security, AOP, MyBatis-Plus, MySQL, Redis, Vue 3, JavaScript, Element Plus, Axios, ECharts, POI, COS, OpenAPI.

**Spec:** `AGENTS.md`, `docs/开发文档.md` sections 4–12, `docs/REQUIREMENTS.md`, `docs/NEXT-STAGE-HANDOFF.md`, `docs/TESTING.md`, `docs/API.md`, `docs/AI-CONTRACT.md`, and `docs/AI-QUERY-ASSISTANT-DESIGN.md`.

## Global Constraints

- Use the workspace Java 23 and Maven; do not change the declared stack without an evidence-backed ADR.
- Teachers are limited to assigned class/course intersections, counselors to assigned classes, and students to themselves on every data-bearing server path.
- Keep writes and derived data transactionally consistent; preserve stable IDs, credit snapshots, uniqueness, reference protection, conflict detection, and atomic grade batches.
- Keep revocation, password-change invalidation, rate limits, and fail-closed behavior active; never expose credentials or secrets.
- For each development session update `docs/TASKS.md`; synchronize contracts and requirements when behavior changes.
- Use LeiBox only for a demonstrated UI need and record source/limits; inspect actual pages with ego-browser and retain evidence.
- Do not perform production deployment work.

---

## Phase 1: Requirement and Evidence Ledger

**Files:** `docs/REQUIREMENTS.md`, `docs/TASKS.md`, `docs/REMAINING-WORK.md`, `docs/NEXT-STAGE-HANDOFF.md`, `docs/TESTING.md`.

- [ ] Compare each AUTH, ADM, PRO, SYS, AOP, QA, data-scope, and AI task row with its source implementation and dated test/browser evidence.
- [ ] Record a per-ID state of complete, partial, open, or blocked; include the exact evidence path/command and uncovered boundary.
- [ ] Resolve stale contradictions across handoff documents without changing the specification baseline.

## Phase 2: Authentication, Identity, and Account Administration

**Primary files:** `src/main/java/edu/stusystem/controller/AuthController.java`, identity services and filters under `service/common/identity`, account/admin services and controllers, `frontend/src/App.vue`, account/profile views, and related API/security tests.

- [ ] Reconcile AUTH-01..06 and QA-01..03, QA-17..18, QA-20, QA-23 against CAPTCHA, bearer lifecycle, revocation, account changes, lockout, Redis outage, and restart evidence.
- [ ] Close any uncovered server behavior with focused unit or isolated MySQL/Redis integration coverage using the documented schema guards.
- [ ] Complete the remaining browser login/session-expiry lifecycle evidence where the automation can interact without recording CAPTCHA answers, credentials, or bearer tokens.
- [ ] Reconcile ADM account, grant, import, export, audit, and last-admin protection requirements with the existing isolated test suites; fix only demonstrated gaps.

## Phase 3: Role and Data-Scope Matrix

**Primary files:** role controllers, `service/{admin,teacher,counselor,student}`, shared grade/scope services, JDBC mappers, `frontend/src/RoleWorkspace.vue`, `docs/API.md`, and scoped MySQL tests.

- [ ] Build the endpoint × role × resource matrix from specification sections 8 and 10.
- [ ] For each ADMIN, TEACHER, COUNSELOR, and STUDENT path, verify list/detail/options/statistics/ranking/export/import/write behavior, including supplied out-of-scope IDs and empty grants.
- [ ] Add or correct focused integration assertions for any matrix cell lacking direct evidence; run only against schema names accepted by each fixture guard and a disposable Redis process.
- [ ] Verify pagination totals, filters, and exports describe the same server-authorized set.
- [ ] Synchronize `docs/API.md`, `docs/REQUIREMENTS.md`, and the test evidence ledger with observed behavior.

## Phase 4: Grade, Administration, Profile, and Cross-Cutting Rules

**Primary files:** grade/student write services, AOP aspects, repositories/mappers, workbook/avatar services, migrations, and their existing Stage 3/4 test suites.

- [ ] Reconcile ADM-01..15, PRO-01..07, SYS-01..02, AOP-01..04, and QA-07..21/QA-23 against current source and isolated evidence.
- [ ] Verify documented GPA thresholds, decimal validation, weights, empty/zero-credit behavior, rankings, class headcounts, updates across old/new ownership, concurrent changes, and rollback paths.
- [ ] Verify workbook limits/atomicity/text cell safety and avatar bounds/owner isolation/cleanup recovery.
- [ ] Close each uncovered behavior with targeted tests before updating its requirement status.

## Phase 5: AI Assistant Requirements and Acceptance

**Primary files:** `service/common/ai`, `frontend/src/AssistantView.vue`, `frontend/src/AssistantChart.vue`, `docs/AI-CONTRACT.md`, `docs/AI-QUERY-ASSISTANT-DESIGN.md`, and AI tests.

- [ ] Reconcile AI-CORE, AI-SCOPE, AI-PERM, AI-CHAT, AI-SUM, AI-CHART, AI-WRITE, AI-QA-01, and AI-QA-02 individually against current code and evidence.
- [ ] Keep any write operation closed until draft integrity, password confirmation, one-time execution, scope revalidation, conflict handling, audit redaction, and rollback evidence pass.
- [ ] Complete only the authorized assistant features that are included in the repository's accepted AI contract; use local stubs for deterministic boundary tests and opt-in real model calls only with locally available secrets.
- [ ] Review chart/session/loading/empty/error/expired/revoked behavior and ensure no private response data is persisted or logged.

## Phase 6: Frontend and QA-22

**Primary files:** `frontend/src/RoleWorkspace.vue`, `frontend/src/AssistantView.vue`, focused frontend tests, `docs/COMPONENT_SOURCES.md`, and `docs/evidence/`.

- [ ] Search LeiBox for Vue components only when a demonstrated workflow has a concrete component need; document source, license, dependencies, and the reason for use or rejection.
- [ ] Review each real role workflow at 1440×900, 1280×800, and 768×1024, covering populated, empty, loading, failure, validation, permission-denied, and expired-session states as applicable.
- [ ] Exercise Tab/Enter/Escape, visible focus, dialog focus/close behavior, table containment, long names, and page/document overflow.
- [ ] Fix every reproduced in-scope issue, rerun the specific review, and retain redacted screenshots plus a concise result index. Mobile viewports remain excluded by the recorded scope clarification.

## Phase 7: Final Closure

- [x] Run the focused isolated test suites required by the completed matrix, then the full Maven suite, frontend build, and OpenAPI smoke against local resources only. (2026-12-06 refresh: Stage 3 22, Stage 4+CAPTCHA 29, AI 30; full Maven 240/0 failures/84 guarded skips; frontend 11/11 and build; OpenAPI 3.1.0/56 paths. Product matrix itself remains open.)
- [ ] Confirm no test writes touched shared `stu_system` or shared Redis; list any environment guard that prevented a required acceptance.
- [ ] Update `docs/REQUIREMENTS.md`, `docs/TASKS.md`, `docs/REMAINING-WORK.md`, `docs/NEXT-STAGE-HANDOFF.md`, API/design/data/testing docs, and evidence indexes to reflect exact final results.
- [ ] Mark the goal complete only when every in-scope requirement is either evidenced complete or explicitly resolved by the user as out of scope; production deployment is never part of this plan.
