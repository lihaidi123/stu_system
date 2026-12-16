const task = await taskSpace(33)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const before = await page.evaluate(() => ({
  heading: document.querySelector("h1")?.innerText || "",
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  token: localStorage.getItem("token"),
}))
if (before.heading !== "我的成绩" || before.role !== "STUDENT" || before.token !== "synthetic-STUDENT") {
  throw new Error(`STUDENT baseline state not loaded: ${JSON.stringify(before)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-student-ai-session-before-expiry-2026-12-12.png` })
const expirySetup = await fetch("http://127.0.0.1:8188/qa/expire-next-conversation-list", { method: "POST" }).then(response => response.json())
if (!expirySetup.success) throw new Error(`Unable to arm synthetic AI expiry: ${JSON.stringify(expirySetup)}`)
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
if (expired.message !== "登录已过期，请重新登录" || expired.identifier !== "synthetic-student" || expired.password !== "" ||
    expired.answer !== "" || expired.token || expired.user || !expired.captchaLoaded) {
  throw new Error(`STUDENT AI session-list 401 recovery mismatch: ${JSON.stringify(expired)}`)
}
await page.evaluate(() => {
  const image = document.querySelector('img[alt="登录验证码图片"]')
  if (image) image.style.filter = "blur(8px)"
})
await page.screenshot({ path: `${evidenceDir}/qa22-student-ai-session-expired-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, expired }, null, 2))
