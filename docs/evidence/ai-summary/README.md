# Dashboard AI 摘要浏览器验收

## 2026-12-13 当前源码四角色真实 UI/API/DB 概览范围

- ego-browser 2.2.1 + 当前 Vue/Vite 工作台（1440×900）访问当前 Spring Boot API；MySQL 9.6 fresh `stu_ai_test_stage2summaryroles20261213`、独立 Redis、只含合成角色/班级/课程/成绩。
- 四个由测试签名 bearer 访问的真实 UI/API 路径与 DB 事实：ADMIN 3 条，TEACHER 授权班级∩课程 1 条，COUNSELOR 负责班级 2 条，STUDENT 本人 2 条。页面 `scopeLabel` 与角色规则一致；均分/GPA及成绩区间、课程/学期表从同一服务端快照呈现。
- TEACHER 页面截图：[教师交集概览](stage2-teacher-api-summary-2026-12-13.png)；其他截图：`stage2-admin-api-summary-2026-12-13.png`、`stage2-counselor-api-summary-2026-12-13.png`、`stage2-student-api-summary-2026-12-13.png`。页面 DOM 对 TEACHER/STUDENT 没有隐藏学生姓名。
- Fresh schema 与专用服务已清理；未启用模型服务，摘要开关关闭。本项关闭当前源码真实本地 API/DB 的四角色概览读取代表格；filter×role 全组合、摘要真实模型解释与刷新/失败状态仍开放。

## 2026-12-13 ADMIN 摘要解释期间 DB 成绩变化

- ego-browser 实际 UI 调用当前 Spring Boot `/summary/explanation`；fresh MySQL `stu_ai_test_stage2summaryraceui20261213`、Redis、local OpenAI-compatible stub。stub 将摘要响应延迟 4 秒。首快照是单条 80 分；解释请求等待期间，浏览器通过真实 ADMIN `/api/v1/grades/101` PATCH 将合成成绩更新为 95（返回 200）。
- summary 服务的事实指纹复验拒绝旧快照；页面刷新新快照并再次请求解释。provider stub 记录 2 次 summary-explanation 请求，最终 UI 显示 1 条记录、加权均分 95、GPA 4 及新的解释。MySQL 同时验证 `grade_record.score_value=95/version=1`、`student_term_summary.weighted_average=95/gpa=4`。
- 截图：[DB 事实变化后恢复的新摘要](stage2-admin-db-stale-summary-recovered-2026-12-13.png)。这是 ADMIN 单角色当前真实本地 API/DB时序；其他角色、并发多筛选、外部真实模型错误与完整重试矩阵仍开放。fresh schema/本地服务已清理。

## 2026-12-13 ADMIN 摘要筛选/迟到响应竞态

- 使用 ego-browser 2.2.1 实际渲染当前 Vue/Vite 工作台（1440×900）；仅接入本机合成 API stub，没有 MySQL、Redis、真实账户或外部模型。
- stub 对旧学期快照延迟 1.8 秒、旧摘要延迟 2.2 秒；最新学期快照/摘要在 120 ms 返回。浏览器先触发旧/新筛选请求交错，再让旧筛选摘要在新摘要之后返回。
- stub 请求日志：summary `all → 81 → 82 → 81 → 82`；explanation `summary-all-1 → summary-82-3 → summary-81-4 → summary-82-5`。全部响应返回后，工作台筛选仍为“最新筛选学期”，显示 `recordCount=5`、加权均分 94 和“最新筛选摘要：平均分 94。”；迟到的旧筛选快照与旧解读均未覆盖当前结果。
- 截图：[ADMIN 筛选竞态完成状态](admin-filter-race-2026-12-13.png)。自动化脚本：`frontend/qa/stage2-summary-race-api.mjs`、`frontend/qa/stage2-summary-race-browser-19.mjs`。
- 此项关闭 ADMIN synthetic UI 的两类筛选迟到响应切片；不代表真实 API/DB、其他角色、真实模型或全部 AI-SUM/AI-CHART 矩阵已通过。

日期：2026-12-04。浏览器：ego-browser 2.2.1。环境仅使用本轮合成数据、专用 MySQL schema/Redis 和本机 HTTP AI stub；没有调用外部模型。页面登录使用隔离管理员账号并通过验证码，另三角色使用只在本轮隔离库有效、每次登出即撤销的合成测试 bearer；服务端身份状态、撤销和范围授权始终开启。

