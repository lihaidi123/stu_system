import { createHmac, randomUUID } from 'node:crypto'

const credentials = globalThis.SCOPE_DEMO_CREDENTIALS || process.env
const secret = credentials.SCOPE_DEMO_JWT_SECRET
const adminId = credentials.SCOPE_DEMO_ADMIN_ID
if (!secret || !adminId) throw new Error('Missing isolated visual-review credentials.')

const user = {
  id: adminId,
  username: credentials.SCOPE_DEMO_ADMIN_USER,
  realName: 'Scope Demo Admin',
  role: 'ADMIN',
  authVersion: 0,
  studentId: null,
}
const now = Math.floor(Date.now() / 1000)
const encode = value => Buffer.from(JSON.stringify(value)).toString('base64url')
const unsigned = `${encode({ alg: 'HS256' })}.${encode({
  sub: String(adminId),
  username: user.username,
  role: user.role,
  version: 0,
  studentId: null,
  jti: randomUUID(),
  iat: now,
  exp: now + 3600,
})}`
const token = `${unsigned}.${createHmac('sha256', secret).update(unsigned).digest('base64url')}`

const task = await taskSpace('stage5 account scope dialog review')
const page = task.page('p1')
async function openScopeFor(name) {
  const lines = String(await page.snapshot({ scope: 'full_page' })).split('\n')
  const nameLine = lines.findIndex(line => line.includes(`text "${name}"`))
  if (nameLine < 0) throw new Error(`Account row not found: ${name}`)
  const nextRow = lines.findIndex((line, index) => index > nameLine && line.trim() === 'table_row')
  const buttonLine = lines.slice(nameLine, nextRow < 0 ? undefined : nextRow).find(line => line.includes('button [ref='))
  const ref = buttonLine?.match(/\[ref=(\d+)\]/)?.[1]
  if (!ref) throw new Error(`Scope control not found for: ${name}`)
  await page.click(`@${ref}`, { label: `Open ${name} scope editor` })
}
await page.goto('http://127.0.0.1:5176/')
await page.evaluate(() => window.resizeTo(1440, 900))
await page.evaluate(({ tokenValue, userValue }) => {
  localStorage.setItem('token', tokenValue)
  localStorage.setItem('user', JSON.stringify(userValue))
}, { tokenValue: token, userValue: user })
await page.reload()
await page.waitForSelector('nav.new-nav button.new-nav-item:nth-child(2)', { state: 'visible', timeout: 15000 })
await page.click('nav.new-nav button.new-nav-item:nth-child(2)', { label: 'Open account directory' })
await page.waitForSelector('.el-table__body-wrapper tr', { state: 'visible', timeout: 15000 })
await openScopeFor('Scope Demo Teacher')
await page.waitForSelector('.scope-section .el-checkbox', { state: 'visible', timeout: 10000 })
await new Promise(resolve => setTimeout(resolve, 450))
console.log('DIALOG_OPEN', await page.evaluate(() => ({ width: innerWidth, height: innerHeight, title: document.querySelector('.scope-dialog .el-dialog__title')?.textContent })))
await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage5/account-scope/account-grant-dialog-1620x949.png' })

const teacherCourseChecked = await page.evaluate(() => document.querySelector('.scope-section:first-of-type .el-checkbox')?.classList.contains('is-checked'))
if (!teacherCourseChecked) await page.click('.scope-section:first-of-type .el-checkbox', { label: 'Select a teacher course' })
await page.click('.scope-section:first-of-type button', { label: 'Save teacher course scope' })
await page.waitForSelector('.scope-section:nth-of-type(2) .el-checkbox', { state: 'visible', timeout: 10000 })
const teacherClassChecked = await page.evaluate(() => document.querySelector('.scope-section:nth-of-type(2) .el-checkbox')?.classList.contains('is-checked'))
if (!teacherClassChecked) await page.click('.scope-section:nth-of-type(2) .el-checkbox', { label: 'Select a teacher class' })
await page.click('.scope-section:nth-of-type(2) button', { label: 'Save teacher class scope' })
const checkedBeforeReopen = await page.evaluate(() => document.querySelectorAll('.scope-check-list .el-checkbox.is-checked').length)
await page.click('.scope-dialog .el-dialog__headerbtn', { label: 'Close scope editor' })
await page.waitForSelector('.scope-dialog', { state: 'hidden', timeout: 5000 })
await openScopeFor('Scope Demo Teacher')
await page.waitForSelector('.scope-check-list .el-checkbox.is-checked', { state: 'visible', timeout: 10000 })
await new Promise(resolve => setTimeout(resolve, 450))
const checkedAfterReopen = await page.evaluate(() => document.querySelectorAll('.scope-check-list .el-checkbox.is-checked').length)
console.log(JSON.stringify({ checkedBeforeReopen, checkedAfterReopen }))
await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage5/account-scope/account-grant-saved-1620x949.png' })

await page.click('.scope-dialog .el-dialog__headerbtn', { label: 'Close teacher scope editor' })
await page.waitForSelector('.scope-dialog', { state: 'hidden', timeout: 5000 })
await openScopeFor('Scope Demo Counselor')
await page.waitForSelector('.scope-section .el-checkbox', { state: 'visible', timeout: 10000 })
const counselorSections = await page.evaluate(() => Array.from(document.querySelectorAll('.scope-section h3')).map(item => item.textContent))
const counselorClassChecked = await page.evaluate(() => document.querySelector('.scope-section .el-checkbox')?.classList.contains('is-checked'))
if (!counselorClassChecked) await page.click('.scope-section .el-checkbox', { label: 'Select counselor class' })
await page.click('.scope-section button', { label: 'Save counselor class scope' })
await page.click('.scope-dialog .el-dialog__headerbtn', { label: 'Close counselor scope editor' })
await page.waitForSelector('.scope-dialog', { state: 'hidden', timeout: 5000 })
await openScopeFor('Scope Demo Counselor')
await page.waitForSelector('.scope-check-list .el-checkbox.is-checked', { state: 'visible', timeout: 10000 })
await new Promise(resolve => setTimeout(resolve, 450))
const counselorCheckedAfterReopen = await page.evaluate(() => document.querySelectorAll('.scope-check-list .el-checkbox.is-checked').length)
await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage5/account-scope/counselor-class-scope-1620x949.png' })
console.log(JSON.stringify({ counselorSections, counselorCheckedAfterReopen }))
