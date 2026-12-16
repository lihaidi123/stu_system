const task = await taskSpace("QA-22 ADMIN account directory long-text")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198/")
await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='账户']", { state: "visible", timeout: 10000 })
await page.fetch("/api/v1/__qa/long-account-text", { method: "POST" })
await page.click("loc=role:button[name='账户']")
await page.waitForFunction(() => document.querySelector(".account-table-scroll tbody tr")?.innerText.includes("VERY-LONG-2026-ADMIN"), undefined, { timeout: 10000 })
const measured = await page.evaluate(() => {
  const holder = document.querySelector(".account-table-scroll")
  const cells = [...holder.querySelectorAll("tbody tr:first-child td")].slice(0, 5).map((td, index) => {
    const cell = td.querySelector(".cell")
    return {
      index: index + 1,
      text: cell?.innerText.trim(),
      width: cell?.clientWidth,
      scrollWidth: cell?.scrollWidth,
      textOverflow: cell ? getComputedStyle(cell).textOverflow : "",
      title: cell?.getAttribute("title"),
      rect: cell?.getBoundingClientRect().toJSON(),
    }
  })
  return {
    viewport: { width: innerWidth, height: innerHeight },
    rootWidth: document.documentElement.scrollWidth,
    holderClient: holder.clientWidth,
    holderScroll: holder.scrollWidth,
    holderOverflow: getComputedStyle(holder).overflowX,
    tableWidth: holder.querySelector(".el-table")?.clientWidth,
    cells,
  }
})
if (measured.rootWidth > measured.viewport.width + 1 || measured.holderScroll <= measured.holderClient || !["auto", "scroll"].includes(measured.holderOverflow)) {
  throw new Error(`Account table horizontal overflow was not contained: ${JSON.stringify(measured)}`)
}
await page.evaluate(() => document.querySelector(".account-table-scroll")?.scrollTo(0, 0))
await page.screenshot({ path: `${evidenceDir}/qa22-admin-account-long-text-1348x663-2026-12-13.png` })
const tooltips = []
for (let column = 1; column <= 4; column += 1) {
  const expected = measured.cells[column - 1].text
  await page.hover(`.account-table-scroll tbody tr:first-child td:nth-child(${column}) .cell`)
  await page.waitForFunction(text => [...document.querySelectorAll("[role='tooltip']")].some(node => node.innerText === text && node.getBoundingClientRect().width > 0), expected, { timeout: 5000 })
  const tooltip = await page.evaluate(text => {
    const node = [...document.querySelectorAll("[role='tooltip']")].find(item => item.innerText === text && item.getBoundingClientRect().width > 0)
    const rect = node?.getBoundingClientRect()
    return { text: node?.innerText, rect: rect?.toJSON(), viewportWidth: innerWidth }
  }, expected)
  if (tooltip.text !== expected || tooltip.rect.left < 0 || tooltip.rect.right > tooltip.viewportWidth) {
    throw new Error(`Account column ${column} tooltip is clipped/outside viewport: ${JSON.stringify(tooltip)}`)
  }
  tooltips.push({ column, ...tooltip })
}
await page.screenshot({ path: `${evidenceDir}/qa22-admin-account-email-tooltip-1348x663-2026-12-13.png` })
await page.evaluate(() => {
  const holder = document.querySelector(".account-table-scroll")
  holder.scrollLeft = holder.scrollWidth
})
const operations = await page.evaluate(() => {
  const holder = document.querySelector(".account-table-scroll")
  const cell = holder?.querySelector("tbody tr:first-child td:last-child")
  const rect = cell?.getBoundingClientRect()
  return { visible: Boolean(rect && rect.left >= holder.getBoundingClientRect().left && rect.right <= holder.getBoundingClientRect().right), scrollLeft: holder?.scrollLeft, label: cell?.innerText }
})
if (!operations.visible || !operations.label.includes("详情 / 编辑")) throw new Error(`Account actions not reachable after horizontal scroll: ${JSON.stringify(operations)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-account-long-text-actions-visible-1348x663-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, measured, tooltips, operations }, null, 2))
