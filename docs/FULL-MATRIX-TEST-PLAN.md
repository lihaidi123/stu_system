# 三阶段开发与验收计划

更新日期：2026-12-14  
依据：[开发文档.md](开发文档.md) 第 11 节、[REQUIREMENTS.md](REQUIREMENTS.md)、[TESTING.md](TESTING.md)、[API.md](API.md) 及相关设计文档。

## 计划范围

本计划按系统实际开发顺序整理为三个阶段。阶段可以交错推进；遇到共享代码变更时协调统一修改。每轮只记录实际完成的工作和验证结果，细分用例与历史证据分别维护在需求、测试和阶段追踪文档中。

本项目范围是设计、实现、本地运行和验收，不包括生产部署、云资源配置或上线操作。

## 阶段一：身份、权限与教学基础

### 主要任务

- 完成四类角色的登录、会话撤销、密码变更和账号状态管理（图形验证码已按 ADR 0005 退役）。
- 完成学院、班级、课程、学期、学生和账号维护，以及教师课程/班级授权、辅导员班级分配。
- 在服务端统一执行角色权限与数据范围；确保详情、列表、选项、统计和写操作使用相同范围。
- 完成个人资料、联系方式、头像和账号安全相关功能。
- 建立必要的审计、输入校验、唯一性和引用保护。

### 完成要求

- 核心 API 对允许和拒绝场景有可复核验证；拒绝写操作不产生部分变更。
- 旧凭据在撤销、改密、禁用、删除或角色变化后不能继续使用；依赖故障不能放宽安全限制。
- 更新 [REQUIREMENTS.md](REQUIREMENTS.md)、[API.md](API.md)、[TESTING.md](TESTING.md) 和 [TASKS.md](TASKS.md) 中相关状态与证据。

### 当前状态（2026-12-14）

阶段一**尚未完成**。本阶段主要功能已有真实隔离 MySQL/Redis、HTTP、审计和并发回归证据；本轮在逐项核验为 task-owned 的 MySQL 9.6/Redis 服务与 fresh V1–V14 schema 上运行当前 Stage3 两类 **82/82**、Stage4 四类 **108 total/105 passed/3 gated skipped**（0 failures/errors）。本轮另以 RED/GREEN 关闭了 `/scope/options` 的 TEACHER/COUNSELOR grants replacement、TEACHER role/status、STUDENT binding authVersion 并发代表格，并确认并发 GET 使用共享行锁可同时完成；AUTH-02 新增 peer 地址与转发头边界测试。较早 33521/16641 端口归属竞态与操作失误已如实记录；详情及已知影响见 [TESTING.md](TESTING.md) 和 [TASKS.md](TASKS.md)。这些回归仍只覆盖被选中的端点与故障格，不满足整阶段完成门槛。

此结果是阶段一代表性数据库/API回归，不构成阶段完成。完成门槛仍要求 AUTH/PRO/SYS/ADM/AOP 的实现编号均有关联直接证据，四角色关键流程与安全依赖故障路径闭环，拒绝写零副作用，完整路由×角色×范围×错误/并发追踪收敛，并核对各文档状态和证据一致。当前仍开放无验证码登录全生命周期与 peer 限流边界、撤销/状态变更的全路由及并发边界、头像供应商/格式极限、账户/档案和授权维护其余字段与并发组合、`/scope/options` 依赖故障及匿名/非法身份组合、其它路由角色/范围错误格、AOP 全操作错误组合及部分真实角色页面验收。开放项按端点见 [STAGE1-ROUTE-MATRIX.md](STAGE1-ROUTE-MATRIX.md)，需求编号边界见 [REQUIREMENTS.md](REQUIREMENTS.md)。不得因 82/82 或历史单项结果将阶段标为完成。

## 阶段二：成绩、派生数据与 AI 功能

### 主要任务

- 完成成绩新增、修改、删除、批量处理、导入导出、详情和统计。
- 保证 GPA、学分快照、学生学期汇总、班级排名和人数统计符合业务规则，并在同一事务中保持一致。
- 覆盖数据归属变化、并发修改、版本冲突、引用保护和整批回滚。
- 完成 AI 查询、摘要、图表、会话及写入确认流程；权限和数据范围始终由服务端校验。
- 验证 AI 请求失败、取消、身份或授权变化后的状态处理，不向模型或日志暴露不必要的敏感数据。

### 完成要求

- 关键成绩与派生数据行为通过隔离 MySQL/Redis 和真实 HTTP 路径验证。
- 允许、拒绝、回滚及授权变化场景有明确结果；AI 写操作需经过用户确认并具备可验证的终态。
- 真实模型或外部凭据不可用时，如实记录阻塞；本地 stub 结果不替代真实模型验证。
- 更新相关需求、数据/API 契约、测试记录及 [AI-STAGE2-ACCEPTANCE-MATRIX.md](AI-STAGE2-ACCEPTANCE-MATRIX.md)。

