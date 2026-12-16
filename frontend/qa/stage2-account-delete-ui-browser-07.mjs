const task = await taskSpace(11)
const page = task.page('p2')
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await page.click('button[aria-label="发送"]')
await page.waitForFunction(() => document.querySelector('.assistant-write-draft-card'), undefined, { timeout: 15000 })
await page.waitForTimeout(500)
console.log({ taskSpaceId: task.spaceId, state: await page.evaluate(() => ({
  card: document.querySelector('.assistant-write-draft-card')?.innerText,
  body: document.querySelector('.assistant-messages')?.innerText,
})), snapshot: await page.snapshot({ scope: 'full_page' }) })
