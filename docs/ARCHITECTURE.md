# Architecture

## 当前共享范围入口与扫描边界

AI-SCOPE 读取使用 `service/common/scope/ScopedQueryService` → QueryScopeGuard + 已有 StudentQueryService/GradeQueryService。范围存在性和分页选项通过 mapper/scope 的带主体 SQL 完成；不增加模型可调用的 Mapper。账户版本、绑定与授权在查询前后复核，数量上限在读取明细时执行；公式继续由原领域服务负责。权限解释 service/common/ai/AiPermissionExplanationService 使用相同守卫生成固定规则，AiPermissionsController 只绑定当前认证主体。

完整上下文验证发现 root 自动扫描会将本仓库留存旧包与当前分层组件同时注册，造成 ApiErrors 等 Bean 冲突。StudentSystemApplication 现明确扫描 controller/config/filter/common/aop/mapper 及 service 的 admin/teacher/counselor/student/common 子包。没有删除留存文件、启用 Bean 覆盖或关闭安全/AOP；后续组件放入这些现行层内。隔离完整上下文和 Stage 4 回归已有通过证据，见 [AI-SCOPE 验证](evidence/ai-scope/README.md)。

## AI 助手增量（范围汇总、摘要与部分图表实现；受控写入待实现）

模块时序见 [AI-CONTRACT](AI-CONTRACT.md) 第 1–3 节，候选依赖见 [ADR 0003](adr/0003-ai-runtime-and-state.md)。沿用 controller/dto/service/common 层次，在 service/common/ai 编排模型、会话和工具；工具只调用当前应用服务，不新增无范围 Mapper 或复制领域公式。教师目录按授权班级，成绩事实按班级课程交集。异步工作显式携带服务端凭据引用，持续验证当前身份与范围，不依赖 ThreadLocal 传播。

MySQL 持久化会话和幂等状态，Redis 限流故障拒绝 AI 请求；首期不缓存业务事实或重放旧工具结果。MVC SseEmitter 使用有界执行器，完整模型文本先检查再分块输出。已实现固定容量 AI worker/有界队列、独立凭据复核调度器、60秒任务期限与失效取消、每账户活动任务登记、账户/IP/会话 Redis 限流，以及会话/流/取消控制器。模型流通过每请求临时白名单工具读取 `ScopedQueryService`，只发送去标识汇总 DTO 或经授权校验的单学生成绩 DTO（不含学号、账户标识、联系方式与密码）；不提供 SQL、Mapper 或任意查询入口。成绩事实请求未取得受限查询结果时拒绝模型正文。Dashboard 摘要与图表快照复用统一受限成绩查询；按班级图表聚合由 `GradeReadMapper.scopedClassAnalytics` 在 SQL 内复用角色过滤条件完成，教师班级与课程交集、辅导员负责班级、学生不开放班级比较。由于 Servlet 异步二次分派不持有初始线程的 SecurityContext，安全链仅允许容器内部 `DispatcherType.ASYNC` 续派；外部初始 `REQUEST` 仍必须 bearer 认证，AI 凭据引用在 worker 和工具执行期间继续复核。助手答案经安全过滤后保留段落换行，前端仅将有限 Markdown 标记转为安全 Vue 文本/元素。确认消费与现有代理领域写服务共同提交，保留 AOP 派生事务。Dashboard 事实不等待模型。provider 默认关闭且全局不自动注册工具，聊天显式配置请求级 advisor/callback，另有固定权限规则路由。CORE 本机证据见 ADR 0003。

## Backend Layers

The backend uses the root package `edu.stusystem` with layer packages: `controller` for REST endpoints, `dto` for transport objects, `entity/<area>` for typed domain records, `mapper/<area>` for database contracts and JDBC implementations, `service` for application workflows, `aop` for cross-cutting behavior, `filter` for bearer request authentication, `config` for framework configuration, and `common` for shared errors, request identity, and domain events. Services are grouped under `service/admin`, `service/teacher`, `service/counselor`, and `service/student` when a workflow has a primary role owner. Role-neutral capabilities live under `service/common` and are further grouped by identity, grade, audit, avatar, or file concerns. Counselor use cases are read-only entry points over the shared role-scoped student and grade query services. Test sources mirror the package structure under `src/test/java`.

Controllers bind HTTP inputs and build response envelopes. They must not own SQL, transaction coordination, or data-scope decisions. Services enforce authorization and coordinate domain rules and persistence operations. Domain records use stable IDs and immutable credit snapshots. Persistence implementations must not bypass service authorization or transaction boundaries.

