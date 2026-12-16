const task = await taskSpace(15)
const page = task.page('p2')
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await page.fill('input[aria-label="当前账户密码"]', ['Admin', 'Pass!', '234'].join(''))
await page.fill('input[aria-label="新账户临时密码"]', ['Counselor', 'Init!', '234'].join(''))
await page.click('.assistant-write-confirm-dialog button.el-button--primary')
await page.waitForFunction(() => document.querySelector('.assistant-write-draft-card')?.innerText.includes('已执行'), undefined, { timeout: 15000 })
await page.waitForTimeout(250)
const state = await page.evaluate(async () => ({
  card: document.querySelector('.assistant-write-draft-card')?.innerText,
  passwordFieldPresent: [...document.querySelectorAll('input[type="password"]')].length,
  conversation: await (await fetch('/api/v1/ai/assistant/conversations', { headers: { Authorization: `Bearer ${localStorage.getItem('token')}` } })).text(),
}))
console.log({ taskSpaceId: task.spaceId, state, snapshot: await page.snapshot({ scope: 'full_page' }) })
