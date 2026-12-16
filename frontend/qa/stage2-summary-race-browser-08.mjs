const task = await taskSpace(5)
const page = task.page('p1')
console.log({
  before: await page.evaluate(() => ({ scrollY, select: document.querySelector('.el-select')?.getBoundingClientRect().toJSON() })),
  clicked: await page.mouse.click(330, 120, { label: 'open current term selector' }),
})
await page.waitForTimeout(150)
console.log(await page.snapshot())
