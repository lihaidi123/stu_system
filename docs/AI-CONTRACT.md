# AI 助手正式增量契约

日期：2026-12-11 更新。状态：provider、严格共享读取、权限解释、会话/SSE、去标识成绩汇总、摘要快照、图表意图/历史重查，以及成绩、学生档案、员工账户和授权白名单草稿、密码确认、一次性执行和前端预览/补充/确认界面已有实现。V14 扩展草稿操作枚举；fresh 隔离 MySQL 验证三类资源的服务端复验与事务写入。真实模型功能调用选择、真实账户 UI/API 联动与 confirmation 攻击矩阵持续见 `TASKS.md` 和 [AI-WRITE 测试指南](AI-WRITE-TESTING.md)，因此 AI-WRITE/AI-QA 不整体标完成。

本文件将 [设计稿](AI-QUERY-ASSISTANT-DESIGN.md) 第 16 节的已确认范围落实为可实施契约。保留原系统所有权限、成绩公式、事务、审计、限流和令牌撤销规则。正式领域文档与本文件共同约束实现；早期设计稿中的建议值和路径以此处定稿为准。生产部署不在范围内。

## 1. 需求与权限

沿用 TASKS 中 AI-CORE/SCOPE/CHAT/WRITE/PERM/SUM/CHART/QA 编号；设计稿第 16.5 节编号是验收子项，不能把同名开发任务完成等同于全部子项通过。

| 资源 | ADMIN | TEACHER | COUNSELOR | STUDENT |
|---|---|---|---|---|
| 学生目录 | 当前管理员可见范围 | 授权班级中的学生；不要求已存在成绩 | 负责班级 | 本人 |
| 成绩事实、汇总、选项、图表 | 现有管理员范围 | 授权班级与课程交集 | 负责班级 | 本人 |
| 排名 | 现有领域服务范围 | 不开放全科排名 | 负责班级 | 仅本人排名行 |
| 权限解释 | 仅当前账户规则 | 同左 | 同左 | 同左 |

| AI 写草稿 | 单条成绩新增/修改/删除；学生档案新增/修改/删除；TEACHER/COUNSELOR 员工账户新增/资料/状态修改/逻辑删除；教师课程与 TEACHER/COUNSELOR 班级授权集合替换 | 仅授权交集内单条成绩新增/修改/删除 | 禁止 | 禁止 |

教师目录返回的学生不意味着可查询其全部课程。显式范围外学生/课程/班级与不存在的目标统一返回 `AI_TARGET_UNAVAILABLE`，不为解释额外执行无范围存在性查询。空授权不解释为全部。模型或客户端不得提交身份、角色或授权列表覆盖认证上下文。

AI 模块仅调用现有应用服务。当前接入点为 `service/student/StudentQueryService`、`service/common/grade/GradeQueryService`、`service/counselor/CounselorService` 和现有领域写服务；不增加供模型调用的 Mapper、SQL 或数据库工具。显式目标的严格验证需补入共享查询边界，不能依赖当前某些查询对学生 ID 的自动替换来掩盖非法输入。

### 已实现的共享读取边界与 AI 汇总工具（AI-SCOPE / CHAT 局部交付）

`service/common/scope/ScopedQueryService` 是严格应用查询入口，提供分页学生/成绩、学生详情、概览、学期/全学期排名、分页类型选项。`QueryScopeGuard` 在前后读取当前账户状态/角色/authVersion/学生绑定与实时授权键，变化时丢弃结果；每个显式学生/班级/课程/学期 ID 通过带调用者范围的存在性 SQL 验证，不另查隐藏对象。分页范围 1–100，关键词最多 200 字符；选项关键词按字面匹配，不能借 `%`、`_` 或 SQL 片段扩展范围。

新 `ScopeQueryMapper` 仅接受服务端 CurrentUser 和固定 ScopeResource 枚举，没有任意表/SQL入口。教师学生/班级选项按班级授权；课程和学期选项要求存在有效班级/课程交集，不能将“目录可查”误当作成绩可查。辅导员课程选项仅来自负责班级的成绩；学生课程来自本人，班级为本人当前班级。可见学期按业务顺序排列；教师/辅导员有对应范围、学生存在有效绑定时，允许选择尚无成绩的已知学期，不要求必须已有成绩。

概览事实最多读取 10,001 条，超过 10,000 拒绝且不聚合；排名同样在 SQL 使用 limit+1，学生本人条件在 SQL 内执行，禁止先载入全班再隐藏。学生详情计数前锁定目标学生和班级，沿用领域服务的同事务汇总。所有 GPA/权重/排名和人数仍来自原有领域逻辑。原业务页面的既有查询契约保留，学生目录新增本人的后端 SQL 分支。

