# 阶段一服务端路由追踪矩阵

更新日期：2026-12-14

当前源码 fresh 集成检查点：Stage3 `GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest` **82/82**；Stage4 `AuthCaptchaLoginMySqlTest,Stage4AccountLifecycleMySqlTest,Stage4AccountSecurityMySqlTest,Stage4StudentAdminMaintenanceMySqlTest` **108 total/105 passed/3 gated skipped**，均 0 failures/errors。`/scope/options` grants/identity/state mutation race 加 GET 共享锁 focused **6/6**；CAPTCHA peer/header boundary **1/1** 为移除前历史结果，不代表当前登录实现复测。最终复跑使用逐一核验归属的 task-owned MySQL/Redis 和空 schema/Flyway V1–V14。较早一次 33521/16641 端口归属误判与清理操作已记录；已知影响和复跑边界见 [TESTING.md](TESTING.md)、[TASKS.md](TASKS.md)。这些整类结果不改变下表其余 Partial 状态，也不构成阶段完成。

本表按 `src/main/java` 当前 Spring MVC 映射建立，路由合并了共享 controller 中相同的映射；只记录有可定位直接 HTTP/数据库测试证据的行为。`Partial` 表示路径有代表性证据，但未完成端点×角色×错误/范围组合；不能用于推断整体通过。AI 路由属于阶段二，在此仅列排除边界。

## 身份与个人资料（AUTH/PRO）

| 方法 | 路由 | 状态/直接证据 | 未闭合格 |
|---|---|---|---|
| GET | `/auth/captcha` | 已移除，不再注册；`AuthControllerLoginTest#captchaEndpointIsNotRegistered` 验证 404 | 不适用 |
| POST | `/auth/login` | 部分：`AuthControllerLoginTest` 验证仅标识/密码登录并先校验 IP limiter；`LoginRequestRateLimitServiceRedisTest` 验证 60/60s、peer 隔离和 Redis fail-closed；账号 5 次失败锁定由既有 IdentityService 保留。历史真实 MySQL/CAPTCHA 登录类未在本轮重构后复跑 | 当前真实 MySQL 无验证码登录、Redis 故障 HTTP 路径及四角色真实浏览器流程仍待验证 |
| POST | `/auth/logout` | 部分：Stage4 logout 重复/过期撤销用例 | 角色×路由及 Redis 故障格 |
| GET | `/me`、`/me/profile` | 部分：Stage4 `profileReturnsNoCredentialFieldsAndContactUpdatesNormalizeAndClear` 现用真实 HTTP 读取四角色自身 profile，排除凭据字段；另有 opt-in `profileBearerFailsClosedWhenDedicatedMysqlStops` 在有效 bearer 后停专用 MySQL，真实 `/me/profile` 返回 503 `AUTH_STATE_UNAVAILABLE` /“认证状态暂不可用”；focused 1/1，精确 schema/专用服务已清理。最新完整 fresh Stage4 Security 回归 **62 total/60 passed/2 gated skips/0 failures/errors** | 非 active/被撤销、其他 DB 依赖故障状态与各角色页面恢复 UX |
| PATCH | `/me/username`、`/me/contact` | 部分：Stage4 长度、唯一性、规范化、清空、拒绝无变更用例；真实 HTTP 并发更新 email/phone 两字段均一成功、一 409 且冲突字段码分别 `EMAIL_TAKEN`/`PHONE_TAKEN`，失败 actor 审计也保留字段码；触发器同步了两个 DB 写入窗口以复现唯一索引冲突 | 更多跨字段/空值/保持不变及并发组合、全错误格 |
| GET | `/me/availability` | 已覆盖代表行为：Stage4 `availabilityChecksUsernameEmailAndPhoneForSelfAndOtherAccounts` | 参数/并发完整格 |
| POST | `/me/password-verifications` | 已覆盖主要 HTTP 生命周期：三次错密锁定，锁内正确密码仍 429 且计数/TTL 不扩展；新增八请求真实并发错误验证，锁状态保持账户级且正确密码仍 429；opt-in fresh MySQL/Redis HTTP 验收实际等待 311.2 秒自动解锁，再正确验证成功并清除计数 | Redis 断连与窗口精确临界竞态仍开放 |
| PUT | `/me/password` | 部分：Stage4 成功改密及旧 bearer 失效；真实 HTTP 覆盖策略不合格新密码→400 `INVALID_PASSWORD`、新密码复用当前密码→400 `PASSWORD_REUSE`；拒绝后 hash/authVersion 不变、旧 bearer 仍有效、敏感验证计数/锁不扩增，失败审计无凭据；最终 fresh Stage4 Security **62 total/60 passed/2 gated skips** | 其余非法字段/空值、角色、Redis/DB outage 及并发交叉格 |
| POST/GET/DELETE | `/me/avatar` | 部分：Stage4 owner、上传/读/删除、清理重试；实际 HTTP 覆盖恰好 2 MiB/20M pixel PNG 边界、PNG/JPEG/GIF/WebP 成功、空/SVG/MIME 欺骗/不可解码 WebP 拒绝，拒绝码/旧头像保留/审计均有断言 | JPEG/GIF/WebP 的字节/像素极限边界、更多损坏内容和存储依赖故障格 |

