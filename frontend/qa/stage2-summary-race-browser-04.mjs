const task = await taskSpace(5)
const page = task.page('p1')
console.log(await page.evaluate(() => [...document.querySelectorAll('.el-select')].map(el => ({
  text: el.innerText,
  rect: (() => { const r = el.getBoundingClientRect(); return { x: r.x, y: r.y, width: r.width, height: r.height } })(),
  html: el.outerHTML.slice(0, 700),
}))))
