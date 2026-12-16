const task = await taskSpace(30)
const page = task.page("p1")
console.log(JSON.stringify(await page.evaluate(() => ({
  url: location.href,
  viewport: { width: innerWidth, height: innerHeight },
  root: document.documentElement.scrollWidth,
  table: document.querySelector(".foundation-directory .el-table")?.outerHTML.slice(0, 800),
  nativeTables: [...document.querySelectorAll(".foundation-directory table")].map(node => ({ width: node.clientWidth, scroll: node.scrollWidth, layout: getComputedStyle(node).tableLayout })),
  tips: [...document.querySelectorAll("[role=tooltip]")].map(node => ({ text: node.innerText, cls: node.className })),
})), null, 2))
