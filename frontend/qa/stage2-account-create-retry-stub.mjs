import http from 'node:http'

let executeAttempts = 0
let firstExecution = null

const draftItems = [
  {
    draftId: 'draft-student-create', operation: 'STUDENT_CREATE', state: 'PREPARED',
    createdAt: '2026-12-10T14:00:00Z', expiresAt: '2026-12-10T14:05:00Z',
    targetBefore: {}, targetAfter: { student: { name: 'Synthetic Student' }, class: { name: 'AI Test Class' }, department: { name: 'Computing' } },
    before: {}, after: { fullName: 'Synthetic Student', gender: 'FEMALE', departmentName: 'Computing', className: 'AI Test Class', major: 'Systems' },
    requiresInput: ['studentNo'], derivedEffects: ['学生人数统计将在确认后按事务规则更新'],
  },
  {
    draftId: 'draft-account-create', operation: 'ACCOUNT_CREATE', state: 'PREPARED',
    createdAt: '2026-12-10T14:00:00Z', expiresAt: '2026-12-10T14:05:00Z',
    targetBefore: {}, targetAfter: { name: 'Synthetic Teacher', role: 'TEACHER' },
    before: {}, after: { realName: 'Synthetic Teacher', role: 'TEACHER', status: 'ACTIVE' },
    requiresInput: ['businessNo', 'username'], derivedEffects: [],
  },
  {
    draftId: 'draft-scope-replace', operation: 'CLASS_SCOPE_REPLACE', state: 'PREPARED',
    createdAt: '2026-12-10T14:00:00Z', expiresAt: '2026-12-10T14:05:00Z',
    targetBefore: { name: 'Synthetic Teacher', role: 'TEACHER' }, targetAfter: { name: 'Synthetic Teacher', role: 'TEACHER' },
    before: { grants: ['Current Class'] }, after: { grants: ['AI Test Class', 'Second Class'] },
    derivedEffects: ['授权集合将整体替换；确认前会再次检查账户角色与所有目标'],
  },
]

const json = (response, status, body) => {
  response.writeHead(status, { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' })
  response.end(JSON.stringify(body))
}

const server = http.createServer(async (request, response) => {
  const url = new URL(request.url, 'http://127.0.0.1:8189')
  if (url.pathname === '/api/v1/me/profile' || url.pathname === '/api/v1/me') {
    return json(response, 200, { success: true, data: { id: 'qa-admin-1', username: 'qa-admin', realName: 'Synthetic Admin', role: 'ADMIN', email: '', phone: '', mustChangePassword: false } })
  }
  if (url.pathname === '/api/v1/ai/assistant/permissions') {
    return json(response, 200, { success: true, data: { role: 'ADMIN', scopeRule: 'ADMIN 当前管理范围', directoryScopeAvailable: true, gradeScopeAvailable: true, classRankingAllowed: true, writeOperationsEnabled: true, adminWriteOperationsEnabled: true, passwordExpandsPermissions: false, scopeNotice: 'Synthetic scope', unavailableTargetMessage: 'Target unavailable' } })
  }
  if (url.pathname === '/api/v1/ai/assistant/conversations') {
    return json(response, 200, { success: true, data: { items: [{ conversationId: 'conversation-ai-write', title: '草稿状态检查' }] } })
  }
  if (url.pathname === '/api/v1/ai/assistant/conversations/conversation-ai-write') {
    return json(response, 200, { success: true, data: { conversationId: 'conversation-ai-write', title: '草稿状态检查', messages: [], charts: [], writeDrafts: [draftItems[1]] } })
  }
  if (url.pathname === '/api/v1/scope/options') {
    return json(response, 200, { success: true, data: { departments: [{ id: '1', name: 'Computing' }], classes: [{ id: '1', name: 'AI Test Class' }, { id: '2', name: 'Second Class' }], courses: [], terms: [], students: [], accounts: [] } })
  }
  if (url.pathname === '/api/v1/analytics/overview' || url.pathname === '/api/v1/ai/assistant/summary') {
    return json(response, 200, { success: true, data: { generatedAt: new Date().toISOString(), metrics: { studentCount: 2, recordCount: 0, totalScore: 0, arithmeticAverage: 0, weightedAverage: 0, gpa: 0, passRate: 0, scoreDistribution: [], courses: [], terms: [] } } })
  }
  if (request.method === 'PUT' && url.pathname.endsWith('/details')) {
    const parts = url.pathname.split('/')
    const id = parts.at(-2)
    const original = draftItems.find(item => item.draftId === id)
    const body = JSON.parse(await new Promise(resolve => { let text = ''; request.on('data', chunk => { text += chunk }); request.on('end', () => resolve(text)) }))
    const updated = { ...original, after: { ...original.after, ...body }, requiresInput: [], state: 'PREPARED' }
    return json(response, 200, { success: true, data: updated })
  }
  if (request.method === 'POST' && url.pathname.endsWith('/confirmations')) {
    const id = url.pathname.split('/').at(-2)
    return json(response, 200, { success: true, data: { ...draftItems.find(item => item.draftId === id), state: 'CONFIRMED', confirmationToken: 'synthetic-one-time-token' } })
  }
  if (request.method === 'POST' && url.pathname.endsWith('/execute')) {
    const body = JSON.parse(await new Promise(resolve => { let text = ''; request.on('data', chunk => { text += chunk }); request.on('end', () => resolve(text)) }))
    executeAttempts++
    if (executeAttempts === 1) {
      firstExecution = { requestId: body.requestId, confirmationToken: body.confirmationToken }
      return json(response, 503, { success: false, code: 'SYNTHETIC_EXECUTE_UNCERTAIN', message: 'synthetic temporary response loss' })
    }
    if (body.requestId !== firstExecution?.requestId || body.confirmationToken !== firstExecution?.confirmationToken
      || typeof body.temporaryPassword !== 'string' || body.temporaryPassword.length < 12) {
      return json(response, 409, { success: false, code: 'SYNTHETIC_RETRY_MISMATCH', message: 'retry did not preserve the original execution identity' })
    }
    return json(response, 200, { success: true, data: { executed: true } })
  }
  if (url.pathname === '/__qa/status') {
    return json(response, 200, { attempts: executeAttempts, retryIdentityMatches: Boolean(firstExecution) })
  }
  if (url.pathname === '/__qa/reset') {
    executeAttempts = 0
    firstExecution = null
    return json(response, 200, { reset: true })
  }
  if (url.pathname.startsWith('/api/v1/')) return json(response, 200, { success: true, data: { items: [], total: 0, page: 1, pageSize: 20 } })
  response.writeHead(404)
  response.end()
})

server.listen(8190, '127.0.0.1')
