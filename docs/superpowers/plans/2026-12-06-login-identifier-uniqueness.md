# Login Identifier Uniqueness Implementation Plan

> **For agentic workers:** Use inline execution with a review checkpoint after each task. Keep each item checked only after its exact verification has passed.

**Goal:** Ensure every normalized username/business number identifies at most one account across manual creation, bootstrap, import, profile changes, student-number synchronization, concurrent writes, and direct SQL.

**Architecture:** Add a normalized identifier registry keyed by the value used by login lookup. V10 backfills existing accounts and installs transactional insert/update triggers so the database is authoritative and concurrent writers cannot create cross-column collisions. Application services precheck for clear 409 errors; the registry unique key remains the race-safe backstop.

**Tech Stack:** Java 23, Spring Boot 4, Spring JDBC, Flyway, MySQL 9.6 isolated integration schema, JUnit 5 / MockMvc.

**Spec:** `docs/superpowers/specs/2026-12-06-login-identifier-uniqueness-design.md`; source rules in `docs/开发文档.md` sections 3.2 and 7.1.

## Global Constraints

- Do not weaken current bearer revocation, authVersion invalidation, password rules, or rate limits.
- Teachers remain scoped to authorized classes AND courses; counselors to assigned classes; students to themselves.
- Use only isolated `stu_stage4_test_*` databases and a Redis instance bound to 127.0.0.1 for this task.
- Do not read or modify account credentials in the shared `stu_system` schema.
- Fail closed on preexisting normalized collisions during V10 backfill; never silently select one owner.
- Preserve existing student business number and username string semantics except normalizing trim/case for identity comparison.

---

### Task 1: Database identifier registry and triggers

**Files:**
- Create: `src/main/resources/db/migration/V10__unique_login_identifiers.sql`
- Test: `src/test/java/edu/stusystem/service/Stage4AccountSecurityMySqlTest.java`

**Interfaces:**
- Registry row: `(identifier VARCHAR(128) PRIMARY KEY, account_id BIGINT NOT NULL)`.
- Normalize key: `LOWER(TRIM(value))` under the same case/accent-insensitive collation used by `iam_account` comparisons.
- Insert/update triggers keep registry keys inside the account-row transaction; account deletion cascades registry cleanup.

- [x] **Step 1: Preserve the direct SQL collision test and run it against V1–V9**

Run:

```powershell
$env:MYSQL_TEST_URL='jdbc:mysql://127.0.0.1:33311/stu_stage4_test_loginconflict20261206'
$env:MYSQL_TEST_USERNAME='root'; $env:MYSQL_TEST_PASSWORD=''; $env:REDIS_TEST_HOST='127.0.0.1'; $env:REDIS_TEST_PORT='16401'
mvn '-Dtest=Stage4AccountSecurityMySqlTest#databaseRejectsUsernameMatchingAnotherBusinessNumber' test
```

Expected before V10: the assertion fails because the direct insert succeeds.

- [x] **Step 2: Create the normalized registry and backfill both identifier columns**

V10 creates `iam_login_identifier` with a primary key on normalized identifier and an account foreign key with `ON DELETE CASCADE`. Backfill groups a `UNION ALL` of normalized usernames and business numbers, deduplicating same-account equal aliases. A cross-account collision signals failure before creating the permanent registry; no row is updated or arbitrarily reassigned.

- [x] **Step 3: Add an AFTER INSERT trigger**

Insert the account username key, then insert its business number key only when the normalized values differ. A primary-key collision aborts and rolls back the account insert.

- [x] **Step 4: Add an AFTER UPDATE trigger**

When normalized username or business number changes, delete the old registry keys for that account and insert its new keys. Any collision aborts the update statement and transaction. Account updates to role, status, password, or authVersion do not rewrite registry keys.

- [x] **Step 5: Run the isolated direct SQL and manual-API RED tests**

Run the two target Stage 4 methods against a fresh disposable `stu_stage4_test_*` schema. Expected after V10: direct SQL fails with a unique conflict; the API case is still red until Task 2 maps the conflict.

