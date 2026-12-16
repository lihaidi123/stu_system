import { createHmac, randomUUID } from 'node:crypto'

const task = await taskSpace('FULL-MATRIX stage2 live ACCOUNT_CREATE TCP response loss 2026-12-14')
const page = await task.newPage()
const secret = 'synthetic-stage2-live-ui-secret-key-20261214'
const b64 = value => Buffer.from(JSON.stringify(value)).toString('base64url')
const now = Math.floor(Date.now() / 1000)
const unsigned = `${b64({ alg: 'HS256', typ: 'JWT' })}.${b64({
  sub: '1', username: 'synthetic-admin', role: 'ADMIN', version: 0, studentId: null,
  jti: randomUUID(), iat: now, exp: now + 3600,
})}`
const token = `${unsigned}.${createHmac('sha256', secret).update(unsigned).digest('base64url')}`

await page.goto('http://127.0.0.1:8192/')
await page.evaluate(value => {
  localStorage.setItem('token', value)
  localStorage.setItem('user', JSON.stringify({ id: 1, username: 'synthetic-admin', realName: 'Synthetic Admin', role: 'ADMIN' }))
}, token)
await page.reload({ waitUntil: 'domcontentloaded' })
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 1100, deviceScaleFactor: 1, mobile: false })
await page.waitForTimeout(250)
console.log({ taskSpaceId: task.spaceId, snapshot: await page.snapshot({ scope: 'full_page' }) })
