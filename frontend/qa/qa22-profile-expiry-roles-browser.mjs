const spaceName = "QA-22 four-role profile session expiry"
const existingSpace = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existingSpace ? await taskSpace(existingSpace.id) : await taskSpace(spaceName)
const page = task.page("p1")
const baseUrl = "http://127.0.0.1:5198"
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const roles = [
  { role: "ADMIN", id: 9901, username: "qa-admin-trend" },
  { role: "TEACHER", id: 9902, username: "qa-teacher-trend" },
  { role: "COUNSELOR", id: 9903, username: "qa-counselor-trend" },
  { role: "STUDENT", id: 9904, username: "qa-student-trend" },
]
const results = []

await page.goto(baseUrl)
for (const item of roles) {
  await page.evaluate(({ role, id, username }) => {
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id, username, realName: `合成${role}`, role }))
    localStorage.setItem(`ai-summary-enabled:${id}`, "false")
  }, item)
  await page.reload()
  await page.waitForSelector("loc=role:button[name='刷新概览']", { state: "visible", timeout: 10000 })
  await page.fetch("/api/v1/__qa/profile-scenario", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "expired" }) })
  await page.click("css=button.account-profile")
  await page.waitForSelector('input[aria-label="用户名或学号 / 工号"]', { state: "visible", timeout: 10000 })
  await page.waitForFunction(() => document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0, undefined, { timeout: 10000 })
  const state = await page.evaluate(() => ({
    token: localStorage.getItem("token"),
    user: localStorage.getItem("user"),
    identifier: document.querySelector('input[aria-label="用户名或学号 / 工号"]')?.value,
    password: document.querySelector('input[aria-label="密码"]')?.value,
    answer: document.querySelector('input[aria-label="验证码"]')?.value,
    expiry: document.querySelector('[role="alert"]')?.innerText,
    captchaLoaded: document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0,
  }))
  if (state.token !== null || state.user !== null || state.identifier !== item.username || state.password !== "" || state.answer !== "" || !state.expiry?.includes("登录已过期") || !state.captchaLoaded) throw new Error(`${item.role} profile 401 recovery violated session state`) 
  await page.evaluate(() => { const image = document.querySelector('img[alt="登录验证码图片"]'); if (image) image.style.filter = "blur(8px)" })
  await page.screenshot({ path: `${evidenceDir}/qa22-${item.role.toLowerCase()}-profile-session-expired-2026-12-11.png` })
  await page.evaluate(() => { const image = document.querySelector('img[alt="登录验证码图片"]'); if (image) image.style.filter = "" })
  results.push({ role: item.role, identifierRetained: state.identifier, passwordCleared: state.password === "", answerCleared: state.answer === "", expiryVisible: true, captchaLoaded: state.captchaLoaded })
}

console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
