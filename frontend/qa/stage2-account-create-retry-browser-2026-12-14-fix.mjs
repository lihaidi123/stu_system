import { createHmac, randomUUID } from 'node:crypto'

const task = await taskSpace('FULL-MATRIX stage2 ACCOUNT_CREATE retry UI fix 2026-12-14')
const page = await task.newPage()
const secret = 'synthetic-stage2-local-ui-secret-key-20261214'
const b64 = value => Buffer.from(JSON.stringify(value)).toString('base64url')
const now = Math.floor(Date.now() / 1000)
const unsigned = `${b64({ alg: 'HS256', typ: 'JWT' })}.${b64({ sub: '1', username: 'synthetic-admin', role: 'ADMIN', version: 0, jti: randomUUID(), iat: now, exp: now + 3600 })}`
const token = `${unsigned}.${createHmac('sha256', secret).update(unsigned).digest('base64url')}`
await fetch('http://127.0.0.1:8190/__qa/reset')

await page.goto('http://127.0.0.1:5230/')
await page.evaluate(value => {
  localStorage.setItem('token', value)
  localStorage.setItem('user', JSON.stringify({ id: 1, username: 'synthetic-admin', realName: 'Synthetic Admin', role: 'ADMIN' }))
}, token)
await page.reload({ waitUntil: 'domcontentloaded' })
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 1100, deviceScaleFactor: 1, mobile: false })
await page.waitForTimeout(300)
await page.click('nav button:nth-child(6)')
await page.waitForFunction(() => [...document.querySelectorAll('.assistant-write-draft-card h3')].some(h => h.innerText.includes('新增员工账户')), undefined, { timeout: 10000 })
const found = await page.evaluate(() => {
  const card = [...document.querySelectorAll('.assistant-write-draft-card')].find(item => item.querySelector('h3')?.innerText.includes('新增员工账户'))
  if (card) card.id = 'qa-account-create-draft'
  return Boolean(card)
})
if (!found) throw new Error('Synthetic ACCOUNT_CREATE draft missing')
await page.fill('#qa-account-create-draft input[aria-label="工号"]', 'SYN-RETRY-001')
await page.fill('#qa-account-create-draft input[aria-label="登录用户名"]', 'synthetic-retry-teacher')
await page.click('#qa-account-create-draft button')
await page.waitForFunction(() => !document.querySelector('#qa-account-create-draft input[aria-label="工号"]'), undefined, { timeout: 8000 })
await page.click('#qa-account-create-draft button')
await page.waitForFunction(() => document.querySelector('.assistant-write-confirm-dialog'), undefined, { timeout: 5000 })
await page.fill('input[aria-label="当前账户密码"]', 'SyntheticCurrent!234')
await page.fill('input[aria-label="新账户临时密码"]', 'SyntheticTemp!234')
await page.click('.assistant-write-confirm-dialog button.el-button--primary')
await page.waitForFunction(() => document.querySelector('.assistant-write-confirm-dialog [role="alert"]')?.innerText.includes('执行结果暂时无法确认'), undefined, { timeout: 8000 })
await page.waitForTimeout(300)
const uncertain = await page.evaluate(() => {
  const dialog = document.querySelector('.assistant-write-confirm-dialog')
  return {
    open: Boolean(dialog),
    reminder: dialog?.innerText.includes('请重新输入临时密码') || false,
    passwordsCleared: [...(dialog?.querySelectorAll('input[type="password"]') || [])].every(input => !input.value),
    retryDisabled: dialog?.querySelector('button.el-button--primary')?.disabled,
  }
})
if (!uncertain.open || !uncertain.reminder || !uncertain.passwordsCleared || !uncertain.retryDisabled) throw new Error(`Unexpected uncertain state: ${JSON.stringify(uncertain)}`)
const uncertainShot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-create-uncertain-retry-2026-12-14.png' })

await page.fill('input[aria-label="新账户临时密码"]', 'SyntheticTemp!234')
await page.click('.assistant-write-confirm-dialog button.el-button--primary')
await page.waitForFunction(() => document.querySelector('#qa-account-create-draft .assistant-write-result')?.innerText.includes('已执行'), undefined, { timeout: 8000 })
await page.waitForFunction(() => {
  const dialog = document.querySelector('.assistant-write-confirm-dialog')
  const rect = dialog?.getBoundingClientRect()
  return !dialog || !rect || rect.width === 0 || rect.height === 0
}, undefined, { timeout: 5000 })
const serverStatus = await (await fetch('http://127.0.0.1:8190/__qa/status')).json()
const successState = await page.evaluate(() => {
  const card = document.querySelector('#qa-account-create-draft')
  const messages = document.querySelector('.assistant-messages')
  if (messages) messages.scrollTop = messages.scrollHeight
  return {
    done: card?.innerText.includes('已执行') || false,
    supplementFormHidden: !card?.querySelector('.assistant-draft-inputs'),
    passwordsCleared: [...document.querySelectorAll('input[type="password"]')].every(input => !input.value),
    cardText: card?.innerText || '',
    viewport: { width: innerWidth, height: innerHeight },
  }
})
if (serverStatus.attempts !== 2 || !serverStatus.retryIdentityMatches || !successState.done || !successState.supplementFormHidden || !successState.passwordsCleared) {
  throw new Error(`Retry terminal state mismatch: ${JSON.stringify({ serverStatus, successState })}`)
}
await page.waitForTimeout(300)
const successShot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-create-uncertain-retry-executed-2026-12-14.png' })
console.log({ taskSpaceId: task.spaceId, uncertain, serverStatus, successState, screenshots: [uncertainShot, successShot] })
