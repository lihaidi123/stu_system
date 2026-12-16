const t = await taskSpace(1)
const p = t.page('p1')
console.log(await p.evaluate(() => {
  let e = document.querySelector('input[aria-label="工号"]')
  const a = []
  for (let i = 0; e && i < 10; i++, e = e.parentElement) {
    const s = getComputedStyle(e), r = e.getBoundingClientRect()
    a.push({tag:e.tagName, cls:String(e.className).slice(0,50), pos:s.position, overflow:s.overflow, top:r.top, bottom:r.bottom})
  }
  return a
}))
