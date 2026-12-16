# Stage 2 real application UI/API evidence

## ACCOUNT_CREATE uncertain execution retry UI (synthetic API, 2026-12-14)

- Ego-browser 2.2.1, current Vue/Vite UI, ADMIN synthetic identity, 1440×1100. A task-owned API stub served one ACCOUNT_CREATE draft; it returned a synthetic 503 on the first execute, then accepted a retry only when the original confirmation token and requestId matched and a temporary password had been re-entered.
- After the 503, the confirmation dialog remained open, both password inputs were empty, the retry action remained disabled until temporary-password re-entry, and the UI instructed that the original request identity would be reused. The second request matched the original token/requestId and the draft showed “已完成”. The current UI also hides the obsolete supplement form on an EXECUTED draft.
- Screenshots: [retry required after uncertain response](account-create-uncertain-retry-2026-12-14.png) and [retry completed](account-create-uncertain-retry-executed-2026-12-14.png). Both were visually reviewed. Browser driver script: `frontend/qa/stage2-account-create-retry-browser-2026-12-14-fix.mjs`; stub: `frontend/qa/stage2-account-create-retry-stub.mjs`.
- This is synthetic UI-state evidence only: no real API, MySQL, Redis, transport reset, or account creation was used. Real HTTP/TCP response-loss replay and a terminal account-create business failure remain Open.

## Staff account create with transient temporary password through the local provider stub (2026-12-13)

- Browser: ego-browser 2.2.1, actual Vue/Vite UI at `127.0.0.1:5211`, current Spring Boot API at `127.0.0.1:8191`, viewport 1440×900.
- Data: fresh MySQL 9.6 schema `stu_ai_test_stage2accountcreateui20261213`, Flyway V1–V14; independent Redis at 16572. Only a synthetic ADMIN existed before the flow.
- Local OpenAI-compatible provider stub selected `prepare_account_create` for a COUNSELOR. The ADMIN entered `SYN-UI-COUNSELOR` and `synthetic-counselor` into the required details controls. The final password dialog displayed the target account, required current ADMIN password and a separate new-account temporary password field.
- MySQL confirmed the COUNSELOR account is ACTIVE, `must_change_password=true`, unbound, with a BCrypt hash; the AI draft is `EXECUTED`, confirmation `CONSUMED`, and result JSON contains only `created/mustChangePassword`. The only persisted conversation USER text is `新建员工账户 Synthetic Counselor`; a browser history check confirmed the temporary password is absent, and the confirmation dialog cleared its password inputs after execution.
- Screenshots: [target and identity fields](account-create-executed-target-2026-12-13.png) and [forced-change notice and execution result](account-create-executed-confirmation-2026-12-13.png).
- Duplicate identifier rejection: a second real UI draft used the existing `SYN-UI-COUNSELOR` business number and a distinct username. The final confirmation surfaced “用户名或学号/工号已被其他账户使用”; DB still had exactly two accounts, no duplicate was inserted, and the losing draft/confirmation were `INVALIDATED` with `LOGIN_IDENTIFIER_TAKEN` failure audit. Screenshot: [duplicate identifier rejection](account-create-duplicate-identifier-2026-12-13.png).
- This closes one ADMIN COUNSELOR account-create success slice and one business-number conflict slice using a local stub. Other duplicate identifier combinations, contact fields, external model, login/CAPTCHA and account/create paths remain open.

## Teacher account delete with grant cleanup through the local provider stub (2026-12-13)

- Browser: ego-browser 2.2.1, current Vue/Vite UI at `127.0.0.1:5210`, actual Spring Boot API at `127.0.0.1:8190`, viewport 1440×900.
- Data: fresh MySQL 9.6 schema `stu_ai_test_stage2deleteui20261213`, Flyway V1–V14; independent Redis at 16571. Synthetic ADMIN and TEACHER were seeded; the TEACHER had one class grant and one course grant.
- A local OpenAI-compatible provider stub selected the registered `prepare_account_delete` tool. The UI draft preview displayed the teacher and both grants to be removed. The final password confirmation was corrected to show the target account and grant sets; the synthetic ADMIN entered its current password and executed.
- MySQL confirmed account 2 became `DISABLED` with `deleted_at` set, `auth_version=1`; both `staff_class_scope` and `teacher_course_scope` rows were removed; draft=`EXECUTED`, confirmation=`CONSUMED`, and `ACCOUNT_DELETE` success audit was present. No student/account binding or grade facts existed for the target.
- Screenshots: [target and completed state](account-delete-executed-target-2026-12-13.png) and [grant cleanup and result](account-delete-executed-visible-2026-12-13.png). The message panel is internally scrollable; the two images show its upper and lower portions.
- This closes one ADMIN TEACHER account-delete UI/API/DB slice with grant cleanup using a local stub. It does not cover COUNSELOR deletion in UI, referenced/bound account rejection in UI, external model, login/CAPTCHA, or other remaining write paths.

