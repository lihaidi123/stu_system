# 数据库访问迁移到 MyBatis-Plus

## 目标

将应用层数据库访问从 `JdbcTemplate` 迁移到 MyBatis-Plus，保留现有服务接口、事务边界、数据范围过滤和错误码，不改变 GPA、排名、审计及权限规则。

## 当前实现

项目使用 `mybatis-plus-spring-boot4-starter:3.5.18`，配置位于 `src/main/resources/application.yml`。迁移后的标准结构为：

1. `*Entity`：只描述数据库表字段；
2. `*PlusMapper`：使用 MyBatis 注解或 XML 执行 SQL；
3. 领域 `*Mapper`/`*Repository`：继续作为服务层依赖的稳定端口；
4. 适配器：负责领域对象与持久化实体之间的转换，不在 Controller 中访问数据库。

迁移已完成。生产代码没有 `JdbcTemplate`、`JdbcClient` 或 JDBC DAO；服务依赖领域端口，MyBatis Mapper 位于 `*PlusMapper` 接口/ XML，适配器负责领域类型转换。迁移涵盖审计、头像、教学目录/授权/账户列表、派生汇总/排名、学生资料与查询、AI 会话/图表/写草稿、数据范围、成绩读写和身份安全。动态范围表只能通过 `ScopeResource` 封闭枚举选择；全部值参数使用 `#{...}` 绑定。账号权限检查、`auth_version`/token 撤销、事务、行锁、锁顺序、唯一约束、CAS、学分快照、GPA 和排名规则均保留。

## 迁移步骤

实施记录：

1. 从现有接口提取表字段，建立实体和稳定列映射；
2. 将查询/写入改为 `@Select`、`@Insert`、`@Update`、`@Delete` 或 XML；复杂动态条件优先 XML；
3. 对单表字段映射和复杂范围 SQL 使用 Mapper 注解/XML；锁、批处理和带权限条件的读写保留自定义 SQL；
4. 保持 `@Transactional`、`FOR UPDATE/FOR SHARE`、唯一约束和 compare-and-set 条件；
5. 删除旧 `Jdbc*` Bean，运行编译和聚焦数据库测试；
6. 移除显式 `spring-boot-starter-jdbc` 依赖；保留 Flyway starter 所需的传递依赖。

## 验证

- `mvn -q clean test`：单元/默认测试套件通过（61 个 Surefire 报告无失败/错误）；需真实 MySQL/Redis 的 opt-in 测试在此命令下按条件跳过。
- 本轮真实 MySQL/Redis：TeachingCatalog **20/20**、GradeConsistency **62/62**、Stage4 Lifecycle **29/29**、Stage4 Security **61 passed / 2 opt-in skipped / 0 failed**；成绩导入写入/派生聚焦用例 **2/2**。使用独立 `stu_stage3_test_mybatis20261215r2`、`stu_stage4_test_mybatis20261215r2` 及临时 Redis 16379，结束后均已清理。
- AI `ScopedQueryMySqlTest` 真实连接专用 MySQL/Redis 后执行 **64 项：10 failures、1 error、2 skipped**；出现 ID map 值类型、stale identity、chart refresh/intent 状态预期不一致。此矩阵未通过，日志为 `target/mybatis-ai-real-sql.log`。
- `mvn -q -DskipTests test-compile`：通过；`git diff --check`：通过。
- 静态扫描：`src/main/java` 无 `JdbcTemplate`、`JdbcClient`、`org.springframework.jdbc` 引用；无 `Jdbc*` mapper 适配器；`pom.xml` 已删除 `spring-boot-starter-jdbc`。
- 依赖树仍出现 `spring-jdbc`，唯一来源是 `spring-boot-starter-flyway` → `spring-boot-jdbc`，用于 Flyway/Spring Boot 数据源集成。它不是应用 DAO 依赖，不应通过排除破坏 Flyway 自动配置。测试源码仍使用 `JdbcTemplate` 做集成测试夹具。
- 真实 SQL 启动与查询发现并修复 Mapper bean 重复注册、UUID `CHAR(36)` TypeHandler、身份 primitive 构造器映射、成绩多参数绑定和缺失学生错误语义。AI 范围套件失败仍待调查。

## 回滚

按模块恢复对应领域端口实现和 Mapper XML/注解；不得通过放宽权限或绕过事务回滚。
