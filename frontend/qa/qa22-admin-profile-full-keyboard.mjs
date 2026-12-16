const task = await taskSpace("QA-22 ADMIN profile full keyboard")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩管理']", { state: "visible", timeout: 10000 })
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => Boolean(document.querySelector('input[aria-label="邮箱"]')?.value), undefined, { timeout: 10000 })
await page.fetch("/api/v1/__qa/password-verification-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "success" }),
})
await page.fill('input[aria-label="当前密码"]', "Synthetic-Focus-Only-123!")
await page.focus('input[aria-label="用户名"]')

const steps = []
const actions = new Map()
for (let i = 0; i < 55; i += 1) {
  const active = await page.evaluate(() => ({
    tag: document.activeElement?.tagName?.toLowerCase() || "",
    label: document.activeElement?.getAttribute("aria-label") || document.activeElement?.innerText?.trim().replace(/\s+/g, " ") || "",
    focusVisible: document.activeElement?.matches(":focus-visible") || false,
    outline: getComputedStyle(document.activeElement).outline,
    disabled: Boolean(document.activeElement?.disabled),
  }))
  if (active.label) steps.push(active)
  const buttons = ["检查占用", "更新用户名", "检查邮箱", "检查手机号", "保存联系方式"]
  if (buttons.some(name => active.label.includes(name))) actions.set(buttons.find(name => active.label.includes(name)), active)
  if (active.label.includes("保存联系方式")) await page.screenshot({ path: `${evidenceDir}/qa22-admin-profile-full-keyboard-contact-focus-2026-12-13.png` })
  if (active.label.includes("当前密码")) break
  await page.keyboard.press("Tab")
}
const expected = ["用户名", "检查占用", "更新用户名", "邮箱", "手机号", "检查邮箱", "检查手机号", "保存联系方式", "当前密码"]
let cursor = 0
for (const step of steps) if (step.label.includes(expected[cursor]) && ++cursor === expected.length) break
if (cursor !== expected.length) throw new Error(`ADMIN profile Tab order incomplete ${cursor}/${expected.length}: ${JSON.stringify(steps)}`)
for (const [name, state] of actions) if (!state.focusVisible || !state.outline.includes("solid")) throw new Error(`${name} focus missing: ${JSON.stringify(state)}`)

await page.keyboard.press("Tab")
let verifyFocus
for (let i = 0; i < 5; i += 1) {
  verifyFocus = await page.evaluate(() => ({ text: document.activeElement?.innerText.trim(), focusVisible: document.activeElement?.matches(":focus-visible"), outline: getComputedStyle(document.activeElement).outline }))
  if (verifyFocus.text === "验证密码") break
  await page.keyboard.press("Tab")
}
if (verifyFocus?.text !== "验证密码" || !verifyFocus.focusVisible || !verifyFocus.outline.includes("solid")) throw new Error(`ADMIN verify action focus mismatch: ${JSON.stringify(verifyFocus)}`)
await page.keyboard.press("Enter")
await page.waitForSelector("text=密码验证通过", { state: "visible", timeout: 5000 })
await page.fill('input[aria-label="新密码"]', "Synthetic-Focus-Only-123!")
await page.keyboard.press("Tab")
let updateFocus
for (let i = 0; i < 4; i += 1) {
  updateFocus = await page.evaluate(() => ({ text: document.activeElement?.innerText.trim(), focusVisible: document.activeElement?.matches(":focus-visible"), outline: getComputedStyle(document.activeElement).outline, disabled: Boolean(document.activeElement?.disabled) }))
  if (updateFocus.text === "更新密码") break
  await page.keyboard.press("Tab")
}
if (updateFocus?.text !== "更新密码" || !updateFocus.focusVisible || !updateFocus.outline.includes("solid") || updateFocus.disabled) throw new Error(`ADMIN password update action focus mismatch: ${JSON.stringify(updateFocus)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-profile-full-keyboard-password-focus-2026-12-13.png` })
await page.fill('input[aria-label="当前密码"]', "")
await page.fill('input[aria-label="新密码"]', "")
console.log(JSON.stringify({ taskSpaceId: task.spaceId, steps, focusedActions: Object.fromEntries(actions), verifyFocus, updateFocus }, null, 2))
