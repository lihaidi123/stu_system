# 2026-12-09 ADM-05 首次强制改密与批量学生账户合成浏览器证据

- `qa22-forced-password-change-form-2026-12-09.png`：带 `mustChangePassword` 状态的 synthetic TEACHER 只显示强制改密页面。
- `qa22-forced-password-change-relogin-2026-12-09.png`：提交成功后回到登录页，提示用新密码重登录，local token/user 已清除。
- `qa22-admin-student-account-batch-dialog-2026-12-09.png`：批量生成弹窗稳定打开后焦点位于范围单选项。
- `qa22-admin-student-account-batch-selected-2026-12-09.png`：选择指定学生时显示搜索项和已选数量，临时密码不进入截图。
- `qa22-admin-student-account-batch-keyboard-2026-12-09.png`：关闭按钮键盘焦点态；DOM 实测其 3px outline。
- `qa22-admin-student-account-batch-result-2026-12-09.png`：指定学生合成报告包含新增/跳过行。
- `qa22-admin-student-account-batch-all-unbound-2026-12-09.png`：全部未绑定模式结果。初次键盘测试发现打开后焦点留在页面头像、Tab 会跑出弹窗；修复后 `opened` 自动聚焦范围单选项，ego-browser 12 个 Tab 均在弹窗内，Escape 关闭后焦点回触发按钮且 DOM 有 2px outline。
- ego-browser 2.2.1，loopback synthetic API/Vite，仅验证前端页面和交互；API 返回合成账号/学生/操作结果，不连接数据库、Redis 或真实账户，也不验证真实 API。

# 2026-12-09 ADMIN 账户生命周期合成浏览器证据

- `qa22-admin-account-detail-2026-12-09.png`：合成账户详情字段及操作面板。
- `qa22-admin-account-edit-controls-2026-12-09.png`：资料、角色、状态和密码操作成功后的页面提示。
- `qa22-admin-account-deleted-from-list-2026-12-09.png`：确认软删除后账户目录从 2 条变为 1 条。
- 使用 ego-browser 2.2.1 + loopback synthetic API/Vite。验证账户 UI 请求/交互反馈，不连接数据库、Redis 或真实账户；删除仅作用于内存 fixture。

# 2026-12-12 QA-22 ADMIN 教学目录加载失败与恢复

- `qa22-admin-catalog-populated-2026-12-12.png`：四类目录各返回一条 synthetic row。
- `qa22-admin-catalog-loading-2026-12-12.png`：课程目录请求延迟期间，全局 polite loading 可见，四类旧行清空，计数显示“数量未知”。
- `qa22-admin-catalog-failure-2026-12-12.png`：课程端点返回 503 后显示持久 alert；四张表旧行清空，计数保持未知；表格以“目录暂时无法读取”解释状态，不呈现成功空目录。
- `qa22-admin-catalog-retry-keyboard-2026-12-12.png`：从页面起点实际 Tab 到唯一“重试”，computed outline 为 `2px solid rgb(127, 36, 27)`、offset 2px。
- `qa22-admin-catalog-recovered-2026-12-12.png`：Enter 重试后四个目录各自恢复一行、计数各为“1 项”、错误消失。
- ego-browser 2.2.1、synthetic ADMIN、loopback Vite/API；不连接真实 API/账号、DB 或 Redis。该切片不覆盖目录表单校验、session expiry 或整个 QA-22。

## 2026-12-12 ADMIN Teaching Catalog Detail Failure and Validation

- `qa22-admin-catalog-detail-failure-2026-12-12.png`: a one-shot synthetic 503 on the selected department detail GET closes the incomplete editor, displays the API error toast, retains the four directory rows, and returns actual focus to the originating “详情 / 编辑” row button.
- `qa22-admin-catalog-detail-loaded-2026-12-12.png`: reopening the same stable-ID detail loads the department record and editable name.
- `qa22-admin-catalog-detail-validation-2026-12-12.png`: clearing the department name and saving receives synthetic 400; the editor stays open with its draft intact and displays “资料名称不能为空”.
- `qa22-admin-catalog-detail-escape-2026-12-12.png`: Escape closes the editor and restores a visible focus ring to its original row trigger.
- ego-browser 2.2.1, synthetic ADMIN, local Vite/API; no real account/API, database, Redis, or catalog writes. The session also retained the list-level loading/failure/retry evidence above. This covers the tested UI error/keyboard slices, not real API optimistic concurrency or all resource-type validations.

## 2026-12-10 ADM-09 学生资料编辑与账户替换真实 API 路径

- ego-browser 2.2.1 used the real student-maintenance page on Vite 5191 and Spring Boot test profile, backed by disposable MySQL 9.6 schema `stu_stage4_test_adm09editreplace20261210`/33318 and isolated Redis/16406. Records used synthetic `EDIT-*` identifiers; authentication was a locally signed ADMIN bearer.
- In the UI, the profile changed from `EDIT-STUDENT-01` / “Before Edit” / “Before Major” / Class A to `EDIT-STUDENT-02` / “Edited Student” / “QA Major Updated” / Class B. SQL confirmed the profile fields and class, the linked old account's business number and display name were synchronized, `auth_version` advanced 0→1, and class counts changed Class A=0/Class B=1.
- The UI replaced the linked account with the separate unbound account `EDIT-REPLACEMENT-01`. SQL confirmed the profile points to the replacement, the old account was unlinked and version advanced 1→2, the new account points back and version advanced 0→1. Bearers from both pre-replacement versions returned HTTP 401 from `/api/v1/me/profile`.
- Screenshots: [edited profile and destination class before save](qa22-admin-student-edit-realapi-before-save-2026-12-10.png), [replacement account selected](qa22-admin-student-replacement-realapi-selected-2026-12-10.png), [replacement binding loaded after save](qa22-admin-student-replacement-realapi-success-2026-12-10.png).
- This verifies the listed real API UI writes for one fixture. Other ADM-09 conflict/concurrency paths, full SYS-01, and QA-22 remain open. Disposable schema and app services were stopped/dropped; shared MySQL/Redis were not used.

## 2026-12-09 QA-22 ADMIN 管理目录分页、弹窗与学生档案批次表单

- ego-browser 2.2.1 检查真实 Vue/Vite 页面，后端使用本地 loopback mock API，浏览器实际 viewport 为 1348×663；未连接数据库/Redis/真实账户，也未提交业务写入。
- 账户目录 fixture 共 26 条，首屏显示 20 条，下一页显示余下 6 条且总数保持 26；按用户名筛选后总数与结果均为 1。账户详情弹窗 8 次 Tab 均留在弹窗内，Escape 关闭并将焦点返回触发按钮。
- 教学资料页面展示学院、班级、课程、学期目录。搜索 Review 后四类目录仍显示匹配项；学院详情/编辑弹窗 Tab 留在弹窗内，Escape 关闭并归还焦点。删除学院先显示目标名称与关联保护提示；Escape 取消后四目录仍存在。
- 学生维护弹窗展示资料、绑定和删除区域；8 次 Tab 均留在弹窗内，Escape 关闭并返回“维护档案”按钮。批量建档表单可增加并移除一行；空表提交显示 `role=alert` 校验，目录数据不变且未调用提交 API。
- Screenshots: [account page 1](qa22-admin-account-pagination-page1-2026-12-09.png), [account page 2](qa22-admin-account-pagination-page2-2026-12-09.png), [account dialog keyboard](qa22-admin-account-dialog-keyboard-2026-12-09.png), [account dialog closed](qa22-admin-account-dialog-escape-closed-2026-12-09.png), [teaching catalogs](qa22-admin-teaching-catalogs-2026-12-09.png), [catalog detail keyboard](qa22-admin-catalog-detail-keyboard-2026-12-09.png), [catalog delete confirmation](qa22-admin-catalog-delete-confirm-2026-12-09.png), [student maintenance page](qa22-admin-student-maintenance-page-2026-12-09.png), [student maintenance dialog keyboard](qa22-admin-student-maintenance-dialog-keyboard-2026-12-09.png), [batch validation](qa22-admin-student-batch-validation-2026-12-09.png).
- This is synthetic frontend evidence only. It does not establish real-API browser integration or close other QA-22 roles/pages/states. Window-size variation is not a blocker per the user clarification.

## 2026-12-09 ADMIN 管理页真实 API 浏览器联调

- Environment: ego-browser 2.2.1, Vite 5191 proxying to local Spring Boot 8080 (`test` profile), isolated MySQL 9.6 port 33318/schema `stu_stage4_test_realapiui20261209`, isolated Redis 16406. The browser used a locally signed synthetic ADMIN bearer; all fixture records use `UI-REALAPI-*`. Actual viewport was 1348×663. No shared MySQL/Redis writes and no production services.
- Account screenshots: [page 1](qa22-admin-accounts-realapi-page1-2026-12-09.png), [page 2](qa22-admin-accounts-realapi-page2-2026-12-09.png), [filtered result](qa22-admin-accounts-realapi-filter-2026-12-09.png), [details dialog keyboard loop](qa22-admin-accounts-realapi-dialog-keyboard-2026-12-09.png). The real API returned 26 rows, paged 20+6; keyword search returned the admin row. Eight Tab presses stayed within account details; Escape closed it and returned focus to the trigger.
- Teaching catalog screenshots: [four directories from API](qa22-admin-catalog-realapi-2026-12-09.png), [college details](qa22-admin-catalog-realapi-dialog-2026-12-09.png), [delete confirmation](qa22-admin-catalog-realapi-delete-confirm-2026-12-09.png). The API supplied all four seeded records; detail showed the real name. Tab stayed inside the dialog and Escape returned focus. Delete confirmation was canceled; rows remained.
- Student screenshots: [directory](qa22-admin-students-realapi-2026-12-09.png), [maintenance dialog](qa22-admin-student-realapi-maintenance-2026-12-09.png), [class transfer](qa22-admin-student-realapi-transfer-2026-12-09.png), [bound-profile delete rejection](qa22-admin-student-realapi-delete-protected-2026-12-09.png), [batch create success](qa22-admin-student-realapi-batch-created-2026-12-09.png). The real API rejected deleting the bound profile with `STUDENT_ACCOUNT_BOUND` and preserved the record. Batch creation added one fixture profile; SQL confirmed it and confirmed Class A headcount rose from 1 to 2. Transferring that profile to Class B changed the census from Class A=2/Class B=0 to Class A=1/Class B=1.
- Scope: this is real API/database browser evidence for the listed ADMIN paths. It does not complete other ADM workflows, other-role data scope, or the QA-22 page/state/keyboard matrix. The disposable schema and services were removed after capture; shared 3306/6379 were untouched.

## 2026-12-09 ADM-09 学生账户绑定/解绑真实 API 浏览器路径

- ego-browser 2.2.1 exercised the actual RoleWorkspace against Spring Boot `test` profile and disposable MySQL schema `stu_stage4_test_adm09bind20261209`/33318 with isolated Redis 16406. Browser authentication used a locally signed synthetic ADMIN bearer; fixture values use `ADM09B-*` only.
- The admin selected unbound account `adm09b-unbound` for `ADM09B-FREE` and submitted the UI binding action. SQL verified `student_profile.account_id=3`, `iam_account.student_id=2`, and account `auth_version=1`.
- After reload, the UI displayed the bound account. Clearing the account selector and submitting “解除绑定” succeeded. SQL verified both relation fields NULL and `auth_version=2`; a bearer issued with the pre-bind version 0 received HTTP 401 from `/api/v1/me/profile`.
- Screenshots: [selected account before binding](qa22-admin-student-bind-realapi-selected-2026-12-09.png), [bound state](qa22-admin-student-bound-realapi-2026-12-09.png), [cleared selection before unbinding](qa22-admin-student-unbind-realapi-selected-2026-12-09.png), [reloaded unbound state](qa22-admin-student-unbound-realapi-2026-12-09.png). UI updates after API completion; final state was confirmed after the dialog closed/reloaded.
- The disposable schema was dropped and the dedicated MySQL instance was shut down. This closes one real API bind/unbind browser path, not every ADM-09 scenario.

## 2026-12-09 TEACHER / COUNSELOR / STUDENT 真实 API 范围与键盘验收

- Same isolated real application fixture as the preceding section, with an added Class B, Course B, a second student profile, teacher grants for Class A ∩ Course A, and counselor assignment to Class A. Three grades were created through `POST /api/v1/grades/batch`: Student A/Course A (authorized intersection), Student A/Course B (course outside teacher grants), and Student B/Class B/Course A (class outside teacher grants).
- TEACHER real UI showed only Student A/Course A, one row; `/scope/options` exposed only Class A and Course A. COUNSELOR UI showed both Class A grades, two rows, with no grade-entry panel; options exposed Class A and no courses. STUDENT UI exposed only own navigation and two own grades; its page showed no write controls. The other student's Class B grade did not appear.
- Direct real API checks returned TEACHER 403 `ROLE_REQUIRED` for single-term and all-terms rankings and 403 `FORBIDDEN` for ADMIN accounts. COUNSELOR received 200 for Class A ranking, 403 `SCOPE_DENIED` for Class B ranking, and 403 `FORBIDDEN` for grade import template. STUDENT received 200 with exactly two own grades and 403 `FORBIDDEN` for student directory administration and import template.
- STUDENT's workspace navigation contains Overview, My Grades, AI Assistant and Profile, with no student-directory page. The shared `GET /students` query is not a directory denial: `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging` verifies it returns exactly the authenticated student's own profile. Other-profile administration remains a separate ADMIN-only `/admin/students` route and is denied to STUDENT.
- Keyboard traversal from page start to the grade-list Filter button showed a visible 2px focus outline for all three roles. Teacher had a grade-entry panel; counselor and student did not. Screenshots: [teacher student directory](qa22-teacher-students-realapi-scope-2026-12-09.png), [teacher grades and focus](qa22-teacher-realapi-grades-keyboard-filter-2026-12-09.png), [counselor grades and focus](qa22-counselor-realapi-grades-keyboard-filter-2026-12-09.png), [student self grades and focus](qa22-student-realapi-grades-keyboard-filter-2026-12-09.png).
- This is one isolated scope fixture, not the complete endpoint × role matrix. Window-size variation is not a blocker per user clarification.
- Student Directory is N/A as a separate UI page: the actual STUDENT screenshot shows no directory navigation, and `RoleWorkspace.vue` defines only Overview/My Grades/AI Assistant for STUDENT (Profile remains in the account area). There is no client router/direct page path. The shared real API `GET /students` returns exactly the bound student's own profile, as asserted by `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging`; it does not list other students. `/admin/students` is a separate ADMIN-only profile-maintenance route and is denied to STUDENT. Existing real-API screenshot was visually rechecked for the navigation and own-grade view on 2026-12-14.

# Stage 5B Admin Student Directory Empty Result Review (2026-12-02)

## QA-22 Admin Overview Snapshot Loading, Failure, Retry and Live Announcement (2026-12-08)

- ego-browser synthetic ADMIN on a loopback API showed a delayed overview snapshot request, then a 503, then a successful retry. During loading, all four metrics showed dashes and an explicit role=status / aria-live=polite message announced “正在读取概览…”. After 503 the status message disappeared, a persistent alert and retry appeared, and old metrics/course data were absent. Tab reached Retry with a visible 2px focus ring. After Enter, the alert cleared and the synthetic snapshot metrics (2 records, weighted average 85, GPA 3.5, pass rate 100%) and course row returned.
- The review found the loading state had only a spinner and no live announcement; RoleWorkspace.vue now renders a polite live status while the overview request is active.
- Screenshots: loading (qa22-admin-overview-snapshot-loading-2026-12-08.png), failure (qa22-admin-overview-snapshot-failure-2026-12-08.png), retry keyboard focus (qa22-admin-overview-retry-keyboard-2026-12-08.png), recovered (qa22-admin-overview-snapshot-recovered-2026-12-08.png). Synthetic ADMIN only; no DB/Redis or real account. Other role/page QA-22 paths remain open.

