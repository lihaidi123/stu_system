const task = await taskSpace("QA-22 TEACHER grade-entry delayed loading")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-TEACHER")
  localStorage.setItem("user", JSON.stringify({ id: 9902, username: "qa-teacher-trend", realName: "合成教师", role: "TEACHER", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9902", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩录入']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩录入']")
await page.waitForFunction(() => [...document.querySelectorAll(".grade-record-table tbody tr")].filter(row => row.innerText.trim()).length === 1, undefined, { timeout: 10000 })
const populated = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  rows: [...document.querySelectorAll(".grade-record-table tbody tr")].filter(row => row.innerText.trim()).length,
}))
if (populated.role !== "TEACHER" || populated.rows !== 1) throw new Error(`TEACHER grade list was not initially populated: ${JSON.stringify(populated)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-entry-populated-2026-12-13.png` })
const armed = await page.fetch("/api/v1/__qa/grade-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "delay" }),
})
if (!armed.ok) throw new Error("Could not arm TEACHER delayed grade refresh")
await page.click("loc=role:button[name='筛选']")
await page.waitForSelector(".grade-loading-state[role='status']", { state: "visible", timeout: 5000 })
const loading = await page.evaluate(() => ({
  status: document.querySelector(".grade-loading-state")?.innerText,
  rows: [...document.querySelectorAll(".grade-record-table tbody tr")].filter(row => row.innerText.trim()).length,
}))
if (!loading.status?.includes("正在读取成绩") || loading.rows !== 0) throw new Error(`TEACHER stale rows remained during delayed refresh: ${JSON.stringify(loading)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-entry-loading-2026-12-13.png` })
await page.waitForFunction(() => [...document.querySelectorAll(".grade-record-table tbody tr")].filter(row => row.innerText.trim()).length === 1, undefined, { timeout: 10000 })
const recovered = await page.evaluate(() => ({
  status: document.querySelector(".grade-loading-state")?.innerText || "",
  row: [...document.querySelectorAll(".grade-record-table tbody tr")].find(row => row.innerText.includes("SYN-TEACHER-01"))?.innerText,
}))
if (recovered.status || !recovered.row) throw new Error(`TEACHER grade list did not recover: ${JSON.stringify(recovered)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-entry-recovered-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, populated, loading, recovered }, null, 2))