`AiGradeOverviewTool` 提供两个受限读取工具：`query_visible_grade_summary`（聚合统计）与 `query_visible_student_grades`（单学生成绩明细）。聚合工具仅接受精确、可见且唯一匹配的学期/班级/课程名称；不接受 ID、SQL、表名或自由筛选表达式。执行只调用 `ScopedQueryService.options/overview`，随后转成 `AiGradeOverview` 白名单 DTO，仅含去标识记录数、人数、均分、加权均分、GPA、通过率、分布及课程/学期聚合，不含学生/账户 ID、姓名或原始成绩行。范围标签由服务端固定类别生成。学生成绩工具仅接受精确、可见且唯一匹配的学生姓名（STUDENT 本人可省略姓名）以及可选的精确可见学期/班级/课程名称；执行调用 `ScopedQueryService.students/studentDetail`，按当前角色/授权范围（管理员全域、教师班级与课程交集、辅导员负责班级、学生本人）返回该学生授权范围内的课程、学期、学分、考核、成绩与绩点，最多 50 条，不含学号、账户标识、联系方式或密码。聊天意图中直接出现可见学生姓名时，服务端可先用同一受限查询边界确定目标并生成中文成绩列表，必要时再交由模型；模型调用工具时同样执行该边界。其他成绩事实请求必须取得受限查询结果，否则丢弃模型猜测正文；每轮最多八次工具调用。写工具仅能创建受控草稿；人工确认之前不执行业务写入。工具失败交给模型的文本固定且不含底层异常和未匹配目标。凭据失效和身份状态故障仍中止输出。外部处理同意涵盖本条消息及必要的授权范围聚合/单学生成绩数据。

管理员学生档案删除请求（例如“删除 <可见学生姓名>”）由服务端先以 `ScopedQueryService.students` 解析当前授权范围内唯一匹配的完整姓名，再准备 `STUDENT_DELETE` 草稿；不依赖模型是否主动调用工具。删除草稿携带 `unbindAccount=true`，预览显示当前 `accountBound` 状态；执行时若目标仍绑定 STUDENT 账户，会在同一事务中先显式解除绑定（用现有 `StudentService.bindStudentAccount` 解绑规则，账户行保留并递增其 `auth_version`，使该账户旧登录失效），再重走 `StudentService.deleteStudent` 删除档案。目标有成绩仍返回 `STUDENT_HAS_GRADES`，不创建草稿或删除档案。辅助工具与确定性路径都设置该标记；独立的学生账户绑定/解绑仍不开放 AI 入口。`list_visible_admin_options` 的 `resource` 接受 `students/accounts/departments/classes/courses` 及等价单数/中文别名，只返回当前管理员可见的安全名称；非法资源类型返回明确提示，不虚报目标不存在。模型在声称“已查找”前必须实际调用该工具。

明确的成绩修改请求（例如“测试学生的数据结构成绩改为98”或“测试学生的数据结构学期改为Seed Term 2”）在 ADMIN/TEACHER 下由服务端确定性处理：用可见完整学生姓名、可见课程名称及可选学期名称定位当前范围内的唯一成绩；未提供旧学期时，仅当该学生该课程在当前范围只有一条成绩才自动匹配，否则返回中文提示要求补充学期。请求包含“学期改为/改成…”时，目标学期取修改动词之后的可见学期名称，并准备只修改 `termId`（或同时修改分数）的 `GRADE_UPDATE` 草稿。成绩相关的 `list_visible_options` 的 `resource` 接受 `STUDENT/CLASS/COURSE/TERM`（大小写、单复数及中文别名），非法值返回明确提示。随后返回 `write_draft_ready`，仍须管理员/教师当前密码确认，不直接写入成绩；查询动作识别不把课程名“数据结构”中的“数据”误当成查询要求。会话中已完成的用户意图与助手回答会作为多轮上下文发送（最多最近 6 轮、单项 700 字符、总 4200 字符截断）；上一轮已准备草稿时，短肯定（如“是”）由服务端固定提示在草稿卡中确认，不重复准备草稿。

聊天系统提示要求所有用户可见回答只使用简体中文，即使用户使用英文或其他语言提问；公式、数字、代码和用户输入中的英文专有名称可以原样引用。服务端在发送 `content_delta` 前检查模型完整回答：若回答不含中文字符且包含三个及以上英文单词，则按 `AI_RESPONSE_UNSAFE` 拒绝并提示“AI 回答未使用中文，请重试”，不展示英文正文。用户提供可见班级/学期/课程名称的成绩统计请求（包括“XX班级的成绩给我”这类没有明确写“查询”的说法）仍视为受限聚合查询，必须实际调用查询工具；具体学生成绩请求通过 `query_visible_student_grades` 或服务端可见姓名解析返回授权范围内明细，无法确定可见目标或姓名不唯一时返回中文提示；密码/凭据请求继续拒绝，不提供密码。


### 受控写操作矩阵

