const spaceName = "QA-22 synthetic TEACHER grade conflict"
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

await page.click("css=.grade-form input.el-select__input >> nth=0")
await page.waitForSelector("loc=role:listboxoption[name*='SYN-TEACHER-01']", { state: "visible", timeout: 5000 })
await page.click("loc=role:listboxoption[name*='SYN-TEACHER-01']")
await page.click("text=选择课程")
await page.waitForSelector("loc=role:listboxoption[name='合成授权课程']", { state: "visible", timeout: 5000 })
await page.click("loc=role:listboxoption[name='合成授权课程']")
await page.click("text=选择学期")
await page.waitForSelector("loc=role:listboxoption[name='2025-2026 第一学期']", { state: "visible", timeout: 5000 })
await page.click("loc=role:listboxoption[name='2025-2026 第一学期']")
await page.fill("css=.grade-form input[type='number'] >> nth=0", "88")
await page.fill("css=.grade-form input[type='number'] >> nth=1", "3")
await page.click("loc=role:button[name='保存成绩']")
await page.waitForSelector("text=合成成绩冲突，未保存", { state: "visible", timeout: 10000 })

const conflict = await page.evaluate(() => {
  const form = document.querySelector(".grade-form")
  return {
    error: document.querySelector(".toast-card[role='alert']")?.innerText,
    formText: form.innerText,
    scores: [...form.querySelectorAll("input[type='number']")].map(input => Number(input.value)),
    rows: document.querySelectorAll(".table-panel .el-table__body tbody tr").length,
    identity: document.querySelector("button.account-profile")?.innerText,
  }
})
if (!conflict.identity.includes("合成教师") || !conflict.error?.includes("合成成绩冲突") || !conflict.formText.includes("SYN-TEACHER-01") || !conflict.formText.includes("合成授权课程") || !conflict.formText.includes("2025-2026 第一学期") || conflict.scores[0] !== 88 || conflict.scores[1] !== 3 || conflict.rows !== 1) throw new Error(`TEACHER grade conflict did not preserve entered values and existing rows: ${JSON.stringify(conflict)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-write-conflict-2026-12-11.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, conflict }, null, 2))
