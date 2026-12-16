# AI-SCOPE 与权限解释后端证据

日期：2026-11-29。仅本地实现与验证；无真实 DeepSeek、助手会话/图表/写操作或前端/浏览器验收。分组计数和清理记录见 [test-summary.json](test-summary.json)，不包含 Surefire XML 的环境变量或原始日志。

## 最终执行结果

| 执行 | 环境 | 结果 |
|---|---|---|
| ScopedQueryMySqlTest | MySQL9.6 专用 stu_ai_test_scope20261129_f31d4015；临时 Redis127.0.0.1:14264 | 15 tests，0 failures/errors/skips |
| Stage4AccountSecurityMySqlTest | 独立 stu_stage4_test_aiscope20261129_f3a32175；临时 Redis127.0.0.1:3941 | 27 tests，0 failures/errors/skips |
| 最终 selected Maven package | 不选择数据库/Redis套件；包含合成 HTTP provider | 56 tests，0 failures/errors/skips；repackage 成功 |

共 98 项互不重复测试。Java23.0.1 / Maven3.9.13；当前 132 main、34 test 源文件已编译。数据库为新建空库，Flyway 应用 V1–V5。每个 fixture 只使用所属隔离 schema；最终数据库均已删除、所属 Redis 进程已停止。没有使用 stu_system 或共享 Redis6379；新 scope fixture 的每个用例在自身事务中插入合成资料并回滚。

本机临时执行器在 target/run-ai-scope.py（构建临时文件，不是产品代码）：仅从忽略的本机配置读取连接信息，通过子进程环境变量传递口令；生成并严格校验专用库名、启动自有 Redis、运行 Maven，在 finally 中删除所建库和停止自有进程。未把真实口令写入命令、追踪文件或本证据。

复跑时必须重新创建空的专用库和临时 Redis，通过进程环境提供新 fixture 的 `AI_MYSQL_TEST_URL/USERNAME/PASSWORD`、`AI_REDIS_TEST_PORT`；URL 仅允许 localhost/127.0.0.1、显式端口、stu_ai_test_* 前缀。Stage4 继续使用原 `MYSQL_TEST_*` 和 `REDIS_TEST_*`，必须是另一个 stu_stage4_test* 空库，不能复用 AI 库或放宽其守卫。完成后只清理自己创建的资源。

```powershell
mvn -B '-Dtest=ScopedQueryMySqlTest' test
mvn -B '-Dtest=Stage4AccountSecurityMySqlTest' test
mvn -B '-Dtest=AiPermissionExplanationServiceTest,ScopedQueryServiceTest,BoundedRankingQueryTest,BoundedAnalyticsQueryTest,AiModelConfigurationTest,AiProviderStubTest,*ApiErrorsTest,*BearerTokenFilterTest,AuthControllerCaptchaTest,GradeMetricsTest,GradeRankingTest,*GradeGpaAspectTest,AccountImportServiceTest,GradeImportServiceTest,SensitivePasswordVerificationServiceTest' package
```

## 覆盖

- 四角色真实 JDBC 范围：教师班级/课程交集与首次成绩学生目录、辅导员负责班级、学生本人、管理员；详情、概览、排名和分页类型选项；无授权、无课程、无成绩与显式未知/越界统一404。
- 授权收回、学生调班、账户版本/角色/禁用，查询前后的授权/账户变化丢弃结果；守卫层数据库故障固定失败，无旧数据回退。长连接原 jti/过期的持续验证仍未实现，不将守卫的 currentUser 复核当作完整凭据验证。
- 学期业务顺序、字符串 ID、分页和字面关键词。排名测试扩展到102个学生×102个学期；SQL LIMIT3 实际只返回3行，strict 全学期排名超过10000拒绝，学生仅查询本人的102行。单位测试验证 max+1 传给 SQL，概览超限在调用领域聚合前拒绝。
- 权限接口真实 Spring Security/BearerTokenFilter/MockMvc：匿名和已撤销401，四角色规则、额外 actorId/role 无效、禁止写操作、不因密码扩权、空授权/no-store、无隐藏 ID。模型关闭/密钥为空时仍可使用固定规则。
- 完整应用上下文在隔离服务下无 AI 密钥启动，并确认只有当前 ApiErrors 与一个 SecurityFilterChain。Stage4 的27项验证包含之前仅编译的辅导员空范围用例及既有安全/文件/账户回归；这不是新的浏览器或AI写确认测试。

## 发现和修正

1. 新入口、有限排名和有界统计先由缺失实现的测试失败开始，再实现并运行通过。
2. 首次完整上下文启动因本仓库旧包和新包组件重名失败；限定到已文档化的当前层次解决，未删除留存文件或启用Bean覆盖。随后完整应用与Stage4通过。
3. 独立静态审查指出排名先全量读取再限额，以及管理员新增班级可能绕过计数预算；已改为SQL limit+1、学生SQL自身条件和有界概览读取。后续审查无新的可操作发现，审查本身没有额外执行测试。
4. 扩展排名夹具最初与现有学期的 year/order 唯一键冲突；修改为不重叠的合成学年后通过，没有修改业务唯一约束。

保留原 MySQL9.6/Flyway verified8.1、Mockito/JDK动态代理、弃用/unchecked警告。配置的负向测试有预期安全启动失败warning。本轮未执行全套测试、Stage3、真实模型、助手会话流、二次密码写、前端构建或ego-browser；不能据此认定整个AI助手可用。