| 操作 | 本期角色与状态 | 草稿字段与保护 |
|---|---|---|
| 单条成绩新增、修改、删除 | ADMIN、TEACHER；已在服务端和应用 UI 开放，继续按 AI-QA 验收 | 模型仅传精确可见名称与字段；服务端解析稳定 ID。考核方式接受 `EXAM`/`考试` 与 `ASSESSMENT`/`考查`（含大小写与“考察”写法），服务端归一化后写入；字段值无效时向模型返回明确说明，不再笼统归因为目标或版本。修改/删除绑定当前版本和旧新范围；新增/更新预检查唯一性；执行重走 GradeService 并更新派生数据 |
| 学生档案新增、修改、删除 | ADMIN；已接入 AI 草稿 | 新增学生号由管理员在草稿补充控件填写；修改工具只能表达是否需要改号，实际新号码由管理员补充。学号不进入提示词、工具结果或模型上下文。院系和班级必须使用当前可见的准确名称；专业 `major` 是自由文本，按用户提供内容填入即可，不要求与课程目录匹配；性别接受男/女/其他或 MALE/FEMALE/OTHER。用户已提供姓名、性别、院系、班级和专业并同意生成草稿时不得仅因专业措辞拒绝，草稿卡仍由管理员补学号并确认。修改与删除准备/确认/执行均重走 StudentService 唯一性、班级学院匹配、已有成绩和账户绑定保护；事务沿用学生人数与班级排名派生事件。管理员按可见完整姓名请求删除时，服务端可确定性解析目标并准备删除草稿；若目标仍绑定学生账户，草稿包含账户解绑，预览显示绑定状态与解除效果，确认后在删除事务内一并解绑（账户保留、旧登录失效）；已有成绩仍拒绝且不创建草稿 |
| TEACHER/COUNSELOR 账户新增、修改、删除 | ADMIN；已接入 AI 草稿 | 模型只能指定可见姓名、角色及普通姓名/启停字段。ADMIN 明确请求新增教师/辅导员账户（姓名可在当前消息或最近已完成对话上下文中给出；未说明角色时按 TEACHER、状态默认 ACTIVE）时，服务端可确定性解析真实姓名、角色和状态并直接准备 `ACCOUNT_CREATE` 草稿，不要求姓名已存在于现有账户；草稿仅含 `realName/role/status`。工号、用户名、邮箱和手机号由管理员在草稿中补充。初始密码只在执行请求中一次性提供给 `createTemporaryAccount`，不保存于草稿、确认结果、审计或对话；强制首次改密。角色/密码重置/学生账户绑定及 ADMIN、STUDENT 账户操作保持关闭 |
| 教师课程授权、教师/辅导员班级授权 | ADMIN；已接入完整集合替换草稿 | 预览显示完整旧/新名称集合；执行重走现有 replace 服务验证目标角色、所有 ID 存在并在单事务内整体替换。空集合代表明确清空。单项追加接口不由模型调用 |
| 角色、密码重置；独立的学生账户绑定/解绑；批量写/导入/批量删除 | 所有角色关闭 AI 入口 | 使用现有显式管理流程；自然语言不得执行。学生档案删除草稿内的账户解绑除外，仍须管理员在草稿预览后输入当前密码确认 |
| 所有写操作 | COUNSELOR、STUDENT 禁止 | 不展示密码确认入口 |

仅表中明确列出的管理员、教师成绩及辅导员查询能力开放 AI 入口；未知操作在 prepare 阶段拒绝，不能先收密码再判权限。密码确认只证明当前账户操作意愿，不扩权。账户标识/密码、学生号及个人联系方式不得由模型生成或推断。新开放操作必须同步此矩阵和验收证据。

## 2. 存储与失效

采用 MySQL 持久化会话、草稿和幂等状态，Redis 只承担限流、并发配额和短期协调。Flyway V6–V8 创建会话、标题、图表意图；V9 创建 `ai_write_draft` 与 `ai_confirmation`；V15 增加安全回答字段。草稿保存规范化白名单 payload、服务端预览、digest、主体/凭据摘要、状态和五分钟期限；confirmation 只保存随机 token 的 SHA-256、草稿 digest、主体/凭据摘要、一次性状态和最多一分钟期限。Confirmation 原文只返回一次，不持久化。执行结果只保存安全业务结果以支持原 requestId 幂等回放。草稿期限由请求检查及每分钟清理共同约束；owner 删除会话时，活动 SSE registry 会在 owner 校验后建立账户/会话级 admission 窗口，随后在 admission 锁外同步取消匹配 lease，再删除 MySQL 会话并由 FK 级联清除消息、草稿和 confirmation；并发 deletion window 以引用计数维持，避免较早完成的 DELETE 提前开放新 stream。此协调为当前应用进程内状态。V1–V8 未改写。