## QA-22 Admin Account Refresh Stale-Row Fix (2026-12-08)

- ego-browser synthetic ADMIN account list initially showed three rows. While a delayed refresh was pending, the page showed “正在读取” but retained the old rows. RoleWorkspace.vue now clears the account rows/count/options at request start.
- After the fix, loading showed no rows; the following 503 showed the persistent alert, unknown count, unavailable-data message, and retry; Retry restored three synthetic rows. Tab focus on the role filter showed a blue inset focus indicator.
- Screenshots: loading (qa22-admin-accounts-retry-loading-2026-12-08.png), failure (qa22-admin-accounts-retry-failure-2026-12-08.png), recovered (qa22-admin-accounts-retry-recovered-2026-12-08.png), keyboard focus (qa22-admin-accounts-retry-keyboard-2026-12-08.png). Loopback synthetic only; other QA-22 pages/roles remain open.

## QA-22 Student Own-Grades Expired Session (2026-12-07)

- A synthetic STUDENT `/me/grades` 401 returned to login, removed local token/user, retained the login identifier, cleared password/CAPTCHA input, announced expiry, and fetched a fresh CAPTCHA.
- Screenshot: [student expired-session recovery](qa22-student-own-grades-session-expired-2026-12-07.png). Synthetic student route only; other QA-22 expiry states remain open.

## QA-22 Student Own-Grades Keyboard and Read-Only Scope (2026-12-07)

- Synthetic STUDENT Tab moved from the term selector to Filter and then the grade table scroll region; focus remained visible. The student page contained own summary/grade only and did not expose teacher filters or write/export actions.
- Screenshots: [Filter focus](qa22-student-own-grades-keyboard-filter-focus-2026-12-07.png), [table focus](qa22-student-own-grades-keyboard-table-end-2026-12-07.png). One synthetic student page only; full role/page keyboard matrix remains open.

## QA-22 Student Own Grades States (2026-12-07)

- Synthetic STUDENT initially saw one own grade and summary; reload showed loading with stale data cleared; 503 produced persistent error/unknown count; retry restored a successful empty result with zero rows.
- Screenshots: [loading](qa22-student-own-grades-loading-2026-12-07.png), [failure](qa22-student-own-grades-failure-2026-12-07.png), [retry to empty](qa22-student-own-grades-recovered-empty-2026-12-07.png). This covers one synthetic STUDENT page flow, not all QA-22 states.

## QA-22 Admin Student Detail Link Focus Contrast (2026-12-07)

- The focused “成绩详情” primary link originally inherited white text from the filled-primary button rule while keeping a transparent background. It now uses a dark link color; ego-browser measured 6.10:1 against the white panel and showed the 2px focus outline.
- Screenshot: [focused detail link after contrast fix](qa22-admin-students-detail-button-focus-contrast-fixed-2026-12-07.png). Synthetic admin page only.

## QA-22 Admin Student Directory States (2026-12-07)

- On ADMIN's synthetic student route, delayed loading showed unknown count; the next 503 kept an alert and retry, unknown count, unavailable-data empty message, and no rows; retry recovered one synthetic student record.
- Screenshots: [loading](qa22-admin-students-loading-2026-12-07.png), [failure](qa22-admin-students-failure-2026-12-07.png), [retry recovery](qa22-admin-students-recovered-2026-12-07.png). This is one synthetic admin student-directory path; other admin pages/states remain open.

## QA-22 Counselor Student Directory States (2026-12-07)

- Synthetic COUNSELOR class-student request showed loading then 503 failure with an alert/retry, unknown count, and unavailable message. Retry recovered one synthetic student from the assigned class.
- Screenshots: [loading](qa22-counselor-students-loading-2026-12-07.png), [failure](qa22-counselor-students-failure-2026-12-07.png), [retry recovery](qa22-counselor-students-recovered-2026-12-07.png). Loopback-only; no DB/Redis. Other counselor states and remaining QA-22 coverage stay open.

## QA-22 Teacher Student Directory Session Expired (2026-12-07)

- A synthetic TEACHER student-directory 401 returned to login, cleared token/user and secret inputs, preserved the identifier, displayed the expiry message and loaded a fresh CAPTCHA.
- Screenshot: [teacher student directory expired-session recovery](qa22-teacher-students-session-expired-2026-12-07.png). This is one synthetic role/page path only; other QA-22 expiry states remain open.

## QA-22 Teacher Student Directory States (2026-12-07)

- A delayed synthetic TEACHER student-list request showed an explicit loading status. The following 503 retained an alert/retry, marked the count unknown, and showed unavailable data with no stale rows. Retry returned a successful empty result and the view changed to zero records plus its normal empty message. Tab traversed search, class filter, and Filter with visible focus.
- Screenshots: [loading](qa22-teacher-students-loading-2026-12-07.png), [failure](qa22-teacher-students-failure-2026-12-07.png), [retry to empty](qa22-teacher-students-recovered-empty-2026-12-07.png), [keyboard focus](qa22-teacher-students-filter-keyboard-focus-2026-12-07.png). Synthetic teacher state only; no DB/Redis; does not complete QA-22.

## QA-22 Admin Foundation Dialog Keyboard Flow (2026-12-07)

- Synthetic ADMIN opened “新增学院”; focus started on the dialog container, Tab cycled through close, text field, Cancel, Save, and stayed inside; Escape from Save closed the dialog and restored focus to the opening action.
- Screenshots: [open](qa22-admin-foundation-dialog-open-2026-12-07.png), [Tab cycle](qa22-admin-foundation-dialog-tab-cycle-2026-12-07.png), [Escape returns focus](qa22-admin-foundation-dialog-escape-return-2026-12-07.png). The form was not saved. This verifies one dialog, not the full QA-22 matrix.

## QA-22 Admin Account Import Template 401 (2026-12-07)

- A synthetic ADMIN template download returned 401 through the shared Blob handler. The app returned to login, cleared token/user, retained the identifier, cleared password/CAPTCHA answer, announced expiry, and requested a fresh challenge.
- Screenshot: [template download expired-session recovery](qa22-admin-account-template-session-expired-2026-12-07.png). This synthetic 401 path does not test 400 template errors or complete QA-22.
- A separate synthetic `INVALID_TEMPLATE_FILTER` 400 kept the account directory visible and rendered the server-provided message in the toast: [template error](qa22-admin-account-template-invalid-request-2026-12-07.png). This is a frontend presentation fixture only, not a claim about the production template API's error contract.

## QA-22 Admin Account Export Error and Expired Session (2026-12-07)

- Synthetic ADMIN account export returned 400 `INVALID_ROLE`, displaying the server prompt while keeping the account directory visible. A subsequent 401 returned to login, retained the identifier, cleared password/CAPTCHA inputs, announced expiry, and refreshed the challenge image.
- Screenshots: [400 export filter error](qa22-admin-account-export-invalid-filter-fixed-2026-12-07.png), [401 session recovery](qa22-admin-account-export-session-expired-fixed-2026-12-07.png). This covers one synthetic ADMIN export path; other page/role states remain open.

## QA-22 Teacher Grade Export Errors (2026-12-07)

- Synthetic TEACHER export returned 400 and then 401. The 400 server message remained readable while the grade page stayed open; the 401 returned to login, kept the identifier, cleared password/CAPTCHA answer, announced expiry, and loaded a fresh CAPTCHA image. Error JSON arrives as a Blob for Axios binary download requests; the view now decodes it and routes 401 through session recovery.
- Screenshots: [400 filter error](qa22-teacher-grade-export-invalid-filter-fixed-2026-12-07.png), [401 session recovery](qa22-teacher-grade-export-session-expired-fixed-2026-12-07.png). Synthetic teacher flow only; no actual export data or real account.

## QA-22 Teacher Grade Session Expired (2026-12-07)

- A synthetic TEACHER `/grades` request returned 401. The app cleared token and user, retained the login identifier, cleared password/CAPTCHA input, announced expiry, and fetched a fresh challenge.
- Screenshot: [teacher expired-session recovery](qa22-teacher-grades-session-expired-2026-12-07.png). This synthetic teacher workflow does not establish expiry states for other roles/pages or full QA-22.

## QA-22 Teacher Batch Grade Dialog Focus and Escape (2026-12-07)

- The synthetic TEACHER batch-entry dialog initially focused its container. After the open transition, the first student selector input receives focus. Tab advances through fields/actions and wraps inside the dialog; Shift+Tab from the first field reaches the dialog close control. Escape closes the dialog and restores focus to the “批量录入” trigger with a visible outline. With the student options popup open, the first Escape closes the popup and the next Escape closes the dialog. No batch was submitted.
- Screenshots: [first student field focused](qa22-teacher-batch-dialog-student-focused-2026-12-07.png), [Tab sequence](qa22-teacher-batch-dialog-tab-sequence-2026-12-07.png), [Shift+Tab close control](qa22-teacher-batch-dialog-shift-tab-wrap-2026-12-07.png), [options popup](qa22-teacher-batch-student-dropdown-open-2026-12-07.png), [Escape returns to trigger](qa22-teacher-batch-dialog-focus-return-2026-12-07.png). One synthetic role/dialog path only; other QA-22 paths remain open.

## QA-22 Counselor Student Grade Detail Dialog Escape (2026-12-07)

- From the synthetic COUNSELOR student list, the grade detail dialog showed the student's summaries and records. Escape closed it and returned focus to the original “成绩详情” row button; ego-browser confirmed the visible focus outline.
- Screenshots: [dialog open](qa22-counselor-student-detail-dialog-open-2026-12-07.png), [Escape and focus returned](qa22-counselor-student-detail-dialog-escape-2026-12-07.png). This is one synthetic counselor flow; the remaining QA-22 dialogs/pages are not implied complete.

## QA-22 AI Grade Confirmation Keyboard Focus (2026-12-07)

- Synthetic TEACHER confirmation dialog initially focused its dialog container rather than the current-password input. After focusing the input on dialog-open completion, ego-browser measured active element `#ai-write-current-password`; Escape then closed the visible dialog and restored focus to the invoking button. No password was entered and no write endpoint was called.
- Screenshots: [password input focused on open](qa22-teacher-write-confirm-password-focused-2026-12-07.png), [Escape restores trigger focus](qa22-teacher-write-confirm-focus-return-fixed-2026-12-07.png). This is one synthetic dialog/role flow and does not complete QA-22.

## QA-22 Counselor Grade Empty and Failure States (2026-12-07)

- Counselor grades returned a successful empty response, then a synthetic 503. The error state showed a persistent alert, unknown count, unavailable-data message, and retry action; keyboard traversal reached each grade filter and the filter button with visible focus. Screenshots: [empty](qa22-counselor-grades-empty-2026-12-07.png), [failure](qa22-counselor-grades-failure-fixed-2026-12-07.png).
- After the CSS change, ego-browser measured `rgb(127, 36, 27)` on `rgb(255, 244, 242)` (8.97:1 contrast): [fixed contrast failure](qa22-counselor-grades-failure-contrast-fixed-2026-12-07.png). Clicking Retry cleared the alert and restored the successful zero-record empty state: [retry recovered](qa22-counselor-grades-retry-recovered-2026-12-07.png). The local stub was adjusted because its original behavior returned 503 forever after the first empty response. This counselor-only synthetic evidence does not close QA-22.

## QA-22 Admin Account Empty, Loading, and Expired States (2026-12-07)

- An unmatched account search produced a successful empty result and zero count: [empty](qa22-admin-accounts-empty-2026-12-07.png).
- During a delayed synthetic account response, the page showed an accessible loading status, loading count, and loading table message: [loading](qa22-admin-accounts-loading-2026-12-07.png).
- A 401 returned the user to login, preserved the identifier, cleared password and CAPTCHA answer, announced expiry, and fetched a fresh CAPTCHA; visible keyboard focus was checked: [expired recovery](qa22-admin-accounts-session-expired-fixed-2026-12-07.png).
- Actual viewport was 888×640, document width matched. These are synthetic ADMIN-only states; they do not verify other role/page states or complete QA-22.

## QA-22 Account Successful Empty Result (2026-12-07)

- An unmatched keyword in the ADMIN account directory returned a successful empty result. The page showed “没有匹配的账户”, a zero count, and kept the local table scroll container. Actual viewport was 888×640 and the document did not widen. Screenshot: [successful empty state](qa22-admin-accounts-empty-2026-12-07.png).
- `qa22-admin-accounts-loading-2026-12-07.png` is not accepted evidence: it captured the old empty view while an attempted delayed request had not been visibly confirmed. Deletion was rejected by automatic approval review, so do not cite that file as a verified loading state.

## QA-22 Account Page Expired Session Recovery (2026-12-07)

- From an ADMIN synthetic workspace, an account search triggered a synthetic 401. The page returned to login, retained the identifier, cleared password and CAPTCHA answer, showed an expiry alert, and loaded a fresh CAPTCHA without page reload.
- Tab from the retained identifier moved to the password input with visible focus. At the actual 888×640 viewport, document width remained 888.
- Screenshot: [expired-session recovery](qa22-admin-accounts-session-expired-fixed-2026-12-07.png). This synthetic API check covers only this ADMIN flow; no real authentication backend or database was used.

## SYS-02 Account Directory Failure and Recovery (2026-12-06)

- On a local Vite page backed only by a synthetic API stub, the account list's GET alternated between success and HTTP 503. The browser showed a persistent alert and retry action, cleared old rows, labeled the total as unknown, and used an unavailable-data empty state. Retry restored three synthetic rows.
- Screenshots: [failure state](admin-account-refresh-error-current-2026-12-06.png) and [recovered state](admin-account-refresh-recovered-current-2026-12-06.png).
- Actual browser dimensions were 888×1024; document width was 888. The account table's local scroller measured 580px client width and 980px scroll width. This evidence covers only this page and state transition. Window-size variation is not a blocker for the current task; no other role, page, or state is implied.

## Isolated Four-Role Core Flow (2026-12-03)

- Environment: disposable MySQL at `127.0.0.1:33306`, isolated schema `stu_stage4_test_20261203ui`, Redis `127.0.0.1:16398`, Spring API `8189`, Vite `5175` proxying only to that API. All new business rows use `QA-20261203` identifiers. No shared database/Redis records were used.
- ADMIN created a department, class, term, course, student profile, teacher, and counselor through the actual UI. ADMIN recorded 88/3 credits; the grade row showed GPA 3.7, student detail showed arithmetic/weighted average 88 and rank 1, and Overview showed one record, GPA 3.7, and 100% pass rate.
- ADMIN created a second, ungranted course and recorded 92/3 credits for the same student. After separate real UI logins, TEACHER (class + only first course grants) saw just the 88 row and the authorized class student; COUNSELOR (assigned class only) saw the student and both rows read-only; STUDENT saw only own navigation and both own rows, with 90 weighted average, GPA 3.85, six credits, and rank 1. These account-scope differences were exercised through the application and its real API.
- Actual viewport for all screenshots was 1681x788; document width equaled viewport. Screenshots: `admin-accounts-1681x788-2026-12-03.png`, `admin-students-1681x788-2026-12-03.png`, `admin-teaching-1681x788-2026-12-03.png`, `admin-grades-1681x788-2026-12-03.png`, `teacher-grades-1681x788-2026-12-03.png`, `teacher-students-1681x788-2026-12-03.png`, `teacher-scope-1681x788-2026-12-03.png`, `counselor-students-1681x788-2026-12-03.png`, `counselor-grades-1681x788-2026-12-03.png`, and `student-grades-1681x788-2026-12-03.png`.
- Counselor keyboard Tab moved from search to class filter, Filter button, and grade detail. Filter and detail computed 2px solid outlines; evidence: `counselor-filter-focus-1681x788-2026-12-03.png`.
- At the time of this 2026-12-03 pass, `Browser.setWindowBounds` did not change the actual page viewport (1681x788); that pass did not establish the listed viewport sizes. Subsequent user clarification removed window-size variation as a blocker. Current QA-22 evidence below covers selected failure and keyboard states only; other page states and real provider flows remain open.
- Temporary services remain available, and the current agent-owned task space is on the counselor grade page. Do not clean up the isolated fixtures until the UI task is finished; then drop only the exact disposable schema and stop only processes created for this run.

