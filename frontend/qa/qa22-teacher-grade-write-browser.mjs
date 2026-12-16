const spaceName = "QA-22 synthetic TEACHER grade-write validation"
const existingSpace = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existingSpace ? await taskSpace(existingSpace.id) : await taskSpace(spaceName)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-TEACHER")
  localStorage.setItem("user", JSON.stringify({ id: 9902, username: "qa-teacher-trend", realName: "合成教师", role: "TEACHER" }))
  localStorage.setItem("ai-summary-enabled:9902", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩录入']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩录入']")
await page.waitForFunction(() => document.querySelectorAll(".table-panel .el-table__body tbody tr").length === 1, undefined, { timeout: 10000 })
await page.focus("css=.grade-form input.el-select__input >> nth=0")
let tabbedToSave = false
for (let index = 0; index < 40; index += 1) {
  await page.keyboard.press("Tab")
  tabbedToSave = await page.evaluate(() => {
    const save = [...document.querySelectorAll(".grade-form button")].find(button => button.innerText.trim() === "保存成绩")
    return Boolean(save && document.activeElement === save)
  })
  if (tabbedToSave) break
}
if (!tabbedToSave) throw new Error("TEACHER grade-entry keyboard traversal did not reach Save")
const focus = await page.evaluate(() => ({
  label: document.activeElement.innerText.trim(),
  outline: getComputedStyle(document.activeElement).outline,
  outlineOffset: getComputedStyle(document.activeElement).outlineOffset,
}))
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-write-keyboard-save-2026-12-11.png` })
await page.keyboard.press("Enter")
await page.waitForSelector("css=.toast-card[role='alert']", { state: "visible", timeout: 10000 })
const rejected = await page.evaluate(() => ({
  message: document.querySelector(".toast-card[role='alert']")?.innerText,
  rows: document.querySelectorAll(".table-panel .el-table__body tbody tr").length,
  formVisible: Boolean(document.querySelector("#grade-entry")),
  inputs: [...document.querySelectorAll(".grade-form input")].map(input => input.value),
}))
if (!rejected.message.includes("请完整填写学生、课程、学期、成绩和学分") || rejected.rows !== 1 || !rejected.formVisible) throw new Error("TEACHER required-fields rejection did not preserve the form and existing row")
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-write-required-fields-2026-12-11.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, focus, rejected }, null, 2))
