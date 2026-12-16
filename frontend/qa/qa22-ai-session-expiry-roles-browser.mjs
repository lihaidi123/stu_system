const task = await taskSpace(2)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const results = []

for (const role of ["ADMIN", "TEACHER", "COUNSELOR"]) {
  const username = `synthetic-${role.toLowerCase()}`
  await page.goto("http://127.0.0.1:5199/")
  await page.evaluate(({ role, username }) => {
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({
      id: username, username, realName: `Synthetic ${role}`, role, mustChangePassword: false,
    }))
  }, { role, username })
  await page.reload()
  await page.waitForSelector("button.new-nav-item", { state: "visible", timeout: 10000 })
  await page.click("loc=role:button[name='概览']")
  await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })
  const armed = await fetch("http://127.0.0.1:8188/qa/expire-next-conversation-list", { method: "POST" }).then(response => response.json())
  if (!armed.success) throw new Error(`${role} expiry scenario did not arm`)
  await page.click("loc=role:button[name='AI 助手']")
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
    throw new Error(`${role} AI session-list 401 recovery mismatch: ${JSON.stringify(expired)}`)
  }
  await page.evaluate(() => {
    const image = document.querySelector('img[alt="登录验证码图片"]')
    if (image) image.style.filter = "blur(8px)"
  })
  await page.screenshot({ path: `${evidenceDir}/qa22-${role.toLowerCase()}-ai-session-expired-2026-12-13.png` })
  results.push({ role, expired })
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
