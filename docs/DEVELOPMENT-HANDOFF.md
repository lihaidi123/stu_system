# 开发交接

更新日期：2026-12-06

## 项目状态

2026-12-06 续验入口：本轮 JWT 七天默认期限规格对齐、V10 跨 login identifier 唯一性、PRO-02/05/06 API 反例、SYS-01 未知异常 HTTP 脱敏、AI 成绩草稿 UI、隔离 Stage 3/4/AI MySQL+Redis、迁移冲突恢复测试见 [TASKS 顶部](TASKS.md)、[TESTING](TESTING.md)、[V10 设计](superpowers/specs/2026-12-06-login-identifier-uniqueness-design.md) 与 [AI 写 UI 证据](evidence/ai-write/README.md)。最新隔离 Stage4/CAPTCHA 40/40、Stage3 22/22、AI 30/30、legacy migration recovery 1/1；完整 Maven 258/0 failures/96 guarded skips；前端 Node 11/11、build通过。测试 schema 已删除、loopback MySQL/Redis 已停止（本机临时 MySQL datadir 保留于 TEMP）。全产品并未完成；下一工作仍是逐项核对 ADM/PRO/SYS/AOP/QA 与数据范围，再补齐 QA-22 页面状态矩阵。当前工作区包含本轮和既有未提交修改，接手前检查 `git status --short` 并保留。

本仓库是学生成绩管理系统的独立实现，规格见 [开发文档](开发文档.md)。后端包已按分层重组到 `edu.stusystem`，前端当前入口为 Vue 登录页和按需加载的 `RoleWorkspace.vue`。Stage 3 与 Stage 4 在各自定义范围内已有验收记录；整个产品仍未完成验收。

本交接生成时，Git 工作区包含已暂存的 `.idea` IDE 设置以及大量未跟踪的仓库文件。接手时先看 `git status --short`，不要假定工作区干净，也不要清理或一次性暂存这些文件。

接手前先读仓库根目录 `AGENTS.md` 和本文件，再读 [TASKS.md](TASKS.md)。按具体工作查阅 [ARCHITECTURE.md](ARCHITECTURE.md)、[REQUIREMENTS.md](REQUIREMENTS.md)、[API.md](API.md)、[DATA_MODEL.md](DATA_MODEL.md) 和 [TESTING.md](TESTING.md)。本仓库禁止参考旧系统源码、SQL、配置、测试或旧索引。

## 后端包结构

源码根：`src/main/java/edu/stusystem/`。

- `controller/`：REST 控制器，负责 HTTP 参数绑定和响应封装。
- `dto/`：传输对象，例如登录请求。
- `entity/<area>/`：学生、成绩、身份等不可变领域记录。
- `mapper/<area>/`：数据访问契约及 JDBC 实现；SQL 与行映射放在这里。
- `service/admin/`、`service/teacher/`、`service/counselor/`、`service/student/`：按主要角色用例组织管理员、成绩写入/导入、辅导员只读查询和学生目录服务。
- `service/common/`：共享服务，按 `identity/`、`grade/`、`audit/`、`avatar/`、`file/` 继续分组。辅导员用例通过独立服务入口委派共享范围查询。
- `service/common/DomainService`：兼容门面，仅供遗留调用与集成夹具；控制器直接注入具体应用服务。
- `aop/`：审计与 GPA/派生数据切面。
- `common/`、`common/event/`：统一异常、请求身份、JWT 和业务事件。
- `filter/`：Bearer 请求认证。
- `config/`：Spring Security 等框架配置。
- `StudentSystemApplication.java`：Spring Boot 启动及本地管理员初始化/恢复入口。

测试按相同包结构位于 `src/test/java/edu/stusystem/`；业务测试目前主要在 `service/`。

当前 Mapper/Repository 使用 `JdbcTemplate` 实现。MyBatis-Plus 依赖仍保留，但尚未作为这些接口的实现。少数 Service 的 `JdbcTemplate` 构造器只用于兼容直接构造的既有测试；生产 Spring wiring 注入 Mapper/Repository 接口。不要把 SQL 加回 Service。

## 关键行为约束