## 管理资源、账户与学生（ADM/SYS/AOP）

| 方法 | 路由 | 状态/直接证据 | 未闭合格 |
|---|---|---|---|
| GET/POST/PATCH/DELETE | `/admin/{departments,classes,courses,terms}` 与 `/{id}` | 部分：`TeachingCatalogAdminMySqlTest` 最新 **20/20**，CRUD、非 ADMIN 拒绝、分页/引用保护；匿名对四类资源 POST/PATCH/DELETE 均 401，行数/审计/样本值不变；班级/课程 POST 越界入学年、无效学院、负学分、重复名称均有稳定 400/409 与零新增/失败审计；学院/班级/课程三类同名 ADMIN 并发 POST 均实测一条 200、一条字段化 409、唯一行与配对审计；班级 RED 200/500 已修复；学期创建/PATCH 参数、保留码及并发重复编码→`TERM_CODE_TAKEN`、重复学年序号→`TERM_ORDER_TAKEN` 均有直接 HTTP/DB/审计证据；删除引用保护与 course DELETE×teacher scope 替换已有证据，新增 class DELETE×COUNSELOR scope 替换竞态只允许 `CLASS_IN_USE` 或 `SCOPE_TARGET_NOT_FOUND` 合法串行结果，无孤儿授权且审计匹配 | 目录并发以外的其他字段竞争、全角色组合、学期删除引用来源和其他删除/维护并发 |
| GET/POST/PATCH/DELETE | `/admin/students` 与 `/{id}` | 部分：Stage3 `GradeConsistencyMySqlTest` 最新 **56/56**；ADMIN GET 过滤/分页/无副作用、TEACHER/COUNSELOR/STUDENT GET 403；ADMIN 单条 POST 学院班级不匹配 400 `CLASS_DEPARTMENT_MISMATCH`、重复学号 409 `STUDENT_NUMBER_EXISTS`，均零档案/人数副作用且失败审计匹配；人数派生 UPDATE 故障时 ADMIN 单条 POST HTTP 500 `INTERNAL_ERROR`、档案/人数回滚且无成功审计；Stage4 `Stage4StudentAdminMaintenanceMySqlTest` 最新 **10/10**：拒绝/绑定错误目标/同账户绑定竞争；学生跨班 PATCH 和单条 DELETE 的 census UPDATE 故障均 HTTP 500、profile 与 class_count 回滚且仅有 OPERATION_FAILED 失败审计；成功调班/绑定解绑/删除也有 HTTP 证据，删除后检查新旧班人数一致；最新 Stage4四类最终fresh组合 **106 total/103 passed/3 gated skips** | ADMIN 创建/更新其他字段错误、单条与批量/绑定交叉竞态及目录筛选×拒绝参数矩阵仍开放 |
| POST | `/admin/students/batch` | 部分：Stage3 service 原子性/派生既有证据及 Stage4 非 ADMIN HTTP 拒绝；ADMIN HTTP 覆盖两行跨班成功、坏行零部分写/逐行审计、人数派生故障整批回滚、空批/重复/超量边界；单条与批量同号竞争一胜一败；新增两个部分重叠多行批次 `{shared,A}`×`{B,shared}` 实际并发，一批成功、一批 409 `STUDENT_NUMBER_EXISTS`，败方独占行回滚、只落赢家两行/人数+2并有一成功一失败审计；fresh Stage3 `GradeConsistencyMySqlTest` 最新 **56/56** | 更多 row 字段错误×位置、更多批次/请求扇入及其排序组合、其它班级锁并发与依赖故障 |
| PUT | `/admin/students/{id}/account` | 部分：Stage3/Stage4 绑定替换/撤销 token、ADMIN 双向绑定/替换/解绑与三个非 ADMIN 拒绝；新增不存在账户 ID→404 `ACCOUNT_NOT_FOUND`、非 STUDENT 账户→409 `ACCOUNT_ROLE_MISMATCH`、已绑定其他档案→409 `ACCOUNT_ALREADY_BOUND`，关系/账户安全快照不变且字段化失败审计匹配；两档案并发争用同一 STUDENT 账户真实 HTTP 一胜一败、败方 `ACCOUNT_ALREADY_BOUND`，只保留一条双向绑定、authVersion 只增一次且成功/失败审计各一；Stage4 Student Maintenance **9/9** | 停用 STUDENT 账户目标、不同账户争用多档案及更广绑定解绑并发顺序仍开放 |
| POST | `/admin/student-accounts` | 部分：Stage4 Lifecycle 指定/全部、重试跳过、预检零写、意外插入故障回滚及强制改密；匿名 401、TEACHER/COUNSELOR/STUDENT 403 且账号/绑定/审计零变化；选择形状错误 `EMPTY_BATCH`、双模式 `INVALID_SELECTION`、非法 ID `INVALID_STUDENT_ID`、1001 项 `BATCH_TOO_LARGE` 均为稳定 400、无账户/绑定写且失败审计匹配；完全重叠集合并发均 200/合计 2 创建+2跳过，部分重叠 `{1,2}`×`{2,3}` 均 200/3创建+1跳过；`allUnbound:true` 与显式重叠并发在统一升序主键锁修复后均 200、每档案一个双向绑定账户、每请求成功审计；Stage4 Lifecycle 最新 **29/29** | 更大请求扇入和更多多集合交错顺序 |
| GET/POST/PATCH/DELETE | `/admin/accounts` 与 `/{id}` | 部分：Stage4 lifecycle/security 列表；manual POST 非法 role/password/email/phone 分别返回稳定 400 码，账户/标识无写入且失败审计匹配；PATCH 禁止字段 role/password/authVersion、非法 email/phone、空 body、空白姓名均有稳定错误码，完整账户快照/标识不变和字段级 failure audit；新增姓名 80 字符成功、81 字符 400 `INVALID_REAL_NAME` 且值保留；显式 `email:null,phone:null` 成功清空并保留省略的姓名/安全字段/标识 registry，成功审计匹配；目录筛选、last-admin/bound-student 删除、并发删除/状态、建户标识/contact 竞争已有证据；fresh Stage4 Lifecycle 最新 **26/26** | 更多筛选边界/组合、其他建户/PATCH 字段长度、引用及多目标/字段并发交叉组合 |
| GET/PUT | `/admin/accounts/{id}/{course-scope,class-scope}` | 部分：Stage4 grant 替换、重复 ID 去重、空集合清空、缺失目标/角色错配/非管理员拒绝；集合有效/无效 ID 的 HTTP 原子性已有直接证据；course-scope 集合替换×TEACHER→COUNSELOR 并发按合法串行结果 200 或 `INVALID_SCOPE`，最终无课程授权泄漏；class-scope 集合替换×TEACHER→COUNSELOR 并发两请求均成功，最终授权集合为合法的0或2项；两条均核对角色/集合审计、无孤儿 grant；fresh Stage4 Security **62 total/60 passed/2 gated skips** | 其他角色变更、清空/重复/invalid target × 全角色交叉、与撤权/删除/依赖故障的并发组合仍开放 |
| PUT | `/admin/accounts/{id}/{role,status,password}` | 部分：Stage4 role/status/password 生命周期与并发保护；新增 ADMIN PUT status=`PAUSED` HTTP 400 `INVALID_STATUS`，account/authVersion/grants 零变化并留同码失败审计；fresh Stage4 Lifecycle **21/21** | 其他非法角色/密码参数、依赖故障与并发状态交叉格 |
| PUT | `/admin/accounts/{id}/{scopeType}/{targetId}` | 部分：Stage4 单项授权成功、角色不符及不存在 course/class target 的 HTTP 格；missing target 为 400 `SCOPE_TARGET_NOT_FOUND`，失败审计同码、grant 行数不变；并发 course grant×TEACHER→COUNSELOR、class grant×COUNSELOR→ADMIN 和 class grant×TEACHER→COUNSELOR 均有实际 HTTP/DB 证据，按各自合法串行顺序核验最终授权及审计；后者两请求均 200，最终 COUNSELOR 的班级授权为 0 或 1（取决于串行先后），无重复/孤儿授权，教师课程授权清零，角色和授权成功审计各一；Stage4 Security 最新 **62 total/60 passed/2 opt-in skips** | 重叠授权替换/删除的更多并发顺序、依赖故障及所有角色/授权目标组合仍开放 |
| GET/POST | `/admin/accounts/{import-template,import,export}` | 部分：Stage4 ADMIN workbook import成功/重复标识幂等重试、模板/导出均有HTTP/审计证据；TEACHER/COUNSELOR/STUDENT携带有效合成XLSX与临时口令请求模板、export、import均403，目标账户、学生、grant和teacher安全快照不变，无import/export成功审计；fresh Stage4 Security **62 total/60 passed/2 opt-in skips** | 匿名、坏工作簿、字段边界与依赖故障完整组合仍开放 |
| GET | `/admin/audit-events` | 部分：Stage3/Stage4 审计元数据与脱敏；`GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging` 覆盖匿名 401、非 ADMIN 三角色 403；`#auditEventsClampLimitsAndReturnOnlyRedactedMetadataNewestFirst` 覆盖默认 100、0→1、1、500、501→500、无效类型 400、500 条上界、最新优先、脱敏字段缺失和读取无审计副作用；该类当前 fresh 全量 **56/56** | 依赖故障行为及更广 AOP 异常分支 |
| GET | `/admin/classes/statistics` | 部分：Stage3/Stage4 统计与范围样本；同一 Stage3 HTTP 方法覆盖 ADMIN 正向和其余三角色 403；新增 malformed `departmentId`/`entryYear` 真实 HTTP 400 `VALIDATION_ERROR`，grade/summary/ranking/census/audit 均不变；Stage3 全类最新 29/29 | 依赖故障、数值边界/未知筛选值语义及完整角色×参数格 |
| POST | `/admin/derived-data/rebuild` | 部分：Stage3 ADMIN 重建成功修复人数；匿名→401 `UNAUTHORIZED`，TEACHER/COUNSELOR/STUDENT→403 `FORBIDDEN` 且 summary/ranking/人数/audit 无变化；ADMIN summary INSERT、ranking INSERT、census UPDATE trigger 故障均实际返回500并完整回滚旧 summary/ranking快照及故意不准census=99，只留 `DERIVED_DATA_REBUILD/OPERATION_FAILED` failure audit；fresh Stage3 `GradeConsistencyMySqlTest` **56/56** | 更丰富原始损坏组合及并发 rebuild/维护竞争仍开放 |
| GET | `/scope/options` | 部分：ADMIN 返回完整目录；TEACHER/COUNSELOR 空授权返回空 class/course；STUDENT 实际只返回空 class/course 与可用 terms，不含 departments，读取不写审计；真实 HTTP/DB 覆盖 ADMIN PUT TEACHER course-scope 与 COUNSELOR class-scope，在 trigger 暂停写入窗口时 OPTIONS 请求等待后只返回已提交的新授权集合，且配对成功审计匹配；options 使用兼容共享锁，两个 GET 可同时完成；TEACHER role/status/authVersion change、STUDENT binding/authVersion change 在 bearer filter 后提交时，旧主体均等待后收到 401；GradeConsistency 当前 fresh **62/62** | 匿名/伪造 bearer、参数、数据库/缓存故障与页面恢复状态仍开放 |

