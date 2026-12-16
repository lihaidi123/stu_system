# Remaining Work Summary

Updated: 2026-12-10

This document summarizes open product work after Stage 4 acceptance. Recent updates add ADM-01/10 account route role denials, ADM-04 account-file role matrix, ADM-09 student maintenance UI, ADM-15 semester trends, AI confirmation expiry/tamper/concurrency/password-failure lock, AUTH-03 lock TTL verification, and QA-22 page-state slices. Product-wide route/state closure remains open; exact evidence and limits are in `TASKS.md` and `TESTING.md`.

## Local acceptance handoff (2026-12-10)

Core local baseline is ready for later feature development: Stage 3/4 isolated security/scope slices and the non-database Maven/frontend suites have recorded passing results, and current synthetic QA-22 evidence includes all four roles across representative pages. The full endpoint×role and page×state×keyboard matrices are not claimed complete; they remain acceptance follow-up items. No production deployment is part of this handoff.

## Stage 4: Accepted

Stage 4 acceptance is complete for the clarified desktop-only scope. It covers account/grade workbook workflows, profile/password/contact, avatar lifecycle, security failure paths, audit redaction, and the desktop workbench.

- [x] Complete `Stage4AccountSecurityMySqlTest` and validate V1-V5 on disposable schema `stu_stage4_test_20261123codex`.
- [x] Verify a real Redis process outage on temporary Redis port 16379 and application-process restart after token revocation.
- [x] Exercise authenticated account and grade imports/exports, profile/username/contact, avatar, password verification/change and new-login flow against the real local API.
- [x] Verify Stage 4 audit success/failure metadata and password/token redaction.
- [x] Reconcile test, build and browser evidence in the task, testing, requirements, handoff and evidence records.

### Final Acceptance Evidence (2026-11-23)

- Final `mvn -q test`: 92 tests, 0 failures/errors, 22 skipped. All 24 Stage 4 MySQL tests passed; 21 Stage 3 cases skipped their separate schema guard. The opt-in Redis process-disconnect acceptance passed separately.
- Flyway validated/applied V1-V5 to the disposable Stage 4 schema. Temporary schema, Redis, API and UI processes were removed; shared services and `stu_system` were left untouched.
- `mvn -q -DskipTests package` and final `npm run build` passed. Login JS is 284.21 kB, workbench JS 264.34 kB, CSS 371.47 kB; no Vite chunk warning.
- Real-API ego-browser evidence is in `docs/evidence/stage4/ego/final-real-api-*.png` at 1440x900 and 1280x800. Account and grade imports each created one synthetic record; template/filtered exports downloaded successfully and were deleted after verification.
- Profile username/contact, avatar upload/removal, current-password verification/change, fresh login, password/token redaction, Redis outage failure-closed behavior, and revoked-token rejection after a complete app process restart passed.
- Fixed the duplicate `/api/v1` avatar URL composition and verified image load/removal without an error banner.
- Removed the repeated generic permission subtitle outside Overview, added accessible names to profile/password inputs, and verified Tab focus is visible. Final screenshots are `final-copy-real-api-accounts-1440x900.png` and `final-copy-real-api-profile-1280x800.png`.

## Remaining Product Scope

The user's request to complete all remaining work authorizes the broader product scope. Stage 4 closure does not complete these requirements:

