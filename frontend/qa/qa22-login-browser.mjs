const spaceName = "QA-22 synthetic CAPTCHA login and four roles"
const existingSpace = (await listTaskSpaces()).find(space => space.name === spaceName && space.ownership === "agent")
const task = existingSpace ? await taskSpace(existingSpace.id) : await taskSpace(spaceName)
const page = task.page("p1")
const baseUrl = "http://localhost:5200"
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const roles = [
  { role: "ADMIN", id: 9901, label: "合成管理员", menu: ["账户", "学生档案", "教学资料", "成绩管理"] },
  { role: "TEACHER", id: 9902, label: "合成教师", menu: ["成绩录入", "学生成绩"] },
  { role: "COUNSELOR", id: 9903, label: "合成辅导员", menu: ["班级学生", "班级成绩"] },
  { role: "STUDENT", id: 9904, label: "合成学生", menu: ["我的成绩"] },
]

await page.goto(baseUrl)
const currentLoginVisible = await page.evaluate(() => Boolean(document.querySelector('input[aria-label="用户名或学号 / 工号"]')))
if (!currentLoginVisible) {
  const existingToken = await page.evaluate(() => localStorage.getItem("token"))
  if (!existingToken?.startsWith("synthetic-")) throw new Error("The login test origin contains a non-synthetic authenticated session")
  await page.click("css=button.header-avatar")
  await page.click("text=退出登录")
}
await page.waitForSelector('input[aria-label="用户名或学号 / 工号"]', { state: "visible", timeout: 10000 })
await page.waitForFunction(() => document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0, undefined, { timeout: 10000 })

await page.focus("body")
await page.keyboard.press("Control+Home")
const tabOrder = []
let reachedSubmit = false
for (let index = 0; index < 16; index += 1) {
  await page.keyboard.press("Tab")
  const step = await page.evaluate(() => ({
    label: document.activeElement.getAttribute("aria-label") || document.activeElement.innerText.trim(),
    submit: Boolean(document.activeElement.closest(".login-submit")),
  }))
  tabOrder.push(step.label)
  if (step.submit) {
    reachedSubmit = true
    break
  }
}
if (!reachedSubmit || tabOrder.slice(0, 5).join("|") !== "用户名或学号 / 工号|密码|验证码|刷新验证码|进入系统") throw new Error(`Unexpected login keyboard order: ${tabOrder.join(" -> ")}`)
await page.evaluate(() => { const image = document.querySelector('img[alt="登录验证码图片"]'); if (image) image.style.filter = "blur(8px)" })
await page.screenshot({ path: `${evidenceDir}/qa22-login-keyboard-submit-order-2026-12-11.png` })
await page.evaluate(() => { const image = document.querySelector('img[alt="登录验证码图片"]'); if (image) image.style.filter = "" })

const challengeBefore = await page.evaluate(() => document.querySelector('img[alt="登录验证码图片"]')?.src)
await page.fill('input[aria-label="用户名或学号 / 工号"]', "qa-invalid-login")
await page.fill('input[aria-label="密码"]', "synthetic-wrong-password")
await page.fill('input[aria-label="验证码"]', "QA135")
await page.click("loc=role:button[name='进入系统']")
await page.waitForSelector("text=账号或密码无效", { state: "visible", timeout: 10000 })
await page.waitForFunction(({ oldSrc }) => {
  const image = document.querySelector('img[alt="登录验证码图片"]')
  return image?.naturalWidth > 0 && image.src !== oldSrc &&
    document.querySelector('input[aria-label="密码"]')?.value === '' &&
    document.querySelector('input[aria-label="验证码"]')?.value === ''
}, { oldSrc: challengeBefore }, { timeout: 10000 })
const rejected = await page.evaluate(() => ({
  message: document.querySelector('[role="alert"]')?.innerText,
  identifier: document.querySelector('input[aria-label="用户名或学号 / 工号"]')?.value,
  password: document.querySelector('input[aria-label="密码"]')?.value,
  captchaAnswer: document.querySelector('input[aria-label="验证码"]')?.value,
  imageLoaded: document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0,
  token: localStorage.getItem("token"),
}))
if (rejected.identifier !== "qa-invalid-login" || rejected.password !== "" || rejected.captchaAnswer !== "" || !rejected.imageLoaded || rejected.token) throw new Error("Invalid login did not preserve safe recovery state")
await page.evaluate(() => { const image = document.querySelector('img[alt="登录验证码图片"]'); if (image) image.style.filter = "blur(8px)" })
await page.screenshot({ path: `${evidenceDir}/qa22-login-invalid-credentials-recovery-2026-12-11.png` })
await page.evaluate(() => { const image = document.querySelector('img[alt="登录验证码图片"]'); if (image) image.style.filter = "" })

const roleResults = []
for (const item of roles) {
  await page.fill('input[aria-label="用户名或学号 / 工号"]', `qa-${item.role.toLowerCase()}-login`)
  await page.fill('input[aria-label="密码"]', "synthetic-password")
  await page.fill('input[aria-label="验证码"]', "QA135")
  await page.click("loc=role:button[name='进入系统']")
  await page.waitForSelector(`loc=role:button[name='${item.label}']`, { state: "visible", timeout: 10000 })
  await page.waitForFunction(() => Boolean(document.querySelector(".overview-updated")) && document.querySelector(".metric strong")?.innerText !== "—", undefined, { timeout: 10000 })
  const workspace = await page.evaluate(({ role, id }) => ({
    token: localStorage.getItem("token"),
    user: JSON.parse(localStorage.getItem("user") || "null"),
    navigation: [...document.querySelectorAll(".new-nav-item")].map(node => node.innerText.trim()),
  }), item)
  if (workspace.token !== `synthetic-${item.role}` || workspace.user?.role !== item.role || !item.menu.every(label => workspace.navigation.includes(label))) throw new Error(`${item.role} login did not open the expected workspace`)
  await page.screenshot({ path: `${evidenceDir}/qa22-${item.role.toLowerCase()}-login-success-synthetic-2026-12-11.png` })
  roleResults.push({ role: item.role, navigation: workspace.navigation })

  await page.click("css=button.header-avatar")
  await page.click("text=退出登录")
  await page.waitForSelector('input[aria-label="用户名或学号 / 工号"]', { state: "visible", timeout: 10000 })
  await page.waitForFunction(() => document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0, undefined, { timeout: 10000 })
}

console.log(JSON.stringify({ taskSpaceId: task.spaceId, tabOrder, rejected, roleResults }, null, 2))
