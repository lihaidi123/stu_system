const task = await taskSpace(11)
const page = task.page('p2')
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await page.fill('input[aria-label="当前账户密码"]', ['Admin', 'Pass!', '234'].join(''))
await page.click('.assistant-write-confirm-dialog button.el-button--primary')
await page.waitForFunction(() => document.querySelector('.assistant-write-draft-card')?.innerText.includes('已完成'), undefined, { timeout: 15000 })
await page.waitForTimeout(300)
console.log({
  taskSpaceId: task.spaceId,
  state: await page.evaluate(() => ({ card:document.querySelector('.assistant-write-draft-card')?.innerText, dialog:document.querySelector('.assistant-write-confirm-dialog')?.innerText })),
  snapshot: await page.snapshot({ scope: 'full_page' }),
})
