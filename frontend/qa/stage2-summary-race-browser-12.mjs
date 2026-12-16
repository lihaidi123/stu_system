const task = await taskSpace(5)
const page = task.page('p1')
await page.click('.el-select-dropdown__item:nth-child(2)')
await page.waitForTimeout(700)
console.log(await page.evaluate(() => ({
  selected: document.querySelector('.el-select')?.innerText,
  scope: document.querySelector('.overview-updated')?.innerText,
  metric: document.querySelector('.overview-strip')?.innerText,
})))