## 成绩、范围与统计（ADM/SYS/AOP）

| 方法 | 路由 | 状态/直接证据 | 未闭合格 |
|---|---|---|---|
| GET | `/students` | 部分：Stage3/4 角色列表样本；四角色非法分页格已有，TEACHER 和 COUNSELOR 空授权且带显式 classId 筛选时目录均为空 | 关键词/class 组合全矩阵及其它错误参数/依赖故障格 |
| GET | `/students/{id}/grade-summary` | 部分：Stage3 角色详情、ADMIN term/course 正向；ADMIN 缺失学生 ID 404 `NOT_FOUND`；TEACHER/COUNSELOR 的缺失 ID 与未授权真实学生均统一 403 `SCOPE_DENIED`（COUNSELOR code/message 同形），无数据/审计副作用；TEACHER 显式授权 term/course 返回准确行和 summary、未授权课程空结果，COUNSELOR 显式 term/course 精确过滤均有 HTTP/DB 证据；fresh Stage3 全类 36/36 | 多课程/多班过滤交叉、COUNSELOR 授权变化时序、学生目标和过滤参数完整笛卡尔组合、依赖故障仍未全矩阵化 |
| GET | `/me/grades`、`/me/grade-summary` | 部分：Stage3 学生本人/伪造 studentId 忽略、非学生拒绝；`/me/grades` 现存 term 返回本人两行、未知 term 返回空页且读无副作用；Stage4 ACTIVE STUDENT 缺失绑定时 `/me/grades` 空页、`/me/grade-summary` 400 `STUDENT_REQUIRED`；最新完整 Stage3 `GradeConsistencyMySqlTest` **56/56**、Stage4 Security **62 total/60 passed/2 opt-in skips** | STUDENT 绑定/解绑生命周期与其他错误参数、认证依赖故障格 |
| GET | `/grades` | 部分：Stage3 ADMIN/TEACHER/COUNSELOR/STUDENT 的非法分页/分数区间/malformed term 均稳定返回 400，快照证明 grade/summary/ranking/audit 零变化；七条匿名路由 401；COUNSELOR/TEACHER 在各自负责/授权班级∩课程下叠加 scoreMin+keyword 精确返回预期行，未授权 teacher course 显式过滤为空且读取无事实/审计副作用；fresh Stage3 `GradeConsistencyMySqlTest` 最新 **56/56** | term/score 数值边界、更多 filter 排列、不同授权规模及依赖故障 |
| POST/PATCH/DELETE | `/grades`、`/grades/{id}` | 部分：Stage3 CRUD、旧新归属及派生事务；ADMIN stale PATCH/DELETE冲突无副作用；TEACHER越权/目标范围 PATCH、DELETE均`SCOPE_DENIED`且facts/projections/census不变并逐action审计；COUNSELOR/STUDENT写拒绝也无副作用；ADMIN派生故障事务回滚；TEACHER单条/批量新增及PATCH/DELETE×course-scope撤权两方向真实HTTP并发已验：写先行成功后撤权，撤权先行写403 `SCOPE_DENIED`且facts/summary/ranking快照不变。Stage3 combined **76/76**（GradeConsistency56/56） | 同路由其余角色/依赖故障交叉；导入撤权顺序见下行 |
| POST | `/grades/batch` | 部分：Stage3原子批量与范围拒绝；TEACHER class/course交集内批次、超范围第二行拒绝零部分写；COUNSELOR/STUDENT有效批次403、facts/projections/census不变；ADMIN HTTP边界/成功及派生故障整批回滚；TEACHER批量新增×course-scope revoke和×class-scope revoke两种HTTP顺序均有证据：写先行POST/撤权均200且整批写入、授权清空；撤权先行批次403 `SCOPE_DENIED`，失败审计匹配、grade/summary/ranking/census快照不变。Fresh Stage3 `GradeConsistencyMySqlTest` **56/56** | TEACHER成绩import×course/class撤权、其他角色、更多row顺序及依赖故障组合仍开放 |
| GET/POST | `/grades/import-template`、`/grades/import` | 部分：Stage4 TEACHER multipart成功/混合范围拒绝整批回滚；ADMIN multipart成功并覆盖派生故障回滚；Stage3 COUNSELOR/STUDENT模板与multipart拒绝且零facts/summary/ranking/census/audit副作用；TEACHER POI真实XLSX multipart import × course/class-scope revoke两种双顺序：写先行导入/撤权均200且两行提交后授权清空；撤权先行import403 `GRADE_IMPORT_REJECTED`，内层batch `SCOPE_DENIED`、外层失败审计匹配且完整快照不变；新增有效首行+越界第二行真实XLSX返回400 `GRADE_IMPORT_INVALID_ROW`、指出源工作表第3行，零部分事实/投影/人数变化，只有导入失败审计且未调用batch事务。Fresh Stage3 `GradeConsistencyMySqlTest` **56/56**、Stage4 Security **62 total/60 passed/2 opt-in skips** | 其他角色、更多列/类型/header/重复键/文件大小与依赖故障交叉仍开放 |
| GET | `/grades/export` | 部分：Stage4 无分页导出、教师班级∩课程范围；HTTP 用例逐字段验证 studentId/termId/classId/courseId/scoreMin/scoreMax/keyword 行数、组合筛选、范围外 empty；ADMIN/TEACHER 成功而 COUNSELOR/STUDENT 403；10,000/10,001 行边界、公式样式姓名 STRING | 更多过滤交叉组合、排序/分页边界、其它公式字符/列、依赖故障和错误审计格 |
| GET | `/classes/{classId}/rankings`、`/all-terms` | 部分：Stage3 ADMIN/COUNSELOR/学生本人成功，TEACHER `ROLE_REQUIRED`；COUNSELOR 撤权和 STUDENT 越班两种排名均 `SCOPE_DENIED`；ADMIN/COUNSELOR/STUDENT 缺 `termId` 均 `VALIDATION_ERROR`；ADMIN 不存在 classId 的 term/all-terms 路由、以及 ADMIN/COUNSELOR/STUDENT 对授权存在班级查询未知 term 均返回空列表；本轮补 ADMIN 缺失 classId 的 term/all-terms 200/空列表，TEACHER 两路由 `ROLE_REQUIRED`，COUNSELOR/STUDENT 两路由均 `SCOPE_DENIED`，拒绝不写审计；malformed classId/termId 返回 `VALIDATION_ERROR` 且快照无变化；fresh Stage3 `GradeConsistencyMySqlTest` 最新 **56/56** | 其它无效 `classId`/`termId` 角色交叉、越权拒绝审计细节及依赖故障 |
| GET | `/analytics/overview`、`/analytics/overview`（兼容映射） | 部分：Stage3 四角色趋势指标/范围及匿名拒绝 | 全组合过滤、错误/依赖故障格 |

