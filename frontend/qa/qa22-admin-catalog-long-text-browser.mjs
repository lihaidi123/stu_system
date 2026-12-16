const task = await taskSpace("QA-22 ADMIN catalog long-text layout")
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
await page.waitForSelector("loc=role:button[name='教学资料']", { state: "visible", timeout: 10000 })
const armed = await page.fetch("/api/v1/__qa/long-catalog-text", { method: "POST" })
if (!armed.ok) throw new Error("Could not arm long catalog text scenario")
await page.click("loc=role:button[name='教学资料']")
await page.waitForFunction(() => document.querySelectorAll(".foundation-directory").length === 4 && [...document.querySelectorAll(".foundation-directory tbody tr")].filter(row => row.innerText.trim()).length === 4, undefined, { timeout: 10000 })
const measurements = await page.evaluate(() => ({
  rootWidth: document.documentElement.scrollWidth,
  viewportWidth: innerWidth,
  directories: [...document.querySelectorAll(".foundation-directory")].map(section => {
    const table = section.querySelector(".el-table")
    const cell = section.querySelector("tbody tr:first-child td:first-child .cell")
    return {
      title: section.querySelector("h2")?.innerText,
      panelClient: section.clientWidth,
      panelScroll: section.scrollWidth,
      tableClient: table?.clientWidth,
      tableScroll: table?.scrollWidth,
      name: cell?.innerText,
      cellWidth: cell?.clientWidth,
      cellScrollWidth: cell?.scrollWidth,
      cellOverflow: getComputedStyle(cell).overflowX,
      cellTextOverflow: getComputedStyle(cell).textOverflow,
      cellTitle: cell?.getAttribute("title"),
      firstCellColumn: cell?.closest("td")?.cellIndex,
    }
  }),
}))
if (measurements.rootWidth > measurements.viewportWidth + 1 || measurements.directories.some(directory => directory.panelScroll > directory.panelClient + 2 || directory.tableScroll > directory.tableClient + 2)) {
  throw new Error(`Catalogs cause horizontal overflow: ${JSON.stringify(measurements)}`)
}
const tooltips = []
await page.evaluate(() => [...document.querySelectorAll(".foundation-directory")].forEach((section, index) => section.setAttribute("data-qa-catalog-index", String(index))))
for (const sectionIndex of [1, 2, 3]) {
  const targetName = measurements.directories[sectionIndex].name
  await page.hover(`[data-qa-catalog-index='${sectionIndex}'] tbody tr:first-child td:first-child .cell`)
  await page.waitForFunction(expected => [...document.querySelectorAll("[role='tooltip']")].some(node => node.innerText === expected && node.getBoundingClientRect().width > 0), targetName, { timeout: 5000 })
  const text = await page.evaluate(expected => [...document.querySelectorAll("[role='tooltip']")].find(node => node.innerText === expected && node.getBoundingClientRect().width > 0)?.innerText || "", targetName)
  if (text !== targetName) throw new Error(`Catalog name tooltip mismatch: ${JSON.stringify({ target: targetName, text })}`)
  tooltips.push(text)
}
for (const sectionIndex of [1, 2]) {
  const departmentName = measurements.directories[0].name
  await page.hover(`[data-qa-catalog-index='${sectionIndex}'] tbody tr:first-child td:nth-child(3) .cell`)
  await page.waitForFunction(expected => [...document.querySelectorAll("[role='tooltip']")].some(node => node.innerText === expected && node.getBoundingClientRect().width > 0), departmentName, { timeout: 5000 })
  const text = await page.evaluate(expected => [...document.querySelectorAll("[role='tooltip']")].find(node => node.innerText === expected && node.getBoundingClientRect().width > 0)?.innerText || "", departmentName)
  if (text !== departmentName) throw new Error(`Department affiliation tooltip mismatch: ${JSON.stringify({ target: departmentName, text })}`)
  tooltips.push(text)
}
await page.screenshot({ path: `${evidenceDir}/qa22-admin-catalog-long-text-1348x663-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, measurements, tooltips }, null, 2))
