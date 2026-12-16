# ADR 0003: AI 依赖候选、会话与流式边界

日期：2026-11-29。状态：Java 23 / Boot 4.0.10 下核心库编译、配置上下文及本机 HTTP/SSE stub 验证通过；真实 DeepSeek 和完整应用/鉴权流尚未验收。

## 依据与核验

当前 pom 使用 Java 23、Spring Boot 4.0.10；本次不修改依赖。官方 Spring AI getting-started 文档声明 2.0.x 支持 Boot 4.0.x 和 4.1.x。本次读取 Maven Central metadata 与实际 POM，确认 `spring-ai-starter-model-openai:2.0.3` 可下载，其显式依赖 `spring-boot-starter-webclient:4.1.3` 与 `spring-boot-starter-restclient:4.1.3`。另核对 2.0.0、2.0.1 starter，分别引用 Boot 4.1.0、4.1.1。不能仅依据支持范围认定直接加 starter 与本项目兼容。

上段是 AI-DOC-02 的初始取证；本次 AI-CORE 实施已修改 pom，按下述决策加入两个核心库，未加入 starter。

资料入口：
- https://docs.spring.io/spring-ai/reference/getting-started.html
- https://repo.maven.apache.org/maven2/org/springframework/ai/spring-ai-bom/maven-metadata.xml
- https://repo.maven.apache.org/maven2/org/springframework/ai/spring-ai-starter-model-openai/2.0.3/spring-ai-starter-model-openai-2.0.3.pom
- https://api-docs.deepseek.com/guides/tool_calls

前三项在文档阶段通过 HTTP 实际读取。CORE 阶段另读取 DeepSeek 工具指南及 Maven Central 发布的 2.0.3 OpenAI/ChatClient source JAR，对照工具协议和默认 advisor 行为；资料读取不是供应商联调。

## 决策

保留 Boot 4.0.10 与 Java 23。已固定 Spring AI 2.0.3 BOM、`spring-ai-openai` 与 `spring-ai-client-chat`，手工构造 OpenAI 兼容 DeepSeek ChatModel/ChatClient，避免 starter 引入 Boot 4.1 专用模块。模型候选 `deepseek-chat`，base-url `https://api.deepseek.com`；必须以真实联调确认模型名称、工具及流式能力。不采用 snapshot，不通过降级现有 Boot 或删除安全能力换取兼容。

已经先以 target/ai-core-probe 隔离 POM 验证依赖树与 Java 23 ChatClient stub 往返，再将依赖加入项目。所有供应商请求/响应日志默认关闭；默认 disabled，无密钥不创建模型 bean，不在仓库配置真实密钥。配置默认 45 秒超时、2048 输出 token、0 次自动重试；启用缺密钥时使用固定安全错误，配置对象 toString 隐藏敏感值。端点仅允许 DeepSeek HTTPS 或合成测试的 127.0.0.1 HTTP，不允许模型或请求改变供应商地址。

Spring AI 2.0.3 默认给 ChatClient 自动注册 ToolCallingAdvisor：stub 测试实际触发了不应执行的回调并失败。通过 `ChatClientAttributes.TOOL_CALLING_ADVISOR_AUTO_REGISTER=false` 显式关闭自动注册后，同一断言通过。当前不注册业务工具、会话 memory、日志 advisor 或 AI HTTP 路由；后续编排层负责显式权限检查与最多八次受控调用。不能根据“未注册默认工具”就推断回调不会自动执行。

## 本次验证证据

- 环境：Java 23.0.1、Maven 3.9.13。隔离 ChatClientProbeTest 1/1 通过，仅访问随机 loopback 端口。
- 项目 `dependency:tree` 输出到 target/ai-core-dependency-tree.txt；检查 40 个 Boot artifact 均为 4.0.10、5 个 AI artifact 均为 2.0.3；没有 Boot webclient/restclient starter 或 spring-webflux。Framework 7.0.11 继续由 Boot 管理。
- 配置测试 5 项 + 实际 HTTP/SSE stub 测试 7 项通过：默认/显式关闭、缺密钥拒绝、有效无请求装配、安全配置拒绝、请求形状/输出上限、typed 工具 schema/不执行回调、完整流、取消关闭连接、503 不重试、超时和 MockMvc SseEmitter 传输。
- 携带认证、错误映射、GPA/排名/AOP、导入及敏感密码回归的 Maven package 共 37 项，0 failure/error/skip，并成功 repackage。jar 内包含新增配置及五个固定 AI 库。没有执行 MySQL/Redis 集成或访问共享服务。
- 初次依赖解析使用本机既有 aliyun mirror，对插件元数据出现无校验和 warning；最终依赖树与 package 成功。测试保留既有 Mockito/JDK 动态代理警告、弃用/unchecked 编译提示；预期的无密钥/无效配置上下文测试会打印固定错误 warning，不包含密钥。

采用 MySQL 持久会话/草稿/确认幂等状态，Redis 限流；现有 MySQL 撤销事实不变。首期无业务事实缓存、无旧工具结果重放。Spring MVC SseEmitter 使用有界执行器，最终模型文本检查后分块输出。一次性写确认与领域执行共用数据库事务，复用敏感密码验证和原 AOP/事务服务。完整契约见 [AI-CONTRACT](../AI-CONTRACT.md)。

2026-12-16 更新：会话历史改为按账户归属并持久保留（空闲 30 天过期，每账户最多 50 个未过期会话），同一账户重新登录后仍可列出、读取和继续；每次访问仍先复核当前凭据有效、账户状态、authVersion 与 jti 撤销。历史图表块和未过期草稿按账户会话读取，草稿确认/执行仍要求当前凭据与当前密码，且草稿 authVersion 必须与当前账户一致。标题由首条成功回答后生成，模型失败或返回空内容时从首条用户消息截取。保存回答时同时记录生成时的账户角色、学生绑定和授权范围键指纹；读取历史时，范围类回答仅在该指纹与当前范围一致或当前角色为 ADMIN 时回放，否则隐藏并返回 `responseHidden=true`。对话图表可结合最近已完成对话解析当前授权范围内唯一可见学生并创建学生受限快照；`ai_chart_block.student_id`（V17）使历史重查继续按当前授权验证该学生范围。

## 影响与待验

AI-SCOPE 后续补证（同日）：隔离完整 Spring 上下文已在 AI 关闭、key 为空时启动，Flyway 应用 V1–V5；发现并修复了本仓库留存旧包与当前组件的扫描冲突。现仅扫描已记录的活动层，不开启 Bean 覆盖、不移除安全/AOP，版本和依赖不变。新权限固定规则接口不调用模型；15 项 AI 隔离集成与 27 项 Stage4 回归通过，详见 [AI-SCOPE 证据](../evidence/ai-scope/README.md)。下段 CORE 时点的未验项中，完整上下文启动已由此补齐，助手持续鉴权和真实供应商仍未验收。

手工配置增加少量装配代码，但保留现有服务端栈和依赖边界。缓冲最终文本会增加首段正文等待时间，换取输出检查先于披露；心跳与工具状态仍可实时显示。MySQL 会话新增迁移和清理责任；每次历史查询重新读取会增加数据库负载，先保证权限与新鲜度，后续缓存必须另有可靠失效设计。当前证据限于 provider 配置上下文、合成连接与 MVC 测试 harness；完整应用在隔离数据库下无密钥启动、长连接实时鉴权、业务工具范围、模型输出安全策略、真实 DeepSeek 和浏览器仍待后续实现/验收，不能登记整套助手可用。
