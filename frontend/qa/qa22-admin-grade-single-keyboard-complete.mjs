const task = await taskSpace("QA-22 ADMIN grade single-create keyboard")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const checkpoint = async expected => {
  const actual = await page.evaluate(() => {
    const node = document.activeElement
    return {
      tag: node?.tagName,
      cls: node?.className,
      text: node?.innerText?.trim(),
      label: node?.getAttribute("aria-label"),
      outline: getComputedStyle(node).outline,
      focusVisible: node?.matches(":focus-visible"),
    }
  })
  if (!expected(actual)) throw new Error(`Keyboard focus mismatch: ${JSON.stringify(actual)}`)
  return actual
}

await page.goto("http://127.0.0.1:5198/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩管理']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩管理']")
await page.waitForFunction(() => [...document.querySelectorAll(".grade-record-table tbody tr")].filter(row => row.innerText.trim()).length === 1, undefined, { timeout: 10000 })
await page.fetch("/api/v1/__qa/grade-write-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "success" }),
})

const student = ".grade-form > label:nth-child(1) input.el-select__input"
await page.focus(student)
await page.keyboard.type("SYN-TEACHER-01")
await page.waitForSelector("loc=role:option[name='SYN-TEACHER-01 · 合成授权学生']", { state: "visible", timeout: 5000 })
await page.keyboard.press("ArrowDown")
await page.keyboard.press("Enter")
await checkpoint(state => state.cls.includes("el-select__input") && state.label === null)

await page.keyboard.press("Tab")
await checkpoint(state => state.cls.includes("el-select__input") && state.tag === "INPUT")
await page.keyboard.press("Enter")
await page.keyboard.press("ArrowDown")
await page.keyboard.press("Enter")

await page.keyboard.press("Tab")
await page.keyboard.press("Enter")
await page.keyboard.press("ArrowDown")
await page.keyboard.press("Enter")

await page.keyboard.press("Tab")
await page.keyboard.press("Tab")
await checkpoint(state => state.tag === "INPUT")
await page.keyboard.press("Control+A")
await page.keyboard.type("91")
await page.keyboard.press("Tab")
await checkpoint(state => state.tag === "INPUT")
await page.keyboard.press("Control+A")
await page.keyboard.type("3")
await page.keyboard.press("Tab")
const saveFocus = await checkpoint(state => state.text === "保存成绩" && state.focusVisible && state.outline.includes("solid 2px"))
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-keyboard-complete-save-focus-2026-12-13.png` })
await page.keyboard.press("Enter")
await page.waitForSelector("text=成绩已保存", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => [...document.querySelectorAll(".grade-record-table tbody tr")].some(row => row.innerText.includes("91.00")), undefined, { timeout: 10000 })
const success = await page.evaluate(() => ({
  rows: [...document.querySelectorAll(".grade-record-table tbody tr")].map(row => row.innerText),
  fields: [...document.querySelectorAll(".grade-form input")].map(input => input.value),
  error: document.querySelector("#grade-form-error")?.innerText || "",
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (success.role !== "ADMIN" || !success.rows.some(row => row.includes("91.00")) || !success.fields.every(value => value === "") || success.error) {
  throw new Error(`ADMIN keyboard grade-create outcome mismatch: ${JSON.stringify(success)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-keyboard-complete-success-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, saveFocus, success }, null, 2))
