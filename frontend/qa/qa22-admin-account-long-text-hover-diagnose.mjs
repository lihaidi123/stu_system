const task = await taskSpace(45)
const page = task.page("p1")
await page.hover(".account-table-scroll tbody tr:first-child td:nth-child(4) .cell")
await page.waitForTimeout(300)
console.log(JSON.stringify(await page.evaluate(() => ({
  tooltipNodes: [...document.querySelectorAll("[role=tooltip]")].map(node => ({ text: node.innerText, rect: node.getBoundingClientRect().toJSON() })),
  email: document.querySelector(".account-table-scroll tbody tr:first-child td:nth-child(4) .cell")?.innerText,
  accountTableScroll: document.querySelector(".account-table-scroll")?.scrollLeft,
})), null, 2))
