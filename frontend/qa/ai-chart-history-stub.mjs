import http from 'node:http'

const roles = ['ADMIN', 'TEACHER', 'COUNSELOR', 'STUDENT']
const rolesSeen = new Set()
const chartRequests = new Map()
let captchaSequence = 0
let delayNextConversationListMs = 0
let failNextConversationList = false
let expireNextConversationList = false
let lastConversationListDelayMs = 0
let conversationListRequests = 0
let longChartHistoryText = false

const json = (res, status, body) => {
  res.writeHead(status, { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' })
  res.end(JSON.stringify(body))
}

const identity = role => ({
  id: `synthetic-${role.toLowerCase()}`,
  username: `synthetic-${role.toLowerCase()}`,
  realName: `Synthetic ${role}`,
  role,
  mustChangePassword: false,
})

const chartSpec = role => {
  const scopeLabel = {
    ADMIN: '管理员可见范围',
    TEACHER: '授权班级与课程交集',
    COUNSELOR: '负责班级',
    STUDENT: '本人',
  }[role]
  return {
    schemaVersion: 1,
    chartId: `synthetic-chart-${role.toLowerCase()}`,
    datasetId: `synthetic-dataset-${role.toLowerCase()}`,
    chartType: 'BAR',
    metric: 'ARITHMETIC_AVERAGE',
    title: longChartHistoryText ? '学生成绩综合统计分析与学期变化情况展示及班级教学质量比较结果说明'.repeat(3) : 'Synthetic 成绩均分',
    unit: '分',
    scopeLabel: longChartHistoryText ? `${scopeLabel}：${'当前角色允许查询的学生、学期、课程和班级范围及授权数据边界说明'.repeat(3)}` : scopeLabel,
    categories: longChartHistoryText ? [`${'2025-2026 学年第二学期跨专业联合培养与课程补修范围'.repeat(3)}`, 'Synthetic Term B'] : ['Synthetic Term A', 'Synthetic Term B'],
    series: [{ name: longChartHistoryText ? '加权平均成绩及课程学分分布综合统计指标说明'.repeat(2) : '平均分', values: [76, 84], recordCounts: [4, 3], studentCounts: [3, 2] }],
    generatedAt: new Date().toISOString(),
    warnings: [],
  }
}

const server = http.createServer((req, res) => {
  const url = new URL(req.url, 'http://127.0.0.1:8189')
  const bearer = req.headers.authorization?.replace(/^Bearer\s+/i, '') || ''
  const role = roles.find(candidate => bearer === `synthetic-${candidate}`) || 'ADMIN'
  rolesSeen.add(role)

  if (req.method === 'POST' && url.pathname === '/qa/delay-next-conversation-list') {
    let body = ''
    req.setEncoding('utf8')
    req.on('data', chunk => { body += chunk })
    req.on('end', () => {
      let delayMs = 1200
      try { delayMs = Number(JSON.parse(body).delayMs) || delayMs } catch { /* Use the bounded default. */ }
      delayNextConversationListMs = Math.max(100, Math.min(5000, delayMs))
      json(res, 200, { success: true, delayMs: delayNextConversationListMs })
    })
    return
  }
  if (req.method === 'POST' && url.pathname === '/qa/fail-next-conversation-list') {
    failNextConversationList = true
    return json(res, 200, { success: true })
  }
  if (req.method === 'POST' && url.pathname === '/qa/expire-next-conversation-list') {
    expireNextConversationList = true
    return json(res, 200, { success: true })
  }
  if (req.method === 'POST' && url.pathname === '/qa/long-chart-history-text') {
    longChartHistoryText = true
    return json(res, 200, { success: true })
  }

  if (url.pathname === '/qa/summary') return json(res, 200, {
    roles: [...rolesSeen], chartRequests: Object.fromEntries(chartRequests),
    conversationListRequests, lastConversationListDelayMs,
  })
  if (url.pathname === '/api/v1/auth/captcha' && req.method === 'GET') {
    const challengeId = `synthetic-ai-captcha-${++captchaSequence}`
    const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="180" height="48"><rect width="180" height="48" fill="#f1f5f2"/><text x="24" y="34" font-size="28" font-family="monospace">QA135</text><!--${challengeId}--></svg>`
    return json(res, 200, { success: true, data: {
      challengeId,
      image: `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`,
      expiresAt: new Date(Date.now() + 5 * 60 * 1000).toISOString(),
    } })
  }
  if (url.pathname === '/api/v1/me' || url.pathname === '/api/v1/me/profile') {
    return json(res, 200, { success: true, data: identity(role) })
  }
  if (url.pathname === '/api/v1/ai/assistant/permissions') {
    return json(res, 200, { success: true, data: {
      role,
      scopeRule: {
        ADMIN: '管理员当前管理范围',
        TEACHER: '教师仅限授权班级与课程的交集',
        COUNSELOR: '辅导员仅限负责班级',
        STUDENT: '学生仅查询本人',
      }[role],
      directoryScopeAvailable: true,
      gradeScopeAvailable: true,
      classRankingAllowed: role === 'ADMIN' || role === 'COUNSELOR',
      writeOperationsEnabled: role === 'ADMIN' || role === 'TEACHER',
      adminWriteOperationsEnabled: role === 'ADMIN',
      passwordExpandsPermissions: false,
      scopeNotice: 'Synthetic UI fixture; no real account or records',
      unavailableTargetMessage: '该对象不存在或不在当前可访问范围',
    } })
  }
  if (url.pathname === '/api/v1/ai/assistant/conversations' && req.method === 'GET') {
    if (expireNextConversationList) {
      expireNextConversationList = false
      return json(res, 401, { success: false, code: 'UNAUTHORIZED', message: 'Synthetic AI session expired' })
    }
    if (failNextConversationList) {
      failNextConversationList = false
      conversationListRequests += 1
      return json(res, 503, { success: false, code: 'SYNTHETIC_SESSION_LIST_UNAVAILABLE', message: 'Synthetic 会话列表暂时无法读取' })
    }
    const delayMs = delayNextConversationListMs
    delayNextConversationListMs = 0
    conversationListRequests += 1
    lastConversationListDelayMs = delayMs
    return setTimeout(() => json(res, 200, { success: true, data: { items: [{ conversationId: `history-${role}`, title: longChartHistoryText ? '跨学科教学质量评估与学生成绩趋势联合分析历史会话标题样例'.repeat(3) : 'Synthetic 图表验收' }] } }), delayMs)
  }
  if (url.pathname === `/api/v1/ai/assistant/conversations/history-${role}` && req.method === 'GET') {
    return json(res, 200, { success: true, data: {
      conversationId: `history-${role}`,
      title: longChartHistoryText ? '跨学科教学质量评估与学生成绩趋势联合分析历史会话标题样例'.repeat(3) : 'Synthetic 图表验收',
      messages: [{ messageId: `message-${role}`, role: 'USER', text: longChartHistoryText ? '请分析当前可见范围中学生成绩及加权平均变化，并说明授权范围内各学期趋势。'.repeat(5) : '查看当前范围的合成趋势', status: 'COMPLETED',
        chartBlocks: [{ blockId: `block-${role}`, order: 1 }] }],
      writeDrafts: [],
    } })
  }
  const chartRoute = new RegExp(`^/api/v1/ai/assistant/conversations/history-${role}/charts/block-${role}$`)
  if (req.method === 'GET' && chartRoute.test(url.pathname)) {
    const count = (chartRequests.get(role) || 0) + 1
    chartRequests.set(role, count)
    if (count === 1) return json(res, 503, { success: false, code: 'SYNTHETIC_CHART_UNAVAILABLE', message: 'Synthetic 图表服务暂时不可用，请重试' })
    return json(res, 200, { success: true, data: chartSpec(role) })
  }
  if (url.pathname.startsWith('/api/v1/')) return json(res, 200, { success: true, data: { items: [], total: 0, page: 1, pageSize: 20 } })
  res.writeHead(404)
  res.end()
})

server.listen(8188, '127.0.0.1')
process.on('SIGTERM', () => server.close(() => process.exit(0)))
