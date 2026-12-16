import http from 'node:http'

const metrics = (recordCount, average) => ({
  studentCount: 1,
  recordCount,
  totalScore: average * recordCount,
  arithmeticAverage: average,
  weightedAverage: average,
  gpa: 3.0,
  passRate: 100,
  scoreDistribution: [{ range: '90-100', count: recordCount }],
  courses: [{ courseId: '1', courseName: '合成课程', recordCount, averageScore: average, passRate: 100, studentCount: 1 }],
  terms: [],
})

let summaryRequests = 0
let explanationRequests = 0
const summaryLog = []
const explanationLog = []
const server = http.createServer((request, response) => {
  response.setHeader('Content-Type', 'application/json; charset=utf-8')
  response.setHeader('Access-Control-Allow-Origin', '*')
  response.setHeader('Access-Control-Allow-Headers', 'Authorization, Content-Type')
  if (request.method === 'OPTIONS') { response.end(); return }
  if (request.url === '/api/v1/me') {
    response.end(JSON.stringify({ success: true, data: { id: 9201, username: 'stage2-summary-admin', realName: '阶段二合成管理员', role: 'ADMIN', email: '', phone: '' } }))
    return
  }
  if (request.url === '/api/v1/scope/options') {
    response.end(JSON.stringify({ success: true, data: {
      departments: [], classes: [{ id: '91', name: '竞态测试班级' }],
      courses: [{ id: '92', name: '竞态测试课程' }],
      terms: [{ id: '81', name: '旧筛选学期' }, { id: '82', name: '最新筛选学期' }],
      students: [], accounts: [],
    } }))
    return
  }
  if (request.url === '/api/v1/ai/assistant/summary' || request.url?.startsWith('/api/v1/ai/assistant/summary?')) {
    const url = new URL(request.url, 'http://127.0.0.1')
    const termId = url.searchParams.get('termId') || 'all'
    summaryRequests += 1
    summaryLog.push(termId)
    const old = termId === '81'
    const delay = old ? 1800 : 120
    setTimeout(() => response.end(JSON.stringify({ success: true, data: {
      snapshotId: `summary-${termId}-${summaryRequests}`,
      generatedAt: '2026-12-13T05:00:00Z',
      expiresAt: '2026-12-13T05:02:00Z',
      scopeLabel: old ? 'OLD FILTER RESPONSE' : (termId === '82' ? 'LATEST FILTER RESPONSE' : '全部合成范围'),
      filters: { termId },
      metrics: metrics(old ? 2 : (termId === '82' ? 5 : 3), old ? 61 : (termId === '82' ? 94 : 80)),
    } })), delay)
    return
  }
  if (request.url === '/api/v1/ai/assistant/summary/explanation' && request.method === 'POST') {
    let body = ''
    request.on('data', chunk => { body += chunk })
    request.on('end', () => {
      const snapshotId = JSON.parse(body).snapshotId
      explanationRequests += 1
      explanationLog.push(snapshotId)
      const old = snapshotId.includes('81')
      setTimeout(() => response.end(JSON.stringify({ success: true, data: {
        text: old ? '旧筛选摘要：平均分 61。' : '最新筛选摘要：平均分 94。',
      } })), old ? 2200 : 120)
    })
    return
  }
  if (request.url === '/qa/state') {
    response.end(JSON.stringify({ summaryRequests, explanationRequests, summaryLog, explanationLog }))
    return
  }
  response.statusCode = 404
  response.end(JSON.stringify({ success: false, code: 'NOT_FOUND', message: 'synthetic fixture endpoint not found' }))
})

server.listen(8199, '127.0.0.1')
