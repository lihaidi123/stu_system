import { createHmac, randomUUID } from "node:crypto"

const task = await taskSpace("QA-22 TEACHER real API current-password error and recovery")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const secret = "stage-4-integration-secret-at-least-32-bytes"
const now = Math.floor(Date.now() / 1000)
const header = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url")
const claims = Buffer.from(JSON.stringify({ sub: "3", username: "teacher", role: "TEACHER", version: 0, studentId: null,
  jti: randomUUID(), iat: now, exp: now + 3600 })).toString("base64url")
const unsigned = `${header}.${claims}`
const bearer = `${unsigned}.${createHmac("sha256", secret).update(unsigned).digest("base64url")}`

await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.goto("http://127.0.0.1:5223/")
await page.evaluate(token => {
  localStorage.setItem("token", token)
  localStorage.setItem("user", JSON.stringify({ id: "3", username: "teacher", realName: "Stage 4 Test TEACHER", role: "TEACHER", mustChangePassword: false }))
}, bearer)
await page.reload()
await page.waitForSelector("css=button.account-profile", { state: "visible", timeout: 15000 })
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 15000 })
await page.waitForSelector('input[aria-label="当前密码"]', { state: "visible", timeout: 10000 })

const before = await page.evaluate(() => ({
  username: JSON.parse(localStorage.getItem("user") || "null")?.username,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  tokenPresent: Boolean(localStorage.getItem("token")),
  updateDisabled: [...document.querySelectorAll(".password-fields button")].find(button => button.innerText.includes("更新密码"))?.disabled,
}))
if (before.username !== "teacher" || before.role !== "TEACHER" || !before.tokenPresent || !before.updateDisabled) {
  throw new Error(`Unexpected current-password verification baseline: ${JSON.stringify(before)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-password-verification-before-2026-12-14.png` })

await page.evaluate(() => {
  window.__qaSensitiveVerification = []
  const originalOpen = XMLHttpRequest.prototype.open
  const originalSend = XMLHttpRequest.prototype.send
  XMLHttpRequest.prototype.open = function(method, url, ...rest) {
    this.__qaRequest = { method, url }
    return originalOpen.call(this, method, url, ...rest)
  }
  XMLHttpRequest.prototype.send = function(body) {
    const request = this.__qaRequest || {}
    if (String(request.url).includes("/me/password-verifications")) {
      window.__qaSensitiveVerification.push(request)
      this.addEventListener("loadend", () => {
        request.status = this.status
        try { request.code = JSON.parse(this.responseText).code || null } catch { request.code = null }
      })
    }
    return originalSend.call(this, body)
  }
})

await page.fill('input[aria-label="当前密码"]', "WrongPass!234")
await page.click("loc=role:button[name='验证密码']")
await page.waitForFunction(() => window.__qaSensitiveVerification?.some(request => request.code === "CURRENT_PASSWORD_INVALID"), undefined, { timeout: 10000 })
const rejected = await page.evaluate(() => ({
  request: window.__qaSensitiveVerification.find(item => item.code === "CURRENT_PASSWORD_INVALID"),
  error: [...document.querySelectorAll(".toast-error")].map(node => node.innerText),
  currentPasswordRetained: Boolean(document.querySelector('input[aria-label="当前密码"]')?.value),
  newPasswordEmpty: !document.querySelector('input[aria-label="新密码"]')?.value,
  updateDisabled: [...document.querySelectorAll(".password-fields button")].find(button => button.innerText.includes("更新密码"))?.disabled,
  tokenPresent: Boolean(localStorage.getItem("token")),
  username: JSON.parse(localStorage.getItem("user") || "null")?.username,
}))
if (rejected.request?.status !== 401 || !rejected.error.some(text => text.includes("当前密码验证失败")) ||
    !rejected.currentPasswordRetained || !rejected.newPasswordEmpty || !rejected.updateDisabled ||
    !rejected.tokenPresent || rejected.username !== "teacher") {
  throw new Error(`Wrong current-password UI state mismatch: ${JSON.stringify(rejected)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-password-verification-rejected-2026-12-14.png` })

await page.fill('input[aria-label="当前密码"]', "TeacherPass!234")
await page.click("loc=role:button[name='验证密码']")
await page.waitForFunction(() => [...document.querySelectorAll(".el-message--success")].some(node => node.innerText.includes("密码验证通过")), undefined, { timeout: 10000 })
const recovered = await page.evaluate(() => ({
  successVisible: [...document.querySelectorAll(".el-message--success")].some(node => node.innerText.includes("密码验证通过")),
  tokenPresent: Boolean(localStorage.getItem("token")),
  updateDisabled: [...document.querySelectorAll(".password-fields button")].find(button => button.innerText.includes("更新密码"))?.disabled,
  newPasswordEmpty: !document.querySelector('input[aria-label="新密码"]')?.value,
  currentPasswordFilled: Boolean(document.querySelector('input[aria-label="当前密码"]')?.value),
}))
if (!recovered.successVisible || !recovered.tokenPresent || !recovered.updateDisabled || !recovered.newPasswordEmpty || !recovered.currentPasswordFilled) {
  throw new Error(`Correct-current-password recovery state mismatch: ${JSON.stringify(recovered)}`)
}
await page.fill('input[aria-label="当前密码"]', "")
await page.waitForFunction(() => !document.querySelector('input[aria-label="当前密码"]')?.value, undefined, { timeout: 3000 })
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-password-verification-recovered-2026-12-14.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, rejected, recovered: { ...recovered, sensitiveValuesOmitted: true }, viewport: await page.evaluate(() => ({ width: innerWidth, height: innerHeight })) }, null, 2))
