const task = await taskSpace("QA-22 TEACHER STUDENT profile full keyboard")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const roles = [
  ["TEACHER", 9902, "qa-teacher-trend"],
  ["STUDENT", 9904, "qa-student-trend"],
]
const results = []

for (const [role, id, username] of roles) {
  await page.goto("http://127.0.0.1:5198/")
  await page.evaluate(({ role, id, username }) => {
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id, username, realName: `合成${role}`, role, mustChangePassword: false }))
    localStorage.setItem(`ai-summary-enabled:${id}`, "false")
  }, { role, id, username })
  await page.reload()
  await page.waitForSelector(".new-nav-item", { state: "visible", timeout: 10000 })
  await page.click("css=button.account-profile")
  await page.waitForSelector(".profile-layout", { state: "visible", timeout: 10000 })
  await page.waitForFunction(() => Boolean(document.querySelector('input[aria-label="邮箱"]')?.value), undefined, { timeout: 10000 })
  await page.fill('input[aria-label="当前密码"]', "Synthetic-Focus-Only-123!")
  await page.fetch("/api/v1/__qa/password-verification-scenario", {
    method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "success" }),
  })
  await page.focus('input[aria-label="用户名"]')

  const steps = []
  const focusedActions = new Map()
  for (let index = 0; index < 55; index += 1) {
    const active = await page.evaluate(() => ({
      tag: document.activeElement?.tagName?.toLowerCase() || "",
      label: document.activeElement?.getAttribute("aria-label") || document.activeElement?.innerText?.trim().replace(/\s+/g, " ") || "",
      focusVisible: document.activeElement?.matches(":focus-visible") || false,
      outline: getComputedStyle(document.activeElement).outline,
      disabled: Boolean(document.activeElement?.disabled),
    }))
    if (active.label) steps.push(active)
    const actions = ["检查占用", "更新用户名", "检查邮箱", "检查手机号", "保存联系方式"]
    if (actions.some(action => active.label.includes(action))) focusedActions.set(actions.find(action => active.label.includes(action)), active)
    if (active.label.includes("保存联系方式")) await page.screenshot({ path: `${evidenceDir}/qa22-${role.toLowerCase()}-profile-full-keyboard-contact-focus-2026-12-13.png` })
    if (active.label.includes("当前密码")) break
    await page.keyboard.press("Tab")
  }

  const expected = ["用户名", "检查占用", "更新用户名", "邮箱", "手机号", "检查邮箱", "检查手机号", "保存联系方式", "当前密码"]
  let cursor = 0
  for (const step of steps) if (step.label.includes(expected[cursor]) && ++cursor === expected.length) break
  if (cursor !== expected.length) throw new Error(`${role} profile Tab sequence incomplete ${cursor}/${expected.length}: ${JSON.stringify(steps)}`)
  for (const [name, state] of focusedActions) {
    if (!state.focusVisible || !state.outline.includes("solid")) throw new Error(`${role} ${name} focus missing: ${JSON.stringify(state)}`)
  }

  await page.keyboard.press("Tab")
  let verifyFocus
  for (let index = 0; index < 5; index += 1) {
    verifyFocus = await page.evaluate(() => ({
      text: document.activeElement?.innerText.trim(),
      focusVisible: document.activeElement?.matches(":focus-visible"),
      outline: getComputedStyle(document.activeElement).outline,
    }))
    if (verifyFocus.text === "验证密码") break
    await page.keyboard.press("Tab")
  }
  if (verifyFocus?.text !== "验证密码" || !verifyFocus.focusVisible || !verifyFocus.outline.includes("solid")) throw new Error(`${role} verification focus mismatch: ${JSON.stringify(verifyFocus)}`)
  await page.keyboard.press("Enter")
  await page.waitForSelector("text=密码验证通过", { state: "visible", timeout: 5000 })
  await page.fill('input[aria-label="新密码"]', "Synthetic-Focus-Only-123!")
  await page.keyboard.press("Tab")
  let updateFocus
  for (let index = 0; index < 4; index += 1) {
    updateFocus = await page.evaluate(() => ({
      text: document.activeElement?.innerText.trim(),
      focusVisible: document.activeElement?.matches(":focus-visible"),
      outline: getComputedStyle(document.activeElement).outline,
      disabled: Boolean(document.activeElement?.disabled),
    }))
    if (updateFocus.text === "更新密码") break
    await page.keyboard.press("Tab")
  }
  if (updateFocus?.text !== "更新密码" || !updateFocus.focusVisible || !updateFocus.outline.includes("solid") || updateFocus.disabled) throw new Error(`${role} password-update focus mismatch: ${JSON.stringify(updateFocus)}`)
  await page.screenshot({ path: `${evidenceDir}/qa22-${role.toLowerCase()}-profile-full-keyboard-password-focus-2026-12-13.png` })
  await page.fill('input[aria-label="当前密码"]', "")
  await page.fill('input[aria-label="新密码"]', "")
  results.push({ role, steps, focusedActions: Object.fromEntries(focusedActions), verifyFocus, updateFocus })
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
