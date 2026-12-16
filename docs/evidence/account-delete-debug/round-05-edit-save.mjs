const SPACE_ID = 13
const task = await taskSpace(SPACE_ID)
const page = task.page('p2')
await page.click('css=button:has-text("详情 / 编辑") >> nth=0', { label: '打开 Seed Student 099 详情' })
await page.waitForSelector('text=账户详情与维护', { timeout: 10000 })
await page.waitForSelector('text=Seed Student 099', { timeout: 10000 })
await page.click('css=button:has-text("编辑资料")', { label: '进入资料编辑' })
await page.waitForSelector('form#account-lifecycle-edit-form', { timeout: 5000 })
const receipt = await page.click('css=button:has-text("保存资料")', { label: '保存资料' })
console.log({ receipt })
await page.waitForTimeout(1200)
console.log(await page.evaluate(() => ({
  dialogVisible: Boolean(document.querySelector('.account-lifecycle-dialog')),
  panelVisible: Boolean(document.querySelector('.account-lifecycle')),
  panelText: document.querySelector('.account-lifecycle')?.innerText || null,
  dialogText: document.querySelector('.account-lifecycle-dialog')?.innerText || null,
  messages: [...document.querySelectorAll('.el-message')].map(n => n.innerText),
})))
console.log(await page.snapshot())