## 通用错误与交叉切面

`ApiErrorsTest` 覆盖稳定错误映射；Stage3/4 集成覆盖若干 401/403/404/409/429/503 行为；`AuditPersistenceFailureTest` 2/2 覆盖代理调用时审计落库失败不覆盖业务结果且不泄漏异常消息/凭证。GPA、ALL/学期汇总、班级人数/排名主要事务由 `GradeConsistencyMySqlTest` 与相关单测覆盖。完整 AOP 切面×操作×成功/拒绝/异常组合仍开放。

## 2026-12-11 contact 唯一性竞态修复

`Stage4AccountSecurityMySqlTest#concurrentManualAccountCreationMapsEmailAndPhoneRacesToStableConflicts` 和 cross-field identifier race 在 fresh `stu_stage4_test_contactfix20261211` / MySQL 9.6 33341 / Redis 16431 合跑 **2/2**；完整 Security 类最终源码 **45 total / 44 passed / 1 opt-in skipped / 0 failed**。邮箱/手机号 duplicate-key 现在由 JDBC 仓储依据明确唯一索引名映射，无失败后的 contact/registry 锁查询；见 `TESTING.md`。独立 schema 已 DROP，专用端口均关闭。该结果关闭的是建户 contact race 格，不关闭本矩阵其余 partial/open 格。