## Isolated Login Page Continuation (2026-12-03)

- ego-browser 0.6.4.28 opened a fresh agent-owned TaskSpace against Vite 5175 and Spring Boot 8189. The backend uses a fresh synthetic-only Stage 4 schema on the disposable MySQL server at 127.0.0.1:33306 and isolated Redis 16398. A synthetic ADMIN was created through the documented local initializer; no shared `stu_system` record was changed.
- The actual browser viewport measured 1693x800, and document width matched it. Login, username, password, CAPTCHA, refresh, and submit controls were present. Refresh changed the CAPTCHA image. Tab order reached password, CAPTCHA, refresh, and submit; refresh and submit had solid computed outlines.
- Screenshots: [login page with CAPTCHA blurred](login-current-2026-12-03.png), [form prepared for human CAPTCHA entry](login-ready-for-human-captcha-2026-12-03.png). Neither image preserves the CAPTCHA answer.
- Viewport emulation is unsupported by the available ego-browser Page API in this environment; this is not evidence for 1440x900, 1280x800, or 768x1024. The task space was handed to the user because CAPTCHA requires human interaction. The browser run is incomplete pending the user's login and continuation.

## Scope and environment

- ego-browser 0.6.4.28, authenticated ADMIN in the local Vite 5173 / Spring Boot 8080 app, signed in through the existing browser profile. The UI used the local `stu_system` data scope; no account, grade, or grant changes were made.
- The student directory initially showed two rows. A synthetic nonmatching search `QA22-no-match-20261202` returned `0 条记录` and `当前范围内没有学生`.
- ego-browser viewport emulation through CDP was applied within each script round. At 1440x900, 1280x800, and 768x1024, `document.documentElement.scrollWidth` equaled `innerWidth` and the empty state remained visible.
- Tab moved from the search field to the class filter and then the Filter button. The Filter button showed a solid 2px focus outline; the class filter showed a contrasting focused border. Screenshots are captured with no student rows:
  - [1440x900 empty state](admin-students-empty-1440x900-2026-12-02.png)
  - [1440x900 Filter button focus](admin-students-empty-keyboard-focus-1440x900-2026-12-02.png)
  - [1440x900 class filter focus](admin-students-empty-class-focus-1440x900-2026-12-02.png)
  - [1280x800 empty state](admin-students-empty-1280x800-2026-12-02.png)
  - [768x1024 empty state](admin-students-empty-768x1024-2026-12-02.png)

## Data caveat

The same ADMIN session previously showed 1 grade record in Overview, while the unfiltered grade page showed 2 records and the unfiltered student directory showed 2 students. These counts differ across views in the current local shared development dataset. No records were changed. This is recorded as an unresolved data consistency observation; no product defect is claimed until the figures are checked in an isolated fixture.

This review covers one ADMIN page's filtered empty state and focus. It does not cover other roles, API failure, permission denial, expired login, or the full QA-22 matrix.
# 2026-12-09 ADMIN 账户生命周期合成浏览器证据

- `qa22-admin-account-detail-2026-12-09.png`：合成账户详情字段及操作面板。
- `qa22-admin-account-edit-controls-2026-12-09.png`：资料、角色、状态和密码操作成功后的页面提示。
- `qa22-admin-account-deleted-from-list-2026-12-09.png`：确认软删除后账户目录从 2 条变为 1 条。
- 使用 ego-browser 2.2.1 + loopback synthetic API/Vite。验证账户 UI 请求/交互反馈，不连接数据库、Redis 或真实账户；删除仅作用于内存 fixture。


# 2026-12-10 ADM-15 学期趋势合成 ADMIN 概览证据

- `qa22-admin-semester-trend-synthetic-2026-12-10.png`：RoleWorkspace 概览呈现合成的两个按学期排序趋势行，含平均分、GPA、及格率、记录数和有成绩学生数。ego-browser 2.2.1 at 1348×663; document width 1348. Synthetic loopback API only; no real API, database, Redis, or real account.

# 2026-12-10 QA-22 登录验证码与键盘状态

- `qa22-login-captcha-error-keyboard-2026-12-10.png` 与 `qa22-login-captcha-retry-2026-12-10.png`：本地 API 不可用时的错误态和刷新操作后仍无法获取验证码。
- `qa22-login-captcha-loaded-2026-12-10.png`：启动隔离测试 API 后整页重载，显示验证码图片且错误提示消失。
- `qa22-login-keyboard-flow-2026-12-10.png`：Tab 顺序验证用户名、密码、验证码、刷新验证码、提交。截图时浏览器 1348×663；输入框的 Element Plus 聚焦边框可见。
- 上述登录图来自 ego-browser 2.2.1 当前本地 Vue 页面，验证码恢复使用隔离 MySQL/Redis 测试服务；本组未测试登录提交，401 会话恢复由下一条截图单独记录。窗口尺寸仅记录实际值，不作为验收阻塞。
- `qa22-expired-session-recovery-2026-12-10.png`：真实本地 Spring API 对无效 synthetic bearer 返回 401 后，旧会话清理、用户名保留、密码为空、过期提示可见，真实验证码图像加载。1348×663；一次性 schema/Redis 已清理，未提交登录。

# 2026-12-10 QA-22 概览加载与结算状态

- `qa22-admin-overview-loading-2026-12-10.png`：合成 ADMIN 概览的 summary API 延迟 1.5 秒时，出现“正在读取概览”状态文案。
- `qa22-admin-overview-settled-2026-12-10.png`：请求完成后播报消失，统计、课程/区间数据及两行学期趋势出现。ego-browser 2.2.1，实际 1348×663；synthetic loopback API/Vite，无真实 API/数据库/账户。

# 2026-12-10 QA-22 ADMIN 账户刷新加载状态

- `qa22-admin-accounts-refresh-loading-2026-12-10.png`：目录已有两项并切换离开后重入；第二次 API 响应延迟期间旧行已消失、计数为“正在读取…”，页面和表格加载提示可见。
- `qa22-admin-accounts-refresh-settled-2026-12-10.png`：延迟响应完成后两行和计数恢复。ego-browser 2.2.1 at 1348×663；synthetic loopback API/Vite，仅 UI 行为，无真实账户/数据库。

# 2026-12-10 QA-22 STUDENT 个人中心状态

- `qa22-student-profile-avatar-fallback-2026-12-10.png`：synthetic STUDENT 的 `/me/avatar` 返回 503 后，工作区和本人资料仍加载、联系方式为空、默认头像显示，只有一条“头像暂时无法读取”warning。
- `qa22-student-profile-contact-save-failure-2026-12-10.png`：合成联系方式保存 API 返回 400 后显示错误，email/phone 输入值保留且 token 仍有效。
- `qa22-student-profile-keyboard-focus-2026-12-10.png`：从 email 输入连续 Tab 至 phone、检查邮箱、检查手机号、保存联系方式；最后保存按钮显示可见 focus outline。
- `qa22-student-profile-password-verification-locked-2026-12-10.png`：合成密码验证返回 429 锁定说明；token 仍有效，截图中的当前密码字段已清空。
- ego-browser 2.2.1、synthetic STUDENT ID 9701、实际 viewport/document width 1348×663/1348。所有 API 仅 loopback synthetic fixture；不连接 MySQL/Redis、无真实身份或数据。

# 2026-12-10 QA-22 TEACHER 个人中心状态

- `qa22-teacher-profile-avatar-recovery-2026-12-10.png`：synthetic TEACHER 的头像 API 返回 503 后仍可进入个人中心，默认头像显示、`qa-teacher` 身份和 token 保留。
- `qa22-teacher-profile-contact-save-failure-2026-12-10.png`：联系方式 PATCH 返回 400；错误提示出现，邮箱和手机号输入值保留，身份 token 不变。
- `qa22-teacher-profile-keyboard-save-focus-2026-12-10.png`：从邮箱输入连续 Tab 至手机号、检查邮箱、检查手机号、保存联系方式；三个按钮焦点轮廓均为 `solid 2px`，截图停在保存按钮。
- `qa22-teacher-profile-password-lock-2026-12-10.png`：密码验证返回 429 锁定；提示可见，个人中心仍在、token 保留。
- ego-browser 2.2.1，实际 viewport 1348×663；synthetic API/Vite loopback fixture，无真实账户、API、MySQL或Redis。窗口尺寸差异不是阻塞条件。

# 2026-12-10 QA-22 COUNSELOR 成绩页状态与键盘

- `qa22-counselor-grades-populated-2026-12-10.png`：synthetic COUNSELOR 首次读到一条负责范围内成绩。
- `qa22-counselor-grades-refresh-loading-2026-12-10.png`：离开后重新进入成绩页，延迟响应期间 status 播报和表格加载文案出现；旧成绩行已清空。
- `qa22-counselor-grades-refresh-settled-2026-12-10.png`：延迟请求完成，一行记录恢复。
- `qa22-counselor-grades-failure-retry-focus-2026-12-10.png`：后续请求返回 503；错误提示、未知记录数和不可读空态出现，Tab 焦点可达重试且有 `solid 2px` outline。
- `qa22-counselor-grades-retry-empty-2026-12-10.png`：键盘 Enter 执行重试，错误消失并恢复为 `0 条记录` 成功空态。
- `qa22-counselor-grades-filter-keyboard-focus-2026-12-10.png`：Tab 顺序为学期、课程、班级、最低分、最高分、筛选；筛选按钮有可见焦点轮廓。成绩页没有行操作或详情弹窗，Escape 路径不适用于该页面。
- ego-browser 2.2.1，实际 viewport 1348×663；synthetic loopback API/Vite，无真实账户、API、MySQL或Redis。

# 2026-12-10 QA-22 STUDENT 本人成绩页状态与键盘

- `qa22-student-grades-current-populated-2026-12-10.png`：synthetic STUDENT 的本人记录和学期摘要显示一条。
- `qa22-student-grades-current-refresh-loading-2026-12-10.png`：刷新/重入时 status 播报、表格加载文案可见，旧成绩和摘要清空。
- `qa22-student-grades-current-refresh-settled-2026-12-10.png`：加载完成后记录和摘要重新出现。
- `qa22-student-grades-current-failure-retry-focus-2026-12-10.png`：/me/grades 503 后错误 alert、未知记录数和不可读空态出现；Tab 焦点到“重试”按钮，`solid 2px` outline。
- `qa22-student-grades-current-retry-empty-2026-12-10.png`：键盘 Enter 重试后进入 0 条记录的成功空态，摘要列表也清空。
- `qa22-student-grades-current-keyboard-focus-2026-12-10.png`：从学期筛选 Tab 至筛选按钮，焦点轮廓可见。该页无详情弹窗可执行 Escape。
- ego-browser 2.2.1，实际 viewport 1348×663；synthetic loopback API/Vite，无真实用户、数据、MySQL或Redis。

# 2026-12-11 QA-22 ADMIN 个人中心失败恢复与键盘

- `qa22-admin-profile-populated-2026-12-11.png`：synthetic ADMIN 个人资料正常加载，含合成邮箱和手机号。
- `qa22-admin-profile-failure-2026-12-11.png`：`/me/profile` 返回 503 后，页面保留错误提示和重试操作。
- `qa22-admin-profile-retry-keyboard-2026-12-11.png`：从头像菜单按 Tab 到重试，截图显示可见的深红色 2px 轮廓。
- `qa22-admin-profile-recovered-2026-12-11.png`：按 Enter 重试后错误消失，合成联系方式重新显示。
- ego-browser 2.2.1，实际 viewport 1348×663、document width 1333；loopback synthetic API/Vite，不连接真实 API、身份、MySQL 或 Redis。此证据只关闭 ADMIN 个人中心的已执行切片，不代表 QA-22 整体完成。

# 2026-12-11 QA-22 TEACHER 成绩列表加载、错误与宽表

- `qa22-teacher-grades-populated-2026-12-11.png`：合成授权范围的一条成绩与教师成绩录入面板。
- `qa22-teacher-grades-loading-2026-12-11.png`：1.3 秒刷新期间 `role=status` 播报，旧记录清空，计数显示“正在读取…”。
- `qa22-teacher-grades-empty-2026-12-11.png`：成功零记录状态与失败态区分显示。
- `qa22-teacher-grades-failure-2026-12-11.png`：503 后显示持久 alert、“记录数未知”并清空旧行。
- `qa22-teacher-grades-retry-keyboard-2026-12-11.png` 与 `qa22-teacher-grades-recovered-2026-12-11.png`：实际 Tab 到重试（2px outline），Enter 后一条 synthetic 记录恢复。
- 宽表检查发现固定操作列覆盖了成绩列尾端并完全遮住 GPA，因 981px table viewport 容纳不了 1110px 列总宽。各列改为总计 930px 的稳定宽度，并为学号/姓名/课程/学期添加 overflow tooltip。修复后 ego-browser DOM 断言确认 scrollWidth=clientWidth=981、GPA 右边界 1153px、操作列左边界 1153px；截图显示所有值与操作按钮完整可见。页面文档宽 1321px，小于 viewport 1336px。
- ego-browser 2.2.1、loopback synthetic API/Vite，无真实 API/DB/Redis/账号或成绩写入。该组关闭 TEACHER 列表的已测状态和桌面宽表切片，不等同于成绩新增/修改/导入全流程验收。

# 2026-12-11 QA-22 合成登录提交与四角色工作区

- `qa22-login-keyboard-submit-order-2026-12-11.png`：实际 Tab 顺序为用户名/学号/工号、密码、验证码、刷新验证码、进入系统。CAPTCHA 像素已在截图中模糊处理，页面实际加载宽度为 180px。
- `qa22-login-invalid-credentials-recovery-2026-12-11.png`：合成无效账号提交后显示统一“账号或密码无效”，保留标识，清空密码/验证码答案、刷新挑战；未产生 token。图片像素已模糊，截图不含挑战答案。
- `qa22-{admin,teacher,counselor,student}-login-success-synthetic-2026-12-11.png`：各角色通过 synthetic login form 提交进入实际 Vue 工作台，服务端 bearer/user role 与其导航菜单匹配；每轮通过 UI 登出后返回登录页并重新加载挑战。
- Browser API 使用本地确定性 CAPTCHA fixture；真实 API/Redis、真实账户、密码、挑战内容和外部身份服务均未使用。该证据验证 UI 提交与角色页面挂载，不证明真实认证/速率限制安全矩阵。

# 2026-12-11 QA-22 TEACHER 成绩录入必填拒绝

- `qa22-teacher-grade-write-keyboard-save-2026-12-11.png`：从学生选择控件连续按 Tab 到“保存成绩”，有 Element Plus 可见焦点边框。
- `qa22-teacher-grade-write-required-fields-2026-12-11.png`：按 Enter 后合成 API 400 显示必填错误 toast，成绩录入面板仍在且已有行数不变。
- Synthetic API 不写成绩；本条只覆盖必填拒绝和主按钮键盘路径，不覆盖有效创建、版本冲突、批量或文件导入。

# 2026-12-11 QA-22 ADMIN 成绩录入必填拒绝