- 权限由后端落实：教师仅限已授权班级与课程的交集；辅导员仅限负责班级；学生仅限绑定的本人档案。详情、列表、统计、选项、导出、批量操作和写入须一致应用范围。
- 学生/成绩并发写入按学生 ID 升序加锁，再按班级 ID 升序加锁。迁移数据访问或服务时保留锁顺序及旧、新归属的重算范围。
- 成绩写入使用稳定学生/课程/学期 ID 和学分快照；批次需原子校验。更新/删除按版本 CAS，事实写入与汇总、排名派生保持同一事务。
- `GradeDerivationAspect` 在 `BEFORE_COMMIT` 处理成绩和人数事件。不要把派生更新移出原业务事务，也不要绕开 Spring 代理调用 GPA/审计用例。
- 角色、状态、密码、用户名及学生账户绑定变化必须递增 `auth_version`；登出撤销记录必须持久核验。Redis 故障不能跳过限流、密码验证或令牌撤销检查。
- 密码、令牌、密钥、临时口令和头像存储对象键不得进入日志、审计明细或 API 响应。

## 本地开发

技术基线为 Java 23、Maven、Spring Boot 4、MySQL、Redis、Vue 3/Vite。Maven 依赖和运行时细节以 [pom.xml](../pom.xml)、[ADR 0001](adr/0001-runtime-compatibility.md) 和当前配置为准。

- 本地数据库使用未跟踪的根目录 `application-local.yml`；可参考 `application-local.example.yml`。不要把密码或密钥写入仓库。
- Flyway 迁移位于 `src/main/resources/db/migration/`。生产业务库不要用于破坏性测试。
- 后端常规启动：`mvn spring-boot:run`；前端在 `frontend/` 下运行 `npm run dev`。
- 管理员首次创建和本地恢复命令见 [README.md](../README.md)，口令通过临时环境变量提供。COS 样例凭据为空时不启用 COS。
- 破坏性 MySQL 集成测试只接受 `stu_stage3_test*` 或 `stu_stage4_test*` 专用 schema 前缀；Redis 故障测试须使用其专用隔离进程/端口。具体测试守卫见 [TESTING.md](TESTING.md)。

## 验证记录

本轮包迁移最近执行的命令为 `mvn -DskipTests test-compile`，通过并编译了 83 个主代码源文件和 20 个测试源文件。`git diff --check` 通过，旧 `api/domain/persistence/security/service.events` 包名在主代码和测试源码中无残留。该命令只编译测试，不执行测试。

Stage 3/4 的历史运行、隔离 MySQL/Redis 和浏览器验收证据记录在 [STAGE-3-REMAINING-HANDOFF.md](STAGE-3-REMAINING-HANDOFF.md)、[STAGE-4-HANDOFF.md](STAGE-4-HANDOFF.md)、[TESTING.md](TESTING.md) 及 `docs/evidence/`。这些是对应日期和范围的历史证据，不能代替包迁移后的本轮回归测试。

## 未完成工作与接手顺序

1. 先按 [REQUIREMENTS.md](REQUIREMENTS.md) 和 [NEXT-STAGE-HANDOFF.md](NEXT-STAGE-HANDOFF.md) 逐项确认范围。AUTH-02 CAPTCHA 生命周期、合成账户成功登录/锁定集成及用户协助输入验证码的浏览器成功登录已有证据；更广 QA-02 生命周期仍待验收。
2. 补齐四角色真实 API 流程与范围测试，尤其教师班级/课程交集、辅导员班级只读、学生本人数据，以及统计、选项和导出路径。2026-12-02 在 disposable MySQL/Redis 上 `ScopedQueryMySqlTest` 24/24 通过；这不替代其他路由和 UI 状态验收。
3. 用隔离环境补跑学生/成绩事务、审计、身份撤销、导入、头像失败恢复和派生数据回归；先阅读测试 schema/Redis 守卫，绝不指向 `stu_system` 做破坏性测试。
4. 按 QA-22 完成 1440x900、1280x800、768x1024 的实际浏览器和键盘检查，逐角色保留证据；移动端视口不属于当前验收范围。
5. Mapper SQL 语义、锁和授权范围经回归确认后，再评估是否将 JDBC 实现替换为 MyBatis-Plus；这不是当前包迁移已完成的内容。

上述事项均未在本交接文档中标为新完成。生产部署、生产服务器配置和发布不在项目范围内。
