# Development Status

Updated: 2026-11-26

## Repository Directory Tree (2026-11-26)

- Moved the GPA aspect test under `aop`; confirmed API exception and bearer filter tests already reside under their declared `common` and `filter` packages. Other tests remain under `service`.
- Removed the accidentally staged `.idea` project settings from the initial Git index; IDE files remain ignored and local files were not deleted.
- Verification performed: pending directory/package checks, Maven test compilation, and `git diff --check`.
- Remaining: report Maven result and complete the scoped Git commit.

## Backend Package Layout (2026-11-26)

- Reorganized the Java package tree under `edu.stusystem`: `controller`, `dto`, `entity`, `mapper`, `service`, `aop`, `common`, `config`, and `filter`.
- Moved REST controllers, domain records, persistence interfaces/JDBC implementations, security configuration/filter, request identity, cross-cutting aspects, and transaction events into their corresponding layer packages. Updated imports and test package declarations.
- Added `dto.LoginRequest` and moved login request validation out of `AuthController`.
- Concrete Spring application services remain in `service`; no service interfaces were introduced solely to create an `impl` folder. Persistence contracts and implementations are separated under `mapper`.
- Updated `docs/ARCHITECTURE.md` and active package references in `docs/NEXT-STAGE-HANDOFF.md`.
- Verification performed: `mvn -DskipTests test-compile` passed; 83 main and 20 test source files compiled. `git diff --check` passed. Search found no old `api`, `domain`, `persistence`, `security`, or `service.events` package references in Java sources. Tests were not run.
- A previous command accidentally truncated this task log while changing its date. No repository copy was found; this file has been reconstructed from the remaining handoff/acceptance documents and the current session record. Historical wording may differ from the lost version.
- AOCI maintenance: all three machine-issued batches for the final package layout were applied; terminal proof returned `aligned=true` with no findings. No API or persistence contract changed.
- Remaining: run focused behavioral tests for the package relocation when requested.

## Backend Layering (2026-11-25)

- Split REST endpoints into `AnalyticsController`, `GradeController`, `StudentController`, `StudentAdminController`, `ProfileController`, `AdminAccountController`, and `TeachingAdminController`, preserving route paths and server-side authorization.
- Extracted application services for domain creation, student writes/queries, grade writes/queries/analytics, teaching administration, and derived-data maintenance. `DomainService` remains a compatibility facade. Transactional audit annotations remain on directly invoked Spring write services; derived projections remain in the originating `BEFORE_COMMIT` transaction.
- Added typed student/account/grade records and aggregate mapper/repository contracts for identity, students, grades, teaching administration, derived data, audit, avatars, creation, and import lookups. SQL is in JDBC mapper implementations; services retain use-case decisions and coordination. Compatibility constructors support existing direct-construction tests.
- Verification performed during that change: `mvn -DskipTests compile` passed with Java 23.0.1 and Maven 3.9.13; 82 source files compiled. Static controller route scan and `git diff --check` passed. Tests and browser review were not run.
- Remaining: focused behavioral regression testing of student/grade transactions, audit, authorization, imports, avatar cleanup, and derived-data updates. Mapper implementations use JDBC; adopting MyBatis-Plus implementations is separate work.

## Frontend Replacement (2026-11-25)

- Replaced the authenticated legacy dashboard route with the lazy-loaded role workspace; login, bearer-token lifecycle, and backend authorization remain the existing contracts. The isolated preview entry was removed.
- LeiBox was searched for Vue navigation candidates; no candidate fit the dense data workflows, so Element Plus remains in use. Sources and selection rationale are recorded in `docs/COMPONENT_SOURCES.md`.
- Verification recorded for the replacement: `npm run build` passed with 286.76 kB entry JS, 289.44 kB workspace JS, and 381.23 kB CSS; `git diff --check` passed. ego-browser opened the login page at 1440x900 and confirmed the heading, fields, and submit action. Screenshot: `docs/evidence/new-workspace/replacement-login-1440x900.png`.
- Limitation: no authenticated isolated API session was available for this frontend pass. Populated role workspaces, file/profile operations, all-role authorization, and full keyboard workflows were not revalidated here. Mobile-specific layout is not claimed.
- Next: exercise authenticated real-API workspaces with isolated accounts; review populated tables, profile actions, role workflows, and the broader QA-22 viewport/keyboard requirements.

## Accepted Stages and Open Scope

- Stage 3 grade and consistency work is complete for its defined scope. User/Excel import subcases were deferred to later file work; see `docs/STAGE-3-REMAINING-HANDOFF.md`.
- Stage 4 account/grade files, profile/password/contact, avatar lifecycle, security failure paths, audit redaction, and desktop workflows were accepted for the clarified desktop-only scope. Its final isolated verification and browser evidence are documented in `docs/STAGE-4-HANDOFF.md`, `docs/TESTING.md`, and `docs/evidence/stage4/README.md`.
- The broader product is partial. CAPTCHA lifecycle, complete four-role workflows, broader remaining AUTH/ADM/PRO/SYS/AOP/QA requirements, and QA-22's 1440x900, 1280x800, 768x1024, and 390x844 review remain open. The current continuation plan is `docs/NEXT-STAGE-HANDOFF.md`.
- Production deployment remains out of scope.

## Current Verification and Next Steps

- Latest backend verification: `mvn -DskipTests test-compile` passed after package relocation (83 main and 20 test sources). No tests were executed in this session.
- Latest source checks: `git diff --check` passed; old package references are absent from main/test Java sources.
- AOCI maintenance after package relocation completed with an aligned terminal proof and no findings.
- Next: inspect package routing and Spring component discovery, then run focused behavior tests against isolated MySQL/Redis fixtures. Record only results actually obtained.

- Latest backend verification: `mvn -DskipTests test-compile` passed after package relocation (83 main and 20 test sources). No tests were executed in this session.
- Latest source checks: `git diff --check` passed; old package references are absent from main/test Java sources.

## Login Redesign and Legacy Frontend Cleanup (2026-11-26)

- Redesigned the unauthenticated page to use the authenticated workspace's light green-gray canvas, white surface, deep green identity, blue primary action, 12px controls, and 16px outer radius. Removed promotional copy and small-print notes; labels, password visibility, submit loading, and error state provide the needed interaction and feedback.
- Renamed `NewWorkspace.vue` to `RoleWorkspace.vue`, `new-workspace.css` to `role-workspace.css`, and `style.css` to `login.css`; updated lazy import and stylesheet references. Removed unreferenced legacy `DashboardView.vue` and `stage4.css`.
- LeiBox search returned `otp-verification`; not integrated because its verification requires a real challenge API, which the current backend does not provide. CAPTCHA remains open under AUTH-02; no front-end-only verification was added.
- Verification performed: `npm run build` passed after the rename (entry JS 287.28 kB, workspace chunk 289.45 kB, CSS 378.52 kB); `git diff --check` passed before the final visual-only refinement. ego-browser 2.2.1 opened the app at 1440x900 and 390x844; both semantic snapshots showed the title, labeled identifier/password fields, and submit control. Desktop screenshot: `docs/evidence/new-workspace/login-redesign-1440x900.png`. No credentials were entered; authentication and CAPTCHA flows were not tested.
- Remaining: rerun build and diff checks after final CSS refinement, update AOCI after final stable source state, and implement CAPTCHA only with the corresponding API contract. Existing four-role real-API verification limits remain as previously recorded.
- Next: run the final frontend build and legacy-reference check, then continue the CAPTCHA contract/design work when authorized by the requirements phase.
