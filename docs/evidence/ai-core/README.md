# AI-CORE 本机 provider 验证

日期：2026-11-29。限本地编译、配置上下文、合成 HTTP/SSE provider 与 MockMvc harness；无真实 DeepSeek、MySQL/Redis 集成、完整应用启动或浏览器证据。

环境：Java 23.0.1、Maven 3.9.13、Spring Boot 4.0.10、Spring AI 2.0.3。测试服务绑定 127.0.0.1 随机端口，使用固定合成 key 和问题，测试结束停止服务及其线程；未修改共享 MySQL/Redis。

## 已执行

1. `mvn -B -f target/ai-core-probe/pom.xml dependency:tree -DoutputFile=dependency-tree.txt -DoutputType=text`：隔离 POM 解析成功。
2. `mvn -B -f target/ai-core-probe/pom.xml -Dtest=ChatClientProbeTest test`：1/1，通过真实 ChatClient 与 SDK 请求合成 provider；临时探针只保留在 target，不是应用功能。
3. 配置测试先在类未实现时编译失败。实现后 5/5 通过。首次工具 stub 因默认 ToolCallingAdvisor 执行回调失败；显式关闭自动注册后通过，断言保留。
4. 最终命令：

```powershell
mvn -B '-Dtest=AiModelConfigurationTest,AiProviderStubTest,*ApiErrorsTest,*BearerTokenFilterTest,AuthControllerCaptchaTest,GradeMetricsTest,GradeRankingTest,*GradeGpaAspectTest,AccountImportServiceTest,GradeImportServiceTest,SensitivePasswordVerificationServiceTest' package
```

共 37 项，0 failures/errors/skips，成功生成 executable jar；其中 AI 配置 5 项、provider stub 7 项，其他 25 项为认证/错误/成绩/AOP/导入/敏感密码回归。分组结果见 [test-summary.json](test-summary.json)。未执行的测试不计为跳过数。

5. `mvn -B dependency:tree -DoutputFile=target/ai-core-dependency-tree.txt -DoutputType=text`：成功；保留 [dependency-tree.txt](dependency-tree.txt)。脚本检查 40 个 Boot artifact 均为 4.0.10，5 个 AI artifact 均为 2.0.3，未引入 Boot webclient/restclient starter 或 spring-webflux。jar 检查确认两个新配置类与五个 AI jar 均已打包。

## 覆盖与限制

- 默认与显式关闭无需 key；启用缺 key 安全拒绝；合法配置构造不发模型请求；敏感 toString 脱敏；非法端点/空模型/超限输出与超时拒绝。
- 真实 HTTP 请求模型名、max_tokens 上限和合成认证头；typed 工具 JSON schema 与返回 tool_calls 解析，不自动执行；真实 SSE 完成、取消关闭 provider 连接、503 不重试和超时。
- 测试专用 MVC controller 通过 SseEmitter 发送完整模型正文。它不属于应用路由，不证明应用 SSE 权限、会话归属或中途撤销有效。
- 初次镜像插件元数据下载有无校验和 warning；最终构建成功。预期无效配置会记录固定启动失败 warning；现有 Mockito/JDK 动态代理、弃用与 unchecked 提示保留。
- 独立静态代码审查未发现 scoped provider 配置的可操作问题；审查没有额外运行测试。

真实供应商模型别名/工具/流式兼容、完整应用启动及状态依赖、业务工具实时范围、输出校验和三个视口的 UI 验收仍待后续阶段。
