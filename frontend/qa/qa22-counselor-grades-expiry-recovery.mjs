const spaceName = "QA-22 COUNSELOR grade-list session expiry"
const found = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
if (!found) throw new Error("Expected task-owned TaskSpace was not found; refusing to create a replacement")
const task = await taskSpace(found.id)
const page = task.page("p1")
const state = await page.evaluate(() => ({
  message: document.querySelector('[role="alert"]')?.innerText,
  identifier: document.querySelector('input[aria-label="用户名或学号 / 工号"]')?.value,
  password: document.querySelector('input[aria-label="密码"]')?.value,
  answer: document.querySelector('input[aria-label="验证码"]')?.value,
  token: localStorage.getItem("token"),
  user: localStorage.getItem("user"),
  captchaLoaded: document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0,
  viewport: { width: innerWidth, height: innerHeight },
}))
if (state.message !== "登录已过期，请重新登录" || state.identifier !== "qa-counselor-trend" || state.password !== "" || state.answer !== "" || state.token || state.user || !state.captchaLoaded) throw new Error(`Session recovery mismatch: ${JSON.stringify(state)}`)
await page.evaluate(() => { const image = document.querySelector('img[alt="登录验证码图片"]'); if (image) image.style.filter = "blur(8px)" })
await page.screenshot({ path: "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state/qa22-counselor-grades-session-expired-2026-12-12.png" })
console.log(JSON.stringify({ taskSpaceId:task.spaceId, state }, null, 2))
