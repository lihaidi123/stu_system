const task = await taskSpace(5)
const page = task.page('p1')
console.log(await page.evaluate(() => [...document.querySelectorAll('.el-select-dropdown__item')].map(el => {
  const r = el.getBoundingClientRect()
  return { text: el.innerText, x: r.x, y: r.y, width: r.width, height: r.height }
})))
