const task = await taskSpace(11)
const page = task.page('p2')
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
await page.evaluate(() => {
  const messages = document.querySelector('.assistant-messages')
  if (messages) messages.scrollTop = messages.scrollHeight
})
await page.waitForTimeout(150)
const screenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-delete-executed-2026-12-13.png', fullPage: true })
console.log({ screenshot, state: await page.evaluate(() => ({
  scroll: { top:document.querySelector('.assistant-messages')?.scrollTop,height:document.querySelector('.assistant-messages')?.scrollHeight },
  card:document.querySelector('.assistant-write-draft-card')?.innerText,
})), snapshot: await page.snapshot({ scope: 'full_page' }) })
