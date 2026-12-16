const SPACE_ID = 13
const task = await taskSpace(SPACE_ID)
const page = task.page('p2')
// close the blank dialog left by the profile-save contract mismatch
if (await page.evaluate(() => Boolean(document.querySelector('.account-lifecycle-dialog')))) {
  await page.click('css=.account-lifecycle-dialog button[aria-label="Close this dialog"]')
  await page.waitForTimeout(400)
}
// open the fifth visible student row: Seed Student 096, which is bound to a profile
await page.click('css=button:has-text("详情 / 编辑") >> nth=4', { label: '打开已绑定学生账户详情' })
await page.waitForSelector('.account-lifecycle h2', { timeout: 10000 })
console.log({ accountHeading: await page.evaluate(() => document.querySelector('.account-lifecycle h2')?.innerText) })
const receipt = await page.click('css=button:has-text("逻辑删除")', { label: '对已绑定账户逻辑删除' })
if (receipt?.dialog) await page.acceptDialog()
await page.waitForTimeout(1200)
console.log(await page.evaluate(() => ({
  heading: document.querySelector('.account-lifecycle h2')?.innerText,
  messages: [...document.querySelectorAll('.el-message')].map(n => n.innerText),
  panelVisible: Boolean(document.querySelector('.account-lifecycle')),
  dialogVisible: Boolean(document.querySelector('.account-lifecycle-dialog')),
})))
