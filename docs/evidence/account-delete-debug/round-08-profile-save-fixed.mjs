const SPACE_ID = 13
const task = await taskSpace(SPACE_ID)
const page = task.page('p2')
await page.goto('http://127.0.0.1:5173/', { timeout: 30000 })
await page.waitForSelector('text=账户', { timeout: 15000 })
await page.click('loc=role:button[name="账户"]', { label: '打开账户管理' })
await page.waitForSelector('text=账户目录', { timeout: 15000 })
await page.fill('css=input[placeholder="搜索学号、工号、用户名或姓名"]', 'SEED-S-099')
await page.press('css=input[placeholder="搜索学号、工号、用户名或姓名"]', 'Enter')
await page.waitForSelector('css=.el-table__row:has-text("SEED-S-099")', { timeout: 15000 })
await page.click('xpath=//tr[contains(., "SEED-S-099")]//button[contains(., "详情 / 编辑")]', { label: '打开未绑定学生账户详情' })
await page.waitForSelector('.account-lifecycle h2', { timeout: 10000 })
await page.click('css=button:has-text("编辑资料")', { label: '进入资料编辑' })
await page.waitForSelector('form#account-lifecycle-edit-form', { timeout: 5000 })
await page.click('css=button:has-text("保存资料")', { label: '保存未变更的资料' })
await page.waitForFunction(() => [...document.querySelectorAll('.toast-card')].some(node => node.innerText.includes('账户资料已更新')), undefined, { timeout: 15000 })
await page.waitForTimeout(500)
console.log(await page.evaluate(() => ({
  panelVisible: Boolean(document.querySelector('.account-lifecycle')),
  heading: document.querySelector('.account-lifecycle h2')?.innerText,
  binding: [...document.querySelectorAll('.account-lifecycle__field')].map(field => field.innerText.replace(/\s+/g, ' ').trim()).find(text => text.startsWith('学生档案绑定')),
  actions: [...document.querySelectorAll('.account-lifecycle__actions button')].map(button => button.innerText.trim()),
  toasts: [...document.querySelectorAll('.toast-card')].map(node => node.innerText.trim()),
  overlayDisplay: document.querySelector('.el-overlay') ? getComputedStyle(document.querySelector('.el-overlay')).display : null,
})))
