const task = await taskSpace(30)
const page = task.page("p1")
await page.hover("[data-qa-catalog-index='2'] tbody tr:first-child td:nth-child(3) .cell")
await page.waitForFunction(() => [...document.querySelectorAll("[role=tooltip]")].some(node => node.innerText.includes("智能科学与工程学院") && node.getBoundingClientRect().width > 0), undefined, { timeout: 5000 })
const state = await page.evaluate(() => {
  const popper = [...document.querySelectorAll("[role=tooltip]")].find(node => node.innerText.includes("智能科学与工程学院"))
  if (!popper) return { missing: true }
  const rect = popper.getBoundingClientRect()
  const style = getComputedStyle(popper)
  return {
    textLength: popper.innerText.length,
    rect: rect.toJSON(),
    viewport: { width: innerWidth, height: innerHeight },
    scrollWidth: popper.scrollWidth,
    clientWidth: popper.clientWidth,
    scrollHeight: popper.scrollHeight,
    clientHeight: popper.clientHeight,
    whiteSpace: style.whiteSpace,
    maxWidth: style.maxWidth,
    overflow: style.overflow,
    inner: popper.firstElementChild ? {
      text: popper.firstElementChild.innerText,
      rect: popper.firstElementChild.getBoundingClientRect().toJSON(),
      style: getComputedStyle(popper.firstElementChild).whiteSpace,
      scrollWidth: popper.firstElementChild.scrollWidth,
      clientWidth: popper.firstElementChild.clientWidth,
    } : null,
  }
})
console.log(JSON.stringify({ taskSpaceId: task.spaceId, state }, null, 2))