## Student create draft through the local provider stub (2026-12-12)

- Browser: ego-browser 2.2.1, viewport 1440×1024, current Vue/Vite app at `127.0.0.1:5199` proxied to current-source Spring Boot API at `127.0.0.1:8188`.
- Data: fresh MySQL 9.6 schema `stu_ai_test_stage2realui20261212`, Flyway V1–V14; independent Redis 5.0.14 at 16533. Synthetic ADMIN record and department/class were created only in this schema.
- Identity: synthetic signed ADMIN bearer for account 1 was set in the local browser storage to reach the authenticated workspace; actual API bearer validation and `/me` identity loading were exercised. This does not cover login/CAPTCHA.
- Model: local OpenAI-compatible provider stub chose the actual registered `prepare_student_create` tool; no external model or live model credential was used.
- Flow: actual UI sent the request; actual API/tool prepared the draft; SSE delivered `write_draft_ready`; UI showed the preview; administrator entered `SYN-UI-001`, reviewed the confirmation dialog, entered the synthetic current password, and executed. Database checks confirmed profile fields/class, class headcount 1, draft `EXECUTED`, confirmation `CONSUMED`.
- Screenshot: [student draft executed](student-draft-executed-2026-12-12.png). It shows the actual page after the successful API write, including student number, name, class, department, and execution result.
- This closes the ADMIN student-create UI/API slice only. External model behavior, login/CAPTCHA, other write resources, and other roles remain open.

## Teacher account realName update through the local provider stub (2026-12-12)

- Browser: ego-browser 2.2.1, actual Vue/Vite UI at `127.0.0.1:5200`, proxied to the current-source Spring Boot API at `127.0.0.1:8193`.
- Data: fresh schema `stu_ai_test_stage2accountui20261212`, Flyway V1–V14, dedicated Redis 16533. The schema held a synthetic ADMIN and a TEACHER named `Synthetic Teacher`.
- The local provider stub selected the registered `prepare_account_update` tool. The real UI displayed before/after account fields; the ADMIN opened the confirmation dialog, entered the synthetic current password, and executed. MySQL confirmed the new `real_name`, `ACCOUNT_UPDATE/EXECUTED`, and `CONSUMED` confirmation.
- Screenshot: [account update executed](account-update-executed-2026-12-12.png). The browser's 1348×663 viewport shows the completed result; some upper preview fields are above the inner scroll position. The exact before/after and DB terminal state were also captured from the live DOM and database query.
- This closes one ADMIN account-update UI/API field slice with a local provider stub. It does not cover external model, login/CAPTCHA, contact/status/delete/grants flows, or other roles.

## Teacher class-grant replacement through the local provider stub (2026-12-12)

- Browser: ego-browser 2.2.1, actual Vue/Vite UI at `127.0.0.1:5201`, proxied to current-source Spring Boot API at `127.0.0.1:8195`.
- Data: fresh schema `stu_ai_test_stage2classui20261212`, Flyway V1–V14, independent Redis 16534. Synthetic ADMIN and TEACHER records had two synthetic classes; the teacher initially held Class A.
- The local OpenAI-compatible stub selected `prepare_class_scope_replace`. The actual UI preview showed the complete old and new sets (Class A → Class B). The administrator entered the current password and executed; MySQL confirmed the teacher now has only class ID 12 and the draft/confirmation are `EXECUTED/CONSUMED`.
- Screenshots: [replacement preview](class-scope-replace-preview-2026-12-12.png) and [execution result](class-scope-replace-executed-2026-12-12.png). The AI message region is internally scrollable; the two images show its preview and completed status at separate scroll positions.
- This closes one ADMIN TEACHER class-scope replacement UI/API slice using a local stub. It does not cover course-scope replacement, counselor grants, empty-set clearing through UI, external model, login/CAPTCHA, or other roles.

## Teacher course-grant replacement through the local provider stub (2026-12-12)

