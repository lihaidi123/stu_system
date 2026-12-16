import http from 'node:http'

let requestCount = 0
let summaryExplanationRequests = 0

const server = http.createServer(async (request, response) => {
  if (request.method === 'GET' && request.url === '/qa/state') {
    const state = JSON.stringify({ requestCount, summaryExplanationRequests })
    response.writeHead(200, { 'content-type': 'application/json', 'content-length': Buffer.byteLength(state) })
    response.end(state)
    return
  }
  if (request.method !== 'POST' || request.url !== '/v1/chat/completions') {
    response.writeHead(404).end()
    return
  }

  let raw = ''
  for await (const chunk of request) raw += chunk

  let body
  try {
    body = JSON.parse(raw)
  } catch {
    response.writeHead(400).end()
    return
  }

  requestCount += 1
  const messages = Array.isArray(body.messages) ? body.messages : []
  const toolNames = (body.tools || []).map(tool => tool.function?.name || tool.name || 'unknown')
  const intentText = messages.filter(message => message.role === 'user').map(message => message.content || '').join('\n')
  const summaryExplanation = messages.some(message => message.role === 'system'
    && String(message.content || '').includes('成绩概览解读助手'))
  if (summaryExplanation) summaryExplanationRequests += 1
  const toolResultAlreadyReturned = messages.some(message => message.role === 'tool' || message.tool_call_id)
  const accountUpdate = intentText.includes('Synthetic Teacher')
    ? (body.tools || []).find(tool => (tool.function?.name || tool.name) === 'prepare_account_update')
    : undefined
  const accountDelete = intentText.includes('删除账户')
    ? (body.tools || []).find(tool => (tool.function?.name || tool.name) === 'prepare_account_delete')
    : undefined
  const accountCreate = intentText.includes('新建员工账户')
    ? (body.tools || []).find(tool => (tool.function?.name || tool.name) === 'prepare_account_create')
    : undefined
  const courseScopeReplace = intentText.includes('课程授权')
    ? (body.tools || []).find(tool => (tool.function?.name || tool.name) === 'prepare_course_scope_replace')
    : undefined
  const classScopeReplace = intentText.includes('班级授权')
    ? (body.tools || []).find(tool => (tool.function?.name || tool.name) === 'prepare_class_scope_replace')
    : undefined
  const counselorClassScope = classScopeReplace && intentText.includes('辅导员')
  const studentDelete = (intentText.includes('删除学生档案') || intentText.includes('Bound Synthetic Student'))
    ? (body.tools || []).find(tool => (tool.function?.name || tool.name) === 'prepare_student_delete')
    : undefined
  const studentCreateTool = (body.tools || []).find(tool => (tool.function?.name || tool.name) === 'prepare_student_create')
  console.log(JSON.stringify({ requestCount, toolNames, messageRoles: messages.map(message => message.role),
    intentKind: accountDelete ? 'account-delete' : accountCreate ? 'account-create' : studentDelete ? 'student-delete' : courseScopeReplace ? 'course-scope-replace' : classScopeReplace ? (counselorClassScope ? 'counselor-class-scope-replace' : 'class-scope-replace')
      : accountUpdate ? 'account-update' : 'student-create',
    toolResultAlreadyReturned }))
  const selectedTool = accountDelete || accountCreate || studentDelete || courseScopeReplace || classScopeReplace || accountUpdate || studentCreateTool
  let courseScopeToolReply = messages.filter(message => message.role === 'tool').at(-1)?.content || '无法准备该变更。'
  if ((intentText.includes('未知课程') || intentText.includes('删除学生档案') || intentText.includes('Bound Synthetic Student')) && toolResultAlreadyReturned) {
    try { courseScopeToolReply = JSON.parse(courseScopeToolReply) } catch { /* Tool result may already be plain text. */ }
  }
  const toolArguments = accountDelete
    ? { accountName: 'Synthetic Teacher', role: 'TEACHER' }
    : accountCreate
    ? { realName: 'Synthetic Counselor', role: 'COUNSELOR', status: 'ACTIVE' }
    : studentDelete
    ? (intentText.includes('绑定学生')
        ? { studentName: 'Bound Synthetic Student', className: 'Protected Class' }
        : { studentName: 'Protected Synthetic Student', className: 'Protected Class' })
    : courseScopeReplace
    ? { accountName: 'Synthetic Teacher', courseNames: intentText.includes('未知课程') ? ['Unknown Synthetic Course'] : intentText.includes('清空') ? [] : ['Synthetic Course B'] }
    : classScopeReplace
    ? { accountName: counselorClassScope ? 'Synthetic Counselor' : 'Synthetic Teacher',
        role: counselorClassScope ? 'COUNSELOR' : 'TEACHER',
        classNames: intentText.includes('清空') ? [] : ['Synthetic Class B'] }
    : accountUpdate
    ? { accountName: 'Synthetic Teacher', role: 'TEACHER', realName: 'Synthetic Teacher Updated' }
    : {
        fullName: 'Synthetic Browser Student',
        gender: 'OTHER',
        departmentName: '合成验收学院',
        className: '合成验收班级',
        major: 'Synthetic',
      }
  const message = summaryExplanation
    ? { role: 'assistant', content: '• 当前范围内的概览已按可见成绩汇总。' }
    : selectedTool && !toolResultAlreadyReturned
    ? {
        role: 'assistant',
        content: null,
        tool_calls: [{
          id: accountDelete ? 'call_stage2_account_delete' : accountCreate ? 'call_stage2_account_create' : studentDelete ? 'call_stage2_student_delete' : courseScopeReplace ? 'call_stage2_course_scope' : classScopeReplace ? 'call_stage2_class_scope'
            : accountUpdate ? 'call_stage2_account_update' : 'call_stage2_student_create',
          type: 'function',
          function: {
            name: accountDelete ? 'prepare_account_delete' : accountCreate ? 'prepare_account_create' : studentDelete ? 'prepare_student_delete' : courseScopeReplace ? 'prepare_course_scope_replace' : classScopeReplace ? 'prepare_class_scope_replace'
              : accountUpdate ? 'prepare_account_update' : 'prepare_student_create',
            arguments: JSON.stringify(toolArguments),
          },
        }],
      }
    : { role: 'assistant', content: (intentText.includes('未知课程') || intentText.includes('删除学生档案') || intentText.includes('Bound Synthetic Student')) && toolResultAlreadyReturned
        ? courseScopeToolReply
        : '本地 provider stub 已按白名单准备草稿，请在应用中检查并确认。' }

  const payload = {
    id: `synthetic-${requestCount}`,
    object: 'chat.completion',
    created: Math.floor(Date.now() / 1000),
    model: body.model || 'synthetic-model',
    choices: [{ index: 0, message, finish_reason: message.tool_calls ? 'tool_calls' : 'stop' }],
  }
  const serialized = JSON.stringify(payload)
  if (summaryExplanation) {
    const delay = Math.max(0, Math.min(10000, Number(process.env.STAGE2_SUMMARY_DELAY_MS || 0)))
    if (delay) await new Promise(resolve => setTimeout(resolve, delay))
  }
  response.writeHead(200, {
    'content-type': 'application/json',
    'content-length': Buffer.byteLength(serialized),
  })
  response.end(serialized)
})

server.listen(Number(process.env.STAGE2_PROVIDER_PORT || 18099), '127.0.0.1')