### Task 2: Stable application conflict behavior

**Files:**
- Modify: `src/main/java/edu/stusystem/service/admin/DomainCreateService.java`
- Modify: `src/main/java/edu/stusystem/service/common/identity/IdentityService.java`
- Test: `src/test/java/edu/stusystem/service/Stage4AccountSecurityMySqlTest.java`

**Interfaces:**
- Public account creation/bootstrap collision code: HTTP 409 `LOGIN_IDENTIFIER_TAKEN`.
- Existing username update continues to report `USERNAME_TAKEN`.
- User import keeps its row-level report and does not commit colliding accounts.

- [x] **Step 1: Add a precheck to manual ADMIN account creation**

Before inserting, call `IdentityRepository.identityExists(businessNo, username)`. If occupied, throw `ApiException(CONFLICT, "LOGIN_IDENTIFIER_TAKEN", fixedMessage)`.

- [x] **Step 2: Map concurrent registry conflicts to the same safe 409**

Catch only `DuplicateKeyException` from account insertion and translate it to `LOGIN_IDENTIFIER_TAKEN`; rethrow unrelated failures unchanged.

- [x] **Step 3: Apply the same rule to local administrator initialization**

Normalize username and trim business number before the collision precheck. Check `identityExists`; map both precheck and racing unique-key conflicts to a stable conflict while preserving the existing local-only recovery boundary.

- [x] **Step 4: Run the manual account creation RED test**

Expected after this task: HTTP 409 with `LOGIN_IDENTIFIER_TAKEN`; no account row is inserted.

### Task 3: Normalize lookups and validate all identity mutation paths

**Files:**
- Modify: `src/main/java/edu/stusystem/mapper/identity/JdbcIdentityRepository.java`
- Modify: `src/main/java/edu/stusystem/service/admin/StudentService.java` only if the trigger conflict is not translated to the existing student-number conflict.
- Test: `src/test/java/edu/stusystem/service/Stage4AccountSecurityMySqlTest.java`

- [x] **Step 1: Use trim/lower normalization consistently**

Apply `LOWER(TRIM(...))` to login candidate selection, account identity existence, and username-taken queries so application checks and registry keys agree.

- [x] **Step 2: Add a concurrent cross-field claim test**

Use two threads released by a `CountDownLatch` to insert `(business_no='cross-left', username='cross-shared')` and `(business_no='cross-shared', username='cross-right')` through the real MySQL mapper. Assert exactly one row commits and one receives a unique conflict.

- [x] **Step 3: Verify student-number rename rollback**

Attempt to change a bound student's business number to another account's username. Expect a stable 409 and assert both `student_profile.student_no` and the linked account `business_no` remain unchanged.

- [x] **Step 4: Run account import, bootstrap, and username-update regressions**

Run the existing import, role/grant, username change, and student lifecycle Stage 4 cases; assert the registry remains consistent through those paths.

### Task 4: Contract, data model, and full verification

**Files:**
- Modify: `docs/DATA_MODEL.md`
- Modify: `docs/ARCHITECTURE.md`
- Modify: `docs/API.md`
- Modify: `docs/REQUIREMENTS.md`
- Modify: `docs/TASKS.md`
- Modify: `docs/TESTING.md`
- Modify: `docs/development-handoffs/DEVELOPMENT_LOG.md`

- [x] **Step 1: Document V10, normalization, uniqueness, FK cleanup, and fail-closed migration behavior**
- [x] **Step 2: Record stable 409 behavior and the covered account/student/import paths**
- [x] **Step 3: Run the full Stage 4 suite on the isolated schema/Redis** (36/36 on first V10 draft; final fresh V1–V10 schema 37/37.)
- [x] **Step 4: Run the complete Maven suite and `git diff --check`** (final Maven and whitespace check recorded in TASKS/TESTING.)
- [x] **Step 5: Drop only the exact test schema and stop only this task's MySQL/Redis processes; confirm shared ports 3306/6379 remain untouched** (four task-owned schemas were dropped; loopback listeners 33311/16401 closed; shared 3306/6379 listeners remained.)
