const task = await taskSpace(5)
const page = task.page('p1')
await page.mouse.click(330, 120, { label: 'open term selector' })
await page.waitForTimeout(100)
await page.mouse.click(300, 180, { label: 'choose old term' })
await page.waitForTimeout(250)
await page.mouse.click(330, 120, { label: 'reopen term selector' })
await page.waitForTimeout(100)
await page.mouse.click(300, 214, { label: 'choose latest term' })
await page.waitForTimeout(2600)
const state = await page.evaluate(async () => ({
  viewport: { width: innerWidth, height: innerHeight },
  selected: document.querySelector('.el-select')?.innerText,
  scope: document.querySelector('.overview-updated')?.innerText,
  metrics: document.querySelector('.overview-strip')?.innerText,
  explanation: document.querySelector('.overview-ai-summary')?.innerText,
  requests: await (await fetch('http://127.0.0.1:8199/qa/state')).json(),
}))
console.log({ taskSpaceId: task.spaceId, state, snapshot: await page.snapshot({ scope: 'full_page' }) })