- `qa22-admin-grade-write-keyboard-save-2026-12-11.png`：实际 ADMIN 合成工作区从学生选择器 Tab 到“保存成绩”，焦点边框可见。
- `qa22-admin-grade-write-required-fields-2026-12-11.png`：空表 Enter 提交 synthetic 400 后显示必填错误，ADMIN 录入表单和一条既有 synthetic 行仍保留。
- 无成绩写入；有效创建、冲突、批量和导入浏览器状态仍开放。

# 2026-12-11 QA-22 TEACHER 成绩录入字段冲突

- `qa22-teacher-grade-write-conflict-2026-12-11.png`：选择合成学生、课程和学期，输入 88 分与 3 学分，按保存后 synthetic API 返回 409；冲突 toast 可见，表单字段保持原值，成绩列表仍为原来一行。
- 未创建或修改成绩；这覆盖用户填写完整后的冲突反馈，不代替真实 API/DB 创建、乐观锁版本冲突、批量或导入路径。

# 2026-12-11 QA-22 四角色个人资料 401 会话恢复

- `qa22-{admin,teacher,counselor,student}-profile-session-expired-2026-12-11.png`：合成已登录角色打开个人中心后，`/me/profile` 返回一次 401；工作区回到登录页，token/user 清除，登录标识保留，密码和验证码答案为空，新验证码图像加载。
- ego-browser 2.2.1 分别以四个 synthetic bearer 检查上述字段与图像 `naturalWidth`；截图中的 CAPTCHA 图像已模糊，未记录挑战答案。Loopback Vite/API，无真实 API、身份、DB 或 Redis。此项仅覆盖前端会话恢复，不代替真实 revoke/authVersion/Redis 故障时序。

# 2026-12-11 QA-22 四角色 Dashboard 学期趋势状态

ego-browser 2.2.1 inspected the actual Vue dashboard separately as ADMIN, TEACHER, COUNSELOR, and STUDENT against the loopback fixture `frontend/qa/qa22-dashboard-roles-api.mjs` and Vite. All identities, facts, scope labels, and responses were synthetic; no database, Redis, real account, or business write was used. Viewport was 1348×663; document width was 1333.

- Each role has six captures: `qa22-{role}-dashboard-trend-populated-2026-12-11.png`, `qa22-{role}-dashboard-trend-loading-2026-12-11.png`, `qa22-{role}-dashboard-trend-empty-2026-12-11.png`, `qa22-{role}-dashboard-trend-failure-2026-12-11.png`, `qa22-{role}-dashboard-trend-retry-keyboard-2026-12-11.png`, and `qa22-{role}-dashboard-trend-recovered-2026-12-11.png`; `{role}` is `admin`, `teacher`, `counselor`, or `student`.
- Populated tables show two ordered terms. ADMIN/TEACHER/COUNSELOR rows each show three records and two scored students per term; STUDENT rows show one record and one student per term. Scope labels match full-campus, teacher grant intersection, counselor assigned class, and student self-only fixture scopes.
- ADMIN/TEACHER/COUNSELOR render term/class/course filters; COUNSELOR course options are empty. STUDENT renders only term filtering. Delayed refresh announces loading and clears old values/rows; empty results show zero records, undefined metrics as dashes, and an empty trend table.
- A 503 shows a persistent alert without stale trend values. Actual keyboard Tab traversal reaches Retry with a visible 2px focus ring; Enter clears the error and restores the synthetic trend rows. The evidence covers these dashboard states only, not the entire QA-22 matrix or a real API browser session.

# 2026-12-11 QA-22 COUNSELOR 个人中心加载、失败与校验

- `qa22-counselor-profile-populated-2026-12-11.png`：合成 Counselor 资料加载出用户名及测试邮箱/手机号。
- `qa22-counselor-profile-loading-2026-12-11.png`：1.3 秒资料延迟时出现 polite loading 状态；旧邮箱和手机号均清空。
- `qa22-counselor-profile-failure-2026-12-11.png`：503 后 persistent alert 和重试可见，之前成功读取的联系方式不残留。
- `qa22-counselor-profile-retry-keyboard-2026-12-11.png` 与 `qa22-counselor-profile-recovered-2026-12-11.png`：从页面起始按 Tab 遍历到重试（2px outline），Enter 后错误清除并重新显示合成资料。
- `qa22-counselor-profile-contact-error-2026-12-11.png`：synthetic PATCH 400 显示服务端错误 toast，输入值保留。
- `qa22-counselor-profile-password-lock-2026-12-11.png`：synthetic 密码验证 429 显示锁定提示，token 仍在，提交字段已清空。
- ego-browser 2.2.1，viewport 1336×651；独立 Vite/loopback synthetic API，无真实账户、API、MySQL 或 Redis。覆盖 Counselor 此页列出的切片，不代表头像失败、401 或完整 QA-22 通过。

# 2026-12-12 QA-22 ADMIN 教学目录新增表单校验与键盘

- `qa22-admin-foundation-{department|class|course|term}-required-2026-12-12.png`：四个实际 Vue 新增对话框逐一空提交，分别显示对应必填错误；弹窗保留，学院/班级/课程/学期四条既有合成目录行不变。
- `qa22-admin-foundation-dialog-keyboard-save-2026-12-12.png`：新增学院弹窗 Tab 到保存，焦点仍在弹窗且显示 2px outline；额外 Tab 留在弹窗，Shift+Tab 返回保存按钮。
- `qa22-admin-foundation-dialog-escape-return-2026-12-12.png`：Escape 关闭弹窗，焦点回到“新增学院”触发器并有可见轮廓。
- ego-browser 2.2.1 + 合成 ADMIN + loopback API/Vite；每个创建请求都是 synthetic 400，未成功创建资料，无真实账户/API/DB/Redis。该切片不覆盖有效创建/冲突或其他表单状态。

# 2026-12-12 QA-22 首次登录强制改密拒绝与键盘

- `qa22-forced-password-form-current-2026-12-12.png`：合成 TEACHER 被标记 `mustChangePassword` 后，强制改密表单替代工作区正常挂载。
- `qa22-forced-password-keyboard-submit-2026-12-12.png`：Tab 顺序为当前密码、新密码、确认新密码、更新；提交按钮有可见实线焦点轮廓。
- `qa22-forced-password-confirmation-mismatch-2026-12-12.png`：两次新密码不匹配时客户端显示错误并保留两项新密码；synthetic API 请求计数仍为 0。
- `qa22-forced-password-current-invalid-2026-12-12.png`：新密码匹配但当前密码错误时，synthetic 400 提示保留，三个输入值和当前会话均保留，强制改密页继续显示。
- ego-browser 2.2.1，viewport 1348×663；仅 loopback synthetic API/Vite，无真实账户、凭据、数据库或 Redis。该拒绝切片本身不覆盖真实 API 改密、限流/锁定计时或实际 token 刷新。
- `qa22-forced-password-success-logout-2026-12-12.png`：synthetic API 接受合成改密后，页面显示“初始密码已更新，请使用新密码重新登录”；token/user 已清除，登录 CAPTCHA 图像在截图中模糊。
- `qa22-forced-password-relogin-new-password-2026-12-12.png`：使用本轮 synthetic 新密码再次登录后进入 TEACHER 工作区，强制改密表单不再挂载；概览两学期数据已完成加载。实际 viewport 1348×663、document width 1333。
- 为完成成功态浏览器流程，本轮专用 loopback fixture 扩展为可校验密码策略、接受合成当前密码并只在内存里更新 synthetic TEACHER 密码。不是生产服务/API 或真实密码验证；没有连接 MySQL/Redis，也未拍摄任何输入凭据明文。真实 API 成功、authVersion/token 轮换和限流计时仍未覆盖。

# 2026-12-12 QA-22 COUNSELOR 成绩页会话过期

- `qa22-counselor-grades-before-session-expiry-2026-12-12.png`：合成 COUNSELOR 的班级成绩页显示一条 assigned-class fixture 行。
- 随后在该 TaskSpace 中把 bearer 改为不可识别的 synthetic expired 值，并通过成绩筛选触发实际 `/grades` 请求 401。`qa22-counselor-grades-session-expired-2026-12-12.png` 显示应用返回登录页、“登录已过期”提示，保留从 `/me` 读取的规范用户名 `qa-counselor-trend`，清空 token/user、密码和验证码答案并重新加载 CAPTCHA（图像模糊）。
- ego-browser 2.2.1，viewport 1348×663；loopback API/Vite 与 synthetic 数据，无真实会话、API、DB 或 Redis。此项关闭 COUNSELOR 成绩页触发 401 后的前端恢复切片；真实 authVersion/revocation/Redis 时序及其他状态仍开放。

# 2026-12-12 QA-22 STUDENT 个人中心延迟加载与失败恢复

- `qa22-student-profile-populated-refresh-2026-12-12.png`：synthetic STUDENT 个人中心载入测试邮箱与手机号。
- `qa22-student-profile-loading-2026-12-12.png`：1.3 秒 profile 延迟期间出现 `role=status` 提示，旧邮箱/手机号清空。实际检查 DOM bounding boxes 后发现 status 原先占用 profile 双列网格第一格，造成资料卡右移、密码卡换行。
- 修复 `frontend/src/role-workspace.css`：profile layout 内的 loading 状态和错误 alert 跨越两列。复测中状态提示覆盖整个网格宽度，资料卡与密码卡处于同一行，document width 不超过 1348 viewport；`qa22-student-profile-recovered-2026-12-12.png` 显示资料恢复。
- `qa22-student-profile-failure-layout-2026-12-12.png`：synthetic 503 后持久错误 alert 跨两列，联系方式仍清空，两个面板保持同行；点击重试后成功恢复，见 `qa22-student-profile-retry-recovered-2026-12-12.png`。
- ego-browser 2.2.1，viewport 1348×663；synthetic loopback API/Vite，无真实账户、API、DB 或 Redis。`node --test test/*.test.js` **45/45**；`npm run build` 成功，AssistantChart 541.09 kB chunk advisory 仍在。其他角色状态和完整 QA-22 仍开放。

# 2026-12-12 QA-22 ADMIN 个人中心延迟加载

- `qa22-admin-profile-populated-refresh-2026-12-12.png`：synthetic ADMIN 个人资料成功载入邮箱和手机号。
- `qa22-admin-profile-loading-2026-12-12.png`：1.3 秒 `/me/profile` 延迟时，polite loading 状态可见，之前的邮箱和手机号清空；两张个人资料/密码卡保持同一网格行。DOM 量测 loading 状态覆盖整个网格宽度（1050px），实际 viewport 1348×663。
- `qa22-admin-profile-recovered-loading-2026-12-12.png`：请求完成后资料恢复，loading 与错误状态消失。此复测确认 STUDENT 上轮引入的共享双列布局修复在 ADMIN 角色也生效。
- ego-browser 2.2.1 + synthetic loopback API/Vite，无真实 API、账户、DB 或 Redis；本轮未改产品代码、未运行测试/build。只关闭 ADMIN profile delayed-load 切片，其余 ADMIN profile 状态仍开放。

# 2026-12-12 QA-22 ADMIN 联系方式拒绝反馈

- synthetic ADMIN 打开个人中心，邮箱填 `synthetic-admin@invalid.test`、手机号填 `13900000001` 后保存；loopback fixture 返回 400。页面显示“合成联系方式校验失败”，两个用户输入值均保留，个人中心和 ADMIN token 仍在。
- Screenshot `qa22-admin-profile-contact-error-2026-12-12.png`; ego-browser 2.2.1，viewport 1348×663、document width 1348。输入均为 synthetic 测试值。
- 仅覆盖前端请求失败反馈与输入保留；不代表真实 API 联系方式校验、唯一性或写入。其他 profile 校验/键盘路径仍开放。

# 2026-12-12 QA-22 ADMIN 用户名可用性检查

- synthetic ADMIN 个人中心对当前用户名 `qa-admin-trend` 点击“检查占用”，页面显示“已占用”；将输入改为 `qa-admin-fresh-name` 再检查，页面显示“可用”。两次均保留对应输入、ADMIN 角色/token，不执行用户名 PATCH。
- Screenshots `qa22-admin-profile-username-self-occupied-2026-12-12.png` 和 `qa22-admin-profile-username-available-2026-12-12.png`；ego-browser viewport 1348×663。
- QA fixture 的 `/me/availability` 仅以 synthetic ADMIN 当前名称做确定性比较，无真实账户目录/API/DB。证据仅覆盖 availability 提示 UI，不证明真实并发唯一性或改名/重新登录流程。

# 2026-12-12 QA-22 COUNSELOR AI 会话列表延迟加载

- 初次 3 秒 synthetic conversations 延迟截图发现：会话列表无 row 时，`v-loading` 没有任何可见 overlay/提示，侧栏完全空白。
- 修复 `AssistantView.vue`，在 `historyBusy` 时显示 `role=status` / `aria-live=polite` 的“正在读取会话…”文案，并为列表容器设最小高度。ego-browser 复测延迟窗口中加载提示可见、session rows 为 0、空态未出现；响应返回后一条 synthetic 历史会话与图表恢复占位可见，loading 文案消失。
- Screenshots `qa22-counselor-ai-sessions-loading-2026-12-12.png`、`qa22-counselor-ai-sessions-recovered-2026-12-12.png`；ego-browser 2.2.1，viewport 1348×663、document width 1348。纯 loopback synthetic API/Vite，无外部模型、真实账户、DB 或 Redis。

# 2026-12-14 QA-22 TEACHER AI 会话列表初次延迟加载

- ego-browser 2.2.1 在独立 loopback Vite/5199 与 synthetic API stub/8188 检查真实 Vue TEACHER 工作区组件，viewport/document 1132×557。task-owned TaskSpace 16；未触碰仍 delegated 给用户的 CAPTCHA TaskSpace 10 与 33488/16608/8202/5222 服务。
- `/qa/delay-next-conversation-list` 注入 2500ms 延迟。真实 DOM 在 pending window 中显示 `role=status` / `aria-live=polite` 的“正在读取会话…”，会话行为 0 条且未出现成功空态；页面保留“教师仅限授权班级与课程的交集”说明、无横向溢出。响应后恢复一条 `Synthetic 图表验收` 会话，loading 消失，真实页面继续不呈现 empty state。
- Screenshots `qa22-teacher-ai-sessions-loading-2026-12-14.png`、`qa22-teacher-ai-sessions-recovered-2026-12-14.png` 已保存并目视检查。该结果关闭 TEACHER synthetic 首次 delayed-load UI slice；不证明真实登录、API/DB 或模型路径。

# 2026-12-12 QA-22 STUDENT AI 会话列表延迟复验

- 以 synthetic STUDENT 角色重访 AI 助手，fixture 延迟会话列表 2.5 秒。加载时显示“正在读取会话…”，没有会话行，也没有错误的“暂无会话”空态。
- 请求完成后出现一条 STUDENT-owned synthetic 历史会话与图表 placeholder；加载状态消失，self-only 的“学生仅查询本人”权限说明存在。
- Screenshots `qa22-student-ai-sessions-loading-2026-12-12.png` 和 `qa22-student-ai-sessions-recovered-2026-12-12.png`; ego-browser 2.2.1，viewport/document width 1348px。Synthetic loopback only，无模型、真实 API、账户、DB 或 Redis。

# 2026-12-12 QA-22 COUNSELOR AI 会话列表失败与键盘恢复

