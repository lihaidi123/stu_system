# Interface Design

## AI 工作台增量（会话和汇总问答局部实现）

活动入口为 `frontend/src/RoleWorkspace.vue`，交互契约见 [AI-CONTRACT](AI-CONTRACT.md) 第 4–5 节。助手 Tab 和会话导航已接入；概览解读与指标共享事实快照。聊天输入区提供“绘制图表”开关，启用后助手先完成文字答复，再以单独气泡显示服务端白名单 `ChartSpec`；类型未明确时由 AI 在受支持组合中判断，信息不足时文字答复解释原因。图表使用固定 ECharts 配置并提供数据表，不接受模型提供的配置；切换会话和卸载时释放实例。助手文本支持安全的标题/粗体/列表/表格子集，不用 `v-html`。密码只在独立确认窗口输入，不写聊天或本地存储。聊天内容和必要的授权范围汇总、单学生成绩查询数据按已批准交互发送至外部 AI；汇总不含个人成绩明细，单学生成绩查询不发送学号、账户标识、联系方式或密码。自动摘要开关关闭不影响基本概览。未验收写操作不展示确认入口。所有加载、空、失效、失败、取消和模型不可用状态需明确反馈。LeiBox 已检索但无适合该状态流的候选。真实浏览器的通用回复和汇总查询记录见 `docs/evidence/ai-chat/README.md`。

Use one Chinese-language application shell with navigation derived from role, as specified in section 10. Keep dense work tables scannable, use restrained surfaces and clear hierarchy, and prioritize keyboard operation and responsive behavior. Avoid decorative dashboard content and repeated explanatory copy.

Every workflow must distinguish loading, empty, error, retry, permission denied, validation failure, and expired login states. Narrow screens may scroll within wide tables but must not cause page-wide horizontal overflow.

2026-12-16 界面调整：应用壳固定视口高度，页面标题与右上角账户头像保持固定，只有内容区（`.new-scroll`）纵向滚动；AI 助手页面的助手布局占满剩余高度，仅消息列表内部滚动（窄屏 ≤600px 允许助手外层滚动以避免裁切）。成绩批量录入由顶部按钮和对话框改为与学生档案“批量新增学生档案”一致的内嵌行卡片面板：标题、行数/添加一行、逐行学生/课程/学期/考核类型/成绩/学分字段、完整校验后统一提交，最多 1000 条，成功或失败均在该面板内反馈。

2026-12-16 草稿卡调整：待确认/待执行草稿增加“取消草稿”按钮；取消后服务端状态为 CANCELLED 并失效活动确认令牌，卡片显示“已取消，不会执行”并隐藏补充表单和确认入口，重复取消幂等。学生档案草稿的专业为自由文本，性别接受男/女/其他或 MALE/FEMALE/OTHER；用户提供足够信息后应生成草稿由管理员补学号并确认，不因专业名称措辞拒绝。

Before UI implementation, search the live LeiBox catalog for a small number of Vue-compatible components relevant to navigation, filtering, or task feedback, verify licenses/dependencies, and record findings in `docs/COMPONENT_SOURCES.md`. The 2026-11-24 workspace reuses existing Element Plus controls; current LeiBox navigation candidates were not adopted because their motion/material treatment does not fit dense admin workflows. The role-aware workspace is the authenticated default view; the existing login and server-side authorization remain in place.
