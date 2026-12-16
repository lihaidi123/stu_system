const task = await taskSpace(5)
const page = task.page('p1')
await page.mouse.click(330, 120, { label: 'open term selector' })
await page.click('.el-select-dropdown__item:nth-child(1)')
await page.waitForTimeout(260)
await page.mouse.click(330, 120, { label: 'reopen term selector' })
await page.click('.el-select-dropdown__item:nth-child(2)')
await page.waitForTimeout(2700)
const result = await page.evaluate(async () => ({
  selected: document.querySelector('.el-select')?.innerText,
  scope: document.querySelector('.overview-updated')?.innerText,
  metrics: document.querySelector('.overview-strip')?.innerText,
  explanation: document.querySelector('.overview-ai-summary')?.innerText,
  requests: await (await fetch('http://127.0.0.1:8199/qa/state')).json(),
}))
console.log({ taskSpaceId: task.spaceId, result, snapshot: await page.snapshot({ scope: 'full_page' }) })
