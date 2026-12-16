const task = await taskSpace(5)
const page = task.page('p1')
await page.click('.el-select:first-child .el-select__wrapper')
await page.click('.el-select-dropdown__item:nth-child(1)')
await page.waitForTimeout(240)
await page.click('.el-select:first-child .el-select__wrapper')
await page.waitForFunction(() => {
  const item = [...document.querySelectorAll('.el-select-dropdown__item')].find(node => node.innerText.trim() === '最新筛选学期')
  return !!item && item.getBoundingClientRect().width > 0
}, undefined, { timeout: 2000 })
await page.click('.el-select-dropdown__item:nth-child(2)')
await page.waitForTimeout(2600)
const result = await page.evaluate(async () => ({
  selected: document.querySelector('.el-select')?.innerText,
  scope: document.querySelector('.overview-updated')?.innerText,
  metrics: document.querySelector('.overview-strip')?.innerText,
  explanation: document.querySelector('.overview-ai-summary')?.innerText,
  requests: await (await fetch('http://127.0.0.1:8199/qa/state')).json(),
}))
console.log({ taskSpaceId: task.spaceId, result, snapshot: await page.snapshot({ scope: 'full_page' }) })