- RED：会话列表 GET 返回 synthetic 503 后，页面虽有短暂 Element toast，却同时显示“暂无会话”，把失败混同成功空列表。
- 修复：`AssistantView.vue` 为 session-list 请求增加 `sessionsLoadError`，失败时在列表侧栏显示持久 `role=alert` 与“重试”按钮，错误期间隐藏 `<el-empty>`；每次重试先清错，失败时加载状态仍独立显示。
- GREEN：Ego 实际 Counseler AI 页面 503 时显示持久 alert、没有“暂无会话”；从页面起点真实 Tab 遍历到 Retry，`:focus-visible=true`、outline 2px solid；Enter 重试后提示“正在读取会话…”，最终 synthetic session 和历史内容恢复，alert/empty/loading 均消失。截图 `qa22-counselor-ai-session-list-{failure,retry-loading,recovered}-2026-12-12.png`。
- ego-browser 2.2.1，fixture/Vite loopback only，无真实模型/账户/API/DB/Redis。页面代码修复及完整前端验证见 `docs/TESTING.md` 与 `TASKS.md`；此项不关闭 AI 真实错误路由/模型矩阵。

# 2026-12-12 QA-22 STUDENT AI 会话列表失败与恢复

- 在修复后的 AI session-list 错误处理中以 synthetic STUDENT 重放 503。列表区显示持久 alert，不显示“暂无会话”；页面保留 STUDENT 本人数据范围说明。
- 从页面起点真实 Tab 到“重试”，`:focus-visible=true` 且焦点轮廓 2px；Enter 触发带 loading status 的延迟重试，之后历史会话/图表 placeholder 恢复，错误/加载提示消失。
- Screenshots `qa22-student-ai-session-list-{failure,retry-loading,recovered}-2026-12-12.png`; ego-browser 2.2.1，viewport/document width 1348px。Loopback synthetic fixture only，无真实模型/API/账户/DB/Redis。

# 2026-12-12 QA-22 ADMIN AI 会话列表失败与重试

- 用 synthetic ADMIN 实际打开 AI 助手，session-list 首次 GET 返回 503。持久 alert 出现、成功空态未显示；thread composer 和 ADMIN 查询/管理权限说明保持可用。
- 从页面起点真实 Tab 到“重试”，焦点 `:focus-visible` 可见且 2px outline；Enter 后出现 polite loading，再恢复 owned synthetic conversation 和历史图表 placeholder，错误清除。
- Screenshots `qa22-admin-ai-session-list-failure-2026-12-12.png`、`qa22-admin-ai-session-list-recovered-2026-12-12.png`; Ego 2.2.1，viewport 1348×663。Synthetic loopback only，无真实模型/账户/API/DB/Redis。

# 2026-12-12 QA-22 TEACHER AI 会话列表失败与重试

- Synthetic TEACHER 的 AI 会话列表首次请求返回 503 时，侧栏持久显示错误 alert、无错误空态；当前查询权限说明保持“教师仅限授权班级与课程的交集”，助手 composer 可用。
- 从页面开头 Tab 到“重试”，可见 2px 焦点；Enter 后 status loading 显示，延迟成功时 owned synthetic session/历史图表 placeholder 恢复，错误消失。
- Screenshots `qa22-teacher-ai-session-list-failure-2026-12-12.png` 和 `qa22-teacher-ai-session-list-recovered-2026-12-12.png`; Ego viewport 1348×663。Loopback synthetic fixture only，无模型或真实账户/API/DB/Redis。

# 2026-12-12 QA-22 ADMIN 成绩列表会话过期

- `qa22-admin-grades-before-session-expiry-2026-12-12.png`：synthetic ADMIN 成绩列表显示一条基线记录。
- 把下一次 `/grades` 请求设置为 synthetic 401，并点击页面“筛选”。应用返回登录页，显示“登录已过期，请重新登录”，清除 token/user、密码与验证码答案，保留从 `/me` 读取的 canonical username `qa-admin-trend`，并加载新 CAPTCHA。截图 `qa22-admin-grades-session-expired-2026-12-12.png` 已模糊 CAPTCHA 图像。
- ego-browser 2.2.1，viewport 1348×663；仅 loopback synthetic API/Vite，无真实账户、API、DB 或 Redis。本条关闭 ADMIN 成绩页触发 401 的前端恢复切片，不证明真实 authVersion/revocation/Redis 行为。

# 2026-12-12 QA-22 COUNSELOR 头像读取失败回退

- synthetic COUNSELOR profile 返回非空 avatar marker，实际 Vue 随后 GET `/me/avatar` 收到 fixture 503。个人中心显示“头像暂时无法读取，已显示默认头像”，使用默认头像图标；姓名、用户名、邮箱、手机号继续显示，ADMIN/COUNSELOR session token 保持，未显示整页 profile 失败/401。
- Screenshot `qa22-counselor-profile-avatar-read-failure-2026-12-12.png`; ego-browser 2.2.1，viewport/document width 1348px。无真实 API、文件存储、账户、DB 或 Redis。
- 只验证可选头像 GET 失败时的前端回退，不覆盖真实上传、替换、删除或存储故障。

# 2026-12-12 QA-22 COUNSELOR 学生目录会话过期

- `qa22-counselor-students-before-session-expiry-2026-12-12.png` 显示 Counselor 负责班级下两条合成学生记录。
- 点击“筛选”时 fixture 令 `/students` 返回一次 synthetic 401；实际页面返回登录界面，显示会话过期提示，清除 token/user、密码和 CAPTCHA 答案，保留 `/me` 得到的 canonical identifier `qa-counselor-trend` 并刷新 CAPTCHA。`qa22-counselor-students-session-expired-2026-12-12.png` 的验证码图片已模糊。
- ego-browser 2.2.1，viewport 1348×663；loopback synthetic API/Vite，无真实账户/API/DB/Redis。仅覆盖 Counselor 学生目录触发 401 后的 UI 恢复。

# 2026-12-12 QA-22 TEACHER 个人中心延迟加载

- `qa22-teacher-profile-populated-refresh-2026-12-12.png`：synthetic TEACHER 资料已加载。
- `qa22-teacher-profile-loading-2026-12-12.png`：1.3 秒 `/me/profile` 延迟期间有 polite loading 状态，旧邮箱/手机号清空；status 占满 profile grid 全宽，个人资料与密码卡保持同行（DOM 量测 grid/status 均 1050px，panel top 相同）。
- `qa22-teacher-profile-recovered-loading-2026-12-12.png`：请求完成后邮箱、手机号恢复，loading 与 error 均不显示。viewport 1348×663，document width 1348。
- ego-browser 2.2.1 + synthetic loopback API/Vite，无真实 API/账户/DB/Redis；本轮无代码变更，未运行测试/build。此项仅关闭 TEACHER profile delayed-load 切片。

# 2026-12-12 QA-22 ADMIN 学期创建冲突反馈

- 在 synthetic ADMIN 的教学资料页打开“新增学期”，填写编码、名称、学年和顺序后提交；fixture 返回 409 `SYNTHETIC_CATALOG_CONFLICT`。
- `qa22-admin-catalog-term-conflict-2026-12-12.png` 显示“合成目录冲突，未保存”，弹窗仍开且四项草稿保留；断言学院/班级/课程/学期目录行内容与提交前完全一致，没有成功写入。
- ego-browser 2.2.1，viewport 1348×663；仅合成 API/Vite，没有真实 API、账户、数据库或 Redis。只验证一个资源的前端冲突反馈；真实 API 唯一性/冲突、有效创建和其余资源表单仍开放。

# 2026-12-12 QA-22 ADMIN 单条成绩成功录入

- 在 synthetic ADMIN 成绩管理页通过实际表单选择合成学生、课程、第二学期、考试，输入 91 分与 3 学分并提交；页面显示“成绩已保存”。列表由 1 行刷新为 2 行，新行显示 2025-2026 第二学期、91.00 分、3.00 学分和 fixture GPA 4.00；录入字段重置。
- 截图 `qa22-admin-grade-write-success-form-2026-12-12.png` 与 `qa22-admin-grade-write-success-rows-2026-12-12.png`，ego-browser 2.2.1，viewport 1348×663、document width 1333。
- 为此路径给 QA fixture 增加显式 `grade-write-scenario=success` 开关；默认仍以 synthetic conflict 拒绝，成功行只存 API 进程内存并随列表读取，没有数据库/Redis/真实 API 写入。此项只验证 ADMIN UI 单条成功流；真实服务持久化、TEACHER 成功、冲突、批次和导入仍开放。

# 2026-12-12 QA-22 TEACHER 单条成绩成功录入

- 在 synthetic TEACHER 成绩录入页选择唯一可见的合成授权学生 SYN-TEACHER-01、授权课程“合成授权课程”和第二学期，输入 92 分/3 学分提交；成功提示可见，录入值重置，列表从 1 条刷新为 2 条，新增行显示第二学期、92.00、3.00。
- 截图 `qa22-teacher-grade-write-success-form-2026-12-12.png` 和 `qa22-teacher-grade-write-success-rows-2026-12-12.png`；ego-browser viewport 1348×663、document width 1333。
- 使用进程内 synthetic fixture 的成功开关，无真实账户/API/DB/Redis 写入。此项不证明真实服务端 teacher 授权校验或持久化；真实 TEACHER 成功、batch/import/conflict 仍开放。

# 2026-12-12 QA-22 TEACHER 两条成绩批量成功

- 实际打开批量录入对话框，填写同一合成授权班级下两名不同 synthetic 学生及其授权课程：学生 01/第二学期/84/3 学分，学生 02/第一学期/96/3 学分。`qa22-teacher-grade-batch-filled-2026-12-12.png` 显示提交前两行均完整，学期 dropdown 已收起。
- 提交后页面显示“成绩批次已保存”，对话框隐藏，表单行清除；成绩表由 1 行变 3 行，并显示新增两条对应学期/分数。证据 `qa22-teacher-grade-batch-success-rows-2026-12-12.png`。
- ego-browser 2.2.1，viewport 1348×663、document width 1333。QA fixture 新增两名同班合成学生与批次内存态响应，不连接真实 API/DB/Redis，也不证明服务端批次原子性。只覆盖 TEACHER UI 双行成功路径；ADMIN batch、真实导入和失败/回滚路径仍开放。

# 2026-12-12 QA-22 TEACHER 批次不完整行拒绝

- 同一 TEACHER synthetic batch dialog 填两行：第一行学生/课程/第二学期/3 学分已填但成绩留空；第二行学生/课程/第一学期/96 分/3 学分完整。提交前成绩表为原有 1 行。
- 提交后 fixture 返回 400，界面显示“合成批次需要至少一条完整成绩”；弹窗仍开，两行选择和数值均保留（第一行成绩仍空），原有成绩列表仍 1 行，没有成功行混入。截图 `qa22-teacher-grade-batch-invalid-row-2026-12-12.png` 与 `qa22-teacher-grade-batch-rejected-preserved-2026-12-12.png`。
- ego-browser 2.2.1，viewport 1348×663；仅 synthetic loopback API/Vite。fixture 在完整批次校验之前不写内存行；此处不证明真实服务端数据库原子回滚，也不覆盖批次其它错误码/角色。

# 2026-12-12 QA-22 ADMIN 双行成绩批次成功

- 实际 ADMIN 成绩管理页提交两条 synthetic 学生/课程/学期成绩；成功提示出现、批量弹窗关闭、单条表单保持重置，成绩列表由 1 行刷新为 3 行。
- 截图 `qa22-admin-grade-batch-filled-2026-12-12.png`、`qa22-admin-grade-batch-success-rows-2026-12-12.png`; ego-browser viewport 1348×663、document width 1333。
- Fixture 仅进程内模拟返回并累加 synthetic rows；无真实 API/DB/Redis。此项覆盖 ADMIN batch UI 成功状态，不证明后端批次原子性、持久化、失败回滚或导入。

# 2026-12-12 QA-22 ADMIN 双行成绩批次成功

- 在 synthetic ADMIN 成绩管理页打开批次窗口，选择两个 synthetic 学生、目录课程和不同学期，提交 87/95 分、各 3 学分。成功提示出现，批次窗口关闭，单条成绩录入表单保持重置；列表由 1 条刷新为 3 条且两条新记录对应学生、学期和分数。
- 截图 `qa22-admin-grade-batch-filled-2026-12-12.png` 与 `qa22-admin-grade-batch-success-rows-2026-12-12.png`; ego-browser 2.2.1，viewport 1348×663、document width 1333。
- QA fixture 内存态，无真实账户/API/DB/Redis，也不证明服务端管理员批量原子性。只覆盖 ADMIN batch UI 成功路径；真实批量 API、导入和失败/回滚仍开放。

# 2026-12-12 QA-22 ADMIN 单条成绩完整表单冲突

- 在 ADMIN 成绩管理页选择 synthetic 学生/课程/第二学期，提交 93 分与 3 学分；loopback fixture 返回 409 “合成成绩冲突，未保存”。
- `qa22-admin-grade-conflict-preserved-2026-12-12.png` 显示错误提示，录入表单保持四个原选择与分数/学分值，成绩列表维持原有一行。
- ego-browser 2.2.1，viewport 1348×663；synthetic in-memory response，无真实 API/DB/Redis。该项只验证 UI 冲突反馈，不证明真实业务唯一性、版本冲突或服务端零副作用/持久层结果。

# 2026-12-12 QA-22 强制改密提交延迟

- synthetic TEACHER 强制改密页把 `/me/password` 响应延迟 1.3 秒。点击 Enter 提交后，更新按钮显示 loading 并禁用，退出登录按钮禁用，三个密码字段保持掩码且仍有值；工作区未提前挂载，也没有错误提示。
- 再在确认密码框按 Enter，QA request counter 仍为 1，验证 loading 期间没有重复 POST。请求完成后应用清除 token/user，显示“初始密码已更新，请使用新密码重新登录”，密码/CAPTCHA 答案为空并刷新 CAPTCHA；登录截图 CAPTCHA 已模糊。
- Screenshots `qa22-forced-password-change-loading-2026-12-12.png` 与 `qa22-forced-password-change-delay-complete-2026-12-12.png`; ego-browser 2.2.1，viewport 1348×663。仅 synthetic API/Vite，fixture 进程内；不代表真实服务端并发请求/密码持久化或限流行为。

# 2026-12-12 QA-22 STUDENT AI 会话列表会话过期恢复

- `qa22-student-ai-session-expired-after-fix-2026-12-12.png`：synthetic STUDENT 打开 AI 助手，会话列表返回一次性 401 后回到登录页；token/user 清除，密码与验证码答案清空，canonical username 保留，验证码图片已加载。截图中的验证码图像已模糊处理。
- ego-browser 2.2.1，viewport 1348×663，loopback synthetic API/Vite（8188/5199）；不是真实 API、登录账户、DB 或 Redis 验收。`frontend/qa/qa22-student-ai-session-expiry-after-fix.mjs` 检查了上述 DOM/localStorage 状态。
- 该证据只关闭 STUDENT AI 会话列表 401 恢复这一状态切片；实时模型、真实 API 和 QA-22 其他页面/角色/状态仍开放。

## 2026-12-13 QA-22 ADMIN / TEACHER / COUNSELOR AI 会话列表 401 恢复

- `qa22-admin-ai-session-expired-2026-12-13.png`、`qa22-teacher-ai-session-expired-2026-12-13.png`、`qa22-counselor-ai-session-expired-2026-12-13.png`：三种 synthetic 角色从各自工作区打开 AI 助手，会话列表返回 401 后回到登录页；token/user 清除、密码和验证码答案为空、canonical username 保留、CAPTCHA 图片加载。截图 CAPTCHA 已模糊。
- ego-browser 2.2.1，Vite 5199 明确代理到 loopback synthetic API 8188。浏览器报告视口 900×490；本切片未做多视口矩阵，不覆盖真实 API/账号/模型/DB，也不代表 QA-22 整体完成。
- 启动时发现 Vite 默认代理指向 localhost:8080，导致 /me 请求失败并清理 synthetic token；本次以 `STU_SYSTEM_API_PROXY_TARGET=http://127.0.0.1:8188` 启动后成功完成角色工作区验收。

