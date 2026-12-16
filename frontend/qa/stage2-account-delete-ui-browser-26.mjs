const task = await taskSpace(11)
const page = task.page('p2')
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
const state = await page.evaluate(() => {
  const messages=document.querySelector('.assistant-messages'), card=document.querySelector('.assistant-write-draft-card')
  card.scrollIntoView({block:'end',behavior:'instant'})
  return {viewport:{width:innerWidth,height:innerHeight}, scrollTop:messages.scrollTop, cardTop:card.getBoundingClientRect().top, messages:messages.getBoundingClientRect().toJSON()}
})
await page.waitForTimeout(150)
const screenshot = await page.screenshot({ path: 'D:/ProjectsX/stu_system/docs/evidence/stage2/real-ui/account-delete-executed-scrolled-2026-12-13.png', fullPage: true })
console.log({ state, screenshot })
