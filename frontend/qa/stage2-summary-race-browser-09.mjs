const task = await taskSpace(5)
const page = task.page('p1')
await page.mouse.click(300, 214, { label: 'select latest term' })
await page.waitForTimeout(600)
console.log(await page.evaluate(() => ({
  selected: document.querySelector('.el-select')?.innerText,
  scope: document.querySelector('.overview-updated')?.innerText,
  metrics: document.querySelector('.overview-strip')?.innerText,
  explanation: document.querySelector('.overview-ai-summary')?.innerText,
})))
