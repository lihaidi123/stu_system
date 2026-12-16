const task = await taskSpace("QA-22 COUNSELOR student-list session expiry")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5198")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-COUNSELOR")
  localStorage.setItem("user", JSON.stringify({ id: 9903, username: "qa-counselor-student-expiry", realName: "合成辅导员", role: "COUNSELOR" }))
})
await page.reload()
await page.waitForSelector("loc=role:button[name='合成辅导员']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='班级学生']")
await page.waitForFunction(() => document.querySelectorAll(".student-directory tbody tr").length === 2, undefined, { timeout: 10000 })
const populated = await page.evaluate(() => ({
  rows: [...document.querySelectorAll(".student-directory tbody tr")].map(row => row.innerText),
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  viewport: { width: innerWidth, height: innerHeight },
}))
if (populated.role !== "COUNSELOR" || !populated.rows.some(row => row.includes("SYN-TEACHER-01"))) {
  throw new Error(`COUNSELOR student directory failed to load fixture rows: ${JSON.stringify(populated)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-students-before-session-expiry-2026-12-12.png` })
await page.fetch("/api/v1/__qa/student-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "expired" }),
})
await page.click("loc=role:button[name='筛选']")
await page.waitForSelector('input[aria-label="用户名或学号 / 工号"]', { state: "visible", timeout: 10000 })
await page.waitForFunction(() => document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0, undefined, { timeout: 10000 })
const expired = await page.evaluate(() => ({
  message: document.querySelector('[role="alert"]')?.innerText || "",
  identifier: document.querySelector('input[aria-label="用户名或学号 / 工号"]')?.value,
  password: document.querySelector('input[aria-label="密码"]')?.value,
  captchaAnswer: document.querySelector('input[aria-label="验证码"]')?.value,
  token: localStorage.getItem("token"),
  user: localStorage.getItem("user"),
  captchaLoaded: document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0,
  viewport: { width: innerWidth, height: innerHeight },
}))
if (expired.message !== "登录已过期，请重新登录" || expired.identifier !== "qa-counselor-trend" || expired.password !== "" ||
    expired.captchaAnswer !== "" || expired.token || expired.user || !expired.captchaLoaded) {
  throw new Error(`COUNSELOR student-list 401 recovery mismatch: ${JSON.stringify(expired)}`)
}
await page.evaluate(() => {
  const image = document.querySelector('img[alt="登录验证码图片"]')
  if (image) image.style.filter = "blur(8px)"
})
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-students-session-expired-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, populated, expired }, null, 2))
