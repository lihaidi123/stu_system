const task = await taskSpace(5)
const page = task.page('p1')
await page.mouse.click(300, 180, { label: 'choose old term' })
await page.waitForTimeout(80)
await page.mouse.click(330, 120, { label: 'reopen term selector' })
await page.waitForTimeout(80)
await page.mouse.click(300, 214, { label: 'choose latest term' })
await page.waitForTimeout(2500)
const state = await page.evaluate(async () => ({
  viewport: { width: innerWidth, height: innerHeight },
  scope: document.querySelector('.overview-updated')?.innerText,
  metrics: document.querySelector('.overview-strip')?.innerText,
  explanation: document.querySelector('.overview-ai-summary')?.innerText,
  bodyText: document.body.innerText,
  requests: await (await fetch('http://127.0.0.1:8199/qa/state')).json(),
}))
console.log({ taskSpaceId: task.spaceId, state })
