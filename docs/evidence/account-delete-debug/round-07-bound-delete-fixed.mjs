const SPACE_ID = 13
const task = await taskSpace(SPACE_ID)
const page = task.page('p2')
await page.reload({ waitUntil: 'domcontentloaded', timeout: 30000 })
await page.waitForSelector('text=账户', { timeout: 15000 })
await page.click('loc=role:button[name="账户"]', { label: '重新打开账户管理' })
await page.waitForSelector('text=账户目录', { timeout: 15000 })
await page.fill('css=input[placeholder="搜索学号、工号、用户名或姓名"]', 'bugtest-20261216-01')
await page.press('css=input[placeholder="搜索学号、工号、用户名或姓名"]', 'Enter')
await page.waitForSelector('css=.el-table__row:has-text("BUGTEST-20261216-01")', { timeout: 15000 })
await page.click('css=.el-table__row:has-text("BUGTEST-20261216-01") button:has-text("详情 / 编辑")', { label: '打开绑定学生账户详情' })
await page.waitForSelector('.account-lifecycle h2', { timeout: 10000 })
const before = await page.evaluate(() => ({
  heading: document.querySelector('.account-lifecycle h2')?.innerText,
  fields: [...document.querySelectorAll('.account-lifecycle__field')].map(field => field.innerText.replace(/\s+/g, ' ').trim()),
  actionButtons: [...document.querySelectorAll('.account-lifecycle__actions button')].map(button => button.innerText.trim()),
}))
console.log({ before })
const receipt = await page.click('css=button:has-text("逻辑删除")', { label: '确认逻辑删除绑定学生账户' })
console.log({ dialog: receipt?.dialog?.message })
if (receipt?.dialog) await page.acceptDialog()
await page.waitForFunction(() => [...document.querySelectorAll('.toast-card')].some(node => node.innerText.includes('账户已逻辑删除')), undefined, { timeout: 15000 })
await page.waitForTimeout(700)
const after = await page.evaluate(() => ({
  toast: [...document.querySelectorAll('.toast-card')].map(node => node.innerText.trim()),
  dialogVisible: Boolean(document.querySelector('.account-lifecycle-dialog')),
  rowStillVisible: [...document.querySelectorAll('.el-table__row')].some(row => row.innerText.includes('BUGTEST-20261216-01')),
  accountSummary: document.querySelector('.panel-heading')?.innerText.replace(/\s+/g, ' ').trim(),
}))
console.log({ after })
