const task = await taskSpace(11)
const page = task.page('p2')
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
console.log({
  dialog: await page.evaluate(() => document.querySelector('.assistant-write-confirm-dialog')?.innerText),
  snapshot: await page.snapshot(),
})