| 逻辑实体 | 必要字段 | 约束 |
|---|---|---|
| ai_conversation | 服务端 UUID、ownerAccountId、authVersion、credentialFingerprint、title、createdAt、lastActivityAt、expiresAt、version | 账户外键；会话归属账户而非单次登录凭据，同一账户重新登录后仍可列出、读取和继续；仅保存创建时登录 jti 的摘要，不保存令牌；标题默认为“新会话”，首条成功回答后生成，模型失败或返回空内容时从首条用户消息截取；空闲 30 天过期；最多 50 个未过期会话 |
| ai_message | 服务端 UUID、conversationId、clientRequestId、role、status、sequence、intentText、responseText、responseScopeHash、requestDigest、createdAt | 会话内 clientRequestId 与 sequence 唯一；消息最多 100 条；意图保存过滤文本，回答只保存安全校验通过的完整文本；V16 增加回答生成时的账户角色、学生绑定与授权范围键的 SHA-256 指纹 |
| ai_chart_block | messageId、blockId、order、枚举 chartType/metric/groupBy | 消息内 blockId 唯一；不存筛选 ID 或图表值；读取时重查所有权、当前授权与当前范围成绩事实 |
| ai_write_draft | UUID、owner、conversationId、operation、canonicalPayload、previewPayload、digest、authVersion、credentialFingerprint、createdAt、expiresAt、state | 五分钟过期；V14 白名单含单条成绩、学生档案、员工账户资料/状态及授权集合替换；V18 状态增加 `CANCELLED`。每次读/确认/取消/执行重查目标、角色、版本、唯一性、绑定与操作限制。人工补充字段更新 payload/preview/digest，仅允许 PREPARED 状态。取消仅接受 PREPARED/CONFIRMED，状态置 CANCELLED 并失效活动 confirmation；已执行不可取消；取消幂等且不需要密码 |
| ai_confirmation | 随机 token 的摘要、draftId、owner、authVersion、credentialFingerprint、digest、expiresAt、state、executionRequestId、resultJson | 一分钟过期且不超过草稿期限；原 token 仅返回一次；一次性消费、同请求幂等、不同请求重放拒绝 |

不持久化密码、访问令牌或未经过滤的原始提示词。输入在模型请求前识别并拒绝凭据/联系方式等非必要字段；不能将任意原文直接存库或发送模型。用户意图保存服务端过滤版本；助手回答仅在完整输出通过敏感信息/个体事实校验、当前凭据和查询范围复核后保存至 `response_text`，并与消息 COMPLETED 状态及当前范围指纹在同一条件更新中提交。历史查询按 owner 账户归属并要求当前凭据有效（含 authVersion 与 jti 撤销复核）且设置 no-store。受范围约束的保存回答仅在当前角色、学生绑定与授权范围键指纹仍与生成时一致时回放；当前角色为 ADMIN 时其可见范围是全域，可按历史回答回放；不匹配或缺少指纹（升级前旧消息）时不下发 `responseText`，返回 `responseHidden=true` 并要求重新提问。回放历史回答带“历史回答，数据可能已变化”的界面提示，不作为当前事实使用。图表及摘要成绩事实不持久化；图表只保存 queryIntent，打开历史图表时按当前权限重查数据。到期或删除后清除意图、回答、图表意图、草稿和确认正文；请求时过期检查是权威规则，清理任务不能替代访问拒绝。脱敏审计仅保留操作类型、结果码、关联 ID 与时间。

账户状态、authVersion、当前角色、原登录 jti 撤销状态每次请求、工具调用和输出前均重查。异步线程传入服务端构造的受限凭据引用，不复制原始 bearer，不依赖 ThreadLocal 身份传播。BearerTokenFilter 在验签且身份仓库确认凭据有效后，将 `AiCredentialReference` 放入请求属性；引用包含账户/版本/角色、到期时间及进程内原 jti，只有 jti 的 SHA-256 摘要可持久化，不提供 bearer 或 jti getter，且不覆盖 `toString`。引用可在每次检查时调用 `IdentityService.currentCredential` 复核。`AiCredentialBoundedExecutor` 使用固定 worker 与有界队列、独立调度器每两秒复核、60秒总时限、提交/执行前后复核，失效时中断任务，身份状态不可用时拒绝。AI 对话 ChatClient 生成任务已接入此执行器；fresh MySQL ChatClient/SSE route 在 provider 等待时分别执行改密、管理员禁用、换角色、实际 jti 撤销、token expiry、TEACHER 课程/班级授权撤销、COUNSELOR 班级授权撤销和 STUDENT 档案调班，9/9 都终止 FAILED 且没有回答内容。另有 owner 删除会话期间取消在途 provider request，SSE 唯一终态 CANCELLED 且无回答内容；最新 route class 为 10/10。流开始捕获由 `QueryScopeGuard` 计算的实时 scope-key snapshot，最终模型输出生成后、每个 text delta 前、chart/write block 发出前和成功终态前都会复核；scope 键变化时返回 `AI_SCOPE_CHANGED`，丢弃仍在服务端内存中的待发结果并以 FAILED 终止。其它资源/角色授权变化时序继续见 `TASKS.md` 与全量验收矩阵。

第一期不引入假定已存在的授权/数据版本号，不缓存业务事实和摘要，不把旧工具原始结果发送模型。对话历史仅包含已存储的过滤后用户意图与通过输出校验的助手回答（不包含原始工具结果），并作为多轮衔接上下文；历史助手回答不得作为当前事实复用，涉及当前成绩、统计、名单或授权时必须重新查询或准备。每次查询实时读取授权；历史图表保存意图并重新受限查询，生成新的数据集。查询到输出前需再次校验授权，范围改变则丢弃待发结果。授权收回后不得通过旧消息、图表、摘要或在途工具结果继续获得旧范围事实。已经到达浏览器的内容无法远程撤回；后续加载和请求必须停止提供。

