# AI Write: grades, student profiles, accounts and scopes

Status: **Awaiting user acceptance**

## Scope and decisions

Implemented the approved expansion of the existing assistant write-draft/confirmation flow. The three documented test groups are grades, student profiles, and accounts/authorizations. Grades remain ADMIN/TEACHER single-record create/update/delete. ADMIN can prepare student profile create/update/delete and TEACHER/COUNSELOR staff account create, safe profile/status update, logical delete, complete teacher-course grant replacement, and complete staff-class grant replacement. COUNSELOR/STUDENT writes, account role/password changes, student-account binding, ADMIN/STUDENT account creation, batch writes, and import remain unavailable to AI.

Student number, staff business number/username, and account contact data are administrator-entered draft details. A student-number update is represented as a boolean intent; the actual new number is entered by ADMIN. Initial staff password is sent only in the final execute request and passed to the existing forced-password-change account service. It is never stored in the draft or returned to the model.

## Implementation pointers

- V14 draft operation enum: `src/main/resources/db/migration/V14__expand_ai_write_draft_operations.sql`.
- Operation-specific normalization, preview, revalidation and execution: `src/main/java/edu/stusystem/service/common/ai/AiAdministrativeWriteSupport.java`.
- Administrator tool allowlist and visible-name resolution: `src/main/java/edu/stusystem/service/common/ai/AiAdministrativeWriteTool.java`; orchestration and shared tool budget: `AiChatService.java`.
- Draft detail completion and operation-role guard: `AiWriteDraftService.java`, `AiWriteExecutionTransaction.java`, `AiWriteDraftController.java`.
- UI draft completion/confirmation: `frontend/src/AssistantView.vue`, `frontend/src/role-workspace.css`.
- Three-part verification guide: `docs/AI-WRITE-TESTING.md`.

## Verification

- Fresh MySQL 9.6 schema `stu_ai_test_aiwritefinal4` on 33317 with isolated Redis 16410, Flyway V1–V14. Full `ScopedQueryMySqlTest`: 40/40.
- Full Maven `mvn test`: 317 tests, 0 failures/errors, 100 guarded/opt-in skips. The AI MySQL class ran; unrelated Stage3/Stage4 DB fixtures and opt-in real-provider/disconnect tests remained skipped.
- AI provider/tool/permission subset: 33/33. Frontend complete Node suite: 37/37. Vite production build succeeded with the existing AssistantChart chunk warning.
- ego-browser 2.2.1 synthetic ADMIN UI review at 1348×663 verified details can be saved before confirmation, the completed profile is shown in the confirmation summary, staff identifiers and temporary password are separately collected, and keyboard focus is visible. Captures live under `docs/evidence/ai-write/`. The browser used a synthetic loopback API, not real identity/API/DB.
- Dedicated MySQL, Redis, Vite/API processes stopped; ports 33317, 16410, 5199, and 8189 were confirmed closed. No shared DB/Redis writes or production deployment.

## Remaining limits

Real DeepSeek function selection and a real authenticated browser/API/database write flow have not been verified. The broader role×operation denial matrix, account/contact and scope concurrency, and the full five-minute password-lock expiry remain open. AI-WRITE stays in progress until those separate acceptance items are completed.

## First continuation action

If acceptance is requested, record it in `docs/development-handoffs/DEVELOPMENT_LOG.md`. Otherwise continue the real-provider/admin workflow and remaining authorization/concurrency tests using fresh disposable MySQL/Redis fixtures.
