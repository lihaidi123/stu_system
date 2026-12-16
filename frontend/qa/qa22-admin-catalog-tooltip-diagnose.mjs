const task = await taskSpace(30)
const page = task.page("p1")
await page.evaluate(() => [...document.querySelectorAll(".foundation-directory")].forEach((section, index) => section.setAttribute("data-qa-catalog-index", String(index))))
const before = await page.evaluate(() => {
  const section = document.querySelector("[data-qa-catalog-index='1']")
  const cell = section?.querySelector("tbody tr:first-child td:first-child .cell")
  const rect = cell?.getBoundingClientRect()
  return {
    viewport: { w: innerWidth, h: innerHeight },
    name: cell?.innerText,
    sectionTitle: section?.querySelector("h2")?.innerText,
    rect: rect?.toJSON(),
    html: cell?.outerHTML,
  }
})
await page.hover("[data-qa-catalog-index='1'] tbody tr:first-child td:first-child .cell")
await page.waitForTimeout(900)
const after = await page.evaluate(() => ({
  hovered: document.querySelector(":hover")?.outerHTML.slice(0, 180),
  cells: [...document.querySelectorAll(".foundation-directory")].map(section => [...section.querySelectorAll("tbody tr:first-child td .cell")].map(node => ({ text: node.innerText, hover: node.matches(":hover"), html: node.outerHTML.slice(0, 150) }))),
  poppers: [...document.querySelectorAll(".el-popper")].map(node => ({ text: node.innerText, role: node.getAttribute("role"), cls: node.className, visible: node.getBoundingClientRect().width > 0 })),
  targetAtMouse: document.elementFromPoint(innerWidth / 2, innerHeight / 2)?.outerHTML.slice(0, 150),
}))
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, after }, null, 2))
