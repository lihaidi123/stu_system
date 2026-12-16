const task = await taskSpace(4)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
await page.fetch("/api/v1/__qa/force-password-change", { method: "POST" })
await page.fill('input[aria-label="当前临时密码"]', "synthetic-current-password")
await page.fill('input[aria-label="新密码"]', "Synth-Teacher-2026!")
await page.fill('input[aria-label="再次输入新密码"]', "Synth-Teacher-2026!")
await page.click("loc=role:button[name='更新密码']")
await page.waitForSelector('input[aria-label="用户名或学号 / 工号"]', { state: "visible", timeout: 10000 })
const afterChange = await page.evaluate(() => ({
  message: document.querySelector('[role="alert"]')?.innerText || document.body.innerText,
  token: localStorage.getItem("token"),
  user: localStorage.getItem("user"),
  passwordInputs: document.querySelectorAll('input[type="password"]').length,
  captchaLoaded: document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0,
}))
if (afterChange.token || afterChange.user || afterChange.passwordInputs !== 1 || !afterChange.captchaLoaded || !afterChange.message.includes("初始密码已更新")) throw new Error(`Successful forced password change did not clear session and return to login safely: ${JSON.stringify(afterChange)}`)
await page.evaluate(() => { const image = document.querySelector('img[alt="登录验证码图片"]'); if (image) image.style.filter = "blur(8px)" })
await page.screenshot({ path: `${evidenceDir}/qa22-forced-password-success-logout-2026-12-12.png` })
await page.evaluate(() => { const image = document.querySelector('img[alt="登录验证码图片"]'); if (image) image.style.filter = "" })
await page.fill('input[aria-label="用户名或学号 / 工号"]', "qa-teacher-login")
await page.fill('input[aria-label="密码"]', "Synth-Teacher-2026!")
await page.fill('input[aria-label="验证码"]', "QA135")
await page.click("loc=role:button[name='进入系统']")
await page.waitForSelector("loc=role:button[name='合成教师']", { state: "visible", timeout: 10000 })
const relogin = await page.evaluate(() => ({
  token: localStorage.getItem("token"),
  user: JSON.parse(localStorage.getItem("user") || "null"),
  mustChangePassword: document.querySelector(".forced-password-form") !== null,
  navigation: [...document.querySelectorAll(".new-nav-item")].map(node => node.innerText.trim()),
  width: document.documentElement.scrollWidth,
  viewport: { width: innerWidth, height: innerHeight },
}))
if (relogin.token !== "synthetic-TEACHER" || relogin.user?.role !== "TEACHER" || relogin.user?.mustChangePassword || relogin.mustChangePassword || !relogin.navigation.includes("成绩录入")) throw new Error(`New-password re-login did not enter TEACHER workspace: ${JSON.stringify(relogin)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-forced-password-relogin-new-password-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, afterChange, relogin }, null, 2))