## 3. API 与流式协议

所有路径前缀 `/api/v1/ai/assistant`，使用现有 bearer 认证和 JSON envelope；ID 序列化为字符串。会话创建/列表/单条读取/删除、`POST /stream` 和请求取消路由已实现。聊天支持一般学习/GPA规则说明及白名单范围汇总查询。创建最多 50 个未过期会话并在 MySQL 账户行锁内检查；空闲 30 天过期。消息通过 MySQL 条件更新从 QUEUED 原子领取为 RUNNING，再转为终态；相同 requestId+相同意图复用同一记录，不会二次调用模型，内容冲突返回409。

| 方法、路径 | 请求/结果 |
|---|---|
| POST /conversations | 服务端生成 conversationId；不接受 owner |
| GET /conversations | 当前账户的未过期会话（同一账户重新登录仍可见），最多 50 条 |
| GET、DELETE /conversations/{id} | 当前账户且当前凭据有效时读取/删除；GET 返回标题、过滤后的意图、通过范围指纹校验的回答（否则 `responseText=null` 且 `responseHidden=true`）、角色、状态、顺序及图表 blockId/order，不返回图表事实。DELETE 先验证 owner，再按 accountId+conversationId 取消匹配的活动 stream 后删除会话；FK 级联清除消息/草稿/确认；其他 owner/conversation 的 lease 不匹配。未知及非本人统一 404 |
| GET /conversations/{id}/charts/{blockId} | 校验会话及 block 所有权后，使用持久化枚举意图重新查询并返回新 ChartSpec；不回放旧值 |
| POST /stream | `{conversationId,clientRequestId,message,consentToExternalProcessing:true,generateChart?:boolean}`；message 最多 2000 字符；返回 SSE；支持一般学习/GPA说明及白名单范围内去标识成绩汇总。`generateChart` 默认 false；启用后服务端先用模型选白名单 ChartIntent 并重验数据，再生成正常文字答复，之后通过 `chart_ready` 发送独立图表块。用户明确指定图表类型时优先遵从；未指定时由模型依据问题和去标识数据计数选择。不足或不支持时不发空图，文字回答附固定原因。文字/图表开关是回答模式约束：文字模式仍必须实际调用查询工具取得当前授权事实，但禁止输出任何图表、ASCII 字符图、文本柱状图、趋势图、饼图或图表代码；服务端会移除模型尝试输出的 ASCII 柱状图块。图表模式才运行 ChartIntent/ChartSpec 流程并发送 `chart_ready`，模型不得用 ASCII 图代替未生成的图表。工作台按用户批准的变更默认同意并自动传 `consentToExternalProcessing:true`；服务端仍要求该字段为 true |
| POST /requests/{clientRequestId}/cancel | 取消当前账户同 requestId 的活动请求；幂等；取消不撤销已提交业务事务 |
| GET /permissions | 当前账户固定规则；不接收目标账户 ID |
| GET /summary?termId=&classId=&courseId= | 受限 Dashboard 事实快照，立即返回，不等待模型 |
| POST /summary/explanation | `{snapshotId}`，重新鉴权并核对快照，返回最多三条 AI 解读 |
| GET /write-drafts/{draftId} | 按 owner 账户校验，重验当前凭据并重新生成当前范围预览；状态/授权失效时不返回旧预览 |
| POST /write-drafts/{draftId}/confirmations | 仅 `{currentPassword}`；先角色、所有权、会话、范围、版本校验，再走现有密码失败限流；只返回一次性 token |
| POST /write-drafts/{draftId}/execute | 仅 `{confirmationToken,requestId}`；再鉴权、锁定并消费 token，事务内复用 GradeService 写入并更新派生事实 |
| POST /write-drafts/{draftId}/cancel | 当前 owner 凭据和角色校验；仅取消 PREPARED/CONFIRMED 草稿，置 `CANCELLED` 并失效该草稿的活动 confirmation；重复取消返回已取消结果；已执行返回 409 `AI_WRITE_DRAFT_NOT_CANCELLABLE`；不需要密码 |

当已复核快照的 `recordCount` 为 0 时，摘要接口直接返回固定文本“暂无可用成绩”，不调用模型；均分、GPA、及格率继续为 `null`，Dashboard 显示“暂无可用成绩”并说明这些指标不计算，避免将空集表达为零分。数值来源校验还允许复述 `scoreDistribution[].range` 服务端固定区间标签中的边界数字；该标签是快照中的可信事实，例如“90-100”，不放宽其他模型自创数字。
| POST /charts | 白名单 ChartIntent，返回完整服务端 ChartSpec |
| GET /charts/{id} | 当前页面内存图表所有者重查；授权不符或过期返回失效；不直接回放旧数据 |
| POST /write-drafts/{id}/confirmations | 仅 `{currentPassword}`；先鉴权/检查草稿再调用现有敏感密码验证，成功返回一次性 token |
| POST /write-drafts/{id}/execute | 仅 `{confirmationToken,requestId}`；再次检查身份、草稿摘要、版本、范围并执行 |