## 2026-12-11 audit-events limit HTTP 矩阵

`GradeConsistencyMySqlTest#auditEventsClampLimitsAndReturnOnlyRedactedMetadataNewestFirst` 在 fresh `stu_stage3_test_auditmatrix20261211` 使用 505 条合成 metadata 记录，真实 HTTP 验证默认 100、limit 0 clamp 为 1、1、500、501 clamp 为 500、类型错误返回 400 `VALIDATION_ERROR`、结果按最新 ID 倒序、响应不含密码/hash/token/request body/secret 字段且读取不写审计。定向 **1/1**；Stage3 全类最终 **28/28**。独立 schema 已 DROP，专用 MySQL/Redis 33342/16432 已关闭。此格关闭 audit-events 参数/脱敏样本；系统依赖故障和完整 AOP 异常矩阵仍开放。

## 阶段边界

初次静态盘点时未执行数据库测试；随后于 2026-12-11 建立专用 loopback 环境并运行下列套件。AI assistant 路由归阶段二，页面/键盘证据归阶段三，不由本表关闭。

## 2026-12-11 本轮运行证据

- Java 23.0.1 / Maven 3.9.13；临时 MySQL 9.6 绑定 `127.0.0.1:33321`，专用 Redis 绑定 `127.0.0.1:16412`，禁用持久化。Stage 3 与 Stage 4 使用独立全新 schema，各自执行 Flyway V1–V14。
- `mvn '-Dtest=GradeConsistencyMySqlTest,TeachingCatalogAdminMySqlTest' test`：34/34，0 failures/errors/skips。
- `mvn '-Dtest=Stage4AccountSecurityMySqlTest,Stage4AccountLifecycleMySqlTest,Stage4StudentAdminMaintenanceMySqlTest,AuthCaptchaLoginMySqlTest' test`：62/62，0 failures/errors/skips。
- 增加 `/admin/derived-data/rebuild` 非管理员拒绝后零副作用的数据库计数断言，并运行 `mvn '-Dtest=GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging' test`：1/1。
- 扩展头像实际 HTTP 测试：使用 2 MiB+1 multipart 内容断言 400 `AVATAR_TOO_LARGE`，数据库保留原头像 object key 和唯一资产记录；定向 Stage4 测试 1/1。
- 最终 fresh-schema 复跑 Stage3 34/34，Stage4 Security 43/43；Surefire XML 确认既有头像测试方法已包含并执行新增 2 MiB+1 场景。
- `GradeConsistencyMySqlTest#authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging` 增加四角色 `/grades` 与 `/students` 非法分页、成绩反向区间稳定错误和零副作用断言，以及匿名访问七个读路由的 401 断言；全类在 fresh `stu_stage3_test_directoryfilters20261211` 上 27/27。
- 同一 Stage3 HTTP 用例现在覆盖成绩导出角色组合：ADMIN、TEACHER 返回 XLSX MIME 且成功审计；COUNSELOR、STUDENT 返回 403 `ROLE_REQUIRED` 且分别记录拒绝审计。全类在 fresh `stu_stage3_test_exportroles20261211` 上再次 27/27。
- Stage4 `gradeExportUsesScopedFullFilterAndDoesNotRequirePageParameters` 逐字段核对 studentId=1 row、termId/classId/courseId=25、scoreMin=80→15、scoreMax=75→6、keyword 精确学号=1、0..100 边界=25；外班 studentId、外班 classId、外课 courseId 均得到空工作簿。多字段组合=1 row。教师默认导出排除“外班但授权课程”和“授权班级但外课”，ADMIN 同查询包含两条。定向 fresh `stu_stage4_test_exportfilters20261211` **1/1**；此前完整类 final scope/limit fixture **43/43**。
- `authenticatedHttpScopesCoverWritesDetailsRankingsAndStudentPaging` 清除教师全部 class/course grants 后验证 students/grades/analytics/options 均为空、summary 详情及单条/批量写拒绝、成绩导出仅表头，facts/summaries/rankings 不变且 create/batch 分别留下 SCOPE_DENIED 审计；完整 fresh `stu_stage3_test_emptyteacheraudit20261211` Stage3 类 **27/27**。
- 同一 Stage3 HTTP 类增强排名格：学生查询别班 term/all-term rankings 和 COUNSELOR 撤销该班授权后查询两种 rankings 均稳定返回 `SCOPE_DENIED`；ADMIN/COUNSELOR/STUDENT 遗漏必填 `termId` 均 400 `VALIDATION_ERROR`。完整 fresh `stu_stage3_test_rankingsparams20261211` **27/27**。
- Fresh Stage4 `Stage4AccountSecurityMySqlTest#counselorWithNoClassGrantsCannotReadOrWriteOutsideScope` 验证 COUNSELOR 无 grant 时 students/grades/analytics/options 返回空，summary/ranking/export/import/template 和单条/批量写拒绝；当前普通完整 Stage4 安全类为 **44 total/43 passed/1 opt-in skip**。
- `Stage4AccountLifecycleMySqlTest` 在 fresh `stu_stage4_test_unbinddelete20261211` 完整类 **12/12**；HTTP 删除最后活跃管理员→`LAST_ACTIVE_ADMIN`、仍绑定档案学生账户→`STUDENT_ACCOUNT_BOUND`，都保留目标状态/失败审计；同一绑定 fixture 随后显式解绑再删成功，双向关系清空、authVersion 两次递增、旧 bearer 401、soft-delete/成功审计正确。
- 首次并发互删测试复现一个 200 成功、另一个 `INTERNAL_ERROR`；InnoDB deadlock report 显示事务分别持有不同管理员主键行锁，随后均以相同排序执行 active-admin `FOR UPDATE` 而互等。`IdentityService` 现让 role/status/delete 操作统一先按 ID 锁整个活跃管理员集合，再锁目标账号，`ensureAnotherActiveAdmin` 复用已锁集合。修复后并发 HTTP 回归一个 200、一个 409 `LAST_ACTIVE_ADMIN`、一活跃/一软删且 success/failure audit 各一；lifecycle fresh suite **13/13**、既有并发降级 focused case **1/1**。
- 新增 MockMvc HTTP 并发 status-disable：两个管理员同时 PUT disabled，一方 200、一方 409，最终一活跃一停用，SUCCESS/FAILURE 审计各一；focused 1/1。生命周期类最终 **14/14**。
- lifecycle + security fresh 合跑 `Stage4AccountLifecycleMySqlTest,Stage4AccountSecurityMySqlTest` **57 total, 56 passed, 1 opt-in skip, 0 failures/errors**（该合跑在加入 status-disable 用例前；最终生命周期独立 fresh 类 14/14），验证共享锁序修复和相邻安全路径。
- 增加 mixed concurrent DELETE×disable HTTP 交叉顺序，一成一败 `LAST_ACTIVE_ADMIN`、最终一活跃管理员及一 success/一 failure 审计；fresh lifecycle **15/15**；最终 lifecycle+security合跑 **59 total/58 passed/1 opt-in skip/0 failed**。
- `avatarUploadReadAndRemovalAreBoundToAuthenticatedOwner` 验证 5,000×4,000=20,000,000 pixels 的有效 1-bit PNG 可上传并记录确切 byte size；另以有效 CRC PNG IHDR 改为 5,000×5,000（小文件、超过 20M pixels）验证 HTTP 返回 400 `AVATAR_DIMENSIONS_INVALID`，保留旧 object key/唯一资产并写入失败审计码；合并用例定向 fresh `stu_stage4_test_avatarpixelboundary20261211` **1/1**。
- 包含精确像素边界场景的最终 Stage4 `Stage4AccountSecurityMySqlTest` 在 fresh `stu_stage4_test_avatarfinal20261211` **43/43**。
- 上传字节边界也补齐：有效 PNG 用 `raNd` ancillary chunk 填充到恰好 `MAX_BYTES=2 MiB`，真实 multipart 接受并持久化准确 size；同方法仍验证 +1 byte 拒绝及旧对象不变。fresh `stu_stage4_test_avatarbyteboundary20261211` 定向 **1/1**。
- 实际 HTTP avatar fixture 又验证 JPEG、GIF、WebP 成功并存储相应 MIME；PNG bytes 声明为 JPEG 返回 `AVATAR_TYPE_INVALID`，不可解码 RIFF/WebP 返回 `AVATAR_CONTENT_INVALID`，二者均保留最近有效 WebP object key 且审计对应错误。定向和最终 Stage4 Security 全类分别 **1/1**、**43/43**。
- 同一 HTTP 用例再验证空 PNG multipart→`AVATAR_EMPTY`、SVG→`AVATAR_TYPE_INVALID`，均保留当前有效头像并写入失败审计；最终 fresh `stu_stage4_test_avatarfinalmatrix20261211` 全类 **43/43**。
- 首次定向运行因当前工作区 `ScopedQueryMySqlTest` 缺少 AssertJ `assertThatThrownBy` 静态导入而未到测试阶段；补入 test-only import 后定向测试通过。未改生产代码。
- MySQL 9.6 高于 Flyway 已验证的 8.1，日志含版本 warning；Mockito dynamic-agent warning 亦出现。共享 MySQL 3306/Redis 6379 未使用。两个测试 schema 已 DROP，loopback 服务已正常关闭，33321/16412 无监听。
- 阶段一尚未整体关闭：本轮复跑 96 个 Stage3/4 集成用例并新增零副作用断言，但 AUTH/PRO/ADM/SYS/AOP 完整 route×role×range×error/time/concurrency 格仍开放。
