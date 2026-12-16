import http from 'node:http'

const teacher = {
  id: 9201,
  username: 'qa-teacher',
  realName: '合成教师',
  role: 'TEACHER',
  email: '',
  phone: '',
  avatarUrl: 'synthetic-avatar',
  mustChangePassword: false,
}

const metrics = {
  studentCount: 0,
  recordCount: 0,
  totalScore: 0,
  arithmeticAverage: 0,
  weightedAverage: 0,
  gpa: 0,
  passRate: 0,
  scoreDistribution: [],
  courses: [],
  terms: [],
}

const server = http.createServer((request, response) => {
  response.setHeader('Content-Type', 'application/json; charset=utf-8')
  const path = request.url?.split('?')[0]

  if (path === '/api/v1/me' || path === '/api/v1/me/profile') {
    response.end(JSON.stringify({ success: true, data: teacher }))
    return
  }
  if (path === '/api/v1/me/avatar') {
    response.statusCode = 503
    response.end(JSON.stringify({ success: false, code: 'AVATAR_UNAVAILABLE', message: 'synthetic avatar outage' }))
    return
  }
  if (path === '/api/v1/ai/assistant/summary') {
    response.end(JSON.stringify({ success: true, data: {
      snapshotId: 'qa22-teacher-profile-snapshot',
      generatedAt: '2026-12-10T11:00:00Z',
      expiresAt: '2026-12-10T11:02:00Z',
      scopeLabel: '本人授权范围',
      metrics,
    } }))
    return
  }
  if (path === '/api/v1/me/contact' && request.method === 'PATCH') {
    response.statusCode = 400
    response.end(JSON.stringify({ success: false, code: 'CONTACT_REJECTED', message: 'synthetic contact validation failure' }))
    return
  }
  if (path === '/api/v1/me/password-verifications' && request.method === 'POST') {
    response.statusCode = 429
    response.end(JSON.stringify({ success: false, code: 'SENSITIVE_VERIFICATION_LOCKED', message: '敏感操作验证已锁定，请稍后再试' }))
    return
  }

  response.statusCode = 404
  response.end(JSON.stringify({ success: false, code: 'NOT_FOUND', message: `unhandled synthetic path: ${path}` }))
})

server.listen(18190, '127.0.0.1')