权限解释使用固定后端规则，`GET /permissions` 在模型关闭时也可用，但必须通过现有 bearer 认证和当前身份/范围复核；不触发模型。返回 `{role,scopeRule,directoryScopeAvailable,gradeScopeAvailable,classRankingAllowed,writeOperationsEnabled,adminWriteOperationsEnabled,passwordExpandsPermissions,scopeNotice,unavailableTargetMessage}`。ADMIN/TEACHER 的 `writeOperationsEnabled=true` 表示单条成绩草稿；仅 ADMIN 的 `adminWriteOperationsEnabled=true` 表示本契约列出的档案/员工账户/授权草稿；COUNSELOR/STUDENT 两者均为 false；`passwordExpandsPermissions` 始终 false。角色、密码重置、学生账户绑定、ADMIN/STUDENT 建户、批量/导入操作不开放。额外 actorId/role 参数不能覆盖当前身份。教师无课程但有班级时区分“学生目录可查”和“成绩范围为空”。

草稿由受控 prepare 工具创建，模型不能调用 confirm/execute。现有 `/me/password-verifications` 返回的 `verified=true` 不能作为 AI 确认凭证。密码验证沿用三次失败锁定五分钟及 Redis 故障拒绝规则。执行在同一 MySQL 事务中锁定确认记录、检查/消费 token，并对管理资源按固定全局顺序先锁定领域目标（账户更新/状态服务也先锁 active-admin set，再锁目标），再执行最终草稿 digest/preview 重验，最后调用现有代理领域服务并写结果。此锁序阻止两个已确认的同目标旧快照在等待期间都成功并发生后写覆盖；等待者必须在赢家提交后重验，否则 stale 拒绝并使确认与草稿失效。已知缺失目标继续映射统一不可用错误。失败全部回滚，过期/版本冲突须重新准备草稿。同 token 携带同一 requestId 的重试只返回已保存的安全结果；已消费 token 携带其他 requestId 拒绝，不会再次写入。前端不自动重试；若结果不确定，用户只能用原 requestId 查询/重试，不能生成新请求重复写入。禁止将 Redis 消费成功和数据库提交分为不可恢复的两步。

采用 Spring MVC `SseEmitter`、有界任务执行器及 `fetch` POST 读取 SSE。暂不引入 WebFlux 服务端；允许 Spring AI 客户端需要的 Reactor。请求最多 60 秒，单工具 10 秒、最多八次工具调用，一账户最多一条活动生成流。消息上下文上限 8K token，单次模型输出上限 2K token；超限明确报错，不静默截断业务事实。限流：账户 10 次/分钟、IP 30 次/分钟、会话 10 次/分钟，失败也计数；Redis 故障拒绝模型请求。2026-11-29 已实现有界执行器、每账户活动请求登记/所有权取消及账户/IP/会话限流，并由聊天路由调用；模型输出完整检查后才发送 SSE。Dashboard 基础指标继续使用现有受限领域查询，不因 AI 限流不可用。

SSE `data` 是单个完整 JSON；公共字段 `conversationId,messageId,clientRequestId,sequence` 均由后端绑定，sequence 单调递增；内容块另有 `blockId,blockOrder`。事件类型：`message_start`、`tool_status`、`content_delta`、`chart_pending`、`chart_ready`、`permission_explanation`、`message_end`、`error`。仅一个终止事件，终止后不再发事件。工具状态只含白名单名称与固定阶段。启用图表时，文字 `content_delta` 完整发送后才可发 `chart_ready`；前端先结束文字气泡，再追加独立图表气泡，随后收到终止 `message_end`。完整 ChartSpec 验证成功才发 chart_ready。图表结果不持久化；成功发送图表前只存 chartIntent。重开会话时仅返回 blockId/order，用户触发后经独立接口重验归属与权限并生成新 ChartSpec。summary explanation 使用独立 JSON 请求，不混入另一条聊天流。

安全校验需要完整文本，因此先在服务端缓冲模型最终文本、完成事实/敏感内容检查，再按块发 content_delta。首期不承诺模型 token 到达即展示；tool_status/心跳可先发送。未经检查的模型 token 不得先发后撤回。客户端关闭连接和 cancel 都停止订阅与后续工具，不自动重试含写意图的消息。不支持 Last-Event-ID 断点恢复；重复 clientRequestId 不创建第二次生成。

握手前错误使用现有 JSON 结构；握手后 error 事件保留稳定 code/message/requestId，无堆栈、原始供应商响应或隐藏对象详情。错误约定：AI_DISABLED/503、AI_RATE_LIMITED/429、AI_TARGET_UNAVAILABLE/404、AI_OPERATION_DENIED/403、AI_TOOL_UNAVAILABLE/503、AI_CONSENT_REQUIRED/400、AI_INPUT_UNSAFE/400、AI_CONVERSATION_EXPIRED/410、AI_REQUEST_CONFLICT/409、AI_LIMIT_EXCEEDED/400、AI_PROVIDER_UNAVAILABLE/503、AI_TOOL_TIMEOUT/504、AI_RESPONSE_UNSAFE/502。凭据及缓存故障沿用现有认证/限流错误码，不改成模型错误后放行。