### 当前状态

阶段二仍未整体完成。成绩与派生数据已有隔离 MySQL/Redis 和 HTTP 验证；AI 服务端有范围、确认、并发和撤权切片。2026-12-14 owner 删除会话 admission race 经过 fresh route/merged AI DB 复验；新加 embedded Spring HTTP + MySQL TCP RST 测试验证成绩事务提交后连接被重置，再用同一 token/requestId 重试返回已存结果且成绩/汇总/排名不重复。最新 merged AI DB 组 **76 total/74 passed/2 outage opt-in skips**，包含 live HTTP route class；focused RST **1/1**。ADMIN `ACCOUNT_CREATE` synthetic Vue/API stub 浏览器路径也覆盖合成 503 后同请求身份重试（前端 **60/60**、build 成功）。真实模型及登录联动、Vue 工作台接真实 API 的 RST恢复、更多写操作终态、AI-SUM/CHART 全页面状态和其它错误并发组合仍开放。细项见 [AI 阶段追踪矩阵](AI-STAGE2-ACCEPTANCE-MATRIX.md)、[AI 写操作测试指南](AI-WRITE-TESTING.md) 和 `docs/evidence/`。

## 阶段三：前端完善与综合本地验收

### 主要任务

- 完成 ADMIN、TEACHER、COUNSELOR、STUDENT 的主要工作流和角色对应的可见操作。
- 检查正常、空数据、加载、失败重试、表单错误、无权限和会话过期等适用状态。
- 检查键盘操作、焦点管理、长文本、表格溢出和常用桌面视口下的可读性。
- 使用 ego-browser 查看真实页面；记录角色、路由、视口、数据来源和截图证据，修复发现的问题并复查。
- 完成前后端综合回归，整理需求覆盖、已知问题、运行说明和后续工作。

### 完成要求

- 关键角色流程有实际页面操作证据；仅构建或 DOM 单测不能替代浏览器验收。
- 真实 API/数据库验证与 synthetic 页面验证分别标注，不互相推断。
- 按实际执行情况记录测试结果、跳过项、阻塞和剩余工作；更新 [QA-22 页面状态矩阵](evidence/stage5/role-state/QA22-STATE-MATRIX.md) 与 [TASKS.md](TASKS.md)。

### 当前状态

阶段三仍未完成。当前前端回归 `node --test test/*.test.js` 为 **61/61**，`npm run build` 最近成功（AssistantChart 541.09 kB chunk advisory）；`npm run qa:evidence` 检查 QA-22 矩阵及 role-state README 的 **465** 条截图引用，445 条匹配实际图片、涉及 **401 个唯一 PNG 文件**，20 条为示意模板。401 个被引用图片均通过 PNG 签名/IHDR 尺寸头检查；此项只证明文件可识别且尺寸非零，不替代截图目视复核。索引无缺失或不完整引用。矩阵已将无独立页面的 STUDENT Student Directory 行改为 N/A，并区分本人范围 `/students` 查询与 ADMIN-only `/admin/students` 管理接口。TEACHER AI 会话列表合成延迟加载/恢复页切片已用 ego-browser 截图并目视复核；它不证明真实 API/DB 或模型。历史四角色页面、键盘、错误恢复和真实本地 API/DB 切片仍只证明其明确记录的场景。

当前明确未关闭的浏览器门槛包括：TaskSpace 10 中人工登录后的真实 TEACHER 工作台状态；该空间仍交由用户控制，不能据此推断登录成功。QA-22 其它页面仍有真实 API/DB 正常与错误组合、表单校验、批次原子性/键盘、AI 模型与写入确认、会话过期、不同桌面布局等开放边界。非数据库全 Maven 的 263 个 guarded/opt-in skips 不是数据库集成通过；已完成的 Stage3/Stage4 隔离集成只覆盖其选定场景。逐格证据与限制见 [QA-22 页面状态矩阵](evidence/stage5/role-state/QA22-STATE-MATRIX.md)、[TASKS.md](TASKS.md) 和 [TESTING.md](TESTING.md)。在关键角色工作流的真实页面检查、后端集成与剩余适用状态形成可核验证据前，不得将阶段三标为完成。

## 每轮收尾

- 在 `TASKS.md` 写明本轮完成内容、实际验证、剩余工作、阻塞和下一步。
- 契约、业务规则或数据模型改变时同步更新对应文档；核心规则变更记录原因及影响。
- 只报告实际执行的测试、构建和浏览器检查结果，不把阶段性切片写成整体完成。
