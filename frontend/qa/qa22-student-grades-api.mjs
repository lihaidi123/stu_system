import http from 'node:http'

const student = {
  id: 9401,
  studentId: '9402',
  username: 'qa-student',
  realName: '合成学生',
  role: 'STUDENT',
  email: '',
  phone: '',
  avatarUrl: null,
  mustChangePassword: false,
}
const grade = {
  id: 'qa-student-grade-1',
  version: 0,
  student_no: 'QA-STUDENT-01',
  full_name: '合成学生',
  course_name: '合成课程',
  term_name: '2099-2100 第一学期',
  credits_snapshot: '3.00',
  assessment_type: 'EXAM',
  score_value: '88.00',
  grade_point: '3.70',
}
const studentSummary = {
  studentId: '9402',
  termId: '41',
  recordCount: 1,
  distinctCourseCount: 1,
  totalScore: 88,
  arithmeticAverage: 88,
  weightedAverage: 88,
  gpa: 3.7,
  totalCredits: 3,
  passedCredits: 3,
  classRank: 1,
}
const metrics = {
  studentCount: 1,
  recordCount: 1,
  totalScore: 88,
  arithmeticAverage: 88,
  weightedAverage: 88,
  gpa: 3.7,
  passRate: 100,
  scoreDistribution: [{ range: '80-89.99', count: 1 }],
  courses: [{ courseId: '21', courseName: '合成课程', recordCount: 1, averageScore: 88, passRate: 100, studentCount: 1 }],
  terms: [],
}

let gradeRequests = 0
const server = http.createServer((request, response) => {
  response.setHeader('Content-Type', 'application/json; charset=utf-8')
  const path = request.url?.split('?')[0]

  if (path === '/api/v1/me' || path === '/api/v1/me/profile') {
    response.end(JSON.stringify({ success: true, data: student }))
    return
  }
  if (path === '/api/v1/scope/options') {
    response.end(JSON.stringify({ success: true, data: {
      departments: [], classes: [], courses: [],
      terms: [{ id: '41', name: '2099-2100 第一学期' }],
      students: [], accounts: [],
    } }))
    return
  }
  if (path === '/api/v1/ai/assistant/summary') {
    response.end(JSON.stringify({ success: true, data: {
      snapshotId: 'qa22-student-snapshot',
      generatedAt: '2026-12-10T12:00:00Z',
      expiresAt: '2026-12-10T12:02:00Z',
      scopeLabel: '本人范围',
      metrics,
    } }))
    return
  }
  if (path === '/api/v1/me/grades') {
    gradeRequests += 1
    if (gradeRequests === 1) {
      response.end(JSON.stringify({ success: true, data: { items: [grade], total: 1, page: 1, pageSize: 20 } }))
      return
    }
    if (gradeRequests === 2) {
      setTimeout(() => response.end(JSON.stringify({ success: true, data: { items: [grade], total: 1, page: 1, pageSize: 20 } })), 1600)
      return
    }
    if (gradeRequests === 3) {
      response.statusCode = 503
      response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_UNAVAILABLE', message: '本人成绩服务暂时不可用' }))
      return
    }
    response.end(JSON.stringify({ success: true, data: { items: [], total: 0, page: 1, pageSize: 20 } }))
    return
  }
  if (path === '/api/v1/me/grade-summary') {
    const empty = gradeRequests >= 4
    response.end(JSON.stringify({ success: true, data: {
      records: empty ? [] : [grade],
      summaries: empty ? [] : [studentSummary],
    } }))
    return
  }

  response.statusCode = 404
  response.end(JSON.stringify({ success: false, code: 'NOT_FOUND', message: `unhandled synthetic path: ${path}` }))
})

server.listen(18192, '127.0.0.1')
