const task = await taskSpace("QA-22 dashboard session expiry roles")
const page = task.page("p1")
const baseUrl = "http://127.0.0.1:5198"
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const roles = [
  ["ADMIN", 9901, "qa-admin-trend"],
  ["TEACHER", 9902, "qa-teacher-trend"],
  ["COUNSELOR", 9903, "qa-counselor-trend"],
  ["STUDENT", 9904, "qa-student-trend"],
]
const results = []

for (const [role, id, username] of roles) {
  await page.goto(baseUrl)
  await page.evaluate(({ role, id, username }) => {
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id, username, realName: `合成${role}`, role, mustChangePassword: false }))
    localStorage.setItem(`ai-summary-enabled:${id}`, "false")
  }, { role, id, username })
  await page.reload()
  await page.waitForSelector(".overview-term-trend", { state: "visible", timeout: 10000 })
  await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })
  const armed = await page.fetch("/api/v1/__qa/scenario", {
    method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "unauthorized" }),
  })
  if (!armed.ok) throw new Error(`${role} dashboard expiry scenario failed to arm: ${armed.status}`)
  await page.click("css=.overview-scope-toolbar button")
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
  if (expired.message !== "登录已过期，请重新登录" || expired.identifier !== username || expired.password !== "" ||
      expired.answer !== "" || expired.token || expired.user || !expired.captchaLoaded) {
    throw new Error(`${role} dashboard 401 recovery mismatch: ${JSON.stringify(expired)}`)
  }
  await page.evaluate(() => {
    const image = document.querySelector('img[alt="登录验证码图片"]')
    if (image) image.style.filter = "blur(8px)"
  })
  await page.screenshot({ path: `${evidenceDir}/qa22-${role.toLowerCase()}-dashboard-session-expired-2026-12-13.png` })
  results.push({ role, expired })
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
