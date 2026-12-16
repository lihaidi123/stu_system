import { createHmac, randomUUID } from "node:crypto"

const task = await taskSpace("QA-22 TEACHER real API password rotation")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const oldPassword = "Replacement!345"
const newPassword = "BrowserRotation!456"
const secret = "stage-4-integration-secret-at-least-32-bytes"
const now = Math.floor(Date.now() / 1000)
const header = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url")
const claims = Buffer.from(JSON.stringify({ sub: "7", username: "teacher-new", role: "TEACHER", version: 2, studentId: null,
  jti: randomUUID(), iat: now, exp: now + 3600 })).toString("base64url")
const unsigned = `${header}.${claims}`
const token = `${unsigned}.${createHmac("sha256", secret).update(unsigned).digest("base64url")}`

await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.goto("http://127.0.0.1:5221/")
await page.evaluate(accessToken => {
  localStorage.setItem("token", accessToken)
  localStorage.setItem("user", JSON.stringify({ id: "7", username: "teacher-new", realName: "Stage 4 Test TEACHER", role: "TEACHER", mustChangePassword: false }))
}, token)
await page.reload()
await page.waitForSelector("css=button.account-profile", { state: "visible", timeout: 15000 })
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 15000 })
await page.waitForSelector('input[aria-label="当前密码"]', { state: "visible", timeout: 10000 })
const before = await page.evaluate(() => ({
  heading: document.querySelector("h1")?.innerText,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  username: JSON.parse(localStorage.getItem("user") || "null")?.username,
  tokenPresent: Boolean(localStorage.getItem("token")),
  passwordFieldsEmpty: [...document.querySelectorAll('input[aria-label="当前密码"], input[aria-label="新密码"]')].every(input => !input.value),
}))
if (before.heading !== "个人中心" || before.role !== "TEACHER" || before.username !== "teacher-new" || !before.tokenPresent || !before.passwordFieldsEmpty) {
  throw new Error(`Unexpected password-rotation initial state: ${JSON.stringify(before)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-realapi-password-before-2026-12-14.png` })

await page.fill('input[aria-label="当前密码"]', oldPassword)
await page.click("loc=role:button[name='验证密码']")
await page.waitForFunction(() => [...document.querySelectorAll(".el-message--success")].some(node => node.innerText.includes("密码验证通过")), undefined, { timeout: 10000 })
const verified = await page.evaluate(() => ({
  toast: [...document.querySelectorAll(".el-message--success")].map(node => node.innerText),
  currentFilled: Boolean(document.querySelector('input[aria-label="当前密码"]')?.value),
  updateDisabled: [...document.querySelectorAll(".profile-layout button")].find(node => node.innerText.includes("更新密码"))?.disabled,
}))
if (!verified.toast.some(text => text.includes("密码验证通过")) || !verified.currentFilled || !verified.updateDisabled) {
  throw new Error(`Current-password verification state mismatch: ${JSON.stringify(verified)}`)
}

await page.fill('input[aria-label="新密码"]', newPassword)
const ready = await page.evaluate(() => ({
  newPasswordFilled: Boolean(document.querySelector('input[aria-label="新密码"]')?.value),
  updateDisabled: [...document.querySelectorAll(".password-fields button")].find(button => button.innerText.includes("更新密码"))?.disabled,
}))
if (!ready.newPasswordFilled || ready.updateDisabled) throw new Error(`New-password action did not enable after verification: ${JSON.stringify(ready)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-realapi-password-ready-2026-12-14.png` })
await page.click("loc=role:button[name='更新密码']")
await page.waitForSelector('input[aria-label="用户名或学号 / 工号"]', { state: "visible", timeout: 15000 })
await page.waitForFunction(() => document.body.innerText.includes("登录") && !localStorage.getItem("token") && !localStorage.getItem("user"), undefined, { timeout: 10000 })
const loggedOut = await page.evaluate(() => ({
  loginVisible: Boolean(document.querySelector('input[aria-label="用户名或学号 / 工号"]')),
  token: localStorage.getItem("token"),
  user: localStorage.getItem("user"),
  passwordEmpty: document.querySelector('input[aria-label="密码"]')?.value === "",
  captchaAnswerEmpty: document.querySelector('input[aria-label="验证码"]')?.value === "",
}))
if (!loggedOut.loginVisible || loggedOut.token || loggedOut.user || !loggedOut.passwordEmpty || !loggedOut.captchaAnswerEmpty) {
  throw new Error(`Password-change logout cleanup mismatch: ${JSON.stringify(loggedOut)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-realapi-password-logged-out-2026-12-14.png` })

const oldBearer = await page.fetch("/api/v1/me/profile", { headers: { Authorization: `Bearer ${token}` } })
if (oldBearer.status !== 401) throw new Error(`Old bearer remained accepted after password change: ${oldBearer.status} ${oldBearer.body}`)
const newVersionClaims = Buffer.from(JSON.stringify({ sub: "7", username: "teacher-new", role: "TEACHER", version: 3, studentId: null,
  jti: randomUUID(), iat: now, exp: now + 3600 })).toString("base64url")
const newVersionUnsigned = `${header}.${newVersionClaims}`
const newVersionToken = `${newVersionUnsigned}.${createHmac("sha256", secret).update(newVersionUnsigned).digest("base64url")}`
const currentPasswordCheck = await page.fetch("/api/v1/me/password-verifications", {
  method: "POST",
  headers: { "content-type": "application/json", Authorization: `Bearer ${newVersionToken}` },
  body: JSON.stringify({ password: newPassword }),
})
let passwordCheckPayload = {}
try { passwordCheckPayload = JSON.parse(currentPasswordCheck.body || "{}") } catch { /* The status assertion below remains authoritative. */ }
if (currentPasswordCheck.status !== 200 || passwordCheckPayload.data?.verified !== true) {
  throw new Error(`New password did not pass current-password verification: ${currentPasswordCheck.status} ${passwordCheckPayload.code || ""}`)
}
console.log(JSON.stringify({
  taskSpaceId: task.spaceId, before, verified, loggedOut,
  oldBearerStatus: oldBearer.status,
  newPasswordMatchesStoredCredential: passwordCheckPayload.data.verified === true,
  viewport: await page.evaluate(() => ({ width: innerWidth, height: innerHeight })),
}, null, 2))
