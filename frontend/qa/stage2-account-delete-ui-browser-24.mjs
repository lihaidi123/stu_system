const task = await taskSpace(11)
const page = task.page('p2')
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
const result = await page.evaluate(() => {
  const messages = document.querySelector('.assistant-messages')
  const card = document.querySelector('.assistant-write-draft-card')
  const before = {top:messages.scrollTop, height:messages.scrollHeight, client:messages.clientHeight, cardTop:card.getBoundingClientRect().top}
  card.scrollIntoView({ block: 'end', behavior: 'instant' })
  const after = {top:messages.scrollTop, height:messages.scrollHeight, client:messages.clientHeight, cardTop:card.getBoundingClientRect().top}
  return {viewport:{width:innerWidth,height:innerHeight},before,after,layout:document.querySelector('.assistant-layout').getBoundingClientRect().toJSON()}
})
console.log(result)