- [x] Implement the one-time CAPTCHA lifecycle with expiry, reuse rejection, atomic consumption, bounded issuance, Redis failure closure, and the login-page challenge refresh flow.
- [x] Complete isolated successful-login and password-failure lockout integration for valid/invalid CAPTCHA ordering. `AuthCaptchaLoginMySqlTest` passed against a disposable Stage 4 schema and Redis endpoint; successful CAPTCHA login, CAPTCHA failure preserving password counters, five-password lockout, and rejection while locked were exercised. User-assisted successful CAPTCHA login was also verified in ego-browser at 1681×800 on 2026-12-03; broader identity lifecycle and QA-22 page/state/keyboard review remain open. Window-size variation is not a blocking requirement per the 2026-12-06 clarification.
- [x] ADM-01 account directory pagination/filtering runs in SQL, returns the standard page envelope and safe `student_id`; isolated HTTP assertions cover pages, filters, and invalid page size.
- [x] ADM-05 student account generation and forced first password change: explicit IDs/all-unbound, deduplication, skip, preflight all-or-none, unexpected write rollback, audit, login flag, strict route gate, and password-change clear are implemented and verified in Stage 4 suites (58/58 combined, plus 11/11 final lifecycle rerun).
- [x] ADM-06..08/11 teaching catalog detail/update/delete API is verified by isolated authenticated HTTP/DB tests (6/6), including pagination and reference protection. Synthetic and real-API ego-browser reviewed catalog data/filtering, detail keyboard flow, and delete cancellation. Real API reads are covered; broader page states remain open.
- [ ] ADM-09 student profile edit/transfer/bind/unbind/delete endpoints passed isolated HTTP/DB maintenance tests (latest 4/4), including non-admin batch-create refusal/no-write. Real-API ego-browser verified profile field edits, transfer/headcount changes, bind/replace/unbind with authVersion invalidation, batch creation, and bound-profile deletion refusal. Other ADM-09 error and concurrency states remain open.
- [ ] Complete ADMIN, TEACHER, COUNSELOR, and STUDENT workflows against the documented route and data-scope matrix. A real API browser fixture verified one teacher class/course intersection, one counselor assigned-class scope, and one student self-only dataset; the full endpoint/resource/role matrix and additional scenarios remain open.
- [ ] SYS-01 gained isolated analytics cases for teacher out-of-class empty aggregation, counselor assigned-class aggregation, and existing student classId self-scope behavior. Full endpoint×role/error matrix remains open.
- [ ] SYS-01 now has an additional isolated HTTP denial slice for teaching catalog list/detail/create/update/delete across all non-admin roles (7/7 full catalog test class); remaining endpoint families and positive scope combinations still require matrix coverage.
- [ ] SYS-01 `/api/v1/me/grade-summary` now explicitly rejects ADMIN/TEACHER/COUNSELOR with 403 `ROLE_REQUIRED`; the prior 400 `STUDENT_REQUIRED` mismatch was reproduced first and the full Stage 3 HTTP/DB class passed 27/27. Remaining route × role × parameter/error cells are still open.
- [ ] SYS-01 ADMIN student detail with term/course filters and complete `/scope/options` positive access now have HTTP/DB assertions in `GradeConsistencyMySqlTest` (27/27); full route × role × parameter/error parity remains open.
- [ ] ADM-01/10 account list/detail/create/PATCH/delete/role/status/password/grant routes have all-non-admin denial and no-side-effect assertions; final combined Stage4 lifecycle/security run passed 55/55. Other admin resource routes and full SYS-01 combinations remain open.
- [x] ADM-04 account workbook HTTP matrix: three non-admin roles are denied template/export/import with zero side effects; ADMIN HTTP import and duplicate retry preserve the original password hash. `Stage4AccountSecurityMySqlTest` passed 42/42 on disposable MySQL/Redis on 2026-12-10. Broader ADM-04 import edge cases and full SYS-01 route matrix remain open.
- [ ] ADM-15 semester trend view renders server-provided rows; focused frontend check, synthetic browser review, and ADMIN/TEACHER/COUNSELOR/STUDENT analytics HTTP/DB scope and term-metric assertions are verified (Stage3 class 27/27). Synthetic ego-browser now checks all four roles' populated/empty/delayed/503/retry states and keyboard recovery; real API/browser visual coverage and AI summary/filter race states remain open.
- [ ] Complete QA-22 page/state/keyboard review; retain per-role evidence and fix demonstrated findings. All four roles have synthetic login/profile 401 recovery evidence; COUNSELOR profile has delayed/failure/retry/contact rejection/password lock; ADMIN profile has loaded/503/retry; ADMIN teaching catalog list/detail and four add forms now cover loading/failure/retry/required validation/Escape focus restoration; grade lists have synthetic loading/failure slices; ADMIN/TEACHER grade forms have required-fields rejection and TEACHER populated-field conflict preservation; dashboard trends cover all four roles. Teacher grade-list visual review fixed score/GPA clipping beside fixed actions. Other page/state paths remain open. Record actual browser dimensions, but per the 2026-12-06 user clarification, window-size variation is not a blocker.
- [ ] QA-22 login slice: unavailable/loaded CAPTCHA and 401 recovery have browser evidence; synthetic invalid credentials now verify generic rejection, password/answer clearing, identifier retention, challenge refresh, and successful submission into all four role workspaces. Tab order is verified with a blurred CAPTCHA screenshot. Real API CAPTCHA/password/rate-limit combinations and all other open page/state/role paths remain open.
- [x] QA-22 loading-state regression: account reload clears stale rows/count and overview exposes a polite loading announcement; frontend suite 30/30 and build passed. ego-browser synthetic ADMIN verified account rows/count clear during delayed refresh and overview announcement appears/disappears as requests settle.
- [ ] Review remaining `AUTH`, `ADM`, `PRO`, `SYS`, `AOP`, `QA`, and data-scope requirements individually; update `REQUIREMENTS.md` only with concrete executed evidence.
- [ ] AOP-04 audit persistence failure degradation now has focused proxy evidence (`AuditPersistenceFailureTest` 2/2, 2026-12-10); other AI write types and remaining denial/edge branches still need review.
- [x] Maintain a staged roadmap and reviewed workstream/design record before implementation; see `docs/superpowers/plans/2026-12-06-product-closure.md`, `docs/NEXT-STAGE-HANDOFF.md`, and the accepted feature designs. The roadmap remains a tracking artifact, not proof that the open implementation work is complete.