- Browser: ego-browser 2.2.1, actual Vue/Vite page at `127.0.0.1:5203`, proxied to current-source Spring Boot API at `127.0.0.1:8197`.
- Data: fresh schema `stu_ai_test_stage2courseui20261212`, Flyway V1–V14, independent Redis 16541. Synthetic ADMIN and TEACHER records had two courses; the teacher initially held Course A.
- The local provider stub selected `prepare_course_scope_replace`. The actual UI showed the full Course A → Course B set, requested the current ADMIN password, and displayed successful execution. MySQL confirmed the teacher now holds only course ID 22; draft and confirmation are `EXECUTED/CONSUMED`.
- Screenshot: [course replacement executed](course-scope-replace-executed-2026-12-12.png), viewport 1440×1024. Details, environment, and limits: local stub only; this does not cover external model, login/CAPTCHA, empty-set UI, counselor grants, or other roles.

## Clear the complete teacher course grant set through the UI (2026-12-12)

- Browser: ego-browser 2.2.1, actual Vue/Vite at `127.0.0.1:5204`, current-source API at `127.0.0.1:8198`.
- Data: fresh `stu_ai_test_stage2courseclearui20261212`, V1–V14; independent Redis 16543. The synthetic TEACHER began with two course grants.
- Local provider stub selected `prepare_course_scope_replace` with an explicit empty `courseNames` array. The actual draft card and confirmation dialog showed both existing courses → “无”. After the synthetic ADMIN password confirmation, UI showed success and MySQL verified zero rows in `teacher_course_scope`; draft and confirmation were `EXECUTED/CONSUMED`.
- `ScopedQueryMySqlTest#staffAuthorizationReplacementShowsFullSetAndExecutesAtomically` separately verifies empty-set preview `grants=[]` and that execution leaves zero grants after a prior nonempty replacement. Focused fresh test 1/1; latest full AI DB suite including it passed 63 total / 61 passed / 2 opt-in outage skips.
- Screenshot: [course scope cleared](course-scope-clear-executed-2026-12-12.png), 1440×1024. This verifies the TEACHER course scope empty-set UI/API slice only; COUNSELOR class empty set, external model, login/CAPTCHA and other roles remain open.

## Clear the complete COUNSELOR class grant set through the UI (2026-12-13)

- Browser: ego-browser 2.2.1, current Vue/Vite UI `127.0.0.1:5212`, current Spring Boot API `127.0.0.1:8192`, viewport 1440×900.
- Data: fresh MySQL 9.6 schema `stu_ai_test_stage2counselorscopeui20261213`, Flyway V1–V14; dedicated Redis 16573. Synthetic ADMIN and COUNSELOR started with two class grants.
- Local provider stub selected `prepare_class_scope_replace` for the COUNSELOR and an empty class set. The application card showed both existing classes → “无”; the final password confirmation also showed `Synthetic Class A、Synthetic Class B → 无`. ADMIN entered the current password and executed.
- DB confirmed zero `staff_class_scope` rows for the COUNSELOR, draft=`EXECUTED`, confirmation=`CONSUMED`, and successful `SCOPE_REPLACE`/`AI_WRITE_EXECUTE` audit rows. Screenshot: [final authorization confirmation](counselor-class-scope-clear-confirmation-modal-2026-12-13.png).
- This closes the COUNSELOR empty class-set real UI/API/DB slice using a local stub. Duplicate class target errors, external model, login/CAPTCHA and other resource operations remain open.

## Unknown course target is rejected before draft preparation (2026-12-13)

- Browser: ego-browser 2.2.1, current UI `127.0.0.1:5214`, Spring Boot API `127.0.0.1:8193`, viewport 1440×900; local provider stub.
- Fresh MySQL 9.6 `stu_ai_test_stage2courseerrorui20261213`, Flyway V1–V14; TEACHER initially held only Synthetic Course A. The ADMIN asked to replace the teacher's course set with `Unknown Synthetic Course`.
- The actual assistant tool flow returned the generic safe refusal “无法准备该变更。目标可能不唯一、不存在、受保护或内容无效…”, exposed no course name in the assistant response, and showed no draft card. MySQL confirmed the original course A grant remained, with zero draft/confirmation rows.
- Screenshot: [unknown course target refusal](course-scope-unknown-target-2026-12-13.png). This closes one ADMIN course-scope unknown-target prepare rejection UI/API/DB slice only; duplicate-name, missing account, counselor grants and other resource errors remain open.

## Student deletion blocked by grade references (2026-12-13)

