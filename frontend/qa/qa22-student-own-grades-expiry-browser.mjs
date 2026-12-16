const task = await taskSpace("QA-22 STUDENT own-grades session expiry")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.goto("http://127.0.0.1:5198/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-STUDENT")
  localStorage.setItem("user", JSON.stringify({ id: 9904, username: "qa-student-trend", realName: "合成学生", role: "STUDENT", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9904", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='我的成绩']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='我的成绩']")
await page.waitForFunction(() => [...document.querySelectorAll(".grade-record-table tbody tr")].filter(row => row.innerText.trim()).length === 1, undefined, { timeout: 10000 })
const before = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  rows: [...document.querySelectorAll(".grade-record-table tbody tr")].filter(row => row.innerText.trim()).length,
}))
if (before.role !== "STUDENT" || before.rows !== 1) throw new Error(`Student own-grade page not populated: ${JSON.stringify(before)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-own-grades-before-session-expiry-2026-12-13.png` })
const armed = await page.fetch("/api/v1/__qa/grade-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "expired" }),
})
if (!armed.ok) throw new Error("Could not arm Student grade-list expiry")
await page.click("css=.grade-filters button")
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
if (expired.message !== "登录已过期，请重新登录" || expired.identifier !== "qa-student-trend" || expired.password !== "" ||
    expired.answer !== "" || expired.token || expired.user || !expired.captchaLoaded) throw new Error(`Student grade expiry recovery mismatch: ${JSON.stringify(expired)}`)
await page.evaluate(() => {
  const image = document.querySelector('img[alt="登录验证码图片"]')
  if (image) image.style.filter = "blur(8px)"
})
await page.screenshot({ path: `${evidenceDir}/qa22-student-own-grades-session-expired-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, expired }, null, 2))
