# Requirements Matrix

Source of truth: [开发文档.md](开发文档.md). This initial matrix groups the complete specification; individual IDs are tracked here as implementation proceeds.

| Area | IDs | Required behavior | Status |
|---|---|---|---|
| Authentication | AUTH-01..06 | Unified login, one-time captcha, throttling, revocation, current identity, immediate credential invalidation | Partial: AUTH-02 challenge issuance/120-second TTL/atomic one-time consumption and Redis fail-closed behavior are implemented with focused Redis tests; login/browser integration still needs real application acceptance. Existing revocation, role/version checks, and limits have prior isolated evidence; broader identity acceptance remains open |
| Profile and system | PRO-01..07, SYS-01..02 | Profile, credential and contact changes, avatar, stable errors and UI states | Stage 4 acceptance complete: isolated profile/contact/username/password/avatar integration, real-API desktop flow, avatar failure handling, and stable session re-login verified; broader role-specific states remain open |
| Administration | ADM-01..15 | Accounts, organization, courses, terms, student records, grants, grades, imports/exports, statistics | Partial: account and grade workbook imports/exports and role scopes passed isolated Stage 4 integration and real-API browser workflows; broader administration and all-role acceptance remain open |
| Cross-cutting | AOP-01..04 | GPA, derived summaries/rankings, class size, audit | GPA, derived summaries/rankings and class size are verified; Stage 4 audit success/failure and password/token redaction now have integration evidence. Broader operation audit coverage remains open |
| Grade rules | Sections 4.1..4.6 | Decimal validation, GPA, weights, summaries, rankings, dashboards | Grade CRUD/batch, term/all-term rankings, role-scoped dashboard, atomic workbook import and filtered export are verified by unit, isolated MySQL and real-API browser evidence; remaining role parity is tracked below |
| Security | Sections 7 and 8 | Token lifecycle, blacklist, data scope, upload safety | Partial: current-role/version rejection, MySQL failure, Redis fail-closed behavior during real process outage, application OS-process restart, prior scope tests, account changes and XLSX resource bounds are verified; student ranking response was narrowed to the authenticated student's row in this session but not behavior-tested; CAPTCHA and broader lifecycle acceptance remain open |
| Frontend | Section 10 | Four role workflows, desktop/tablet UI and actual browser review | Four-role real-API review covers 1440x900, 1280x800, and 768x1024 overviews, plus primary role pages at 1440x900. Remaining QA-22 page/state checks are tracked in `TASKS.md`; mobile viewports are excluded by the 2026-11-28 scope clarification |
| Delivery | Sections 2, 11..13 | Local setup, docs, tests, initialization, independent AOCI | Stage 4 local acceptance and AOCI are aligned; the broader product remains partial pending CAPTCHA, four-role workflows, and remaining requirement IDs |

## Scope Guard

Cloud server deployment and production launch are future work and are not part of the current implementation scope.
