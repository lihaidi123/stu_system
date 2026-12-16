const task = await taskSpace("QA-22 read-only grade-entry UI roles")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const roles = [
  ["COUNSELOR", 9903, "qa-counselor-trend", "班级成绩"],
  ["STUDENT", 9904, "qa-student-trend", "我的成绩"],
]
const results = []

for (const [role, id, username, gradesLabel] of roles) {
  await page.goto("http://127.0.0.1:5198/")
  await page.evaluate(({ role, id, username }) => {
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id, username, realName: `合成${role}`, role, mustChangePassword: false }))
    localStorage.setItem(`ai-summary-enabled:${id}`, "false")
  }, { role, id, username })
  await page.reload()
  await page.waitForSelector(`loc=role:button[name='${gradesLabel}']`, { state: "visible", timeout: 10000 })
  await page.click(`loc=role:button[name='${gradesLabel}']`)
  await page.waitForSelector(".grade-record-table", { state: "visible", timeout: 10000 })
  await page.waitForFunction(() => !document.querySelector(".grade-loading-state[role='status']"), undefined, { timeout: 10000 })
  const state = await page.evaluate(() => ({
    role: JSON.parse(localStorage.getItem("user") || "null")?.role,
    title: document.querySelector(".page-heading h1")?.innerText,
    gradeRows: [...document.querySelectorAll(".grade-record-table .el-table__body tbody tr")].filter(row => row.innerText.trim()).length,
    entryPanel: Boolean(document.querySelector("#grade-entry")),
    importPanel: Boolean(document.querySelector(".grade-file-panel")),
    batchButton: [...document.querySelectorAll("button")].some(button => button.innerText.trim() === "批量录入"),
    rowMutationButtons: [...document.querySelectorAll(".grade-record-table button")].map(button => button.getAttribute("aria-label")).filter(label => ["修改成绩", "删除成绩"].includes(label)),
    viewport: { width: innerWidth, height: innerHeight },
  }))
  if (state.role !== role || !state.gradeRows || state.entryPanel || state.importPanel || state.batchButton || state.rowMutationButtons.length) {
    throw new Error(`${role} read-only grades UI mismatch: ${JSON.stringify(state)}`)
  }
  await page.screenshot({ path: `${evidenceDir}/qa22-${role.toLowerCase()}-grades-read-only-2026-12-13.png` })
  results.push(state)
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
