const task = await taskSpace("QA-22 TEACHER grade single-create keyboard")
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
await page.fetch("/api/v1/__qa/grade-write-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "success" }),
})

await page.focus(".grade-form > label:nth-child(1) input.el-select__input")
await page.keyboard.type("SYN-TEACHER-01")
await page.waitForSelector("loc=role:option[name='SYN-TEACHER-01 · 合成授权学生']", { state: "visible", timeout: 5000 })
await page.keyboard.press("ArrowDown")
await page.keyboard.press("Enter")
await page.keyboard.press("Tab")
await page.keyboard.press("Enter")
await page.keyboard.press("ArrowDown")
await page.keyboard.press("Enter")
await page.keyboard.press("Tab")
await page.keyboard.press("Enter")
await page.keyboard.press("ArrowDown")
await page.keyboard.press("Enter")
await page.keyboard.press("Tab")
await page.keyboard.press("Tab")
await page.keyboard.press("Control+A")
await page.keyboard.type("92")
await page.keyboard.press("Tab")
await page.keyboard.press("Control+A")
await page.keyboard.type("3")
await page.keyboard.press("Tab")
const save = await page.evaluate(() => ({
  text: document.activeElement?.innerText.trim(),
  focusVisible: document.activeElement?.matches(":focus-visible"),
  outline: getComputedStyle(document.activeElement).outline,
}))
if (save.text !== "保存成绩" || !save.focusVisible || !save.outline.includes("solid 2px")) throw new Error(`TEACHER Save focus mismatch: ${JSON.stringify(save)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-keyboard-complete-save-focus-2026-12-13.png` })
await page.keyboard.press("Enter")
await page.waitForSelector("text=成绩已保存", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => [...document.querySelectorAll(".grade-record-table tbody tr")].some(row => row.innerText.includes("92.00")), undefined, { timeout: 10000 })
const success = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  rows: [...document.querySelectorAll(".grade-record-table tbody tr")].map(row => row.innerText),
  fields: [...document.querySelectorAll(".grade-form input")].map(input => input.value),
  error: document.querySelector("#grade-form-error")?.innerText || "",
}))
if (success.role !== "TEACHER" || !success.rows.some(row => row.includes("92.00")) || !success.fields.every(value => value === "") || success.error) {
  throw new Error(`TEACHER keyboard grade-create outcome mismatch: ${JSON.stringify(success)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-keyboard-complete-success-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, save, success }, null, 2))
