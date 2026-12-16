import http from 'node:http'

const metrics = {
  studentCount: 3,
  recordCount: 4,
  totalScore: 330,
  arithmeticAverage: 82.5,
  weightedAverage: 81.7,
  gpa: 3.2,
  passRate: 75.0,
  scoreDistribution: [
    { range: '90-100', count: 1 },
    { range: '80-89.99', count: 1 },
    { range: '70-79.99', count: 1 },
    { range: '60-69.99', count: 0 },
    { range: '0-59.99', count: 1 },
  ],
  courses: [{ courseId: '1', courseName: '数据结构', recordCount: 4, averageScore: 82.5, passRate: 75.0, studentCount: 3 }],
  terms: [
    { termId: '1', termName: '2025-2026 第一学期', averageScore: 78.0, gpa: 3.0, recordCount: 2, passRate: 50.0, studentCount: 2 },
    { termId: '2', termName: '2025-2026 第二学期', averageScore: 87.0, gpa: 3.4, recordCount: 2, passRate: 100.0, studentCount: 2 },
  ],
}

let accountRequests = 0
const server = http.createServer((request, response) => {
  response.setHeader('Content-Type', 'application/json; charset=utf-8')
  response.setHeader('Access-Control-Allow-Origin', '*')
  if (request.url === '/api/v1/me') {
    response.end(JSON.stringify({ success: true, data: { id: 9001, username: 'qa-admin', realName: '合成管理员', role: 'ADMIN', email: '', phone: '' } }))
    return
  }
  if (request.url === '/api/v1/me/profile') {
    response.end(JSON.stringify({ success: true, data: { id: 9001, username: 'qa-admin', realName: '合成管理员', role: 'ADMIN', email: '', phone: '', mustChangePassword: false } }))
    return
  }
  if (request.url === '/api/v1/scope/options') {
    response.end(JSON.stringify({ success: true, data: { departments: [], classes: [{ id: 1, name: '计算机一班' }], courses: [{ id: 1, name: '数据结构' }], terms: [{ id: 1, name: '2025-2026 第一学期' }, { id: 2, name: '2025-2026 第二学期' }], students: [], accounts: [] } }))
    return
  }
  if (request.url?.startsWith('/api/v1/admin/accounts')) {
    accountRequests += 1
    const payload = { success: true, data: { items: [
      { id: 'qa-account-1', business_no: 'QA-ADMIN-01', username: 'qa-admin', real_name: '合成管理员', email: '', phone: '', role: 'ADMIN', status: 'ACTIVE' },
      { id: 'qa-account-2', business_no: 'QA-TEACHER-02', username: 'qa-teacher', real_name: '合成教师', email: '', phone: '', role: 'TEACHER', status: 'ACTIVE' },
    ], total: 2, page: 1, pageSize: 20 } }
    if (accountRequests === 2) setTimeout(() => response.end(JSON.stringify(payload)), 1500)
    else response.end(JSON.stringify(payload))
    return
  }
  if (request.url?.startsWith('/api/v1/ai/assistant/summary')) {
    setTimeout(() => response.end(JSON.stringify({ success: true, data: { snapshotId: 'qa-synthetic-snapshot', generatedAt: '2026-12-10T06:00:00Z', expiresAt: '2026-12-10T06:02:00Z', scopeLabel: '全域', metrics } })), 1500)
    return
  }
  response.statusCode = 404
  response.end(JSON.stringify({ success: false, code: 'NOT_FOUND', message: 'synthetic fixture endpoint not found' }))
})

server.listen(8189, '127.0.0.1')
