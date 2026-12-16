const task = await taskSpace("QA-22 ADMIN account-list expiry")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198/")
await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='账户']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='账户']")
await page.waitForFunction(() => [...document.querySelectorAll(".account-table-scroll tbody tr")].some(row => row.innerText.includes("SYN-ADMIN-STUDENT-ACCOUNT")), undefined, { timeout: 10000 })
const before = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  rows: [...document.querySelectorAll(".account-table-scroll tbody tr")].filter(row => row.innerText.trim()).length,
  tokenPresent: Boolean(localStorage.getItem("token")),
}))
if (before.role !== "ADMIN" || before.rows < 1 || !before.tokenPresent) throw new Error(`ADMIN account directory not populated: ${JSON.stringify(before)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-accounts-before-session-expiry-2026-12-13.png` })
const armed = await page.fetch("/api/v1/__qa/account-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "expired" }),
})
if (!armed.ok) throw new Error("Could not arm ADMIN account-list 401")
const keyword = '.filter-toolbar input[placeholder^="搜索学号"]'
await page.fill(keyword, "synthetic")
await page.press(keyword, "Enter")
await page.waitForSelector('input[aria-label="用户名或学号 / 工号"]', { state: "visible", timeout: 10000 })
await page.waitForFunction(() => document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0, undefined, { timeout: 10000 })
const expired = await page.evaluate(() => ({
  message: document.querySelector('[role="alert"]')?.innerText || "",
  identifier: document.querySelector('input[aria-label="用户名或学号 / 工号"]')?.value,
  password: document.querySelector('input[aria-label="密码"]')?.value,
  answer: document.querySelector('input[aria-label="验证码"]')?.value,
  token: localStorage.getItem("token"),
  user: localStorage.getItem("user"),
  captchaLoaded: document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0,
  viewport: { width: innerWidth, height: innerHeight },
}))
if (expired.message !== "登录已过期，请重新登录" || expired.identifier !== "qa-admin-trend" || expired.password !== "" || expired.answer !== "" || expired.token || expired.user || !expired.captchaLoaded) {
  throw new Error(`ADMIN account-list 401 recovery mismatch: ${JSON.stringify(expired)}`)
}
await page.evaluate(() => {
  const image = document.querySelector('img[alt="登录验证码图片"]')
  if (image) image.style.filter = "blur(8px)"
})
await page.screenshot({ path: `${evidenceDir}/qa22-admin-accounts-session-expired-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, expired }, null, 2))