## 2026-12-13 QA-22 四角色 Dashboard 概览 401 恢复

- `qa22-admin-dashboard-session-expired-2026-12-13.png`、`qa22-teacher-dashboard-session-expired-2026-12-13.png`、`qa22-counselor-dashboard-session-expired-2026-12-13.png`、`qa22-student-dashboard-session-expired-2026-12-13.png`：synthetic Dashboard 概览请求收到一次性 401 后均回到登录页；token/user、密码、验证码答案清空，登录名保留且 CAPTCHA 图像加载。截图验证码均模糊。
- ego-browser 2.2.1，Vite 5198 显式代理到 loopback synthetic API 8189，浏览器报告 viewport 900×490。仅关闭 overview 401 状态样本；真实 API/DB、其它 Dashboard 失败和 QA-22 整体仍开放。
- 为适配当前日期，synthetic API CAPTCHA 有效期由已过期的固定时间改为请求时后五分钟。场景通过 `/api/v1/__qa/scenario` 的 `unauthorized` 状态注入 401。

## 2026-12-13 QA-22 ADMIN 教学资料课程目录 401 恢复

- `qa22-admin-catalog-session-expired-2026-12-13.png`：先确认 ADMIN 教学资料页四类目录各有一条 synthetic row，再让课程目录请求返回一次 401；工作区回登录，清除 token/user、密码和验证码答案，保留 `qa-admin-trend` 登录名，并加载 CAPTCHA。图中验证码已模糊。
- ego-browser 2.2.1，Vite 5198 显式代理到 loopback synthetic API 8189，视口 900×490。仅覆盖课程目录列表读取 401；其他目录端点、详情/写入真实 API 和整体 QA-22 仍开放。

## 2026-12-13 QA-22 COUNSELOR / STUDENT 成绩页只读入口检查

- `qa22-counselor-grades-read-only-2026-12-13.png` 与 `qa22-student-grades-read-only-2026-12-13.png`：各角色页面显示一条 synthetic grade；学生本人页与辅导员班级成绩页均不显示成绩录入面板、导入面板、批量录入按钮或行内修改/删除操作。
- ego-browser 2.2.1，Vite 5198 → loopback synthetic API 8189，viewport 900×490。synthetic 页面证据只证明 UI 隐藏入口；COUNSELOR/STUDENT 写 API 拒绝由独立服务端测试覆盖，不能将二者混成同一个运行路径。

## 2026-12-13 QA-22 TEACHER / COUNSELOR 学生成绩详情键盘与焦点返回

- `qa22-teacher-student-detail-keyboard-open-2026-12-13.png`、`qa22-counselor-student-detail-keyboard-open-2026-12-13.png`：键盘 Enter 打开合成授权学生成绩详情，呈现学生学号/班级、学期汇总和成绩记录。
- `qa22-teacher-student-detail-escape-focus-return-2026-12-13.png`、`qa22-counselor-student-detail-escape-focus-return-2026-12-13.png`：Escape 关闭弹窗，焦点返回原“成绩详情”按钮；computed focus-visible 为真，outline 为 2px solid。
- ego-browser 2.2.1，Vite 5198 → synthetic API 8189，视口 900×490。数据为合成记录；只证明当前 Vue 弹窗与键盘行为，不代替真实 API 的服务端授权范围验收。

## 2026-12-13 QA-22 ADMIN 成绩录入页延迟加载与恢复

- `qa22-admin-grade-entry-populated-2026-12-13.png`：筛选前一条 synthetic grade。
- `qa22-admin-grade-entry-loading-2026-12-13.png`：刷新延迟时 `role=status` 宣告“正在读取成绩”，旧成绩行已清空。
- `qa22-admin-grade-entry-recovered-2026-12-13.png`：响应完成后状态提示消失，原 synthetic grade 恢复。
- ego-browser 2.2.1，Vite 5198 → synthetic API 8189，视口 900×490。只关闭 ADMIN 成绩页 delayed-load slice，不覆盖真实 API、批次事务或导入。

## 2026-12-13 QA-22 ADMIN 学生档案目录 401 会话过期

- `qa22-admin-students-before-session-expiry-2026-12-13.png`：synthetic ADMIN 学生目录有两条记录，行内“维护档案”入口存在。
- `qa22-admin-students-session-expired-2026-12-13.png`：筛选请求一次性返回 401 后回登录页，token/user、密码、验证码答案清除；`qa-admin-trend` 保留，CAPTCHA 图片加载且截图已模糊。
- ego-browser 2.2.1，Vite 5198 → synthetic API 8189，900×490。此证据只覆盖 ADMIN 学生列表 401 UI 路径，不覆盖真实 API、维护表单其他错误或 QA-22 全矩阵。

## 2026-12-13 QA-22 ADMIN 学生成绩详情键盘与焦点返回

- `qa22-admin-student-detail-keyboard-open-2026-12-13.png`：Enter 打开“成绩详情”，显示合成学生学号/班级与成绩记录。
- `qa22-admin-student-detail-escape-focus-return-2026-12-13.png`：Escape 关闭弹窗，焦点返回行内触发按钮，`:focus-visible` 为真且 outline 2px solid。
- ego-browser 2.2.1，Vite 5198 → synthetic API 8189，900×490。仅覆盖 ADMIN 学生详情弹窗键盘/UI，不替代真实 API/DB 的范围授权检查。

## 2026-12-13 QA-22 ADMIN 成绩写入 401 会话过期修复

- 浏览器首次复现 ADMIN 有效成绩表单提交遇到 401 后仍留在工作区、token/user 未清除，只显示普通错误提示。`RoleWorkspace.run()` 的统一写操作 catch 未识别 401。
- 修复后 `qa22-admin-grade-write-session-expired-2026-12-13.png` 证明同一路径回登录、清除 token/user、密码和验证码答案，保留 `qa-admin-trend` 且刷新 CAPTCHA。ego-browser 2.2.1，Vite 5198 → synthetic API 8189，视口 900×490。
- 同一 `run()` 被成绩新增/修改/删除和其他调用方复用；修复覆盖经该 helper 执行的写操作 401。文件导入独立路径未由本切片覆盖，真实 API 未执行。

### TEACHER 复测（同一工作操作 401 路径）

- `qa22-teacher-grade-write-session-expired-2026-12-13.png`：TEACHER 使用授权学生、授权课程和有效表单提交；synthetic API 返回 401 后按与 ADMIN 相同的清理流程回登录。
- ego-browser 2.2.1 浏览器实报 viewport 888×478。该 fixture 有授权课程选项；本截图仅是 synthetic UI session-expiry 证据，不是服务端授权交集测试。

## 2026-12-13 QA-22 ADMIN 成绩 XLSX 导入 UI 成功与过期

- `qa22-admin-grade-import-selected-2026-12-13.png`：从 Apache POI 生成的有效 `stage4-browser-grades.xlsx` 选择文件，导入按钮启用。
- `qa22-admin-grade-import-success-2026-12-13.png`：synthetic API 报告已处理 1 行/新增 1 行，成绩列表显示 88.25 新行。
- `qa22-admin-grade-import-session-expired-2026-12-13.png`：再次导入注入 401 后回登录、清理 token/user/密码/CAPTCHA 答案、保留用户名并刷新 CAPTCHA。
- ego-browser 2.2.1，Vite 5198 → synthetic API 8189，视口 888×478。浏览器使用真实有效 XLSX 字节，但导入响应和持久化均由 synthetic API 提供；不证明真实后端导入/DB。
- 修复发现的 UI 路由问题：成绩页过去因 ADMIN 身份而误发 `/admin/accounts/import`，现在只在 ADMIN Accounts 页选择账户导入路由；成绩页均发 `/grades/import`。导入 401 也接共享过期登出流程。

## 2026-12-13 QA-22 COUNSELOR 个人中心全键盘序列

- 从用户名起按 Tab 依次到“检查占用”“更新用户名”、邮箱、手机号、“检查邮箱”“检查手机号”“保存联系方式”、当前密码、“验证密码”、新密码和“更新密码”。所有可用操作按钮实测 `:focus-visible`，outline 为 2px solid；邮箱输入获得 focus 时 Element Plus wrapper 呈蓝色 1px inset ring。
- `qa22-counselor-profile-full-keyboard-contact-focus-2026-12-13.png`、`qa22-counselor-profile-full-keyboard-password-focus-2026-12-13.png`。密码验证用 one-shot synthetic success 使更新按钮可聚焦；两个密码框只填入临时 synthetic 值，保持掩码、未点击更新，脚本结束前清空。未提交联系方式或执行改密。
- ego-browser 2.2.1，Vite 5198 → loopback synthetic API 8189，浏览器视口 888×478。页面键盘序列与响应为 synthetic UI evidence，不代表真实账号/API验证。

## 2026-12-13 QA-22 ADMIN / TEACHER 成绩必填错误焦点定位

- 浏览器实测两角色从“保存成绩”聚焦后按 Enter 提交空表单：错误由普通 toast 修正为表单内 `role=alert`，说明学生、课程、学期、成绩、学分缺失；焦点自动转到第一个缺失的学生控件，原生 input 获得 `aria-describedby=grade-form-error` 与 `aria-invalid=true`。其余四个缺失控件也各标记 `aria-invalid=true`。
- ADMIN 选定学生后，关联错误文本更新为剩余课程/学期/成绩/学分，aria-invalid 数降为 4，证明修正输入时提示同步收敛。
- 截图：`qa22-admin-grade-required-error-focused-2026-12-13.png`、`qa22-admin-grade-required-error-after-student-2026-12-13.png`、`qa22-teacher-grade-required-error-focused-2026-12-13.png`。ego-browser 2.2.1，Vite 5198 → synthetic API 8189。仅验证必填前端错误定位，不覆盖服务端字段边界或真实写入。

## 2026-12-13 QA-22 ADMIN 单条成绩完整键盘提交

- `qa22-admin-grade-keyboard-complete-save-focus-2026-12-13.png`：键盘完成学生远程搜索/选项、课程与学期下拉选择、成绩 91、学分 3；Tab 到“保存成绩”时实测 2px solid 可见焦点。
- `qa22-admin-grade-keyboard-complete-success-2026-12-13.png`：按 Enter 提交后 synthetic 成绩 91.00 出现在表格，录入字段重置、无错误提示。
- ego-browser 2.2.1，synthetic ADMIN，Vite 5198 → loopback API 8189，视口 888×478。全部 API/持久化为 synthetic；这是一条有效单条成绩 UI 键盘路径，不代表真实 API/batch/import。

## 2026-12-13 QA-22 ADMIN / TEACHER 单条成绩键盘成功闭环

- `qa22-admin-grade-keyboard-complete-save-focus-2026-12-13.png`、`qa22-teacher-grade-keyboard-complete-save-focus-2026-12-13.png`：学生远程搜索结果用 ArrowDown/Enter 选择；课程和学期以下拉 Enter/方向键选择；成绩/学分用 Tab 与键盘输入；最终 Save 有 2px solid visible focus。
- `qa22-admin-grade-keyboard-complete-success-2026-12-13.png`、`qa22-teacher-grade-keyboard-complete-success-2026-12-13.png`：Enter 后分别出现 ADMIN 91.00、TEACHER 92.00 synthetic grade row，表单重置且验证错误清除。
- ego-browser 2.2.1，Vite 5198 → synthetic API 8189，viewport 888×478。此证据关闭两角色单条成绩 UI 键盘成功路径，不覆盖服务端持久化、batch/import 或真实授权验收。

## 2026-12-13 QA-22 TEACHER 成绩录入延迟刷新

- `qa22-teacher-grade-entry-populated-2026-12-13.png`：授权成绩页初始一行 synthetic grade。
- `qa22-teacher-grade-entry-loading-2026-12-13.png`：1.3 秒列表延迟期间显示“正在读取成绩”，旧行清零。
- `qa22-teacher-grade-entry-recovered-2026-12-13.png`：加载结束后授权成绩行恢复。
- ego-browser 2.2.1，Vite 5198 → synthetic API 8189，888×478。该切片只证明教师成绩录入页 stale-row/loading/recovery UI，不替代真实 API 授权验收。

## 2026-12-13 QA-22 COUNSELOR / STUDENT AI 写入入口隐藏

- `qa22-counselor-ai-write-denial-ui-2026-12-13.png`、`qa22-student-ai-write-denial-ui-2026-12-13.png`：AI 助手显示各角色范围与“AI 助手只能查询；当前角色不能准备成绩变更。密码验证不会扩大权限。”；保留问答输入框，但 DOM 没有 write-draft 卡片、检查并确认、执行变更或补充信息保存按钮。
- ego-browser 2.2.1，复用 `frontend/qa/ai-chart-history-stub.mjs`，Vite 5199 → synthetic API 8188，viewport 888×478。只证明只读角色 UI 状态；不能替代后端拒绝/模型提示注入/真实 API 验收。

## 2026-12-13 QA-22 TEACHER / STUDENT 个人中心全键盘序列

- `qa22-teacher-profile-full-keyboard-contact-focus-2026-12-13.png`、`qa22-student-profile-full-keyboard-contact-focus-2026-12-13.png`：从用户名开始连续 Tab 到用户名检查/更新、邮箱、手机号检查、保存联系方式及当前密码；按钮焦点为 2px solid。
- `qa22-teacher-profile-full-keyboard-password-focus-2026-12-13.png`、`qa22-student-profile-full-keyboard-password-focus-2026-12-13.png`：synthetic 密码验证成功后 Tab 到更新密码按钮，验证与更新按钮均有 2px solid focus。临时密码值保持掩码，未点更新；结束前清空。
- ego-browser 2.2.1，Vite 5198 → synthetic API 8189，viewport 888×478。只覆盖 Tab 顺序/焦点路径，不代表真实 API 改资料或密码结果。

## 2026-12-13 QA-22-C 四角色成绩表长名称与桌面溢出

- ADMIN、TEACHER、COUNSELOR、STUDENT 的 synthetic 成绩页统一在 1348×663 检查。长课程名和长学期名的 cell 均使用 ellipsis；hover tooltip 能读出完整课程名“面向复杂数据系统的软件工程设计与大型分布式应用实践课程”及完整学期名。页面根宽均不超过 viewport，Element Plus 表格内部保持设计宽度。
- 截图：`qa22-{admin,teacher,counselor,student}-grades-long-text-1348x663-2026-12-13.png`。STUDENT 本人成绩页按设计不显示姓名列，因此学生全名行文本断言不适用；课程/学期长标签和 tooltip 正常。
- 该切片证明成绩页长课程/学期名称可通过 hover 读取且无页面横向溢出；不代表教学目录/账户/对话框/错误消息等页面已完成 QA-22-C。synthetic API only。

## 2026-12-13 QA-22-C ADMIN 教学目录长名称与布局修复

- 首次长文本 fixture 浏览器实际 viewport 为 1705px，测得 `documentElement.scrollWidth=1690`；目录表随长名称显著增宽，确认自动布局会按内容增长。该次数据未证明在 1348px 下发生 overflow，因此不作为 target-viewport RED 证据。
- `RoleWorkspace.vue` 的四类教学目录表改为固定布局，并为目录名称和班级/课程所属学院添加 `show-overflow-tooltip`。修复后 1348×663 浏览器测得 root width=1333（不超过视口），四个 panel/table scrollWidth 均不超各自 clientWidth；超长学院、班级、课程、学期名以及关联学院名通过 hover tooltip 显示完整值。
- 截图 `qa22-admin-catalog-long-text-1348x663-2026-12-13.png`。ego-browser 2.2.1，synthetic API/Vite，ADMIN；只修复/关闭教学目录这一 QA-22-C 长文本/横向溢出切片，其他页面及其他视口/缩放仍开放。