## 4. 事实快照与图表

快照由统一 Dashboard 查询入口在一个一致性读事务中生成；包含 snapshotId、规范化筛选、scopeLabel、generatedAt、指标编号、数值、单位、分母与数据集摘要。内存中的 owner-bound 快照引用最多有效两分钟，读取时重鉴权并重查数据摘要；变更返回 `AI_SNAPSHOT_STALE`/409，前端刷新，禁止旧解读盖新快照。服务重启或引用缺失同样刷新；不回退旧事实。

实现进度（2026-12-06）：`GET /summary` 已接入 `ScopedQueryService.overview`，快照记录绑定账户、authVersion、角色、授权 scope key 摘要和原 bearer 指纹，内存保留上限 512；内部 `revalidate` 会重查相同筛选、复核原凭据并比较 SHA-256 数据指纹。`POST /summary/explanation` 已加入现有限流与有界凭据执行器，模型只接收去标识整体计数、汇总数值与固定区间计数；模型前、后均重查快照，并对输出长度、最多三条和数值来源做校验。零记录直接返回固定无成绩提示。2026-12-04 首次真实 DeepSeek 摘要合成数据验收发现固定区间标签数字不在数值白名单；现已将服务端 `scoreDistribution[].range` 的边界数字纳入许可集合，并由 stub 与真实 DeepSeek 验收复核。2026-12-06 在一份合成快照上重复真实摘要调用 3 次，三次均通过现有输出安全校验，不代表长期稳定性。Dashboard 已加入角色可见筛选、快照更新时间/范围、刷新、收起、账户隔离的本地关闭偏好、自动按需解读及助手趋势提示；AI 失败不清除基础指标。ego-browser 使用合成 API stub 对四角色 Dashboard 在 1440×900、1280×800、768×1024 验收空成绩状态、角色范围、null 指标和页面溢出，ADMIN 另有填充数据及加载/失败/键盘等证据；汇总见 `docs/evidence/ai-summary/README.md`。AI-SUM Dashboard 摘要实现与这些本地验收已完成。完整模型角色集成、其他 AI 助手界面和更广 AI-QA 项目仍由 AI-QA-02 追踪。

均分、GPA、有效权重、排名复用领域算法与成绩学分快照。通过率明确为 score>=60 的可见成绩记录数/可见成绩记录数；学生人数另计 distinct studentId，不能混用分母。零记录的均分/通过率为 null。学期按 academicYear/termOrder 业务顺序，不按 ID；默认最近两个有成绩学期，一个学期不生成环比，课程构成/人数/权重变化附提示。

ChartIntent 仅支持 LINE/BAR/DISTRIBUTION、TERM_GPA/ARITHMETIC_AVERAGE/RECORD_COUNT/PASS_RATE/SCORE_DISTRIBUTION 及 TERM/COURSE/CLASS 分组的显式有效组合。TERM_GPA 仅用于单个可见学生的学期趋势，不计算班级 GPA。对话图表可把快照限定为当前授权范围内唯一可见学生；该学生快照下的 LINE/BAR + TERM 组合按该学生的授权事实计算，回放和重查仍以当前权限为准。学生不支持 CLASS 分组；教师的所有事实保持班级课程交集。分布区间固定为 [0,60)、[60,70)、[70,80)、[80,90)、[90,100]；指标必须明确单位（分、GPA、条、%）。组合不支持时拒绝，不自行换指标。

ChartSpec schemaVersion=1，含 chartId、datasetId、chartType、metric、title、unit、scopeLabel、categories、series、generatedAt、warnings。每个 series 的 values、recordCounts、studentCounts 与 categories 等长，所有值来自同一受限数据集；缺失 values 为 null，不补零。旧草案单一 sampleCounts 字段由这两个明确分母数组取代。最多 12 学期、8 序列、500 点，每回答两张图；超限要求缩小范围。分数轴 0–100、GPA 轴按正式公式范围，通过率 0–100%。服务端不接受模型 ChartSpec、HTML、脚本、formatter、任意 ECharts option 或外部 URL。

