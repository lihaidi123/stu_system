const task = await taskSpace("QA-22 teacher counselor student detail keyboard")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const roles = [
  ["TEACHER", 9902, "qa-teacher-trend", "学生成绩"],
  ["COUNSELOR", 9903, "qa-counselor-trend", "班级学生"],
]
const results = []

for (const [role, id, username, studentsLabel] of roles) {
  await page.goto("http://127.0.0.1:5198/")
  await page.evaluate(({ role, id, username }) => {
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id, username, realName: `合成${role}`, role, mustChangePassword: false }))
    localStorage.setItem(`ai-summary-enabled:${id}`, "false")
  }, { role, id, username })
  await page.reload()
  await page.waitForSelector(`loc=role:button[name='${studentsLabel}']`, { state: "visible", timeout: 10000 })
  await page.click(`loc=role:button[name='${studentsLabel}']`)
  await page.waitForSelector(".table-panel .el-table__body tbody tr", { state: "visible", timeout: 10000 })
  await page.waitForFunction(() => [...document.querySelectorAll(".table-panel .el-table__body tbody tr")].some(row => row.innerText.includes("SYN-TEACHER-01")), undefined, { timeout: 10000 })
  await page.evaluate(() => document.querySelector('.table-panel button')?.focus())
  await page.keyboard.press("Tab")
  const focusedTrigger = await page.evaluate(() => {
    const active = document.activeElement
    if (active.innerText.trim() === "成绩详情") return true
    const triggers = [...document.querySelectorAll(".table-panel button")].filter(button => button.innerText.trim() === "成绩详情")
    triggers[0]?.focus()
    return document.activeElement === triggers[0]
  })
  if (!focusedTrigger) throw new Error(`${role}: could not focus the first detail trigger`)
  await page.keyboard.press("Enter")
  await page.waitForSelector(".student-detail-dialog", { state: "visible", timeout: 10000 })
  await page.waitForFunction(() => !document.querySelector(".student-detail-dialog .el-loading-mask"), undefined, { timeout: 10000 })
  const detail = await page.evaluate(() => ({
    title: document.querySelector(".student-detail-dialog .el-dialog__title")?.innerText,
    identity: document.querySelector(".student-detail-identity")?.innerText,
    records: [...document.querySelectorAll(".student-detail-dialog .el-table__body tbody tr")].filter(row => row.innerText.trim()).length,
    summaries: [...document.querySelectorAll(".student-detail-dialog .el-table__body tbody tr")].map(row => row.innerText).filter(text => text.includes("2025-2026 第一学期")).length,
  }))
  if (!detail.title.includes("合成授权学生") || !detail.identity.includes("SYN-TEACHER-01") || detail.records < 2 || detail.summaries < 1) {
    throw new Error(`${role} student detail content mismatch: ${JSON.stringify(detail)}`)
  }
  await page.screenshot({ path: `${evidenceDir}/qa22-${role.toLowerCase()}-student-detail-keyboard-open-2026-12-13.png` })
  await page.keyboard.press("Escape")
  await page.waitForSelector(".student-detail-dialog", { state: "hidden", timeout: 5000 })
  const returned = await page.evaluate(() => ({
    label: document.activeElement?.innerText.trim(),
    isDetailTrigger: document.activeElement?.innerText.trim() === "成绩详情",
    focusVisible: document.activeElement?.matches(":focus-visible"),
    outline: getComputedStyle(document.activeElement).outline,
  }))
  if (!returned.isDetailTrigger || !returned.focusVisible || !returned.outline.includes("solid")) {
    throw new Error(`${role} detail Escape did not return visible focus to trigger: ${JSON.stringify(returned)}`)
  }
  await page.screenshot({ path: `${evidenceDir}/qa22-${role.toLowerCase()}-student-detail-escape-focus-return-2026-12-13.png` })
  results.push({ role, detail, returned })
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
