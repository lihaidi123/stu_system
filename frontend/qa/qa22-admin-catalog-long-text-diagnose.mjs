const existing = (await listTaskSpaces()).find(space => space.name === "QA-22 ADMIN catalog long-text layout" && space.ownership === "agent")
if (!existing) throw new Error("Expected active catalog QA TaskSpace is missing")
const task = await taskSpace(existing.id)
const page = task.page("p1")
console.log(JSON.stringify({
  taskSpaceId: task.spaceId,
  events: await page.events(),
  state: await page.evaluate(() => ({
    text: document.querySelector(".foundation-directory")?.innerText,
    rootWidth: document.documentElement.scrollWidth,
    cells: [...document.querySelectorAll(".foundation-directory tbody tr:first-child td:first-child .cell")].map(node => ({ text: node.innerText, html: node.outerHTML, rect: node.getBoundingClientRect().toJSON() })),
    tooltips: [...document.querySelectorAll("[role=tooltip],.el-popper")].map(node => ({ role: node.getAttribute("role"), cls: node.className, text: node.innerText })),
  })),
}, null, 2))
