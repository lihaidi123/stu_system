const task = await taskSpace(16)
const page = task.page("p1")
const results = []
for (const [role, id, username, gradesLabel] of [
  ["ADMIN", 9901, "qa-admin-trend", "成绩管理"],
  ["TEACHER", 9902, "qa-teacher-trend", "成绩录入"],
]) {
  await page.goto("http://127.0.0.1:5198/")
  await page.evaluate(({ role, id, username }) => {
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id, username, realName: `合成${role}`, role, mustChangePassword: false }))
    localStorage.setItem(`ai-summary-enabled:${id}`, "false")
  }, { role, id, username })
  await page.reload()
  await page.waitForSelector(`loc=role:button[name='${gradesLabel}']`, { state: "visible", timeout: 10000 })
  await page.click(`loc=role:button[name='${gradesLabel}']`)
  await page.waitForFunction(() => document.querySelectorAll(".grade-record-table tbody tr").length === 1, undefined, { timeout: 10000 })
  await page.focus("css=.grade-form input.el-select__input >> nth=0")
  let save = false
  for (let i = 0; i < 50; i += 1) {
    await page.keyboard.press("Tab")
    save = await page.evaluate(() => [...document.querySelectorAll(".grade-form button")].some(button => button.innerText.trim() === "保存成绩" && document.activeElement === button))
    if (save) break
  }
  if (!save) throw new Error(`${role}: did not reach grade Save button`)
  await page.keyboard.press("Enter")
  await page.waitForSelector("#grade-form-error[role='alert']", { state: "visible", timeout: 5000 })
  const state = await page.evaluate(() => ({
    alert: document.querySelector("#grade-form-error[role='alert']")?.innerText,
    activeText: document.activeElement?.innerText?.trim(),
    activeLabel: document.activeElement?.getAttribute("aria-label"),
    activeTag: document.activeElement?.tagName,
    activeClass: document.activeElement?.className,
    focusVisible: document.activeElement?.matches(":focus-visible"),
    describedBy: document.activeElement?.getAttribute("aria-describedby"),
    invalidControls: [...document.querySelectorAll(".grade-form input")].map(input => ({ label: input.getAttribute("aria-label"), value: input.value, required: input.required, invalid: input.getAttribute("aria-invalid") })),
  }))
  if (!state.alert.includes("学生") || !state.alert.includes("学分") || state.activeTag !== "INPUT" || state.describedBy !== "grade-form-error" || state.invalidControls.filter(input => input.invalid === "true").length !== 5) throw new Error(`${role} required-field error did not focus/link missing controls: ${JSON.stringify(state)}`)
  await page.screenshot({ path: `D:/ProjectsX/stu_system/docs/evidence/stage5/role-state/qa22-${role.toLowerCase()}-grade-required-error-focused-2026-12-13.png` })
  if (role === "ADMIN") {
    await page.fill("css=.grade-form input.el-select__input >> nth=0", "SYN-TEACHER-01")
    await page.waitForSelector("loc=role:option[name='SYN-TEACHER-01 · 合成授权学生']", { state: "visible", timeout: 5000 })
    await page.click("loc=role:option[name='SYN-TEACHER-01 · 合成授权学生']")
    await page.waitForFunction(() => document.querySelector("#grade-form-error")?.innerText.includes("课程、学期、成绩、学分"), undefined, { timeout: 5000 })
    const corrected = await page.evaluate(() => ({
      alert: document.querySelector("#grade-form-error")?.innerText,
      invalidCount: [...document.querySelectorAll(".grade-form input")].filter(input => input.getAttribute("aria-invalid") === "true").length,
    }))
    if (!corrected.alert.includes("课程、学期、成绩、学分") || corrected.invalidCount !== 4) throw new Error(`ADMIN correction did not update the missing-field error: ${JSON.stringify(corrected)}`)
    await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state/qa22-admin-grade-required-error-after-student-2026-12-13.png" })
    state.corrected = corrected
  }
  results.push({ role, state })
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
