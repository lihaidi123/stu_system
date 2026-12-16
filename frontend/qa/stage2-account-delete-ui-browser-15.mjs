const task = await taskSpace(11)
const page = task.page('p2')
await page.cdp('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false })
console.log(await page.evaluate(() => {
  const card=document.querySelector('.assistant-write-draft-card')
  return {card:card?.innerText, button:[...card?.querySelectorAll('button')||[]].map(el=>({text:el.innerText,rect:el.getBoundingClientRect().toJSON(),disabled:el.disabled,html:el.outerHTML}))}
}))
