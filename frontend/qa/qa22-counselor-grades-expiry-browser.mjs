const spaceName = "QA-22 COUNSELOR grade-list session expiry"
const found = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = found ? await taskSpace(found.id) : await taskSpace(spaceName)
const page = task.page("p1")
const baseUrl = "http://127.0.0.1:5198"
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
await page.goto(baseUrl)
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-COUNSELOR")
  localStorage.setItem("user", JSON.stringify({ id: 9903, username: "qa-counselor-expiry", realName: "合成辅导员", role: "COUNSELOR" }))
})
await page.reload()
await page.waitForSelector("loc=role:button[name='班级成绩']", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => document.querySelectorAll(".overview-term-trend tbody tr").length === 2, undefined, { timeout: 10000 })
await page.click("loc=role:button[name='班级成绩']")
await page.waitForFunction(() => document.querySelectorAll(".grade-record-table tbody tr").length === 1, undefined, { timeout: 10000 })
const populated = await page.evaluate(() => ({
  heading: [...document.querySelectorAll("h1,h2")].map(node => node.innerText).join(" | "),
  row: document.querySelector(".grade-record-table tbody tr")?.innerText,
  user: JSON.parse(localStorage.getItem("user") || "null"),
  viewport: { width: innerWidth, height: innerHeight },
  documentWidth: document.documentElement.scrollWidth,
}))
if (!populated.heading.includes("班级成绩") || !populated.row?.includes("合成授权学生")) throw new Error(`COUNSELOR grade page did not load: ${JSON.stringify(populated)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-grades-before-session-expiry-2026-12-12.png` })
await page.evaluate(() => localStorage.setItem("token", "synthetic-expired-session"))
await page.click("loc=role:button[name='筛选']")
await page.waitForSelector('input[aria-label="用户名或学号 / 工号"]', { state: "visible", timeout: 10000 })
await page.waitForFunction(() => document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0, undefined, { timeout: 10000 })
const expired = await page.evaluate(() => ({
  message: document.querySelector('[role="alert"]')?.innerText,
  identifier: document.querySelector('input[aria-label="用户名或学号 / 工号"]')?.value,
  password: document.querySelector('input[aria-label="密码"]')?.value,
  answer: document.querySelector('input[aria-label="验证码"]')?.value,
  token: localStorage.getItem("token"),
  user: localStorage.getItem("user"),
  captchaLoaded: document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0,
  viewport: { width: innerWidth, height: innerHeight },
}))
if (expired.message !== "登录已过期，请重新登录" || expired.identifier !== "qa-counselor-trend" || expired.password !== "" || expired.answer !== "" || expired.token || expired.user || !expired.captchaLoaded) throw new Error(`COUNSELOR grade 401 recovery mismatch: ${JSON.stringify(expired)}`)
await page.evaluate(() => { const image = document.querySelector('img[alt="登录验证码图片"]'); if (image) image.style.filter = "blur(8px)" })
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-grades-session-expired-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, populated, expired }, null, 2))
