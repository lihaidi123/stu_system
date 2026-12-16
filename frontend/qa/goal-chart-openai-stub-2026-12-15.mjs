import http from 'node:http'

const state = { calls: 0, selection: 0, title: 0, answer: 0 }

function completion(content, model) {
  return {
    id: `goal-chart-${state.calls}`,
    object: 'chat.completion',
    created: Math.floor(Date.now() / 1000),
    model: model || 'goal-chart-synthetic-model',
    choices: [{ index: 0, message: { role: 'assistant', content }, finish_reason: 'stop' }],
    usage: { prompt_tokens: 1, completion_tokens: 1, total_tokens: 2 },
  }
}

const server = http.createServer(async (request, response) => {
  if (request.method === 'GET' && request.url === '/qa/stats') {
    response.writeHead(200, { 'content-type': 'application/json', 'cache-control': 'no-store' })
    response.end(JSON.stringify(state))
    return
  }
  if (request.method === 'POST' && request.url === '/qa/reset') {
    state.calls = 0
    state.selection = 0
    state.title = 0
    state.answer = 0
    response.writeHead(200, { 'content-type': 'application/json', 'cache-control': 'no-store' })
    response.end(JSON.stringify({ reset: true }))
    return
  }
  if (request.method !== 'POST' || request.url !== '/v1/chat/completions') {
    response.writeHead(404).end()
    return
  }

  let raw = ''
  for await (const chunk of request) raw += chunk
  let body
  try { body = JSON.parse(raw) } catch {
    response.writeHead(400).end()
    return
  }

  state.calls += 1
  const systemText = (body.messages || []).filter(item => item.role === 'system')
    .map(item => String(item.content || '')).join('\n')
  let kind
  let content
  if (systemText.includes('为用户的图表请求选择一个允许的 ChartIntent')) {
    kind = 'selection'
    state.selection += 1
    content = JSON.stringify({ generate: true, chartType: 'DISTRIBUTION', metric: 'SCORE_DISTRIBUTION', groupBy: 'TERM', reason: null })
  } else if (systemText.includes('为这段学习助手对话生成一个简短中文标题')) {
    kind = 'title'
    state.title += 1
    content = '成绩分布图'
  } else {
    kind = 'answer'
    state.answer += 1
    content = '已根据当前授权范围生成成绩分布图，请查看下方图表。'
  }

  response.writeHead(200, { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' })
  response.end(JSON.stringify(completion(content, body.model)))
  process.stdout.write(`${JSON.stringify({ call: state.calls, kind })}\n`)
})

server.listen(18199, '127.0.0.1')
process.on('SIGTERM', () => server.close(() => process.exit(0)))
