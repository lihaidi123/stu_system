const task = await taskSpace(5)
const page = task.page('p1')
await page.mouse.click(330, 120, { label: 'open current term selector' })
await page.waitForTimeout(120)
console.log({ options: await page.evaluate(() => [...document.querySelectorAll('.el-select-dropdown__item')].map(el => {
  const r = el.getBoundingClientRect(); return { text: el.innerText, x:r.x, y:r.y, width:r.width, height:r.height }
})), snapshot: await page.snapshot() })