2026-12-06 补充空成绩前端页面检查：ego-browser 2.2.1 + Vite + 本地 HTTP 合成 API stub（不连接 MySQL/Redis/外部模型），以合成 ADMIN 和 `recordCount=0`、空分布/课程、`null` 均分/GPA/通过率检查概览空状态。实际 viewport 1681×788，document 宽度 1681，无水平页面溢出；指标显示 `0 / — / — / —`，AI 区显示“暂无可用成绩，平均分、GPA 和及格率不计算。”截图：[ADMIN 空成绩概览](admin-empty-grade-1681x788-2026-12-06.png)。本轮发现摘要文案先于空状态提示渲染，已调整模板分支优先级并添加 `overview-empty-summary.test.js` 回归保护。该次仅 ADMIN 单视口；其他角色空成绩 UI 与要求的三视口仍未复验。

同日继续验证关闭 AI 摘要后的空状态：说明现在位于 AI 摘要面板外，关闭摘要仍显示“暂无可用成绩，平均分、GPA 和及格率不计算。”、`0 / — / — / —` 与两个表格空状态；摘要已关闭提示也正常。截图：[ADMIN 空成绩且 AI 摘要关闭](admin-empty-grade-ai-off-1681x788-2026-12-06.png)。实际 viewport 1681×788，无页面水平溢出。新增第二条回归检查先失败后通过；仅 ADMIN 单视口，未覆盖其他角色或三指定视口。

另在同日针对 768×1024 进行空成绩窄视口复核。首轮发现摘要标题与操作区同排挤压；900px 以下改为纵向标题/操作区后复拍：[ADMIN 768×1024 空成绩](admin-empty-grade-768x1024-2026-12-06.png)。实际 viewport/document 为 768×1024，摘要操作分行、筛选可换行、统计值显示 `0 / — / — / —`、两张表上下排列，无页面级水平溢出。该次只覆盖 ADMIN synthetic API stub。

同日补充 ADMIN 1440×900 空成绩视口：[ADMIN 1440×900 空成绩](admin-empty-grade-1440x900-2026-12-06.png)。实际 viewport/document 均为 1440×900；说明、零值指标、成绩区间和课程概况空表完整显示，无页面级水平溢出。仅 synthetic API stub，无数据库或真实模型。

## 2026-12-06 空成绩四角色视口矩阵

本轮用角色感知的本机 synthetic API stub（无数据库/Redis/真实 API/外部模型），以 ego-browser 对四角色在三个目标视口逐一加载和检查。每张截图都对应浏览器读数确认的实际 viewport；每组均有正确角色 scopeLabel、空状态说明、`0 / — / — / —`、两个空表、无水平页面溢出。零记录时重解按钮隐藏，避免触发没有可见结果的请求。

| 角色 | 1280×800 | 1440×900 | 768×1024 |
|---|---|---|---|
| ADMIN | [概览](admin-empty-grade-1280x800-2026-12-06.png) | [概览](admin-empty-grade-1440x900-2026-12-06.png) | [概览](admin-empty-grade-768x1024-2026-12-06.png) |
| TEACHER | [概览](teacher-empty-grade-1280x800-2026-12-06.png) | [概览](teacher-empty-grade-1440x900-2026-12-06.png) | [概览](teacher-empty-grade-768x1024-2026-12-06.png) |
| COUNSELOR | [概览](counselor-empty-grade-1280x800-2026-12-06.png) | [概览](counselor-empty-grade-1440x900-2026-12-06.png) | [概览](counselor-empty-grade-768x1024-2026-12-06.png) |
| STUDENT | [概览](student-empty-grade-1280x800-2026-12-06.png) | [概览](student-empty-grade-1440x900-2026-12-06.png) | [概览](student-empty-grade-768x1024-2026-12-06.png) |

四角色的范围标签分别为管理员可见范围、授权班级与课程交集、负责班级、本人；学生筛选只有学期，其他角色还有班级和课程。首轮矩阵视觉抽查发现空数据时“重新解读”按钮没有可见效果，已在零记录时隐藏；修复后重跑全部 12 个组合，均确认按钮缺席。

## 页面与视口证据

| 角色 | 1280×800 | 1440×900 | 768×1024 | 1920×1080 |
|---|---|---|---|---|
| ADMIN | [概览](admin-dashboard-1280x800-2026-12-04.png) | [概览](admin-filtered-summary-1440x900-2026-12-04.png) | [概览](admin-dashboard-768x1024-2026-12-04.png) | [概览](admin-dashboard-1920x1080-2026-12-04.png) |
| TEACHER | [概览](teacher-dashboard-1280x800-2026-12-04.png) | [概览](teacher-dashboard-1440x900-2026-12-04.png) | [概览](teacher-dashboard-768x1024-2026-12-04.png) | — |
| COUNSELOR | [概览](counselor-dashboard-1280x800-2026-12-04.png) | [概览](counselor-dashboard-1440x900-2026-12-04.png) | [概览](counselor-dashboard-768x1024-2026-12-04.png) | — |
| STUDENT | [概览](student-dashboard-1280x800-2026-12-04.png) | [概览](student-dashboard-1440x900-2026-12-04.png) | [概览](student-dashboard-768x1024-2026-12-04.png) | — |

