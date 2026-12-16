import { syntheticAdminBearer } from './qa22-real-admin-bearer.mjs'

const task = await taskSpace("QA-22 ADMIN real API grade import")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const workbookPath = "D:/ProjectsX/stu_system/target/browser-acceptance-fixtures/qa22-real-grade-import.xlsx"

await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.goto("http://127.0.0.1:5212/")
await page.evaluate(token => {
  localStorage.setItem("token", token)
  localStorage.setItem("user", JSON.stringify({ id: "1", username: "admin", realName: "Stage4 Test Admin", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:1", "false")
}, syntheticAdminBearer)
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩管理']", { state: "visible", timeout: 15000 })
await page.click("loc=role:button[name='成绩管理']")
await page.waitForSelector(".grade-record-table", { state: "visible", timeout: 15000 })
await page.waitForFunction(() => document.querySelectorAll(".grade-record-table tbody tr").length >= 1, undefined, { timeout: 10000 })
const before = await page.evaluate(() => ({
  user: JSON.parse(localStorage.getItem("user") || "null"),
  rows: [...document.querySelectorAll(".grade-record-table tbody tr")].filter(row => row.innerText.trim()).map(row => row.innerText),
}))
if (before.user?.role !== "ADMIN" || !before.rows.some(row => row.includes("Stage 4 Student")) || before.rows.some(row => row.includes("94.75"))) {
  throw new Error(`Real API ADMIN pre-import UI state unexpected: ${JSON.stringify(before)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-import-realapi-before-2026-12-13.png` })

await page.setInputFiles("input[type=file]", [workbookPath])
await page.waitForFunction(() => document.querySelector(".grade-file-panel")?.innerText.includes("qa22-real-grade-import.xlsx"), undefined, { timeout: 5000 })
const selected = await page.evaluate(() => ({
  filename: document.querySelector(".grade-file-panel")?.innerText,
  disabled: [...document.querySelectorAll(".grade-file-panel button")].find(button => button.innerText.includes("导入成绩"))?.disabled,
}))
if (selected.disabled) throw new Error(`Real grade-import action stayed disabled after file select: ${JSON.stringify(selected)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-import-realapi-selected-2026-12-13.png` })
await page.click("loc=role:button[name='导入成绩']")
await page.waitForFunction(() => document.querySelector(".import-result")?.innerText.includes("新增 1"), undefined, { timeout: 20000 })
await page.waitForFunction(() => [...document.querySelectorAll(".grade-record-table tbody tr")].some(row => row.innerText.includes("94.75")), undefined, { timeout: 15000 })
const imported = await page.evaluate(() => ({
  report: document.querySelector(".import-result")?.innerText,
  row: [...document.querySelectorAll(".grade-record-table tbody tr")].find(row => row.innerText.includes("94.75"))?.innerText,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  pageError: document.querySelector(".page-load-error")?.innerText || "",
}))
if (!imported.report.includes("新增 1") || !imported.row.includes("Stage 4 Spring") || imported.role !== "ADMIN" || imported.pageError) {
  throw new Error(`Real grade import UI result mismatch: ${JSON.stringify(imported)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-import-realapi-success-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, selected, imported, viewport: await page.evaluate(() => ({ width: innerWidth, height: innerHeight })) }, null, 2))
