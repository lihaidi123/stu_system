import crypto from 'node:crypto'

const task = await taskSpace("四角色真实应用 AI 图表链路")
const page = task.page("p1")
const secret = 'goal-chart-live-synthetic-secret-20261215-at-least-32-bytes'
const roles = [
  { role: 'ADMIN', id: 1, menu: 6, scope: '管理员可见范围', counts: [[1,0],[1,0],[1,2],[1,2],[1,1]] },
  { role: 'TEACHER', id: 2, menu: 4, scope: '授权班级与课程交集', counts: [[0,0],[1,0],[0,1],[1,1],[0,0]] },
  { role: 'COUNSELOR', id: 3, menu: 4, scope: '负责班级', counts: [[0,0],[1,0],[1,1],[1,2],[1,1]] },
  { role: 'STUDENT', id: 4, menu: 3, scope: '本人', counts: [[0,0],[0,0],[0,0],[1,1],[1,1]] },
]

await fetch('http://127.0.0.1:18199/qa/reset', { method: 'POST' })

function tokenFor({ id, role }) {
  const now = Math.floor(Date.now() / 1000)
  const header = Buffer.from(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).toString('base64url')
  const claims = { sub: String(id), username: `goal-${role.toLowerCase()}`, role, version: 0,
    studentId: role === 'STUDENT' ? 41 : null, jti: crypto.randomUUID(), iat: now, exp: now + 3600 }
  const payload = Buffer.from(JSON.stringify(claims)).toString('base64url')
  const unsigned = `${header}.${payload}`
  const signature = crypto.createHmac('sha256', secret).update(unsigned).digest('base64url')
  return `${unsigned}.${signature}`
}

for (const actor of roles) {
  const token = tokenFor(actor)
  const identity = { id: String(actor.id), username: `goal-${actor.role.toLowerCase()}`,
    realName: `Synthetic ${actor.role}`, role: actor.role, mustChangePassword: false,
    studentId: actor.role === 'STUDENT' ? '41' : null }
  await page.goto('http://127.0.0.1:5213/')
  await page.evaluate(({ token: signed, user }) => {
    localStorage.setItem('token', signed)
    localStorage.setItem('user', JSON.stringify(user))
    localStorage.setItem(`ai-summary-enabled:${user.id}`, 'false')
  }, { token, user: identity })
  await page.reload({ waitUntil: 'domcontentloaded' })
  await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
  await page.waitForSelector('.new-shell .new-nav-item', { timeout: 10000 })
  const profile = await page.evaluate(() => ({
    role: JSON.parse(localStorage.getItem('user') || '{}').role,
    shell: Boolean(document.querySelector('.new-shell')),
  }))
  if (profile.role !== actor.role || !profile.shell) throw new Error(`workspace failed for ${actor.role}: ${JSON.stringify(profile)}`)

  await page.click(`button.new-nav-item:nth-child(${actor.menu})`)
  await page.click('.assistant-thread-tools button[aria-label="新建会话"]')
  await page.waitForSelector('.assistant-composer-tools .el-switch__core', { timeout: 10000 })
  await page.click('.assistant-composer-tools .el-switch__core')
  const switchState = await page.evaluate(() => document.querySelector('.assistant-composer-tools input[role="switch"]')?.checked)
  if (switchState !== true) throw new Error(`chart mode did not enable for ${actor.role}: ${switchState}`)
  await page.fill('[aria-label="消息内容"]', '请生成当前授权范围的成绩分布图。')
  await page.click('button[aria-label="发送"]')
  await page.waitForSelector('.assistant-chart-card .assistant-chart-canvas[role="img"]', { timeout: 30000 })
  await page.waitForSelector('.assistant-chart-card table tbody tr', { timeout: 10000 })

  const result = await page.evaluate(() => ({
    role: JSON.parse(localStorage.getItem('user') || '{}').role,
    title: document.querySelector('.assistant-chart-heading h3')?.innerText || '',
    scope: document.querySelector('.assistant-chart-heading')?.innerText || '',
    canvas: Boolean(document.querySelector('.assistant-chart-canvas[role="img"]')),
    rows: document.querySelectorAll('.assistant-chart-card table tbody tr').length,
    distributionCounts: [...document.querySelectorAll('.assistant-chart-card table tbody tr')].map(row =>
      [...row.querySelectorAll('td')].slice(0, 2).map(cell => Number(cell.innerText.trim()))),
    completed: [...document.querySelectorAll('.assistant-message')].some(item => item.innerText.includes('已根据当前授权范围生成成绩分布图')),
    width: document.documentElement.scrollWidth,
    viewport: innerWidth,
  }))
  if (result.role !== actor.role || !result.canvas || result.rows !== 5 || !result.completed
      || !result.scope.includes(actor.scope) || result.width !== result.viewport
      || JSON.stringify(result.distributionCounts) !== JSON.stringify(actor.counts))
    throw new Error(`rendered AI chart invalid for ${actor.role}: ${JSON.stringify(result)}`)
  await page.screenshot({ path: `D:/ProjectsX/stu_system/docs/evidence/ai-chat/goal-realapp-${actor.role.toLowerCase()}-chart-2026-12-15.png` })
  console.log({ result })
}

const provider = await (await fetch('http://127.0.0.1:18199/qa/stats')).json()
if (provider.selection !== 4 || provider.answer !== 4 || provider.title < 1) throw new Error(`provider call counts invalid: ${JSON.stringify(provider)}`)
console.log({ taskSpaceId: task.spaceId, provider })
