const task = await taskSpace(12)
const page = task.page("p1")
await page.goto("http://127.0.0.1:5198/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩管理']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩管理']")
await page.waitForFunction(() => document.querySelectorAll(".grade-record-table tbody tr").length === 1, undefined, { timeout: 10000 })
await page.fetch("/api/v1/__qa/grade-write-scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "expired" }) })
await page.fill("css=.grade-form input.el-select__input >> nth=0", "SYN-TEACHER-01")
await page.waitForSelector("loc=role:option[name='SYN-TEACHER-01 · 合成授权学生']", { state: "visible", timeout: 5000 })
await page.click("loc=role:option[name='SYN-TEACHER-01 · 合成授权学生']")
await page.click("css=.grade-form .el-select >> nth=1")
await page.click("loc=role:option[name='目录合成课程']")
await page.click("css=.grade-form .el-select >> nth=2")
await page.click("loc=role:option[name='2025-2026 第二学期']")
await page.fill("css=.grade-form input.el-input__inner >> nth=0", "91")
await page.fill("css=.grade-form input.el-input__inner >> nth=1", "3")
await page.click("loc=role:button[name='保存成绩']")
await page.waitForSelector('input[aria-label="用户名或学号 / 工号"]', { state: "visible", timeout: 10000 })
await page.waitForFunction(() => document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0, undefined, { timeout: 10000 })
const state = await page.evaluate(() => ({
  message: document.querySelector('[role="alert"]')?.innerText || "",
  identifier: document.querySelector('input[aria-label="用户名或学号 / 工号"]')?.value,
  password: document.querySelector('input[aria-label="密码"]')?.value,
  answer: document.querySelector('input[aria-label="验证码"]')?.value,
  token: localStorage.getItem("token"),
  user: localStorage.getItem("user"),
  captchaLoaded: document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0,
  viewport: { width: innerWidth, height: innerHeight },
}))
if (state.message !== "登录已过期，请重新登录" || state.identifier !== "qa-admin-trend" || state.password !== "" ||
    state.answer !== "" || state.token || state.user || !state.captchaLoaded) {
  throw new Error(`ADMIN grade-write 401 recovery mismatch: ${JSON.stringify(state)}`)
}
await page.evaluate(() => {
  const image = document.querySelector('img[alt="登录验证码图片"]')
  if (image) image.style.filter = "blur(8px)"
})
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state/qa22-admin-grade-write-session-expired-2026-12-13.png" })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, state }, null, 2))