The backend now has focused controllers for authentication, teaching administration, account administration, student administration/query, grades, profile/avatar, and analytics. Controllers inject the application services that own their use cases instead of routing requests through a cross-domain facade. Admin-owned workflows live under `service/admin`; grade writes and imports live under `service/teacher`; counselor read-only workflows live under `service/counselor`; student directory queries live under `service/student`. Shared identity, grade query/derivation, audit, avatar, and spreadsheet services live under `service/common/<area>`. `DomainService` remains only as a compatibility facade for legacy callers and existing integration fixtures. `GradeRecord` is the typed grade domain model; `GradeRecordRepository` and `JdbcGradeRecordRepository` provide the first persistence boundary, including transactional `FOR UPDATE` reads used by grade update/delete.

All application database operations now pass through aggregate-specific interfaces under `mapper` (`*Mapper` / `*Repository`); their JDBC implementations own SQL and row mapping. Import use cases depend directly on the account-creation and grade-write application services rather than routing writes back through the compatibility `DomainService` facade. Import services and tests use the same explicit application and persistence dependencies; they do not construct JDBC adapters. MyBatis-Plus remains available in the stack, but these mapper implementations currently use `JdbcTemplate` rather than MyBatis annotations/BaseMapper.

## Baseline

The intended architecture is a modular Spring Boot 4 application with the available Java 23 runtime and Maven. Keep HTTP controllers, application services, domain rules, persistence mappers, security, and infrastructure adapters as explicit boundaries. Use MyBatis-Plus with MySQL; Redis supports short-lived challenges and throttling, while durable revocation facts remain in MySQL. A Vue 3/Vite single-page app communicates through the versioned REST API.

## Initial Delivery Order

1. Identity and teaching foundation.
2. Grade writes and transactionally consistent derived data.
3. Imports/exports, profile and avatar storage.
4. Complete role workflows and acceptance review.

## Compatibility Decisions

See [ADR 0001](adr/0001-runtime-compatibility.md) for the verified Java 23/Spring Boot 4 build and local startup baseline. AOP grade derivation and census synchronization run in `BEFORE_COMMIT` on the originating transaction through `GradeDerivationAspect` and `DerivedDataService`. Write use cases keep `@Transactional` and `@Audited` on their directly invoked Spring service beans; compatibility facade calls delegate to those beans. Authentication is audited explicitly at the credential boundary: CAPTCHA rejection produces an anonymous failure event; once a unique account candidate is known, `IdentityService.authenticate` records success or failure with that account snapshot. Logout passes the authenticated `CurrentUser` into `IdentityService.revoke`; the audit aspect uses its numeric ID for both actor and target attribution. The aspect normalizes a `CurrentUser` target argument to its account ID. Submitted identifiers, passwords, challenge answers, and bearer tokens are not audit fields. Workbook export is audited at its controller operation boundary because it includes both scoped row retrieval and XLSX generation: `AdminAccountController.export` emits `ACCOUNT_EXPORT`, and `GradeController.exportGrades` emits `GRADE_EXPORT`. The audit aspect records success after a workbook response is built and records stable API failure codes when row retrieval or workbook generation throws. Services retain authorization and business decisions; mappers implement the scoped query predicates, persistence operations, row locks, and compare-and-set writes requested by services.

## Boundaries

Authorization belongs in backend services and scoped queries, not only the UI. MySQL constraints are authoritative for uniqueness and relationships. COS is behind a storage adapter and must fail clearly when unconfigured. No production deployment design is in scope.

## AI grade write drafts

`AiGradeWriteTool` is registered only for ADMIN/TEACHER conversations and exposes visible-name lookup plus single-grade create/update/delete prepare callbacks. It returns a server-built preview and never confirms or executes. `AiWriteDraftController` delegates owner/current-credential checks, password throttling, scope/version/uniqueness revalidation, and confirmation lifecycle to `AiWriteDraftService`. `AiWriteExecutionTransaction` locks and consumes the confirmation in the same MySQL transaction that invokes the proxied `GradeService`, so GPA/summary/ranking derivation participates in the originating transaction. V9 stores only normalized draft fields and a token digest; the original confirmation token is returned once. COUNSELOR/STUDENT are denied before draft/password processing. HTTP/API/UI acceptance remains partial; see `TASKS.md` and `AI-CONTRACT.md`.

## Login identifier uniqueness

Flyway V10 maintains `iam_login_identifier`, a unique registry of normalized username/business number values. Account INSERT/UPDATE triggers modify it in the same database transaction, so concurrent requests and writes that bypass application services cannot create ambiguous login identifiers. Application services precheck and translate conflicts to stable 409 codes; the registry's unique key remains authoritative. Migration backfill fails before creating the permanent registry if legacy accounts have a cross-account collision, and never picks an owner automatically.
