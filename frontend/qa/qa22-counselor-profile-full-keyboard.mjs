const task = await taskSpace("QA-22 COUNSELOR profile full keyboard")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-COUNSELOR")
  localStorage.setItem("user", JSON.stringify({ id: 9903, username: "qa-counselor-trend", realName: "合成辅导员", role: "COUNSELOR", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9903", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='合成辅导员']", { state: "visible", timeout: 10000 })
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => document.querySelector('input[aria-label="邮箱"]')?.value === "counselor@example.test", undefined, { timeout: 10000 })
await page.fetch("/api/v1/__qa/password-verification-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "success" }),
})
await page.fill('input[aria-label="当前密码"]', "synthetic-focus-only")
await page.focus('input[aria-label="用户名"]')

const steps = []
const focusTargets = new Map()
for (let index = 0; index < 55; index += 1) {
  const active = await page.evaluate(() => {
    const node = document.activeElement
    const tag = node?.tagName?.toLowerCase() || ""
    const label = node?.getAttribute("aria-label") || node?.innerText?.trim().replace(/\s+/g, " ") || ""
    const style = getComputedStyle(node)
    return {
      tag, label,
      focusVisible: node?.matches(":focus-visible") || false,
      outline: style?.outline || "",
      disabled: Boolean(node?.disabled),
    }
  })
  if (active.label) steps.push(active)
  const targets = ["检查占用", "更新用户名", "检查邮箱", "检查手机号", "保存联系方式"]
  if (targets.some(target => active.label.includes(target))) focusTargets.set(targets.find(target => active.label.includes(target)), active)
  if (active.label.includes("保存联系方式")) await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-full-keyboard-contact-focus-2026-12-13.png` })
  if (active.label.includes("当前密码")) break
  await page.keyboard.press("Tab")
}

const expectedOrder = ["用户名", "检查占用", "更新用户名", "邮箱", "手机号", "检查邮箱", "检查手机号", "保存联系方式", "当前密码"]
let cursor = 0
for (const step of steps) {
  if (step.label.includes(expectedOrder[cursor])) cursor += 1
  if (cursor === expectedOrder.length) break
}
if (cursor !== expectedOrder.length) throw new Error(`COUNSELOR profile keyboard sequence incomplete (${cursor}/${expectedOrder.length}): ${JSON.stringify(steps)}`)
for (const [name, state] of focusTargets) {
  if (!state.focusVisible || !state.outline.includes("solid")) throw new Error(`${name} focus not visibly indicated: ${JSON.stringify(state)}`)
}
await page.keyboard.press("Tab")
let verificationFocus
for (let index = 0; index < 5; index += 1) {
  verificationFocus = await page.evaluate(() => ({
    text: document.activeElement?.innerText.trim(),
    outline: getComputedStyle(document.activeElement).outline,
    focusVisible: document.activeElement?.matches(":focus-visible"),
  }))
  if (verificationFocus.text === "验证密码") break
  await page.keyboard.press("Tab")
}
if (verificationFocus?.text !== "验证密码" || !verificationFocus.focusVisible || !verificationFocus.outline.includes("solid")) {
  throw new Error(`Password verification action not keyboard-visible: ${JSON.stringify(verificationFocus)}`)
}
await page.keyboard.press("Enter")
await page.waitForSelector("text=密码验证通过", { state: "visible", timeout: 5000 })
await page.fill('input[aria-label="新密码"]', "Synthetic-Focus-Only-123!")
await page.keyboard.press("Tab")
let updateFocus
for (let index = 0; index < 4; index += 1) {
  updateFocus = await page.evaluate(() => ({
    text: document.activeElement?.innerText.trim(),
    outline: getComputedStyle(document.activeElement).outline,
    focusVisible: document.activeElement?.matches(":focus-visible"),
    disabled: Boolean(document.activeElement?.disabled),
  }))
  if (updateFocus.text === "更新密码") break
  await page.keyboard.press("Tab")
}
if (updateFocus?.text !== "更新密码" || !updateFocus.focusVisible || !updateFocus.outline.includes("solid") || updateFocus.disabled) {
  throw new Error(`Password update action not keyboard-visible/enabled after synthetic verification: ${JSON.stringify(updateFocus)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-full-keyboard-password-focus-2026-12-13.png` })
await page.fill('input[aria-label="当前密码"]', "")
await page.fill('input[aria-label="新密码"]', "")
const result = { taskSpaceId: task.spaceId, steps, focusedActions: Object.fromEntries(focusTargets), verificationFocus, updateFocus }
console.log(JSON.stringify(result, null, 2))
