const spaceName = "QA-22 synthetic COUNSELOR profile states"
const existingSpace = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existingSpace ? await taskSpace(existingSpace.id) : await taskSpace(spaceName)
const page = task.page("p1")
const baseUrl = "http://127.0.0.1:5198"
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto(baseUrl)
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-COUNSELOR")
  localStorage.setItem("user", JSON.stringify({ id: 9903, username: "qa-counselor-trend", realName: "合成辅导员", role: "COUNSELOR" }))
  localStorage.setItem("ai-summary-enabled:9903", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })

await page.click("css=button.account-profile")
await page.waitForSelector("css=.profile-layout", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => document.querySelector('input[aria-label="邮箱"]')?.value === "counselor@example.test", undefined, { timeout: 10000 })
const loaded = await page.evaluate(() => ({
  heading: document.querySelector("h1")?.innerText,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  width: document.documentElement.scrollWidth,
  viewport: { width: innerWidth, height: innerHeight },
}))
if (loaded.heading !== "个人中心" || loaded.email !== "counselor@example.test") throw new Error("COUNSELOR profile did not load expected synthetic data")
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-populated-2026-12-11.png` })

await page.click("loc=role:button[name='概览']")
await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })
await page.fetch("/api/v1/__qa/profile-scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "delay" }) })
await page.click("css=button.account-profile")
await page.waitForSelector("css=.profile-loading-state[role='status']", { state: "visible", timeout: 5000 })
const loading = await page.evaluate(() => ({
  status: document.querySelector(".profile-loading-state")?.innerText,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
}))
if (loading.email !== "" || loading.phone !== "" || !loading.status.includes("正在读取个人资料")) throw new Error("COUNSELOR profile loading state retained old contact values")
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-loading-2026-12-11.png` })
await page.waitForFunction(() => document.querySelector('input[aria-label="邮箱"]')?.value === "counselor@example.test", undefined, { timeout: 10000 })

await page.click("loc=role:button[name='概览']")
await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })
await page.fetch("/api/v1/__qa/profile-scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "failure" }) })
await page.click("css=button.account-profile")
await page.waitForSelector("css=.page-load-error[role='alert']", { state: "visible", timeout: 10000 })
const failed = await page.evaluate(() => ({
  message: document.querySelector(".page-load-error")?.innerText,
  loading: Boolean(document.querySelector(".profile-loading-state")),
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
}))
if (!failed.message.includes("合成个人资料暂时无法读取") || failed.loading) throw new Error("COUNSELOR profile failure state did not persist as an alert")
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-failure-2026-12-11.png` })

await page.focus("body")
await page.keyboard.press("Control+Home")
let tabbedToRetry = false
for (let index = 0; index < 45; index += 1) {
  await page.keyboard.press("Tab")
  tabbedToRetry = await page.evaluate(() => document.activeElement === document.querySelector(".page-load-error button"))
  if (tabbedToRetry) break
}
if (!tabbedToRetry) throw new Error("COUNSELOR keyboard traversal did not reach profile retry")
const retryFocus = await page.evaluate(() => ({
  label: document.activeElement.innerText.trim(),
  outline: getComputedStyle(document.activeElement).outline,
  outlineOffset: getComputedStyle(document.activeElement).outlineOffset,
}))
if (!retryFocus.outline.includes("solid 2px")) throw new Error(`COUNSELOR retry focus is not visible: ${retryFocus.outline}`)
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-retry-keyboard-2026-12-11.png` })
await page.keyboard.press("Enter")
await page.waitForSelector("css=.page-load-error[role='alert']", { state: "hidden", timeout: 10000 })
await page.waitForFunction(() => document.querySelector('input[aria-label="邮箱"]')?.value === "counselor@example.test", undefined, { timeout: 10000 })
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-recovered-2026-12-11.png` })

await page.fill('input[aria-label="邮箱"]', "not-an-email")
await page.click("loc=role:button[name='保存联系方式']")
await page.waitForSelector("css=.toast-card[role='alert']", { state: "visible", timeout: 10000 })
const contactFailure = await page.evaluate(() => ({
  message: document.querySelector(".toast-card[role='alert']")?.innerText,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  role: JSON.parse(localStorage.getItem("user")).role,
}))
if (contactFailure.email !== "not-an-email" || !contactFailure.message.includes("合成联系方式校验失败")) throw new Error("COUNSELOR contact failure did not preserve input and show the server message")
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-contact-error-2026-12-11.png` })

await page.fill('input[aria-label="当前密码"]', "synthetic-only")
await page.click("loc=role:button[name='验证密码']")
await page.waitForSelector("text=合成敏感操作验证已锁定", { state: "visible", timeout: 10000 })
await page.fill('input[aria-label="当前密码"]', "")
const passwordLock = await page.evaluate(() => ({
  message: [...document.querySelectorAll(".toast-card")].map(node => node.innerText).find(text => text.includes("合成敏感操作验证已锁定")),
  passwordValue: document.querySelector('input[aria-label="当前密码"]')?.value,
  tokenRetained: localStorage.getItem("token") === "synthetic-COUNSELOR",
}))
if (!passwordLock.message || passwordLock.passwordValue !== "" || !passwordLock.tokenRetained) throw new Error("COUNSELOR password lock state did not preserve safe session behavior")
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-password-lock-2026-12-11.png` })

console.log(JSON.stringify({ taskSpaceId: task.spaceId, loaded, loading, failed, retryFocus, contactFailure, passwordLock }, null, 2))
