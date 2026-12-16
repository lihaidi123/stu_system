const task = await taskSpace("QA-22 ADMIN complete grade conflict feedback")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-grade-conflict", realName: "合成管理员", role: "ADMIN" }))
})
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩管理']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩管理']")
await page.waitForFunction(() => document.querySelectorAll(".grade-record-table tbody tr").length === 1, undefined, { timeout: 10000 })
await page.fetch("/api/v1/__qa/grade-write-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "conflict" }),
})
await page.fill("css=.grade-form input.el-select__input >> nth=0", "SYN-TEACHER-01")
await page.waitForSelector("loc=role:option[name='SYN-TEACHER-01 · 合成授权学生']", { state: "visible", timeout: 5000 })
await page.click("loc=role:option[name='SYN-TEACHER-01 · 合成授权学生']")
await page.click("css=.grade-form .el-select >> nth=1")
await page.click("loc=role:option[name='目录合成课程']")
await page.click("css=.grade-form .el-select >> nth=2")
await page.click("loc=role:option[name='2025-2026 第二学期']")
await page.fill("css=.grade-form input.el-input__inner >> nth=0", "93")
await page.fill("css=.grade-form input.el-input__inner >> nth=1", "3")
const before = await page.evaluate(() => ({
  selections: [...document.querySelectorAll(".grade-form .el-select")].map(node => node.innerText.trim()),
  values: [...document.querySelectorAll(".grade-form input")].map(input => input.value),
  rowCount: document.querySelectorAll(".grade-record-table tbody tr").length,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (before.role !== "ADMIN" || before.rowCount !== 1 || !before.selections.some(text => text.includes("SYN-TEACHER-01")) ||
    !before.selections.some(text => text.includes("目录合成课程")) || !before.selections.some(text => text.includes("2025-2026 第二学期")) ||
    Number(before.values.at(-2)) !== 93 || Number(before.values.at(-1)) !== 3) {
  throw new Error(`ADMIN grade form was not fully populated: ${JSON.stringify(before)}`)
}
await page.click("loc=role:button[name='保存成绩']")
await page.waitForSelector("text=合成成绩冲突，未保存", { state: "visible", timeout: 10000 })
const conflict = await page.evaluate(() => ({
  message: [...document.querySelectorAll(".toast-card[role='alert']")].map(node => node.innerText).at(-1),
  selections: [...document.querySelectorAll(".grade-form .el-select")].map(node => node.innerText.trim()),
  values: [...document.querySelectorAll(".grade-form input")].map(input => input.value),
  rowCount: document.querySelectorAll(".grade-record-table tbody tr").length,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  formVisible: Boolean(document.querySelector("#grade-entry")),
  viewport: { width: innerWidth, height: innerHeight },
}))
if (!conflict.message.includes("合成成绩冲突") || conflict.role !== "ADMIN" || !conflict.formVisible || conflict.rowCount !== 1 ||
    !conflict.selections.some(text => text.includes("SYN-TEACHER-01")) || !conflict.selections.some(text => text.includes("目录合成课程")) ||
    !conflict.selections.some(text => text.includes("2025-2026 第二学期")) || Number(conflict.values.at(-2)) !== 93 || Number(conflict.values.at(-1)) !== 3) {
  throw new Error(`ADMIN grade conflict did not preserve form and list: ${JSON.stringify(conflict)}`)
}
await page.evaluate(() => document.querySelector("#grade-entry")?.scrollIntoView({ block: "start" }))
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-conflict-preserved-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, conflict }, null, 2))
