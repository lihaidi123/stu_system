const task = await taskSpace("QA-22 ADMIN student detail keyboard")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='学生档案']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='学生档案']")
await page.waitForFunction(() => [...document.querySelectorAll(".table-panel .el-table__body tbody tr")].some(row => row.innerText.includes("SYN-TEACHER-01")), undefined, { timeout: 10000 })
const focused = await page.evaluate(() => {
  const trigger = [...document.querySelectorAll(".table-panel button")].find(button => button.innerText.trim() === "成绩详情")
  trigger?.focus()
  return document.activeElement === trigger
})
if (!focused) throw new Error("Could not focus ADMIN student-detail trigger")
await page.keyboard.press("Enter")
await page.waitForSelector(".student-detail-dialog", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => !document.querySelector(".student-detail-dialog .el-loading-mask"), undefined, { timeout: 10000 })
const detail = await page.evaluate(() => ({
  title: document.querySelector(".student-detail-dialog .el-dialog__title")?.innerText,
  identity: document.querySelector(".student-detail-identity")?.innerText,
  grades: [...document.querySelectorAll(".student-detail-dialog .el-table__body tbody tr")].filter(row => row.innerText.trim()).length,
}))
if (!detail.title.includes("合成授权学生") || !detail.identity.includes("SYN-TEACHER-01") || detail.grades < 2) {
  throw new Error(`ADMIN student detail content mismatch: ${JSON.stringify(detail)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-admin-student-detail-keyboard-open-2026-12-13.png` })
await page.keyboard.press("Escape")
await page.waitForSelector(".student-detail-dialog", { state: "hidden", timeout: 5000 })
const returned = await page.evaluate(() => ({
  label: document.activeElement?.innerText.trim(),
  isDetailTrigger: document.activeElement?.innerText.trim() === "成绩详情",
  focusVisible: document.activeElement?.matches(":focus-visible"),
  outline: getComputedStyle(document.activeElement).outline,
}))
if (!returned.isDetailTrigger || !returned.focusVisible || !returned.outline.includes("solid")) {
  throw new Error(`ADMIN Escape did not return visible focus: ${JSON.stringify(returned)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-admin-student-detail-escape-focus-return-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, detail, returned }, null, 2))