- Browser: ego-browser 2.2.1, current UI `127.0.0.1:5216`, current Boot API `127.0.0.1:8195`, viewport 1440×900; local OpenAI-compatible provider stub.
- Fresh MySQL 9.6 `stu_ai_test_stage2studentdeleteui20261213`, Flyway V1–V14; synthetic student `Protected Synthetic Student` in `Protected Class` had one grade row.
- ADMIN asked the actual `prepare_student_delete` tool to delete the protected student. The assistant returned the generic safe refusal; no write-draft card appeared. Database after the request still had one student row, one grade, class headcount 1, zero AI write drafts and zero confirmations.
- Screenshot: [student delete reference refusal](student-delete-grade-reference-refusal-2026-12-13.png). This closes one grade-reference delete prepare refusal UI/API/DB slice; account-bound student deletion, other references, roles, and external model remain open.

## Student deletion blocked by account binding (2026-12-13)

- Fresh MySQL 9.6 schema `stu_ai_test_stage2studentboundui20261213`, V1–V14; synthetic ADMIN, bound STUDENT account/profile, Protected Class with headcount 1; no grade row. Current Vue/API and local provider stub routed the ADMIN request through `prepare_student_delete`.
- The UI showed the generic safe refusal and no draft card. DB verification kept `student_profile.account_id=2`, `iam_account.student_id=41`, class headcount 1, no grade facts, zero draft rows and zero confirmations.
- Screenshot: [student delete bound-account refusal](student-delete-bound-account-refusal-2026-12-13.png). This closes one account-binding reference refusal UI/API/DB slice; other target/error roles and external model remain open.

## Expired write confirmation closes the dialog and invalidates the card (2026-12-13)

- Browser: ego-browser 2.2.1; current Vue/Vite at `127.0.0.1:5219`, current Spring Boot API `127.0.0.1:8198`, synthetic ADMIN.
- Fresh MySQL 9.6 schema `stu_ai_test_stage2confirmexpiryfinal20261213`, Flyway V1–V14; dedicated Redis 16579. A task-only `BEFORE INSERT ON ai_confirmation` trigger set the new confirmation expiry to one second before current UTC; trigger/schema existed only in this disposable acceptance DB.
- Real UI flow prepared `STUDENT_CREATE`, manually supplied `SYN-EXPIRY-001`, opened the actual password confirmation dialog, and submitted current password. Execute returned `AI_CONFIRMATION_CONSUMED`; the UI closed the password dialog, cleared password fields, and showed the draft as “已失效”.
- DB confirmed failure audit `AI_WRITE_EXECUTE/FAILURE/AI_CONFIRMATION_CONSUMED`, draft and confirmation `INVALIDATED`, and zero new student rows/class headcount. Screenshot: [expired confirmation result](write-confirmation-expired-closed-2026-12-13.png).
- This closes one expired-confirmation UI/API/DB slice. Token/digest tampering UI, response loss, other roles and additional timing combinations remain open.

## Tampered confirmation token does not invalidate the draft (2026-12-13)

- Browser: ego-browser 2.2.1, actual Vue/Vite at `127.0.0.1:5222`, Spring Boot API `127.0.0.1:8201`, synthetic ADMIN, fresh DB.
- After a real student-create draft was completed and confirmed, a browser-only test hook changed one character in the `confirmationToken` in exactly one `/execute` XHR body. No token value was logged or emitted.
- The API returned the uniform `AI_WRITE_DRAFT_UNAVAILABLE` response. The UI retained the confirmation dialog and `CONFIRMED` draft state, cleared the current-password input, and rendered no success. Fresh MySQL showed zero student rows created; draft remained `CONFIRMED`, confirmation remained `ACTIVE`; failure audit contained the stable generic error only.
- Screenshot: [tampered token rejection](write-confirmation-token-tamper-rejected-2026-12-13.png). This closes one ADMIN student-create token mutation UI/API/DB slice; retrying the untouched legitimate token, other resources and full tamper matrix remain open.
- Immediate legitimate retry: the ADMIN re-entered its current password after the tamper refusal. The UI obtained a new confirmation and successfully created exactly one student; the final card is `已完成`. DB audit order is execute FAILURE / `AI_WRITE_DRAFT_UNAVAILABLE`, reconfirm SUCCESS, domain create SUCCESS, execute SUCCESS; class headcount is 1. Screenshot: [successful legitimate retry](write-confirmation-tamper-valid-retry-2026-12-13.png). This proves one UI recovery retry using a newly issued confirmation; a lost response with the original unchanged token remains a separate idempotency case.

The final confirmation now renders the full before/after class set because `AssistantView` displays both `field.before` and `field.after`. Evidence: [final confirmation with old and new set](counselor-class-scope-clear-confirmation-modal-2026-12-13.png).