## 2026-12-13 QA-22-C ADMIN 教学目录长错误文案与 Retry 可达

- 课程目录请求返回约 3 倍长度的 synthetic 503 消息；1348×663 下 alert 自然换行至三行，文案高度与内容一致，Retry 按钮仍在容器内完整显示。`documentElement.scrollWidth=1333`，未超过 viewport。
- 从页面起点实际 Tab 遍历到 Retry；`:focus-visible=true`，outline 为 2px solid、offset 2px。截图：`qa22-admin-catalog-long-error-1348x663-2026-12-13.png`、`qa22-admin-catalog-long-error-retry-focus-2026-12-13.png`；已目视检查无文案/按钮重叠。
- ego-browser 2.2.1，ADMIN synthetic API/Vite；这只覆盖教学目录错误栏，不代表其他页面长错误文案矩阵完成。

## 2026-12-13 QA-22-C 强制改密长错误文案、无遮挡和焦点

- `qa22-forced-password-long-error-focus-1348x663-2026-12-13.png`：TEACHER 强制改密 API 返回长策略服务错误。1348×663 下错误提示自然换行，提示框底部在“更新密码”按钮之前，无重叠；页面 `scrollWidth=1333`。键盘仍可 Tab 到 enabled 更新按钮，实测 2px solid `:focus-visible`。
- 三个密码值均为 synthetic 并保持掩码；Stub 仅返回 503，没有执行密码修改，临时输入已在验收脚本结束前清空。
- ego-browser 2.2.1，Vite 5198 → synthetic API 8189。此项只验证 forced-password long error layout/focus，不覆盖真实服务故障或实际改密。

## 2026-12-13 QA-22-C ADMIN 学生维护长错误 inline 修复与纵向滚动

- 原始长 400 提示以全局 toast 出现在弹窗前景，红测截图显示覆盖了学生姓名控件。`saveStudentAdminProfile()` 失败现在将错误写入弹窗内资料区域的 `role=alert`，错误文本支持 anywhere 换行，不关闭对话框、不丢草稿；不再产生遮挡 toast。
- 修复后复测：1348×663 下错误框位于姓名等字段下、保存资料按钮上；输入值保留、无 toast、root width=1348。弹窗高于视口时 overlay `overflow-y:auto`，实测 scrollHeight=874/clientHeight=663/maxScroll=211；滚到底部“删除档案”按钮完整落入视口。Escape 关闭后焦点回到“维护档案”，`:focus-visible` 与 2px outline 可见。
- 截图：`qa22-admin-student-maintenance-long-error-1348x663-2026-12-13.png`、`qa22-admin-student-maintenance-long-error-scroll-bottom-1348x663-2026-12-13.png`；此前被 toast 遮挡的 RED 截图仍保留用于对照。ego-browser 2.2.1，synthetic ADMIN API，未提交资料；仅覆盖该维护弹窗长错误 UI slice。

## 2026-12-13 QA-22 ADMIN AI 授权确认弹窗键盘环路

- `qa22-admin-ai-write-confirm-password-focus-2026-12-13.png`：授权替换草稿“检查并确认”后，opened 焦点落在“当前账户密码”。
- `qa22-admin-ai-write-confirm-execute-focus-2026-12-13.png`：Tab 遍历取消、验证密码并执行、关闭确认窗口，焦点均保持在弹窗内，执行按钮有 2px solid 可见焦点。
- `qa22-admin-ai-write-confirm-escape-focus-return-2026-12-13.png`：Escape 关闭，焦点返回“检查并确认”触发按钮且可见。
- 浏览器事件检查确认没有请求 confirmations 或 execute endpoint。密码框填入的仅是 synthetic 测试字符串、截图保持掩码；未向 API 提交，未执行变更。ego-browser 2.2.1，AI write synthetic stub/Vite 5199，viewport 1693×882。

## 2026-12-13 QA-22 ADMIN 个人中心全键盘序列

- `qa22-admin-profile-full-keyboard-contact-focus-2026-12-13.png`、`qa22-admin-profile-full-keyboard-password-focus-2026-12-13.png`：从用户名开始 Tab 到用户名检查/更新、邮箱/手机号、联系方式检查/保存、当前密码、密码验证和更新密码。操作按钮焦点均为 2px solid；更新密码前需先经 one-shot synthetic 密码验证。
- 仅填入掩码 synthetic 密码用于启用更新按钮、查看焦点；未保存联系方式或提交密码更新，结束前已清空。ego-browser 2.2.1，Vite 5198 → synthetic API 8189，视口 888×478。

## 2026-12-13 QA-22 STUDENT 本人成绩列表 401 恢复

- `qa22-student-own-grades-before-session-expiry-2026-12-13.png`：synthetic STUDENT 自查页有一条本人成绩。
- `qa22-student-own-grades-session-expired-2026-12-13.png`：筛选刷新让 `/me/grades` 返回 401 后回登录、清除 token/user/密码/CAPTCHA 答案，保留 `qa-student-trend` 并加载验证码图像；截图 CAPTCHA 已模糊。
- ego-browser 2.2.1，Vite 5198 → synthetic API 8189，视口 1348×663。仅验证 UI 过期处理，真实 API 会话拒绝路径没有在本次浏览器运行中调用。

## 2026-12-13 QA-22 STUDENT 本人成绩 401 会话清理

- `qa22-student-own-grades-before-session-expiry-2026-12-13.png`：synthetic 本人成绩页有本人记录。
- `qa22-student-own-grades-session-expired-2026-12-13.png`：刷新 401 后回登录，清理本地 session/秘密，保留用户名并刷新 CAPTCHA。
- ego-browser 2.2.1 / Vite 5198 + stub 8189 / 1348×663。Synthetic client-path evidence only.

## 2026-12-13 QA-22 ADMIN 成绩导入真实 API/DB 浏览器往返

- `qa22-admin-grade-import-realapi-before-2026-12-13.png`：真实隔离 API 的 ADMIN 工作区，导入前成绩列表仅有已存在的 Stage 4 Fall 88.50 行。
- `qa22-admin-grade-import-realapi-selected-2026-12-13.png`：从 Apache POI fixture 选择有效 `qa22-real-grade-import.xlsx`（学期 `stage4-2099-spring`，避免与已有记录冲突）。
- `qa22-admin-grade-import-realapi-success-2026-12-13.png`：真实 Spring API multipart 上传成功，页面报告新增 1 行，表格显示 Stage 4 Spring/94.75。
- 环境：浏览器 Vite 5212 代理至本地 Spring Boot 8192；fresh disposable MySQL 33453/schema `stu_stage4_test_qa22gradeui20261213r2`，专用 Redis 16583。浏览器使用只对这份 test schema 有效的合成 ADMIN bearer。MySQL 查询确认事实 `score=94.75/credits_snapshot=3.00/GPA=4.00`，term summary `record_count=1/weighted_average=94.75/GPA=4.00`，class ranking `competition_rank=1`，`GRADE_IMPORT` audit `SUCCESS`。全部数据为一次性测试记录。
- 独立 `Stage4AccountSecurityMySqlTest#gradeImportAllowsAdminAndWritesFactAndDerivedRows` **1/1** 通过；fixture generator test **1/1**。此证据只关闭一个 ADMIN 真实 UI/API/DB import 成功样本，其他角色、XLSX 错误边界、批次和并发仍开放。

## 2026-12-13 QA-22 ADMIN 成绩导入真实 API/UI/DB fixture 续验

- 真实 ADMIN RoleWorkspace 上传有效 `qa22-real-grade-import.xlsx` 到隔离 Spring API；UI 显示新增 1 条、94.75。专用 schema 查询核实事实 score 94.75/credit snapshot 3.00/GPA 4.00，学期 summary 一条/均分94.75/GPA4.00，班级 competition rank=1，`GRADE_IMPORT` audit SUCCESS。
- Browser screenshots: `qa22-admin-grade-import-realapi-before-2026-12-13.png`, `...selected...png`, `...success...png`。ego-browser 2.2.1，实际视口 1348×663。环境与 fixture bearer 限制见 TESTING；不扩展为全导入错误/角色矩阵通过声明。

## 2026-12-13 QA-22-C ADMIN 账户目录长标识、姓名与邮箱

- `qa22-admin-account-long-text-1348x663-2026-12-13.png`：synthetic 账户行包含长 business number、real name、username 与 email。1348×663 下 document width=1348，账户表由 `.account-table-scroll` 内部横向滚动（client 1008/scroll 1070），没有扩宽整页；长标识/姓名/用户名在单元格内换行。
- 首次红测发现完整 email tooltip 的 bounding box 向 viewport 外延伸 29px。全局 dark tooltip 现限制为 `min(600px, calc(100vw - 32px))` 并允许换行；`qa22-admin-account-email-tooltip-1348x663-2026-12-13.png` 验证完整 email 展开在 viewport 内（rect x=437/right=1037）。
- ego-browser 2.2.1，synthetic ADMIN/Vite/API。该切片覆盖账户表长文本和 email tooltip，不代表其他列/页面 QA-22-C 整体完成。
- 修复回归：前端 CSS 新增 global dark tooltip 最大宽度约束与换行规则；`node --test test/*.test.js` **53/53**，`npm run build` 成功（AssistantChart 541.09 kB advisory），`git diff --check` 通过。

## 2026-12-13 QA-22-C 四角色 AI 历史长文本与图表布局修复

- 四角色 AI 会话标题、历史用户消息、图表标题/范围、分类和指标名都改为 long synthetic fixture。首轮真实页面测量发现 `.assistant-thread-top` 标题按内容扩宽至 1344px，把 136px 工具栏推到视口外；长 ChartSpec 使 chart heading/table wrapper 宽达 1284px，刷新等按钮也跑出图表卡片。
- `.assistant-thread-top` 标题现以单行 ellipsis 收纳、工具栏保持固定宽；`.assistant-chart-card` 使用可收缩 grid 列，heading 与 table wrapper 受卡片宽度约束，表格自身保留局部横向滚动。修复后 ADMIN/TEACHER/COUNSELOR/STUDENT 在 1348×663 均实测页面无水平溢出、thread/layout/article/chart card 均不超容器宽、三个图表操作按钮都留在视口/顶栏内；长表仍可内部滚动。
- Screenshots: `qa22-{admin,teacher,counselor,student}-ai-long-history-layout-1348x663-2026-12-13.png`. ego-browser 2.2.1, Vite 5199 + loopback long-text AI history fixture; no real account/model/API/DB.

- 修复方式：`.assistant-thread-top` 标题设为可收缩的单行 ellipsis，线程工具栏保持固定宽度；`.assistant-chart-card` 使用 `minmax(0,1fr)` grid，标题区域/表格 wrapper 的 min-width 受限，图表表格继续在卡片内横向滚动。修复后四角色实页证据显示工具栏可见、无页面溢出、长图表标题/历史消息保留在自身滚动区域。

- Account-table follow-up: business number, real name, username and email hover targets each returned the full original string in an in-viewport tooltip; after setting the internal scroller to its right edge, the detail/edit and grant action cell remained visible/reachable. `qa22-admin-account-email-tooltip-1348x663-2026-12-13.png` visually shows the wrapped email tooltip and local horizontal scrollbar.

## 2026-12-13 QA-22 ADMIN 账户目录列表 401 恢复

- `qa22-admin-accounts-before-session-expiry-2026-12-13.png`：synthetic ADMIN 账户列表在有效会话下显示一条记录。
- `qa22-admin-accounts-session-expired-2026-12-13.png`：账户关键字搜索触发 `/admin/accounts` 一次性 401 后，回登录页并清除 token/user、密码、验证码答案；保留 `qa-admin-trend` 登录名且 CAPTCHA 图像已加载（截图模糊）。
- ego-browser 2.2.1，Vite 5198 → synthetic API 8189，viewport 1348×663。这里只验证前端列表 401 的 session recovery，真实 API 授权/状态拒绝与其余账户 lifecycle 仍独立开放。

## 2026-12-13 QA-22-C ADMIN 账户详情弹窗长值与纵向可达

- `qa22-admin-account-detail-long-text-1348x663-2026-12-13.png`：账户详情显示长工号、用户名、姓名、邮箱；视口 1348×663 下弹窗宽 720px，字段在两栏中换行且无水平溢出。
- `qa22-admin-account-detail-long-text-bottom-actions-1348x663-2026-12-13.png`：详情含管理/密码操作时纵向内容超过 viewport；overlay `overflow-y:auto`，滚到底部可完整显示重置密码按钮。未触发编辑、删除、改角色/状态或密码操作。
- Ego-browser synthetic ADMIN 数据，Vite 5198 → stub 8189。此为详情展示/可滚动性 slice，不覆盖真实 API 生命周期写入。
- 回归：student-maintenance focused test 1/1、完整前端 suite 51/51、build 成功（AssistantChart 541.09 kB advisory），diff check 通过。

## 2026-12-13 QA-22 三种非管理员角色 ADMIN-only 菜单隐藏

- `qa22-teacher-admin-only-management-hidden-2026-12-13.png`、`qa22-counselor-admin-only-management-hidden-2026-12-13.png`、`qa22-student-admin-only-management-hidden-2026-12-13.png`：实际 RoleWorkspace 分别挂载 TEACHER/COUNSELOR/STUDENT，导航无账户/教学资料页面，DOM 无管理页标题及相关创建、模板下载、批量账户操作入口。
- ego-browser 2.2.1，Vite 5198 → synthetic API 8189，视口由浏览器实报。截图证明 UI 菜单与动作隐藏；管理路由 HTTP 拒绝仍由 `Stage4AccountLifecycleMySqlTest` / `TeachingCatalogAdminMySqlTest` 的独立集成证据支持，不混为一次测试。

## 2026-12-14 QA-22-C 四角色 AI 长文本 1280×800 复验

- 复用 QA-22 AI 长历史 TaskSpace 1，以 1280×800 viewport 对 ADMIN、TEACHER、COUNSELOR、STUDENT 实际渲染长会话标题、长历史消息与宽 ChartSpec。四角色均 document width=1280、assistant layout/thread 无内部横向溢出、标题为 ellipsis；顶栏新建/刷新/隐藏会话三个按钮均显示且位于工具栏和 viewport 内；图表卡不溢出，长表仅在表格区域内部滚动（clientWidth=587、scrollWidth=2383）。
- 首次旧脚本失败是验证器选择器错误：将图表卡的“刷新数据”按钮与 `.assistant-thread-tools` 顶栏作边界比较，导致错误失败；实际图表按钮位于 y≈492，顶栏工具按钮位于 y≈116–150。修正为直接检查 `.assistant-thread-tools button` 后四角色复验通过；未发现需改 CSS 的新布局缺陷。
- Screenshots: `qa22-{admin,teacher,counselor,student}-ai-long-history-layout-1280x800-2026-12-14.png`. ego-browser 2.2.1，Vite 5199 + loopback synthetic AI history/chart fixture；无真实账号、模型、API 或 DB。该浏览器尺寸切片关闭，不代表 AI 全状态或 QA-22 整体完成。

## 2026-12-14 QA-22 ADMIN 成绩导入拒绝反馈与重试

