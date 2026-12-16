import http from 'node:http'

const people = {
  ADMIN: { id: 9901, username: 'qa-admin-trend', realName: '合成管理员', role: 'ADMIN' },
  TEACHER: { id: 9902, username: 'qa-teacher-trend', realName: '合成教师', role: 'TEACHER' },
  COUNSELOR: { id: 9903, username: 'qa-counselor-trend', realName: '合成辅导员', role: 'COUNSELOR' },
  STUDENT: { id: 9904, username: 'qa-student-trend', realName: '合成学生', role: 'STUDENT' },
}

const scopeNames = {
  ADMIN: '全域（合成）',
  TEACHER: '授权班级与课程（合成）',
  COUNSELOR: '负责班级（合成）',
  STUDENT: '本人范围（合成）',
}

let scenario = 'populated'
let profileScenario = 'success'
let studentScenario = 'populated'
let longStudentUpdateErrorScenario = false
let counselorAvatarScenario = false
let gradeScenario = 'populated'
let longGradeTextScenario = false
let gradeWriteScenario = 'conflict'
let gradeImportScenario = 'success'
const syntheticGradeRows = []
let failNextCatalogRequest = false
let longCatalogFailure = false
let longCatalogTextScenario = false
let longAccountTextScenario = false
let accountScenario = 'populated'
const longDepartmentName = '智能科学与工程学院数据治理及人工智能联合创新中心'.repeat(4)
const longClassName = '计算机科学与技术学院软件工程专业二年级联合培养重点关注实验班'.repeat(3)
const longCourseName = '面向复杂数据系统的软件工程设计与大型分布式应用实践课程'.repeat(3)
const longTermName = '2025-2026 学年第二学期（秋季学段补修与跨专业联合培养）'.repeat(3)
let unauthorizedNextCatalogRequest = false
let delayNextCatalogRequest = false
let failNextCatalogDetail = false
let forcePasswordChange = false
let longPasswordErrorScenario = false
let passwordChangeRequests = 0
let passwordChangeDelayMs = 0
let passwordVerificationScenario = 'locked'
let teacherPassword = 'synthetic-password'
let challengeSequence = 0
const consumedChallenges = new Set()
async function collectRequestBody(request) {
  const chunks = []
  for await (const chunk of request) chunks.push(chunk)
  return Buffer.concat(chunks).toString()
}
const server = http.createServer(async (request, response) => {
  response.setHeader('Content-Type', 'application/json; charset=utf-8')
  response.setHeader('Access-Control-Allow-Origin', '*')
  response.setHeader('Access-Control-Allow-Methods', 'GET,POST,OPTIONS')
  response.setHeader('Access-Control-Allow-Headers', 'Content-Type,Authorization')
  if (request.method === 'OPTIONS') {
    response.statusCode = 204
    response.end()
    return
  }

  const path = request.url?.split('?')[0]
  if (path === '/api/v1/auth/captcha' && request.method === 'GET') {
    const challengeId = `synthetic-captcha-${++challengeSequence}`
    const answer = 'QA135'
    const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="180" height="48"><rect width="180" height="48" fill="#f1f5f2"/><text x="24" y="34" font-size="28" font-family="monospace">${answer}</text><!--${challengeId}--></svg>`
    response.end(JSON.stringify({ success: true, data: {
      challengeId,
      image: `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`,
      expiresAt: new Date(Date.now() + 5 * 60 * 1000).toISOString(),
    } }))
    return
  }
  if (path === '/api/v1/auth/login' && request.method === 'POST') {
    const chunks = []
    for await (const chunk of request) chunks.push(chunk)
    const payload = JSON.parse(Buffer.concat(chunks).toString())
    const role = Object.keys(people).find(candidate => payload.identifier?.toLowerCase().includes(candidate.toLowerCase()))
    if (consumedChallenges.has(payload.challengeId)) {
      response.statusCode = 401
      response.end(JSON.stringify({ success: false, code: 'CAPTCHA_INVALID', message: 'synthetic challenge rejected' }))
      return
    }
    consumedChallenges.add(payload.challengeId)
    if (payload.captchaAnswer !== 'QA135') {
      response.statusCode = 401
      response.end(JSON.stringify({ success: false, code: 'CAPTCHA_INVALID', message: 'synthetic challenge rejected' }))
      return
    }
    const expectedPassword = role === 'TEACHER' ? teacherPassword : 'synthetic-password'
    if (!role || payload.password !== expectedPassword) {
      response.statusCode = 401
      response.end(JSON.stringify({ success: false, code: 'AUTHENTICATION_FAILED', message: 'synthetic credentials rejected' }))
      return
    }
    const user = { ...people[role], email: '', phone: '', avatarUrl: null, mustChangePassword: false }
    response.end(JSON.stringify({ success: true, data: { token: `synthetic-${role}`, user, mustChangePassword: false, expiresIn: 3600 } }))
    return
  }
  if (path === '/api/v1/__qa/scenario' && request.method === 'POST') {
    const chunks = []
    for await (const chunk of request) chunks.push(chunk)
    scenario = JSON.parse(Buffer.concat(chunks).toString()).scenario
    response.end(JSON.stringify({ success: true, scenario }))
    return
  }
  if (path === '/api/v1/__qa/profile-scenario' && request.method === 'POST') {
    const chunks = []
    for await (const chunk of request) chunks.push(chunk)
    profileScenario = JSON.parse(Buffer.concat(chunks).toString()).scenario
    response.end(JSON.stringify({ success: true, scenario: profileScenario }))
    return
  }
  if (path === '/api/v1/__qa/student-scenario' && request.method === 'POST') {
    const chunks = []
    for await (const chunk of request) chunks.push(chunk)
    studentScenario = JSON.parse(Buffer.concat(chunks).toString()).scenario
    response.end(JSON.stringify({ success: true, scenario: studentScenario }))
    return
  }
  if (path === '/api/v1/__qa/student-update-long-error' && request.method === 'POST') {
    longStudentUpdateErrorScenario = true
    response.end(JSON.stringify({ success: true }))
    return
  }
  if (path === '/api/v1/__qa/counselor-avatar-failure' && request.method === 'POST') {
    counselorAvatarScenario = true
    response.end(JSON.stringify({ success: true }))
    return
  }
  if (path === '/api/v1/__qa/grade-scenario' && request.method === 'POST') {
    const chunks = []
    for await (const chunk of request) chunks.push(chunk)
    gradeScenario = JSON.parse(Buffer.concat(chunks).toString()).scenario
    response.end(JSON.stringify({ success: true, scenario: gradeScenario }))
    return
  }
  if (path === '/api/v1/__qa/long-grade-text' && request.method === 'POST') {
    longGradeTextScenario = true
    response.end(JSON.stringify({ success: true }))
    return
  }
  if (path === '/api/v1/__qa/grade-write-scenario' && request.method === 'POST') {
    const chunks = []
    for await (const chunk of request) chunks.push(chunk)
    gradeWriteScenario = JSON.parse(Buffer.concat(chunks).toString()).scenario
    response.end(JSON.stringify({ success: true, scenario: gradeWriteScenario }))
    return
  }
  if (path === '/api/v1/__qa/grade-import-scenario' && request.method === 'POST') {
    const payload = JSON.parse(await collectRequestBody(request))
    gradeImportScenario = payload.scenario || 'success'
    response.end(JSON.stringify({ success: true, scenario: gradeImportScenario }))
    return
  }
  if (path === '/api/v1/__qa/catalog-failure' && request.method === 'POST') {
    failNextCatalogRequest = true
    response.end(JSON.stringify({ success: true }))
    return
  }
  if (path === '/api/v1/__qa/catalog-long-failure' && request.method === 'POST') {
    failNextCatalogRequest = true
    longCatalogFailure = true
    response.end(JSON.stringify({ success: true }))
    return
  }
  if (path === '/api/v1/__qa/catalog-expired' && request.method === 'POST') {
    unauthorizedNextCatalogRequest = true
    response.end(JSON.stringify({ success: true }))
    return
  }
  if (path === '/api/v1/__qa/catalog-delay' && request.method === 'POST') {
    delayNextCatalogRequest = true
    response.end(JSON.stringify({ success: true }))
    return
  }
  if (path === '/api/v1/__qa/long-catalog-text' && request.method === 'POST') {
    longCatalogTextScenario = true
    response.end(JSON.stringify({ success: true }))
    return
  }
  if (path === '/api/v1/__qa/long-account-text' && request.method === 'POST') {
    longAccountTextScenario = true
    response.end(JSON.stringify({ success: true }))
    return
  }
  if (path === '/api/v1/__qa/account-scenario' && request.method === 'POST') {
    accountScenario = JSON.parse(await collectRequestBody(request)).scenario || 'populated'
    response.end(JSON.stringify({ success: true, scenario: accountScenario }))
    return
  }
  if (path === '/api/v1/__qa/force-password-change' && request.method === 'POST') {
    forcePasswordChange = true
    response.end(JSON.stringify({ success: true }))
    return
  }
  if (path === '/api/v1/__qa/long-password-error' && request.method === 'POST') {
    longPasswordErrorScenario = true
    response.end(JSON.stringify({ success: true }))
    return
  }
  if (path === '/api/v1/__qa/password-change-stats' && request.method === 'GET') {
    response.end(JSON.stringify({ success: true, requests: passwordChangeRequests }))
    return
  }
  if (path === '/api/v1/__qa/password-change-delay' && request.method === 'POST') {
    const payload = JSON.parse(await collectRequestBody(request))
    passwordChangeDelayMs = Math.max(0, Math.min(5000, Number(payload.delayMs) || 0))
    response.end(JSON.stringify({ success: true, delayMs: passwordChangeDelayMs }))
    return
  }
  if (path === '/api/v1/__qa/password-verification-scenario' && request.method === 'POST') {
    passwordVerificationScenario = JSON.parse(await collectRequestBody(request)).scenario || 'locked'
    response.end(JSON.stringify({ success: true, scenario: passwordVerificationScenario }))
    return
  }
  if (path === '/api/v1/__qa/catalog-detail-failure' && request.method === 'POST') {
    failNextCatalogDetail = true
    response.end(JSON.stringify({ success: true }))
    return
  }

  const token = request.headers.authorization?.replace(/^Bearer\s+/i, '')
  const role = token?.startsWith('synthetic-') ? token.slice('synthetic-'.length) : ''
  const person = people[role]
  if (!person) {
    response.statusCode = 401
    response.end(JSON.stringify({ success: false, code: 'UNAUTHORIZED', message: 'synthetic bearer required' }))
    return
  }

  if (path === '/api/v1/auth/logout' && request.method === 'POST') {
    response.end(JSON.stringify({ success: true }))
    return
  }

  if (path === '/api/v1/me') {
    response.end(JSON.stringify({ success: true, data: { ...person, email: '', phone: '', avatarUrl: null, mustChangePassword: false } }))
    return
  }

  if (path === '/api/v1/me/profile') {
    const currentProfileScenario = profileScenario
    if (currentProfileScenario === 'delay') await new Promise(resolve => setTimeout(resolve, 1300))
    if (currentProfileScenario === 'expired') {
      profileScenario = 'success'
      response.statusCode = 401
      response.end(JSON.stringify({ success: false, code: 'UNAUTHORIZED', message: 'synthetic session expired' }))
      return
    }
    if (currentProfileScenario === 'failure') {
      profileScenario = 'success'
      response.statusCode = 503
      response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_PROFILE_UNAVAILABLE', message: '合成个人资料暂时无法读取' }))
      return
    }
    response.end(JSON.stringify({ success: true, data: { ...person, email: 'counselor@example.test', phone: '13800000003', avatarUrl: counselorAvatarScenario && role === 'COUNSELOR' ? 'synthetic-avatar' : null, createdAt: '2026-01-10T00:00:00Z', mustChangePassword: forcePasswordChange && role === 'TEACHER' } }))
    return
  }

  if (path === '/api/v1/me/avatar' && request.method === 'GET') {
    response.statusCode = 503
    response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_AVATAR_UNAVAILABLE', message: '合成头像暂时无法读取' }))
    return
  }

  if (path === '/api/v1/me/password' && request.method === 'PUT') {
    passwordChangeRequests += 1
    const payload = JSON.parse(await collectRequestBody(request))
    if (longPasswordErrorScenario) {
      longPasswordErrorScenario = false
      response.statusCode = 503
      response.end(JSON.stringify({ success: false, code: 'PASSWORD_POLICY_TEMPORARILY_UNAVAILABLE', message: '当前无法安全验证新密码策略，请保持网络连接并确认账户密码服务状态；本次修改未提交，当前密码与新密码输入已保留，您可以稍后重试，或联系学校信息中心并提供本页面显示的错误编号 QA-PASSWORD-POLICY-RETRY。' }))
      return
    }
    if (payload.oldPassword !== 'synthetic-current-password') {
      response.statusCode = 400
      response.end(JSON.stringify({ success: false, code: 'CURRENT_PASSWORD_INVALID', message: '合成当前密码不正确' }))
      return
    }
    if (payload.newPassword === payload.oldPassword) {
      response.statusCode = 400
      response.end(JSON.stringify({ success: false, code: 'PASSWORD_REUSE', message: '合成新密码不能复用当前密码' }))
      return
    }
    const newPassword = payload.newPassword || ''
    const categories = [/[A-Z]/.test(newPassword), /[a-z]/.test(newPassword), /\d/.test(newPassword), /[^A-Za-z0-9]/.test(newPassword)].filter(Boolean).length
    if (newPassword.length < 8 || newPassword.length > 20 || categories < 3) {
      response.statusCode = 400
      response.end(JSON.stringify({ success: false, code: 'INVALID_PASSWORD', message: '合成新密码未满足策略' }))
      return
    }
    if (passwordChangeDelayMs > 0) await new Promise(resolve => setTimeout(resolve, passwordChangeDelayMs))
    teacherPassword = newPassword
    forcePasswordChange = false
    response.end(JSON.stringify({ success: true, message: 'synthetic password changed' }))
    return
  }

  if (path === '/api/v1/me/contact' && request.method === 'PATCH') {
    response.statusCode = 400
    response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_CONTACT_REJECTED', message: '合成联系方式校验失败' }))
    return
  }

  if (path === '/api/v1/me/availability' && request.method === 'GET') {
    const params = new URL(request.url, 'http://127.0.0.1').searchParams
    const field = params.get('field')
    const value = params.get('value') || ''
    const current = field === 'username' ? person.username : field === 'email' ? 'counselor@example.test' : '13800000003'
    response.end(JSON.stringify({ success: true, data: { field, value, available: value.trim().toLowerCase() !== current.toLowerCase() } }))
    return
  }

  if (path === '/api/v1/me/password-verifications' && request.method === 'POST') {
    if (passwordVerificationScenario === 'success') {
      passwordVerificationScenario = 'locked'
      response.end(JSON.stringify({ success: true, data: { verified: true } }))
      return
    }
    response.statusCode = 429
    response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_VERIFICATION_LOCKED', message: '合成敏感操作验证已锁定' }))
    return
  }

  if (path === '/api/v1/scope/options') {
    const isStudent = role === 'STUDENT'
    response.end(JSON.stringify({ success: true, data: {
      departments: role === 'ADMIN' ? [{ id: 301, name: longCatalogTextScenario ? longDepartmentName : '合成学院' }] : [],
      classes: isStudent ? [] : [{ id: 501, name: longCatalogTextScenario ? longClassName : role === 'ADMIN' ? '目录合成班级' : '合成授权班级', department_id: 301, entry_year: 2025, student_count: 1 }],
      courses: role === 'TEACHER' || role === 'ADMIN' ? [{ id: 601, name: role === 'ADMIN' ? '目录合成课程' : '合成授权课程', department_id: 301, default_credits: '3.00' }] : [],
      terms: [{ id: 701, name: '2025-2026 第一学期', code: '2025FALL', academic_year: '2025-2026', term_order: 1 }, { id: 702, name: '2025-2026 第二学期', code: '2026SPRING', academic_year: '2025-2026', term_order: 2 }],
      students: [],
      accounts: [],
    } }))
    return
  }

  if (role === 'ADMIN' && path?.startsWith('/api/v1/admin/')) {
    const resourceParts = path.slice('/api/v1/admin/'.length).split('/')
    const resource = resourceParts[0]
    if (resource === 'accounts' && request.method === 'GET') {
      if (accountScenario === 'expired') {
        accountScenario = 'populated'
        response.statusCode = 401
        response.end(JSON.stringify({ success: false, code: 'UNAUTHORIZED', message: 'synthetic admin account-list session expired' }))
        return
      }
      if (longAccountTextScenario && resourceParts.length === 1) {
        response.end(JSON.stringify({ success: true, data: {
          items: [{
            id: '899', business_no: 'SYNTHETIC-ACCOUNT-IDENTIFIER-VERY-LONG-2026-ADMIN-899',
            username: 'synthetic.account.name.with.multiple.departments-and-long-suffix-899',
            real_name: '合成管理员测试数据平台建设与跨部门联合培养长期名称样例',
            email: `${'long-account-address-segment-'.repeat(5)}@synthetic.invalid`,
            phone: '13800000003', role: 'TEACHER', status: 'ACTIVE', student_id: null,
          }], total: 1, page: 1, pageSize: 20,
        } }))
        return
      }
      if (resourceParts.length === 2) {
        response.end(JSON.stringify({ success: true, data: {
          id: '899', business_no: 'SYNTHETIC-ACCOUNT-IDENTIFIER-VERY-LONG-2026-ADMIN-899',
          username: 'synthetic.account.name.with.multiple.departments-and-long-suffix-899',
          real_name: '合成管理员测试数据平台建设与跨部门联合培养长期名称样例',
          email: `${'long-account-address-segment-'.repeat(5)}@synthetic.invalid`,
          phone: '13800000003', role: 'TEACHER', status: 'ACTIVE',
          must_change_password: false, student_id: null,
        } }))
        return
      }
      response.end(JSON.stringify({ success: true, data: {
        items: [{ id: '803', business_no: 'SYN-ADMIN-STUDENT-ACCOUNT', username: 'synthetic-student-account', real_name: '合成学生账户', role: 'STUDENT', status: 'ACTIVE', student_id: null }],
        total: 1, page: 1, pageSize: 100,
      } }))
      return
    }
    if (resourceParts.length === 1 && request.method === 'POST') {
      const payload = JSON.parse(await collectRequestBody(request))
      const requiredField = {
        departments: ['name', '学院名称'],
        classes: ['name', '班级名称'],
        courses: ['name', '课程名称'],
        terms: ['code', '学期编码'],
      }[resource]
      if (requiredField && !String(payload[requiredField[0]] ?? '').trim()) {
        response.statusCode = 400
        response.end(JSON.stringify({ success: false, code: `SYNTHETIC_${resource.toUpperCase()}_REQUIRED`, message: `${requiredField[1]}不能为空` }))
        return
      }
      response.statusCode = 409
      response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_CATALOG_CONFLICT', message: '合成目录冲突，未保存' }))
      return
    }
    if (resourceParts.length === 2 && request.method === 'GET') {
      if (failNextCatalogDetail) {
        failNextCatalogDetail = false
        response.statusCode = 503
        response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_CATALOG_DETAIL_UNAVAILABLE', message: '合成目录详情暂时无法读取' }))
        return
      }
      const detail = {
        departments: { id: 301, name: '目录合成学院' },
        classes: { id: 501, name: '目录合成班级', department_id: 301, entry_year: 2025, student_count: 1 },
        courses: { id: 601, name: '目录合成课程', department_id: 301, default_credits: '3.00' },
        terms: { id: 701, name: '2025-2026 第一学期', code: '2025FALL', academic_year: '2025-2026', term_order: 1 },
      }[resource]
      if (detail) {
        response.end(JSON.stringify({ success: true, data: detail }))
        return
      }
    }
    if (resourceParts.length === 2 && request.method === 'PATCH') {
      const payload = JSON.parse(await collectRequestBody(request))
      if (resource === 'students' && longStudentUpdateErrorScenario) {
        longStudentUpdateErrorScenario = false
        response.statusCode = 400
        response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_STUDENT_UPDATE_REJECTED', message: '合成学生档案校验未通过：请核对学号格式、姓名字段长度、性别选项、所属学院与班级匹配关系。修改尚未保存，请检查各项必填信息及数据范围后再重试；如问题持续存在，请联系学生管理支持人员并提供错误编号 QA-STUDENT-UPDATE-VALIDATION-RETRY。'.repeat(2) }))
        return
      }
      if (!payload.name?.trim()) {
        response.statusCode = 400
        response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_CATALOG_NAME_REQUIRED', message: '资料名称不能为空' }))
        return
      }
      response.end(JSON.stringify({ success: true, data: {} }))
      return
    }
    if (delayNextCatalogRequest && resource === 'courses') {
      delayNextCatalogRequest = false
      await new Promise(resolve => setTimeout(resolve, 1300))
    }
    if (unauthorizedNextCatalogRequest && resource === 'courses') {
      unauthorizedNextCatalogRequest = false
      response.statusCode = 401
      response.end(JSON.stringify({ success: false, code: 'UNAUTHORIZED', message: 'synthetic catalog session expired' }))
      return
    }
    if (failNextCatalogRequest && resource === 'courses') {
      failNextCatalogRequest = false
      response.statusCode = 503
      const message = longCatalogFailure
        ? '合成课程目录暂时无法读取，请检查当前网络连接、课程筛选条件与学院范围；如果问题持续存在，请稍后重试或联系教学管理支持人员。'.repeat(3)
        : '合成课程目录暂时无法读取'
      longCatalogFailure = false
      response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_CATALOG_UNAVAILABLE', message }))
      return
    }
    const directoryData = {
      departments: [{ id: 301, name: longCatalogTextScenario ? longDepartmentName : '目录合成学院' }],
      classes: { items: [{ id: 501, name: longCatalogTextScenario ? longClassName : '目录合成班级', department_id: 301, entry_year: 2025, student_count: 1 }], total: 1, page: 1, pageSize: 20 },
      courses: { items: [{ id: 601, name: longCatalogTextScenario ? longCourseName : '目录合成课程', department_id: 301, default_credits: '3.00' }], total: 1, page: 1, pageSize: 20 },
      terms: [{ id: 701, name: longCatalogTextScenario ? longTermName : '2025-2026 第一学期', code: '2025FALL', academic_year: '2025-2026', term_order: 1 }],
    }
    const body = directoryData[resource]
    if (body !== undefined) {
      response.end(JSON.stringify({ success: true, data: body }))
      return
    }
  }

  if (path === '/api/v1/students' || path === '/api/v1/admin/students') {
    if ((path === '/api/v1/students' || path === '/api/v1/admin/students') && studentScenario === 'expired') {
      studentScenario = 'populated'
      response.statusCode = 401
      response.end(JSON.stringify({ success: false, code: 'UNAUTHORIZED', message: 'synthetic student-list session expired' }))
      return
    }
    if (path === '/api/v1/students' && studentScenario === 'failure') {
      studentScenario = 'populated'
      response.statusCode = 503
      response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_STUDENTS_UNAVAILABLE', message: '合成学生目录暂时无法读取' }))
      return
    }
    response.end(JSON.stringify({ success: true, data: {
      items: [
        { id: '801', student_no: longCatalogTextScenario ? 'SYN-ADMIN-12345678901234567890' : 'SYN-TEACHER-01', full_name: longCatalogTextScenario ? '合成学生姓名长度边界检查样例'.repeat(3) : '合成授权学生', major: longCatalogTextScenario ? '软件工程与智能数据治理联合培养方向'.repeat(3) : '合成专业', department_id: '301', class_id: '501', class_name: longCatalogTextScenario ? longClassName : '合成授权班级', account_id: null },
        { id: '802', student_no: 'SYN-TEACHER-02', full_name: '合成授权学生乙', class_id: '501', class_name: '合成授权班级', account_id: null },
      ],
      total: 2, page: 1, pageSize: 100,
    } }))
    return
  }

  if (/^\/api\/v1\/students\/\d+\/grade-summary$/.test(path || '') && request.method === 'GET') {
    const studentId = path.split('/')[4]
    const studentNo = studentId === '801' ? 'SYN-TEACHER-01' : 'SYN-TEACHER-02'
    const fullName = studentId === '801' ? '合成授权学生' : '合成授权学生乙'
    response.end(JSON.stringify({ success: true, data: {
      student: { id: studentId, student_no: studentNo, full_name: fullName, class_name: '合成授权班级' },
      summaries: [{ termId: '701', recordCount: 1, arithmeticAverage: 88, weightedAverage: 88, gpa: 3.7, classRank: 1 }],
      records: [{ id: '901', student_no: studentNo, full_name: fullName, course_name: '合成授权课程', term_name: '2025-2026 第一学期', credits_snapshot: '3.00', assessment_type: 'EXAM', score_value: '88.00', grade_point: '3.70' }],
    } }))
    return
  }

  if (path === '/api/v1/me/grades' && request.method === 'GET') {
    if (gradeScenario === 'expired') {
      gradeScenario = 'populated'
      response.statusCode = 401
      response.end(JSON.stringify({ success: false, code: 'UNAUTHORIZED', message: 'synthetic student grade session expired' }))
      return
    }
    response.end(JSON.stringify({ success: true, data: { items: [{
      id: '904', version: 1, student_no: 'SYN-STUDENT-01', full_name: longGradeTextScenario ? '合成本人学生（数据科学与人工智能交叉培养方向二年级重点关注样例学生甲）' : '合成本人学生',
      course_id: '601', course_name: longGradeTextScenario ? '面向复杂数据系统的软件工程设计与大型分布式应用实践课程' : '合成课程', term_id: '701', term_name: longGradeTextScenario ? '2025-2026 学年第二学期（秋季学段补修与跨专业联合培养）' : '2025-2026 第一学期',
      credits_snapshot: '3.00', assessment_type: 'EXAM', score_value: '91.00', grade_point: '4.00',
    }], total: 1, page: 1, pageSize: 20 } }))
    return
  }
  if (path === '/api/v1/me/grade-summary' && request.method === 'GET') {
    response.end(JSON.stringify({ success: true, data: { summaries: [] } }))
    return
  }
  if (path === '/api/v1/grades/import' && request.method === 'POST') {
    await collectRequestBody(request)
    if (gradeImportScenario === 'expired') {
      gradeImportScenario = 'success'
      response.statusCode = 401
      response.end(JSON.stringify({ success: false, code: 'UNAUTHORIZED', message: 'synthetic grade import session expired' }))
      return
    }
    if (gradeImportScenario === 'invalid') {
      gradeImportScenario = 'success'
      response.statusCode = 400
      response.end(JSON.stringify({ success: false, code: 'GRADE_IMPORT_INVALID_ROW', message: '第2行：成绩文件数据无效' }))
      return
    }
    const created = {
      id: String(950 + syntheticGradeRows.length), version: 1,
      student_no: 'SYN-TEACHER-02', full_name: '合成授权学生乙', class_id: '501', class_name: '合成授权班级',
      course_id: '601', course_name: '合成授权课程', term_id: '702', term_name: '2025-2026 第二学期',
      credits_snapshot: '3.00', assessment_type: 'EXAM', score_value: '88.25', grade_point: '4.00',
    }
    syntheticGradeRows.push(created)
    response.end(JSON.stringify({ success: true, data: { total: 1, created: 1, skipped: 0, failed: 0, rows: [created] } }))
    return
  }
  if (path === '/api/v1/grades' && request.method === 'GET') {
    const currentGradeScenario = gradeScenario
    if (currentGradeScenario === 'delay') await new Promise(resolve => setTimeout(resolve, 1300))
    if (currentGradeScenario === 'expired') {
      gradeScenario = 'populated'
      response.statusCode = 401
      response.end(JSON.stringify({ success: false, code: 'UNAUTHORIZED', message: 'synthetic grade-session expired' }))
      return
    }
    if (currentGradeScenario === 'failure') {
      gradeScenario = 'populated'
      response.statusCode = 503
      response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_GRADES_UNAVAILABLE', message: '合成授权成绩暂时无法读取' }))
      return
    }
    const rows = currentGradeScenario === 'empty' ? [] : [{
      id: '901', version: 1, student_no: 'SYN-TEACHER-01', full_name: longGradeTextScenario ? '合成授权学生（智能科学与技术专业数据治理方向二年级重点关注样例）' : '合成授权学生',
      class_id: '501', class_name: longGradeTextScenario ? '计算机科学与技术学院软件工程专业二年级联合培养重点关注实验班' : '合成授权班级', course_id: '601', course_name: longGradeTextScenario ? '面向复杂数据系统的软件工程设计与大型分布式应用实践课程' : '合成授权课程',
      term_id: '701', term_name: longGradeTextScenario ? '2025-2026 学年第二学期（秋季学段补修与跨专业联合培养）' : '2025-2026 第一学期', credits_snapshot: '3.00',
      assessment_type: 'EXAM', score_value: '88.00', grade_point: '3.70',
    }, ...syntheticGradeRows]
    response.end(JSON.stringify({ success: true, data: { items: rows, total: rows.length, page: 1, pageSize: 20 } }))
    return
  }

  if (path === '/api/v1/grades' && request.method === 'POST') {
    const chunks = []
    for await (const chunk of request) chunks.push(chunk)
    const payload = JSON.parse(Buffer.concat(chunks).toString())
    const missing = ['studentId', 'courseId', 'termId', 'score', 'credits'].filter(key => payload[key] === null || payload[key] === undefined || payload[key] === '')
    if (missing.length) {
      response.statusCode = 400
      response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_GRADE_REQUIRED', message: '请完整填写学生、课程、学期、成绩和学分' }))
      return
    }
    if (gradeWriteScenario === 'expired') {
      gradeWriteScenario = 'conflict'
      response.statusCode = 401
      response.end(JSON.stringify({ success: false, code: 'UNAUTHORIZED', message: 'synthetic grade write session expired' }))
      return
    }
    if (gradeWriteScenario !== 'success') {
      response.statusCode = 409
      response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_GRADE_CONFLICT', message: '合成成绩冲突，未保存' }))
      return
    }
    const created = {
      id: String(902 + syntheticGradeRows.length), version: 1,
      student_no: 'SYN-TEACHER-01', full_name: '合成授权学生', class_id: '501', class_name: '合成授权班级',
      course_id: String(payload.courseId), course_name: '合成授权课程',
      term_id: String(payload.termId), term_name: String(payload.termId) === '702' ? '2025-2026 第二学期' : '2025-2026 第一学期',
      credits_snapshot: Number(payload.credits).toFixed(2), assessment_type: payload.assessmentType,
      score_value: Number(payload.score).toFixed(2), grade_point: '4.00',
    }
    syntheticGradeRows.push(created)
    response.end(JSON.stringify({ success: true, data: created }))
    return
  }

  if (path === '/api/v1/grades/batch' && request.method === 'POST') {
    const payload = JSON.parse(await collectRequestBody(request))
    const missingRows = Array.isArray(payload) ? payload.filter(row => ['studentId', 'courseId', 'termId', 'score', 'credits'].some(key => row[key] === null || row[key] === undefined || row[key] === '')) : []
    if (!Array.isArray(payload) || payload.length === 0 || missingRows.length > 0) {
      response.statusCode = 400
      response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_GRADE_BATCH_INVALID', message: '合成批次需要至少一条完整成绩' }))
      return
    }
    const created = payload.map((row, index) => {
      const studentNo = String(row.studentId) === '802' ? 'SYN-TEACHER-02' : 'SYN-TEACHER-01'
      const fullName = String(row.studentId) === '802' ? '合成授权学生乙' : '合成授权学生'
      const record = {
        id: String(1000 + syntheticGradeRows.length + index), version: 1,
        student_no: studentNo, full_name: fullName, class_id: '501', class_name: '合成授权班级',
        course_id: String(row.courseId), course_name: '合成授权课程',
        term_id: String(row.termId), term_name: String(row.termId) === '702' ? '2025-2026 第二学期' : '2025-2026 第一学期',
        credits_snapshot: Number(row.credits).toFixed(2), assessment_type: row.assessmentType,
        score_value: Number(row.score).toFixed(2), grade_point: '4.00',
      }
      return record
    })
    syntheticGradeRows.push(...created)
    response.end(JSON.stringify({ success: true, data: { total: created.length, created: created.length, skipped: 0, failed: 0, rows: created } }))
    return
  }

  if (path === '/api/v1/ai/assistant/summary') {
    const currentScenario = scenario
    if (currentScenario === 'delay') await new Promise(resolve => setTimeout(resolve, 1300))
    if (currentScenario === 'unauthorized') {
      scenario = 'populated'
      response.statusCode = 401
      response.end(JSON.stringify({ success: false, code: 'UNAUTHORIZED', message: 'synthetic session expired' }))
      return
    }
    if (currentScenario === 'failure') {
      scenario = 'populated'
      response.statusCode = 503
      response.end(JSON.stringify({ success: false, code: 'SYNTHETIC_OVERVIEW_UNAVAILABLE', message: '合成概览服务暂时不可用' }))
      return
    }

    const empty = currentScenario === 'empty'
    const metrics = empty ? {
      studentCount: 0, recordCount: 0, totalScore: 0, arithmeticAverage: null,
      weightedAverage: null, gpa: null, passRate: null,
      scoreDistribution: [], courses: [], terms: [],
    } : {
      studentCount: role === 'STUDENT' ? 1 : 3,
      recordCount: role === 'STUDENT' ? 2 : 6,
      totalScore: role === 'STUDENT' ? 170 : 498,
      arithmeticAverage: role === 'STUDENT' ? 85 : 83,
      weightedAverage: role === 'STUDENT' ? 86 : 82.5,
      gpa: role === 'STUDENT' ? 3.5 : 3.2,
      passRate: 100,
      scoreDistribution: [{ range: '80-89.99', count: role === 'STUDENT' ? 2 : 4 }],
      courses: [{ courseId: '601', courseName: '合成授权课程', recordCount: role === 'STUDENT' ? 2 : 6, averageScore: 85, passRate: 100, studentCount: role === 'STUDENT' ? 1 : 3 }],
      terms: [
        { termId: '701', termName: '2025-2026 第一学期', averageScore: 80, gpa: 3.0, passRate: 100, recordCount: role === 'STUDENT' ? 1 : 3, studentCount: role === 'STUDENT' ? 1 : 2 },
        { termId: '702', termName: '2025-2026 第二学期', averageScore: 90, gpa: 3.8, passRate: 100, recordCount: role === 'STUDENT' ? 1 : 3, studentCount: role === 'STUDENT' ? 1 : 2 },
      ],
    }
    response.end(JSON.stringify({ success: true, data: {
      snapshotId: `qa22-${role.toLowerCase()}-trend`,
      generatedAt: '2026-12-11T00:00:00Z',
      expiresAt: '2026-12-11T00:02:00Z',
      scopeLabel: empty ? `${scopeNames[role]} · 无成绩` : scopeNames[role],
      metrics,
    } }))
    return
  }

  if (path === '/api/v1/ai/assistant/summary/explanation' && request.method === 'POST') {
    response.end(JSON.stringify({ success: true, data: { text: '合成摘要：当前角色授权范围内的学期数据已汇总，详情以页面表格为准。' } }))
    return
  }

  response.statusCode = 404
  response.end(JSON.stringify({ success: false, code: 'NOT_FOUND', message: `unhandled synthetic path: ${path}` }))
})

server.listen(8189, '127.0.0.1')
