# Login Identifier Uniqueness Design

Date: 2026-12-06
Status: implementation authorized by the active full-product completion goal

## Requirement and reproduced failure

The specification distinguishes account ID, username, and business number and forbids cross-account collisions between usernames and business numbers. Authentication resolves a normalized identifier against `username OR business_no` and rejects when the candidate count is not exactly one. The active `POST /api/v1/admin/accounts` path does not precheck the cross-column set, and the existing database has only separate unique constraints for each column. A Stage 4 isolated test reproduced a 200 response for a new username equal to another account's business number; direct SQL accepted the same collision; two concurrent direct inserts both committed.

## Invariant

After normalization with trim plus locale-independent lowercasing, one login identifier maps to no more than one account across both `iam_account.username` and `iam_account.business_no`. Matching semantics in login lookup and collision prechecks must use the same normalization. An account may use the same normalized value for both of its own fields; that creates one identifier mapping to that same account.

## Persistence and write behavior

Flyway V10 adds `iam_login_identifier(identifier PRIMARY KEY, account_id FK ON DELETE CASCADE)`. Migration backfills normalized username and business-number values, deduplicating identical aliases for the same account. A preexisting identifier owned by different accounts causes migration failure before the application can serve ambiguous logins; the migration will not arbitrarily select an owner or rewrite account data.

MySQL insert and update triggers maintain the identifier table in the same transaction as the account row. Updates reindex only when username or business number changes. The unique primary key enforces cross-field uniqueness under concurrent writes and direct SQL calls. Deleting an account removes its mappings by cascade.

Application services precheck and return stable HTTP 409 `LOGIN_IDENTIFIER_TAKEN` for ordinary account creation and administrator initialization. The database unique key remains authoritative for races. Username changes keep their existing precheck and map the unique conflict to `USERNAME_TAKEN`; student-number rename keeps its stable `STUDENT_NUMBER_EXISTS`; user import retains its row-report contract. All login lookup and identifier collision queries normalize trim/case consistently.

## Verification

- Stage 4 API test: creating an account whose username matches another account's business number returns 409 and creates no row.
- Direct SQL test: bypassing services still receives a unique-key conflict and leaves no row.
- Concurrent two-claim test: exactly one direct database insert commits.
- Existing username change, import, student-number rename, CAPTCHA login, authentication invalidation, and full Stage 4 suites must pass on disposable MySQL/Redis only.
- Migration must be tested from empty V1–V9 schema; shared `stu_system` is never used for migration tests.

No JWT format, role scope, password policy, or grant behavior changes.
