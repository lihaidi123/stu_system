import { createHmac, randomUUID } from 'node:crypto'

const task = await taskSpace('FULL-MATRIX stage2 account delete UI 2026-12-13')
const page = await task.newPage()
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
const secret = 'synthetic-stage2-local-ui-secret-key-20261213'
const base64url = value => Buffer.from(JSON.stringify(value)).toString('base64url')
const now = Math.floor(Date.now() / 1000)
const signingInput = `${base64url({ alg: 'HS256', typ: 'JWT' })}.${base64url({ sub: '1', username: 'synthetic-admin', role: 'ADMIN', version: 0, jti: randomUUID(), iat: now, exp: now + 3600 })}`
const token = `${signingInput}.${createHmac('sha256', secret).update(signingInput).digest('base64url')}`
await page.goto('http://127.0.0.1:5210/')
await page.evaluate(tokenValue => {
  localStorage.setItem('token', tokenValue)
  localStorage.setItem('user', JSON.stringify({ id: 1, username: 'synthetic-admin', realName: 'Synthetic Admin', role: 'ADMIN' }))
  localStorage.setItem('ai-summary-enabled:1', 'false')
}, token)
await page.reload({ waitUntil: 'domcontentloaded' })
await page.waitForTimeout(1000)
console.log({ taskSpaceId: task.spaceId, page: page.label, snapshot: await page.snapshot({ scope: 'full_page' }) })