实现进度（2026-12-02）：开放学期趋势（GPA/均分/记录数/通过率）、课程柱状比较（均分/记录数/通过率）、按学期成绩分布，以及 CLASS 柱状比较（均分/记录数/通过率）。CLASS 数据由同一受限 GradeFilter 在 SQL 内按班级聚合；教师执行班级授权与课程授权交集，辅导员执行负责班级范围，管理员执行当前范围，学生明确拒绝。班级标签、均分、通过率、记录数和去重人数由服务端 SQL 提供，并纳入快照事实指纹以便历史重查时重验；最多 8 个班级，只有一个可见班级时拒绝比较。TERM_GPA 不计算班级 GPA。图表引用按当前账户、authVersion、角色、原 bearer 和快照绑定，GET 刷新会重验数据并签发新 chartId/datasetId。聊天 composer 已增加可选图表开关；意图选择只接收去标识数据计数（含可见班级数，不含班名），用户明确指定图表类型时要求遵从，否则由模型从白名单中选择。`AiProviderStubTest` 已通过本地真实 SDK HTTP stub 验证：CLASS 选择提示仅含班级数，不含班名/ID；单班级时即使模型错选仍拒绝生成；学生主体即使模型返回 CLASS 仍被服务端拒绝。隔离 MySQL 验收覆盖 ADMIN/TEACHER/COUNSELOR/STUDENT 班级范围与学生拒绝。2026-12-02 另用 opt-in 合成数据验收通过一次真实 DeepSeek CLASS 均分意图和 ChartSpec 生成。2026-12-16 起，图表规划会读取最近已完成对话的用户意图并解析当前授权范围内唯一可见学生；命中学生时创建学生受限快照（规划事实带 `studentScoped=true`），单学生自己的 LINE/BAR + TERM 趋势可生成；显式折线图且学生受限、数据含至少两个学期时，图表类型选择失败也使用安全的学期均分回退。当前对话图表默认使用整个已授权范围快照；仍不支持按指定课程、班级或单个学期进一步筛选，模型需拒绝这类额外子范围。文字完成后通过 `chart_ready` 返回 ChartSpec，前端以单独气泡显示 ECharts 和同源数据表；当前页可刷新，历史页只加载 queryIntent 占位，用户主动重查后生成新的数据集；信息不足/组合不支持会在文字回答中说明且不发空图。教师/辅导员/管理员真实浏览器页面验收仍未完成。

历史图表块随会话归属账户，V17 增加 `student_id` 保存单学生快照筛选；生成后的内存图表引用两分钟过期；恢复历史通过原 queryIntent（及学生筛选）按当前授权重新查询并分配新 chartId/datasetId。仅用旧 ID 或旧学生 ID 不构成访问授权。无法验证范围、学生不再可见或已过期时显示失效，用户显式重新查询。

## 5. 外部模型数据与界面

工作台默认同意将必要脱敏内容交由 DeepSeek；该同意交互从显式勾选改为默认开启，是用户批准的界面行为变更。自动摘要开关独立于基础 Dashboard。模型仅接收过滤后的当前意图、有限最近意图、白名单工具定义和本次必要结果。默认使用请求内代号替代学生姓名/学号，不发送账户 ID、联系方式、密码/散列、jti、token、密钥、授权名单、完整班级花名册或历史成绩全文。需要结果映射时留在本次服务端内存中，向用户显示前重鉴权。日志、Tracing、模型请求/响应自动记录默认关闭；只记录安全操作元数据。提示词注入不能突破工具边界，输出过滤不代替服务端授权。

活动入口是 `frontend/src/RoleWorkspace.vue`，保持现有概览导航；解读嵌入同一个 Dashboard，与原指标共用事实快照。AI 助手新增 Tab，回答内按 blockId 展示文字、图表、数据表；不用独立图表页替代。切换筛选/会话、取消、重试按 request/message/block ID 隔离并丢弃晚到事件。关闭 AI、模型失败仍可用原业务界面与固定筛选图表。密码窗口不把输入存入聊天、浏览器存储或模型；图表卸载释放 ECharts 实例及监听。助手 UI 支持会话导航、通用问答与授权范围汇总查询；必要外发按用户批准的变更默认同意，同时保留服务端范围与输入过滤。历史回放已持久化的过滤用户意图与通过完整校验的助手回答；受范围约束的回答在回放时继续隐藏并要求重新查询，图表只回放意图占位。LeiBox 已检索，候选不适用于该状态流而未接入。真实浏览器验收等待登录后完成。

## 6. 验证门槛与开发入口

依赖候选和兼容性门槛见 [ADR 0003](adr/0003-ai-runtime-and-state.md)。AI-CORE-01 必须先证明关闭功能无密钥可启动、受控 stub 能调用 ChatClient、MVC SSE 可取消且异步鉴权有效，再连接真实 DeepSeek。任何新 starter 均需检查有效依赖树，不能把 Boot 4.1 组件混入当前 Boot 4.0 基线。

AI-QA-01 使用受控模型 stub（模型文本/工具调用可注入、阻塞、失败和晚到），独立 `stu_ai_test*` 空库及临时 Redis。至少覆盖四角色范围、空授权、未知/越界同形、教师新旧归属、学生自查、注入、凭据/授权中途改变、数据库/Redis 故障、超时取消、重复请求、历史重查、摘要筛选竞态、图表边界与人数分母。写操作另覆盖错误密码/共享限流、草稿篡改、token 重放/过期、并发版本、响应丢失和派生事务回滚；没有覆盖的操作保持关闭。

AI-QA-02 才进行真实模型与 ego-browser 验收，使用合成数据和本地密钥；在 1440×900、1280×800、768×1024 验证四角色概览、对话内图表、密码窗口及键盘和各失败状态并保存脱敏证据。未经执行不得登记通过。
