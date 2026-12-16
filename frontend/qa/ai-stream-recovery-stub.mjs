import http from 'node:http'

let requestId = ''
let streamCalls = 0
let statusReads = 0
const conversationId = 'synthetic-recovery-conversation'
const messageId = 'synthetic-recovery-message'
const draft = {
  draftId: 'synthetic-recovery-draft',
  operation: 'STUDENT_CREATE',
  state: 'PREPARED',
  before: {},
  after: { fullName: 'Synthetic Draft Student' },
  requiresInput: [],
  expiresAt: new Date(Date.now() + 300_000).toISOString(),
}

const json = (res, status, data) => {
  res.writeHead(status, { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' })
  res.end(JSON.stringify({ success: status < 400, data, ...(status >= 400 ? { code: 'SYNTHETIC_ERROR', message: '合成服务不可用' } : {}) }))
}

const appUser = {
  id: 'synthetic-admin', username: 'synthetic-admin', realName: 'Synthetic Administrator',
  role: 'ADMIN', mustChangePassword: false,
}

const server = http.createServer((req, res) => {
  const url = new URL(req.url || '/', 'http://127.0.0.1:8191')
  if (url.pathname === '/api/v1/me' || url.pathname === '/api/v1/me/profile') return json(res, 200, appUser)
  if (url.pathname === '/api/v1/ai/assistant/permissions') return json(res, 200, {
    role: 'ADMIN', scopeRule: 'Synthetic 管理员测试范围', directoryScopeAvailable: true,
    gradeScopeAvailable: true, classRankingAllowed: true, writeOperationsEnabled: true,
    adminWriteOperationsEnabled: true, passwordExpandsPermissions: false,
    scopeNotice: 'Synthetic browser fixture only', unavailableTargetMessage: '目标不可用',
  })
  if (url.pathname === '/api/v1/ai/assistant/conversations' && req.method === 'GET') {
    return json(res, 200, { items: [{ conversationId, title: 'Synthetic recovery check' }] })
  }
  if (url.pathname === `/api/v1/ai/assistant/conversations/${conversationId}` && req.method === 'GET') {
    statusReads++
    return json(res, 200, { conversationId, title: 'Synthetic recovery check', messages: requestId ? [{
      messageId, role: 'USER', text: 'Synthetic create draft', status: 'FAILED', chartBlocks: [],
    }] : [], writeDrafts: requestId ? [draft] : [] })
  }
  if (url.pathname === '/api/v1/ai/assistant/stream' && req.method === 'POST') {
    const chunks = []
    req.on('data', chunk => chunks.push(chunk))
    req.on('end', () => {
      const body = JSON.parse(Buffer.concat(chunks).toString('utf8'))
      requestId = body.clientRequestId
      streamCalls++
      res.writeHead(200, { 'content-type': 'text/event-stream; charset=utf-8', 'cache-control': 'no-cache', 'content-length': '8192', connection: 'close' })
      res.write('event:message_start\ndata:{"conversationId":"synthetic-recovery-conversation","messageId":"synthetic-recovery-message","clientRequestId":"' + requestId + '","sequence":0,"status":"running"}\n\n')
      res.write('event:content_delta\ndata:{"conversationId":"synthetic-recovery-conversation","messageId":"synthetic-recovery-message","clientRequestId":"' + requestId + '","sequence":1,"blockId":"text","blockOrder":0,"text":"这段未完成回答应被清除"}\n\n')
      const clientSocket = res.socket
      setTimeout(() => {
        if (clientSocket?.resetAndDestroy) clientSocket.resetAndDestroy()
        else clientSocket?.destroy()
      }, 150)
    })
    return
  }
  if (url.pathname === '/api/v1/__qa/summary') return json(res, 200, { streamCalls, statusReads, requestId })
  if (url.pathname.startsWith('/api/v1/')) return json(res, 200, { items: [], total: 0, page: 1, pageSize: 20 })
  res.writeHead(404).end()
})

server.listen(8191, '127.0.0.1')
process.on('SIGTERM', () => server.close(() => process.exit(0)))
