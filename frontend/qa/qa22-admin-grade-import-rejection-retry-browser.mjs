const task = await taskSpace("QA-22 ADMIN grade import rejection retry")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const workbookPath = "D:/ProjectsX/stu_system/target/browser-acceptance-fixtures/stage4-browser-grades.xlsx"

await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.goto("http://127.0.0.1:5198/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩管理']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩管理']")
await page.waitForSelector(".grade-file-panel", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => [...document.querySelectorAll(".table-panel .el-table__body tbody tr")].some(row => row.innerText.trim()), undefined, { timeout: 10000 })
const before = await page.evaluate(() => [...document.querySelectorAll(".table-panel .el-table__body tbody tr")].map(row => row.innerText).filter(Boolean))

await page.setInputFiles("input[type=file]", [workbookPath])
await page.waitForFunction(() => document.querySelector(".file-row")?.innerText.includes("stage4-browser-grades.xlsx"), undefined, { timeout: 5000 })
const armed = await page.fetch("/api/v1/__qa/grade-import-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "invalid" }),
})
if (!armed.ok) throw new Error("Could not arm synthetic row-validation rejection")

await page.click("loc=role:button[name='导入成绩']")
await page.waitForFunction(() => document.body.innerText.includes("第2行：成绩文件数据无效"), undefined, { timeout: 10000 })
const rejected = await page.evaluate(() => ({
  rows: [...document.querySelectorAll(".table-panel .el-table__body tbody tr")].map(row => row.innerText).filter(Boolean),
  file: document.querySelector(".file-row")?.innerText,
  importDisabled: [...document.querySelectorAll(".grade-file-panel button")].find(button => button.innerText.includes("导入成绩"))?.disabled,
  error: document.querySelector(".import-error")?.innerText,
  errorRole: document.querySelector(".import-error")?.getAttribute("role"),
  errorVisible: document.body.innerText.includes("第2行：成绩文件数据无效"),
  viewport: { width: innerWidth, height: innerHeight },
}))
if (rejected.rows.length !== before.length || JSON.stringify(rejected.rows) !== JSON.stringify(before) ||
    !rejected.file.includes("stage4-browser-grades.xlsx") || rejected.importDisabled ||
    rejected.error !== "第2行：成绩文件数据无效" || rejected.errorRole !== "alert" || !rejected.errorVisible) {
  throw new Error(`Rejected import UI did not preserve a retryable, unchanged state: ${JSON.stringify(rejected)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-import-rejected-retryable-2026-12-14.png` })

const retryArmed = await page.fetch("/api/v1/__qa/grade-import-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "success" }),
})
if (!retryArmed.ok) throw new Error("Could not arm synthetic valid retry")
await page.click("loc=role:button[name='导入成绩']")
await page.waitForSelector(".import-result", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => [...document.querySelectorAll(".table-panel .el-table__body tbody tr")].some(row => row.innerText.includes("88.25")), undefined, { timeout: 10000 })
const recovered = await page.evaluate(() => ({
  report: document.querySelector(".import-result")?.innerText,
  rows: [...document.querySelectorAll(".table-panel .el-table__body tbody tr")].map(row => row.innerText).filter(Boolean),
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (!recovered.report?.includes("新增 1") || recovered.rows.length !== before.length + 1 || recovered.role !== "ADMIN") {
  throw new Error(`Valid retry did not complete once: ${JSON.stringify(recovered)}`)
}
await page.waitForFunction(() => !document.querySelector(".import-error") &&
  ![...document.querySelectorAll("[class*=message]")].some(node => node.innerText.includes("第2行：成绩文件数据无效")), undefined, { timeout: 10000 })
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-import-retry-success-2026-12-14.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, rejected, recovered }, null, 2))