## Local Setup and Operational Follow-up

- [x] Keep destructive MySQL integration runs isolated to their required `stu_stage3_test`, `stu_stage4_test`, or `stu_ai_test_*` schema prefixes; 2026-12-09 runs used disposable schemas and removed them afterward. Credentials/services remain process-local and are not written into tracked files.
- [ ] Preserve the local-only administrator recovery boundary and verify any future recovery changes with their own tests; the 2026-11-23 recovery command was packaged and exercised, but no automated tests were added for it in that update.
- [ ] Treat local servers and credentials as developer environment state. Production deployment and production server work are explicitly out of scope.

## Next Sequence

1. Continue SYS-01 endpoint×role coverage across remaining ADM, grade, profile, and export routes; catalog, account lifecycle and account privilege/file slices have recent Stage3/4 evidence.
2. Continue QA-22 page×state×keyboard coverage using `docs/evidence/stage5/role-state/QA22-STATE-MATRIX.md`; synthetic four-role login/dashboard and selected grade/profile flows are now covered, while real authentication boundary cases, remaining write forms, expiry, AI and recovery UI states remain open.
3. Expand AI security evidence beyond tested grade-create: draft expiry/digest/token mutation, same-token same/different-requestId concurrency, five-minute lock expiry, management profile/account/grant/role races, email/phone conflict and parallel claims, bound-profile protection, cross-role/owner denial, chart scope/fact-change/class-limit behavior, real Redis/MySQL outage fail-closed and in-flight database password-change worker interruption now have isolated evidence. Remaining: ChatClient/SSE end-to-end against in-flight database credential change, more management target/reference rejection cells, real model tool choice and live authenticated account UI/API/browser acceptance.
4. Keep production deployment out of scope.

## Blockers and Boundaries

- No Stage 4 environment blocker remains. Its temporary schema and services were removed after verification.
- Broader product requirements remain unimplemented or unverified; their scope is recorded above. Do not mark them complete based on Stage 4 evidence.
- No production deployment work is included.
