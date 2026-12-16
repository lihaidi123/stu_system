const task = await taskSpace("QA-22 ADMIN grade-entry delayed loading")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩管理']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩管理']")
await page.waitForFunction(() => [...document.querySelectorAll(".grade-record-table .el-table__body tbody tr")].filter(row => row.innerText.trim()).length === 1, undefined, { timeout: 10000 })
const populated = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  rows: [...document.querySelectorAll(".grade-record-table .el-table__body tbody tr")].filter(row => row.innerText.trim()).length,
  count: document.querySelector(".grade-count")?.innerText || "",
}))
if (populated.role !== "ADMIN" || populated.rows !== 1) throw new Error(`ADMIN grade list was not populated: ${JSON.stringify(populated)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-entry-populated-2026-12-13.png` })

const armed = await page.fetch("/api/v1/__qa/grade-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "delay" }),
})
if (!armed.ok) throw new Error(`Could not arm delayed grades: ${armed.status}`)
await page.click("loc=role:button[name='筛选']")
await page.waitForSelector(".grade-loading-state[role='status']", { state: "visible", timeout: 5000 })
const loading = await page.evaluate(() => ({
  status: document.querySelector(".grade-loading-state")?.innerText,
  rows: [...document.querySelectorAll(".grade-record-table .el-table__body tbody tr")].filter(row => row.innerText.trim()).length,
  total: document.querySelector(".grade-pagination")?.innerText || "",
}))
if (!loading.status?.includes("正在读取成绩") || loading.rows !== 0) throw new Error(`Stale grade rows remained during loading: ${JSON.stringify(loading)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-entry-loading-2026-12-13.png` })
await page.waitForFunction(() => [...document.querySelectorAll(".grade-record-table .el-table__body tbody tr")].filter(row => row.innerText.trim()).length === 1, undefined, { timeout: 10000 })
const recovered = await page.evaluate(() => ({
  status: document.querySelector(".grade-loading-state")?.innerText || "",
  rows: [...document.querySelectorAll(".grade-record-table .el-table__body tbody tr")].filter(row => row.innerText.trim()).length,
  student: document.querySelector(".grade-record-table .el-table__body tbody tr")?.innerText || "",
}))
if (recovered.status || recovered.rows !== 1 || !recovered.student.includes("SYN-TEACHER-01")) throw new Error(`Grade list did not recover: ${JSON.stringify(recovered)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-entry-recovered-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, populated, loading, recovered }, null, 2))
