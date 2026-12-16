import { createHmac, randomUUID } from 'node:crypto'

const task = await taskSpace('FULL-MATRIX stage2 account create UI 2026-12-13')
const page = await task.newPage()
const secret = 'synthetic-stage2-local-ui-secret-key-20261213'
const base64url = value => Buffer.from(JSON.stringify(value)).toString('base64url')
const now = Math.floor(Date.now() / 1000)
const signingInput = `${base64url({ alg: 'HS256', typ: 'JWT' })}.${base64url({ sub: '1', username: 'synthetic-admin', role: 'ADMIN', version: 0, jti: randomUUID(), iat: now, exp: now + 3600 })}`
const token = `${signingInput}.${createHmac('sha256', secret).update(signingInput).digest('base64url')}`
await page.goto('http://127.0.0.1:5211/')
await page.evaluate(tokenValue => {
  localStorage.setItem('token', tokenValue)
  localStorage.setItem('user', JSON.stringify({ id: 1, username: 'synthetic-admin', realName: 'Synthetic Admin', role: 'ADMIN' }))
  localStorage.setItem('ai-summary-enabled:1', 'false')
}, token)
await page.reload({ waitUntil: 'domcontentloaded' })
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await page.waitForTimeout(500)
await page.click('nav button:nth-child(6)')
await page.waitForTimeout(300)
await page.fill('textarea[aria-label="消息内容"]', '新建员工账户 Synthetic Counselor')
await page.click('button[aria-label="发送"]')
await page.waitForFunction(() => document.querySelector('.assistant-write-draft-card'), undefined, { timeout: 15000 })
console.log({ taskSpaceId: task.spaceId, snapshot: await page.snapshot({ scope: 'full_page' }) })
