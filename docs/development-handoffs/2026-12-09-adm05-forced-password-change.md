# ADM-05 Student Account Generation and Forced Password Change Handoff

Date: 2026-12-09 (Asia/Shanghai). Phase status: implementation and local verification complete; overall `stu_system` goal remains active. This is not a production deployment handoff.

## Requirements and decisions

- Source: `docs/开发文档.md` §3.3, §7.1, §8.1–8.2 and `AGENTS.md` security/atomicity rules.
- `POST /api/v1/admin/student-accounts` is ADMIN-only and requires exactly one selector: `studentIds` or `allUnbound:true`, plus a separate `temporaryPassword`.
- Student number supplies the new account business number and username; the student profile's stable ID remains the relationship key. Student numbers over the username limit fail as a batch preflight error. A selected bound profile is skipped and a retry never changes its credentials.
- Profile candidates are locked in stable ID order. Preflight errors create no accounts. An unexpected account insert/bind failure rolls back the whole batch. Successful new rows link both profile/account sides and set `must_change_password=true`.
- Batch audit is recorded once at the outer transaction result. No per-account REQUIRES_NEW success audit is written from inside the batch transaction, avoiding success entries for rows rolled back with the batch.
- V12 adds the flag with default false, preserving existing accounts. Each protected Bearer request checks the flag from MySQL. Only GET `/me`, GET `/me/profile`, PUT `/me/password`, and POST `/auth/logout` remain available before the change. State lookup failure is fail-closed. Self password change clears the flag and increments `auth_version` in the same transaction. XLSX temporary-password import, admin password reset, and local admin recovery also force the first change; direct admin account creation with an administrator-selected password does not.
- LeiBox search found no matching first-login password form. Feedback candidates `ai-generating`, `transfer-glow`, and `dot-status` describe simulated loading/transfer/emoji states and were not adopted. Record: `docs/COMPONENT_SOURCES.md`.

## Implementation pointers

- Migration: `src/main/resources/db/migration/V12__forced_password_change.sql`.
- Global access guard and state read: `src/main/java/edu/stusystem/filter/BearerTokenFilter.java`, `service/common/identity/IdentityService.java`, `mapper/identity/JdbcIdentityRepository.java`.
- Batch service/controller: `service/admin/StudentAccountBatchService.java`, `controller/TeachingAdminController.java`; ordered lock queries: `mapper/student/JdbcStudentProfileRepository.java`.
- Temporary account issuance and import: `service/admin/DomainCreateService.java`, `service/admin/AccountImportService.java`.
- Frontend: `frontend/src/ForcedPasswordChange.vue`, `frontend/src/App.vue`, `frontend/src/RoleWorkspace.vue`.
- Contract/evidence: `docs/API.md`, `docs/开发文档.md`, `docs/REQUIREMENTS.md`, `docs/TESTING.md`, `docs/TASKS.md`, `docs/evidence/stage5/role-state/README.md`.

## Verification performed

- Isolated MySQL 9.6/Redis 5.0 suites: after the final audit-boundary correction, `Stage4AccountLifecycleMySqlTest` 11/11, `Stage4AccountSecurityMySqlTest` 44/44, and `AuthCaptchaLoginMySqlTest` 3/3; combined 58/58 on disposable schema `stu_stage4_test_forcebatchaudit20261209`. An additional lifecycle rerun with audit and duplicate/missing-ID assertions passed 11/11. Schemas were dropped and dedicated listeners stopped; shared 3306/6379 were not used for test writes.
- Frontend `node --test test/*.test.js`: 25/25. `npm run build`: passed; existing AssistantChart 541.09 kB warning remains. `git diff --check`: passed with Markdown CRLF normalization warnings.
- ego-browser 2.2.1 synthetic loopback review covered forced password change/re-login and selected/all-unbound batch dialogs/results. Initial focus defect was fixed; 12 Tab presses stayed in the dialog, Escape returned focus to the trigger with a visible 2px outline. Screenshots are linked in the role-state README. This is not real API/database browser integration.

## Remaining overall work

- Account pagination, catalog maintenance, and student profile maintenance pages still need ego-browser review and applicable isolated real-API browser integration.
- The broader SYS-01 endpoint-role matrix and QA-22 page/state/keyboard coverage remain open. Window-size differences are not blocking per user instruction.
- Continue auditing remaining ADM/PRO/AOP/API requirements against `docs/TASKS.md`; do not mark the overall goal complete until every requirement has direct evidence.

## Next steps

1. Run ego-browser on account pagination and teaching catalog maintenance; capture relevant loading/error/retry and keyboard paths.
2. Start an isolated real backend for student profile maintenance and verify edits/transfers/binding/reference-protected deletion through the browser.
3. Continue SYS-01 and QA-22 route/page matrix, update `docs/TASKS.md` after each session, and remain within local development/verification scope.
