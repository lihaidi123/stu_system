const SPACE_ID = 13
const task = await taskSpace(SPACE_ID)
const page = task.page('p2')
await page.waitForSelector('.account-lifecycle h2', { timeout: 10000 })
console.log(await page.evaluate(() => document.querySelector('.account-lifecycle h2')?.innerText))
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
