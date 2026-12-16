# ADMIN Account Detail, Profile Update, and Logical Delete Implementation Plan

> For agentic workers: execute tasks in order with focused review.

**Goal:** Complete the specified ADMIN account detail, non-credential profile update, and logical-delete workflow while preserving identifier reservations, invalidating credentials, enforcing last-admin/student-binding protection, and retaining audit history.

**Architecture:** Add a nullable deleted_at marker to iam_account, retaining the account row and login-identifier registry entries. Make deleted accounts unusable for login, protected credentials, profile access, account directory/export, and grant maintenance. Add ADMIN-only item GET/PATCH/DELETE operations through the existing controller/service/mapper layers, with transactional delete guards and audit events. Add account-row UI actions and a detail/edit dialog; keep role, status, password reset, and scope operations on their existing APIs.

**Tech Stack:** Java 23, Spring Boot 4, Spring Security, JDBC repositories, MySQL/Flyway, Vue 3, Element Plus, JavaScript, Axios.

**Spec:** AGENTS.md; docs/开发文档.md §§3.1–3.3, §5.1, §8.1; docs/API.md.

## Global Constraints

- Keep deleted business numbers and usernames reserved; do not remove iam_login_identifier rows or cascade account deletion.
- A deleted account cannot authenticate, pass bearer/current-credential validation, access its profile, or regain access through reactivation.
- Reject deleting the final active administrator with conflict; reject deleting a student account still bound to a student profile until explicit unbind.
- In one transaction, mark deletion, increment auth_version, revoke active credentials, clear obsolete grants, and record an auditable logical deletion without secrets.
- PATCH may update only documented basic profile fields; reject role/status/password/authVersion/ID writes and preserve stable ID.
- ADMIN-only authorization is enforced server-side; UI behavior never replaces API checks.
- Test only against disposable stu_stage4_test* MySQL and isolated non-6379 Redis. No production deployment.

---

## File Map

- Create: src/main/resources/db/migration/V11__account_logical_delete.sql — add deleted_at.
- Modify: src/main/java/edu/stusystem/mapper/identity/IdentityRepository.java — add detail, update, and soft-delete persistence contracts.
- Modify: src/main/java/edu/stusystem/mapper/identity/JdbcIdentityRepository.java — implement active/deleted predicates and persistence helpers.
- Modify: src/main/java/edu/stusystem/service/common/identity/IdentityService.java — add admin detail/update/delete business rules and keep auth checks fail-closed.
- Modify: src/main/java/edu/stusystem/controller/AdminAccountController.java — add item GET/PATCH/DELETE endpoints.
- Modify: src/main/java/edu/stusystem/mapper/teaching/JdbcTeachingAdminMapper.java and its interface — exclude deleted accounts from directory/export/scope-target queries.
- Modify: src/main/java/edu/stusystem/service/admin/TeachingAdminService.java — prevent grant operations on deleted accounts.
- Modify: frontend/src/RoleWorkspace.vue — add account detail/edit/delete actions, confirmation, and refresh behavior.
- Modify: frontend/src/role-workspace.css only if the new account dialog or row actions need focused styling.
- Test: add a dedicated isolated Stage4AccountLifecycleMySqlTest.java.
- Update: docs/API.md, docs/REQUIREMENTS.md, docs/TASKS.md, docs/TESTING.md.

## Task 1: Add database marker and authentication exclusion

1. Add migration declaring nullable iam_account.deleted_at DATETIME(6).
2. Write isolated integration assertions first: deleted identifier cannot log in; old bearer is 401; current identity/profile are unavailable; username/businessNo remain reserved by the deleted row.
3. Update JdbcIdentityRepository.findLoginCandidates, findLoginState, findActiveUser, isCredentialCurrent, findCurrentCredential, findRevokedCredentialForLogout, findActivePasswordHash, and findProfile to require deleted_at IS NULL wherever an account can be used.
4. Run focused tests against a fresh stu_stage4_test_accountdelete* schema and isolated Redis; confirm RED before implementation and GREEN afterward.

## Task 2: Add account detail and safe profile PATCH

1. Add repository methods returning safe account fields and updating only real_name, email, and phone. Never include credential or authorization fields.
2. Add IdentityService.adminAccountDetail(actor,id) and updateAdminAccount(actor,id,body); require ADMIN, lock the target, reject deleted/missing IDs, reuse contact normalization/uniqueness checks, and audit ACCOUNT_UPDATE.
3. Add GET /api/v1/admin/accounts/{id} and PATCH /api/v1/admin/accounts/{id}. Reject unknown/protected fields, invalid types, and empty patch with stable validation errors. Return no password/hash/token/authVersion.
4. Verify API field behavior, contact conflicts, deleted target behavior, and audit redaction in the isolated lifecycle fixture.

## Task 3: Add transactional logical delete

1. Add IdentityService.deleteAccount(actor,id) and repository soft-delete operation; use a transaction and @Audited(action=ACCOUNT_DELETE,targetType=account,targetIdArgument=1).
2. Lock target and guard: missing/deleted => 404; final active ADMIN => 409 LAST_ACTIVE_ADMIN; bound STUDENT => 409 STUDENT_ACCOUNT_BOUND.
3. On success set deleted_at=CURRENT_TIMESTAMP(6), increment auth_version, set status DISABLED, clear teacher course/class grants, preserve login identifier registry, and retain audit event without cascading row deletion.
4. Test concurrent attempts to remove/demote the final active admin do not leave zero active admins, and deletion followed by reactivation cannot restore the account.

## Task 4: Hide deleted accounts from admin directory and grant management

1. Filter deleted_at IS NULL in account list/export, account scope target reads/replacements, and role/status/password targets.
2. Preserve iam_login_identifier entries; creation/import attempts using a logically deleted username or business number must return stable identifier-taken behavior.
3. Test list/export exclusion, scope replacement denial for deleted targets, and identifier reservation through create/import.

## Task 5: Add ADMIN account detail/edit/delete UI

1. Add row actions for account detail/edit and logical delete. Hide delete for the current account and require confirmation for other targets.
2. Detail/edit UI exposes business number and username read-only, real name, email, phone, role/status summary, and created time; credential fields never render.
3. Save uses PATCH and existing normalization; surface server validation/conflict messages. Delete refreshes only on success; failure keeps the row and displays the stable message.
4. Verify keyboard traversal, focus return/visible focus, loading/error/retry states, and empty list in ego-browser with local synthetic or isolated API fixtures.

## Task 6: Reconcile contracts and verify the complete slice

1. Update API, requirements, task, and testing docs with exact endpoint fields/statuses and actual evidence.
2. Run focused lifecycle and relevant account import/export/grant tests, frontend tests/build, and git diff --check.
3. Confirm disposable schema dropped, temporary MySQL/Redis stopped, and shared MySQL 3306/Redis 6379 not used for writes.

## Scope Notes

This slice completes ADM-01 account detail and ADM-02 basic update/logical-delete functions. It does not imply completion of ADM-03..05, the full route-role matrix, or QA-22 outside the account workspace. Track further gaps separately.