ADMIN 另有 [AI 服务不可用但基础指标保留](admin-ai-unavailable-1440x900-2026-12-04.png)、[摘要加载中](admin-summary-loading-1440x900-2026-12-04.png) 和 [键盘焦点](admin-summary-keyboard-focus-1440x900-2026-12-04.png) 截图。

## 实测结果

- 后续服务回归：零记录快照走固定“暂无可用成绩”路径，不调用模型；Dashboard 对均分、GPA、及格率显示不计算。2026-12-06 ADMIN 单视口空状态页面截图见上方补充记录；其他角色/视口未覆盖。

- ADMIN 全范围为 3 条记录；筛选到 `2026 秋季学期 / QA 一班 / QA 数学` 后为 1 条、加权平均 80、GPA 3、及格率 100%，AI 摘要与同一快照一致。
- TEACHER 在授权班级与授权课程交集内看到 1 条记录；COUNSELOR 的负责班级范围看到 2 条；STUDENT 本人范围看到 2 条。四角色实际快照 scopeLabel 与角色一致。
- 在 768×1024 首轮检查发现分数区间和课程表双列挤压导致列裁切。将 900px 以下的 `.overview-grid` 改为单列后四角色复验：两个表格上下排列，列标题/值均完整，`document.scrollWidth == document.clientWidth`；无水平页面溢出。
- 各角色在 1280×800、1440×900 和 768×1024 视口下重新登录、检查摘要和指标后通过应用登出流程清除会话。ADMIN 另在 1920×1080 检查，无页面级横向溢出。
- 手动快速连续改选筛选、等待新快照后，结果范围更新一致。加载中会显示固定状态，指标由后端同一快照提供；AI stub 延迟时摘要生成完成后出现。停止仅本机合成 stub 后，显示“AI 服务暂时不可用”，基础指标、更新时间和重试操作仍在。
- 关闭 AI 摘要后摘要面板隐藏，指标保留；重新开启后基于当前快照重新生成。刷新/筛选、过期快照与摘要失败路径均未显示旧摘要替代当前事实。
- 键盘 Tab 顺序可从导航到筛选、摘要控件及“让 AI 分析趋势”；关闭按钮与趋势按钮均测得 2px solid 焦点环。按 Enter 关闭摘要后基础指标仍可用；按 Enter 启动趋势操作会挂载助手面板，并预填受控筛选名称及“重新查询并生成图表”意图，不携带摘要指标正文。
- 实测趋势入口未挂载助手，根因为 `AssistantView` 立即 watch 在 `busy` ref 初始化前执行。新增回归测试并调整初始化顺序后，重新实际检查助手成功挂载并预填正确范围。
- 真实浏览器对状态及视口验收后均经产品退出流程注销并撤销每个临时会话。用户验证码从未读取/记录。合成账号及成绩只存在于本轮隔离 schema。

## 限制与清理

- 本次浏览器会话未调用 DeepSeek 或任何外部模型；AI 摘要由本机 stub 返回，验证 API 状态、事实绑定、失败回退和 UI 展示，不证明真实模型措辞质量。
- 另于 2026-12-04 通过独立 opt-in `AiRealSummaryAcceptanceTest` 对合成聚合数据执行一次真实 DeepSeek 摘要调用；该结果见 `docs/TESTING.md`，不属于本 README 所记录的浏览器会话，也不改变本地 stub 页面验收的性质。
- 页面范围只覆盖概览/AI 摘要。没有把本次检查扩展为全工作区 QA-22，也没有测未列出的辅助设备或浏览器缩放。
- 专用 schema `stu_ai_test_dashboard_20261204` 已删除；本轮 MySQL 33310、Redis 16399、stub 18100、API 8080、Vite 5173 均已停止。共享 MySQL 3306 与 Redis 6379 未用于本轮业务验证。
- 递归删除本轮 MySQL datadir 受到自动执行审查拒绝，目录保留于 `%TEMP%\stu-ai-dashboard-foreground-a44fb40cdd0d431a8b981ff5cbec71c3`；没有换其他方式重试。