- `qa22-admin-grade-import-rejected-retryable-2026-12-14.png`：1348×663 实际 ADMIN RoleWorkspace 上传已选中的合成 XLSX；synthetic API `/grades/import` 返回 400 `GRADE_IMPORT_INVALID_ROW` / `第2行：成绩文件数据无效`。页面在“成绩文件”面板内显示可读 `role=alert`，保留工作簿与导入按钮，成绩行快照不变；截图目视确认右上角批量录入和头像菜单没有被错误覆盖。
- `qa22-admin-grade-import-retry-success-2026-12-14.png`：同一工作簿重试后 synthetic API 返回成功，UI 显示新增 1 条且表格增加一行。仅证明前端拒绝/重试状态；stub 数据为合成数据，不构成后端解析或数据库零写入证据。
- RED 时确认旧版错误 toast 固定浮在右上并遮住页头控件。修复将上传错误放入表单状态，通过 Element Plus `ElAlert` 内联呈现；选新文件或开始重试时清除旧错误，开始重试时清除旧报告；401 仍走统一退出流程。补齐 `ElAlert` 显式导入后实页显示了 alert 文案。
- ego-browser 2.2.1，TaskSpace 2，Vite 5198 → synthetic API 8189；复用 POI 生成的 `stage4-browser-grades.xlsx`。同一流程先用 400 row-validation 拒绝，再用 200 synthetic success 重试。真实 API/DB 的拒绝/回滚证据由 Stage4 HTTP 测试单独负责；该 UI 切片不关闭真实 API 浏览器错误格。

## 2026-12-14 QA-22 TEACHER 成绩导入真实 API/DB 范围拒绝

- `qa22-teacher-grade-import-realapi-before-2026-12-14.png`：isolated Stage4 test API 上 TEACHER 成绩录入页，初始 0 条成绩；`...selected...png` 显示选中两行 POI XLSX。第一行属于教师获准课程，第二行使用未授权课程。
- `qa22-teacher-grade-import-realapi-rejected-2026-12-14.png`：实际 Vue 工作台 multipart POST 到本地 Spring Boot；API 返回 403 `GRADE_IMPORT_REJECTED`，界面以 `role=alert` 显示“第3行：成绩批次校验失败”，保留 XLSX 与可用重试，成绩表仍为 0 条。截图目视复核，1348×663。
- DB 在浏览器请求后复核：`grade_record=0`、`student_term_summary=0`、`class_term_ranking=0`；actor TEACHER ID 3 的 `GRADE_IMPORT` audit 为 `FAILURE/GRADE_IMPORT_REJECTED`，`GRADE_BATCH_CREATE` audit 为 `FAILURE/SCOPE_DENIED`。相同隔离 schema 上先运行的 `Stage4AccountSecurityMySqlTest#gradeImportScopeFailureRollsBackEveryRow` **1/1** 也断言两行工作簿拒绝与零成绩/summary 副作用。
- 环境：ego-browser 2.2.1 / TaskSpace 3；MySQL 9.6 `127.0.0.1:33475`、fresh schema `stu_stage4_test_qa22realimport20261214`；独立 Redis 5.0.14/16595；Spring Boot 4 `test` profile/8193；Vite 5214 代理真实 API。浏览器 bearer 为只对这份 disposable test schema 有效的合成 HS256 token。未使用共享 MySQL 3306/Redis 6379；结束后按本轮进程清理并精确 DROP schema。
- Fixture `qa22-real-grade-import-rejected.xlsx` 由 POI 生成并经 `BrowserAcceptanceWorkbookFixtureTest` **1/1** 重新读取校验。此证据只覆盖 TEACHER 混合授权范围拒绝；其他角色/错误行/文件类型和真实登录流程仍开放。

## 2026-12-14 QA-22 TEACHER 个人中心联系方式真实 API 保存

- `qa22-teacher-profile-realapi-contact-before-2026-12-14.png`：真实隔离 TEACHER profile 初始 email/phone 为空。`...saved...png`：在真实 Vue 个人中心填写合成 email `qa22.teacher.contact@example.org` 与合成 phone `13900139111`，点击保存后观察到实际 XHR `PATCH /api/v1/me/contact` HTTP 200 和成功提示。`...persisted...png`：页面刷新后重新打开个人中心，实际 `GET /api/v1/me/profile` 返回相同 email/phone；1348×663。
- MySQL post-check：`iam_account` TEACHER ID 3 存有完全匹配的 email/phone，`auth_version` 保持 0；最新 `PROFILE_CONTACT_CHANGE` audit 为 `SUCCESS`、actor_id=3，不涉及密码或 token。
- Stage4 已有 `profileReturnsNoCredentialFieldsAndContactUpdatesNormalizeAndClear` fresh-schema **1/1**，本轮在其后将专用测试账户联系方式清空作为浏览器起始 fixture。Ego-browser 2.2.1 TaskSpace 4；MySQL 9.6/33476、schema `stu_stage4_test_qa22profileui20261214`，独立 Redis 5.0.14/16596，Spring Boot 4 `test`/8194，Vite 5215。仅该合成测试账户和 disposable schema；共享 3306/6379 未触碰。
- 此格仅证明 TEACHER 联系方式一次合法写入及刷新读取；重复值/格式拒绝、COUNSELOR/STUDENT/ADMIN 实际 profile 提交、密码更改和上传头像仍分别开放。

## 2026-12-14 QA-22 ADMIN/COUNSELOR 真实联系方式唯一性拒绝与恢复

- ADMIN 在真实工作台将 `qa22-admin-owner@example.org` / `13900139201` 保存成功；截图 `qa22-admin-profile-realapi-contact-before-2026-12-14.png`、`...saved...png`。随后 COUNSELOR 输入同一 email/phone，真实 XHR `PATCH /api/v1/me/contact` 返回 409 `EMAIL_TAKEN`，页面显示“邮箱已被使用”，两个输入仍保留、session 未变；见 `qa22-counselor-profile-realapi-contact-email-collision-2026-12-14.png`。用户随后改用 `qa22-counselor-contact@example.org` / `13900139202`，真实 API 200，成功 toast 显示；reload 后 GET profile 读回保存值，见 `...saved...png` / `...persisted...png`。
- MySQL post-check：ADMIN ID 1 与 COUNSELOR ID 5 分别只持有自己的唯一 email/phone，`auth_version` 均为 0；审计按时序包含 ADMIN `SUCCESS`、COUNSELOR `FAILURE/EMAIL_TAKEN`、COUNSELOR `SUCCESS`，重复邮箱没有被覆盖或转移。
- Stage4 `profileReturnsNoCredentialFieldsAndContactUpdatesNormalizeAndClear` **1/1** 用 fresh schema 提供 ADMIN/COUNSELOR 合成账户；随后 browser 使用其同一 test schema。ego-browser 2.2.1 TaskSpace 5；MySQL 9.6/33477、`stu_stage4_test_qa22profilecollision20261214`，专用 Redis 5.0.14/16597，Spring Boot 4 `test`/8195，Vite/5216；1348×663。没有使用真实用户账户/联系方式，未触碰共享 DB/cache。该格验证 ADMIN 保存、COUNSELOR 唯一冲突拒绝和修正后保存；手机号格式错误及其他角色/密码/头像状态仍开放。

## 2026-12-14 QA-22 STUDENT 真实联系方式唯一性拒绝与恢复

- `qa22-student-profile-realapi-contact-before-2026-12-14.png`：STUDENT ID 4（绑定 profile ID 1）真实个人中心，email/phone 为空。专用 schema 中 ADMIN 是合成联系方式 owner `qa22-student-owner@example.org`/`13900139311`。
- `qa22-student-profile-realapi-contact-email-collision-2026-12-14.png`：STUDENT 提交同一 email 后实际 XHR `PATCH /api/v1/me/contact` 返回 409 `EMAIL_TAKEN`，界面 toast“邮箱已被使用”、保留 email/phone 输入及 STUDENT 会话。随后改用 `qa22-student-contact@example.org`/`13900139312`，XHR 200；保存截图 `...saved...png`，reload 并重新进入个人中心后 profile GET 读回值，见 `...persisted...png`。
- MySQL post-check：ADMIN ID 1 仍持有 owner 值；STUDENT ID 4 保持 student_id=1 并存有独立唯一联系方式，`auth_version=0`；audit actor 4 为 FAILURE/EMAIL_TAKEN 后 SUCCESS；数据库无重复 email，grade_record 仍为 0。
- Stage4 `profileReturnsNoCredentialFieldsAndContactUpdatesNormalizeAndClear` **1/1** fresh schema；ego-browser 2.2.1 TaskSpace 6，MySQL 9.6/33478、`stu_stage4_test_qa22studentprofile20261214`，Redis 5.0.14/16598，Spring Boot 4 `test`/8196，Vite/5217，1348×663。所有账户和联系方式均为合成数据，专用 schema/服务使用完后移除；共享 3306/6379 未触碰。
- 关闭 STUDENT 联系方式实际写入、email 唯一冲突拒绝和修正后恢复这三个相连 UI/API/DB 行为；另有下述 phone 唯一冲突 slice。邮箱/手机号格式拒绝、密码/avatar 与其他 profile state 仍开放。

## 2026-12-14 QA-22 STUDENT phone duplicate refusal and correction

- 专用 fresh Stage4 schema 上 ADMIN 已占用 `13900139311`。真实 STUDENT 页面填写一条新的可用 email 和该已占用手机号后，XHR `PATCH /api/v1/me/contact` 返回 409 `PHONE_TAKEN`；错误 toast 显示“手机号已被使用”，email/phone 输入均保留。随后手机号改成 `13900139312`，同一 email 保存成功，reload 后 GET profile 读回 email/phone。
- Screenshots: `qa22-student-profile-realapi-contact-phone-collision-2026-12-14.png`, `qa22-student-profile-realapi-phone-saved-2026-12-14.png`, `qa22-student-profile-realapi-phone-persisted-2026-12-14.png`; ego-browser 2.2.1，1348×663。MySQL confirms ADMIN owner unchanged, STUDENT ID4/student_id1 has corrected number, `auth_version=0`, audit `FAILURE/PHONE_TAKEN`→`SUCCESS`, and no duplicate phone/email.
- MySQL 9.6/33479 schema `stu_stage4_test_qa22studentphone20261214`, Redis/16599, Spring Boot `test`/8197, Vite/5218; all isolated and removed after run. This closes one real phone uniqueness rejection and recovery slice; other format boundaries and broader profile states remain open.

## 2026-12-14 QA-22 STUDENT contact malformed email and phone

- `qa22-student-profile-realapi-contact-format-before-2026-12-14.png`: actual STUDENT profile starts with empty contacts. Submitting `not-an-email` returns XHR 400 `INVALID_EMAIL`, inline page toast “邮箱格式无效”, and preserves the entered email. Submitting a valid available email plus `12345` returns XHR 400 `INVALID_PHONE`, displays “手机号格式无效”, and preserves both values. Screenshots: `qa22-student-profile-realapi-invalid-email-2026-12-14.png` and `qa22-student-profile-realapi-invalid-phone-2026-12-14.png`.
- Correcting the phone to `13900139355` returns 200; reload and reopening the profile shows `qa22-student-format@example.org` and the corrected phone from GET profile. Screenshots `qa22-student-profile-realapi-format-corrected-2026-12-14.png` and `...persisted...png`.
- MySQL 9.6/33480, schema `stu_stage4_test_qa22studentcontactinvalid20261214`; ADMIN owner was `owner@example.org`/`13900139000`, STUDENT ID 4 remained linked to profile 1. After both 400 responses the student contact columns stayed NULL; after successful correction they contain the values above. Actor 4 audit order: `FAILURE/INVALID_EMAIL`, `FAILURE/INVALID_PHONE`, `SUCCESS`; no duplicate email/phone and no grade rows changed. Ego-browser 2.2.1, Spring Boot `test`/8198, Vite/5219, Redis/16600, 1348×663; task services/schema were removed after use.
- This closes one real UI/API/DB malformed-email and malformed-phone pair with corrected retry. Other field-length and normalization boundaries remain separate QA cells.

## 2026-12-14 QA-22 TEACHER current-password verification, rotation, and session invalidation

- Used the real TEACHER profile page after a fresh focused Stage4 `usernameAndPasswordChangesInvalidateOldBearerCredentials` run established the synthetic `teacher-new` account and initial bearer generation. On the workbench, current-password verification displayed success, the policy-valid replacement stayed masked, and submitting it returned the app to login with local token, user, password and CAPTCHA answer cleared.
- `qa22-teacher-profile-realapi-password-before-2026-12-14.png`, `...ready...png`, `...logged-out...png`; screenshots were visually reviewed and contain no plaintext credential. Browser GET `/api/v1/me/profile` with the pre-change bearer returned 401. No browser `/auth/login` attempt was made.
- To prove the saved password without a login/CAPTCHA flow, a short-lived synthetic bearer for the new database auth version called the existing `/api/v1/me/password-verifications` endpoint; it returned 200/verified=true. This endpoint verifies current password only and creates no reusable authorization grant.
- DB: TEACHER ID 7 username `teacher-new`, ACTIVE, `auth_version=3`, `must_change_password=false`; PROFILE_USERNAME_CHANGE and PROFILE_PASSWORD_CHANGE audits were SUCCESS. One password-change audit belongs to the focused route test, the later one to the actual browser submission. Passwords/hashes/tokens were not printed. The test fixture itself proves old bearer 401 and new-credential authentication in its own isolated execution.
- Ego-browser 2.2.1 TaskSpace 9; MySQL 9.6/33483 schema `stu_stage4_test_qa22passwordui20261214`, Redis/16603, Spring Boot 4 test profile/8201, Vite/5221; viewport 1348×663. The schema and task-owned services were removed after verification; shared MySQL/Redis untouched. Full CAPTCHA login re-entry and other role/password failure paths remain open.

## 2026-12-14 QA-22 TEACHER wrong current-password refusal and retry

- Focused Stage4 `profileAuditCapturesOutcomesWithoutPasswordsOrBearerTokens` **1/1** used one incorrect-current-password HTTP request, asserted `CURRENT_PASSWORD_INVALID`, failed-audit redaction, and still-valid bearer afterward. Its `finally` clears only that synthetic account's sensitive-password failure/lock keys.
- Actual TEACHER profile UI at 1348×663 submitted one wrong password to `/me/password-verifications`: XHR 401 `CURRENT_PASSWORD_INVALID`, visible “当前密码验证失败”, current-password input retained, new-password empty and Update disabled, session remains active. Correct test current password then returned success; current-password field was cleared and Update remained disabled because no new password was entered. Screenshots `qa22-teacher-profile-password-verification-{before,rejected,recovered}-2026-12-14.png` were visually reviewed; values remain masked and omitted from browser output.
- MySQL confirms TEACHER ID 3 `auth_version=0`, ACTIVE, no password-change audit, and one `PROFILE_PASSWORD_CHANGE FAILURE/CURRENT_PASSWORD_INVALID`. The focused fixture clears its failure/lock keys; the subsequent successful verification also clears them. No password change was submitted.
- Ego-browser 2.2.1 TaskSpace 11; MySQL 9.6/33495 schema `stu_stage4_test_qa22passwordverifyerrorui20261214`, Redis/16615, Spring Boot test/8204, Vite/5224. Disposable schema and task services cleaned afterward; shared services untouched. This is one TEACHER wrong-current-password retry slice; lockout boundary and other password paths remain separate.

## 2026-12-14 QA-22 post-rotation CAPTCHA login handoff (pending)

- Password rotation was re-established in fresh `stu_stage4_test_qa22passwordlogin20261214`; current Vue profile, old bearer 401, and replacement-password verification endpoint were checked. Ego TaskSpace 10 is delegated to the user with the real login view open, synthetic username/new password prefilled (password masked), random CAPTCHA loaded and answer blank.
- No `/auth/login` request or login-success screenshot exists yet. This is a pending human CAPTCHA action, not a pass. After user submits, continue in the same TaskSpace to capture the TEACHER workspace and verify session/DB before cleanup.
- Pending disposable services: MySQL 33488, Redis 16608, Spring Boot 8202, Vite 5222 and schema `stu_stage4_test_qa22passwordlogin20261214`. Shared services untouched.

