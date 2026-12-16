import { createHmac, randomUUID } from "node:crypto"

const task = await taskSpace("QA-22 TEACHER password rotation then human CAPTCHA login")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const currentPassword = "Replacement!345"
const newPassword = "BrowserLogin!678"
const secret = "stage-4-integration-secret-at-least-32-bytes"
const now = Math.floor(Date.now() / 1000)
const header = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url")
const claims = Buffer.from(JSON.stringify({ sub: "3", username: "teacher-new", role: "TEACHER", version: 2, studentId: null,
  jti: randomUUID(), iat: now, exp: now + 3600 })).toString("base64url")
const unsigned = `${header}.${claims}`
const oldBearer = `${unsigned}.${createHmac("sha256", secret).update(unsigned).digest("base64url")}`

await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.goto("http://127.0.0.1:5222/")
await page.evaluate(token => {
  localStorage.setItem("token", token)
  localStorage.setItem("user", JSON.stringify({ id: "3", username: "teacher-new", realName: "Stage 4 Test TEACHER", role: "TEACHER", mustChangePassword: false }))
}, oldBearer)
await page.reload()
await page.waitForSelector("css=button.account-profile", { state: "visible", timeout: 15000 })
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 15000 })
await page.waitForSelector('input[aria-label="当前密码"]', { state: "visible", timeout: 10000 })

const initial = await page.evaluate(() => ({
  username: JSON.parse(localStorage.getItem("user") || "null")?.username,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  tokenPresent: Boolean(localStorage.getItem("token")),
  passwordFieldsEmpty: [...document.querySelectorAll('input[aria-label="当前密码"],input[aria-label="新密码"]')].every(input => !input.value),
}))
if (initial.username !== "teacher-new" || initial.role !== "TEACHER" || !initial.tokenPresent || !initial.passwordFieldsEmpty) {
  throw new Error(`Unexpected initial password-change state: ${JSON.stringify(initial)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-realapi-password-login-before-2026-12-14.png` })

await page.fill('input[aria-label="当前密码"]', currentPassword)
await page.click("loc=role:button[name='验证密码']")
await page.waitForFunction(() => [...document.querySelectorAll(".el-message--success")].some(node => node.innerText.includes("密码验证通过")), undefined, { timeout: 10000 })
await page.fill('input[aria-label="新密码"]', newPassword)
const updateReady = await page.evaluate(() => ({
  filled: Boolean(document.querySelector('input[aria-label="新密码"]')?.value),
  disabled: [...document.querySelectorAll(".password-fields button")].find(button => button.innerText.includes("更新密码"))?.disabled,
}))
if (!updateReady.filled || updateReady.disabled) throw new Error("Password update did not become enabled after current-password verification")
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-realapi-password-login-ready-2026-12-14.png` })

await page.click("loc=role:button[name='更新密码']")
await page.waitForSelector('input[aria-label="用户名或学号 / 工号"]', { state: "visible", timeout: 15000 })
await page.waitForFunction(() => !localStorage.getItem("token") && !localStorage.getItem("user"), undefined, { timeout: 10000 })
await page.waitForFunction(() => document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0, undefined, { timeout: 10000 })
const oldBearerResponse = await page.fetch("/api/v1/me/profile", { headers: { Authorization: `Bearer ${oldBearer}` } })
if (oldBearerResponse.status !== 401) throw new Error(`Pre-change bearer was not denied: ${oldBearerResponse.status}`)

await page.fill('input[aria-label="用户名或学号 / 工号"]', "teacher-new")
await page.fill('input[aria-label="密码"]', newPassword)
const handoffState = await page.evaluate(() => ({
  loginVisible: Boolean(document.querySelector('input[aria-label="用户名或学号 / 工号"]')),
  identifier: document.querySelector('input[aria-label="用户名或学号 / 工号"]')?.value,
  passwordFilled: Boolean(document.querySelector('input[aria-label="密码"]')?.value),
  passwordType: document.querySelector('input[aria-label="密码"]')?.type,
  captchaAnswer: document.querySelector('input[aria-label="验证码"]')?.value,
  captchaLoaded: document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0,
  tokenPresent: Boolean(localStorage.getItem("token")),
  userPresent: Boolean(localStorage.getItem("user")),
}))
if (!handoffState.loginVisible || handoffState.identifier !== "teacher-new" || !handoffState.passwordFilled ||
    handoffState.passwordType !== "password" || handoffState.captchaAnswer || !handoffState.captchaLoaded ||
    handoffState.tokenPresent || handoffState.userPresent) {
  throw new Error(`CAPTCHA handoff state is not ready: ${JSON.stringify(handoffState)}`)
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, initial, oldBearerStatus: oldBearerResponse.status,
  captchaLoaded: handoffState.captchaLoaded, identifierPrefilled: true, passwordPrefilledAndMasked: true,
  captchaAnswerBlank: true, sessionCleared: true, awaitingHumanCaptcha: true }))
await task.handOff()
