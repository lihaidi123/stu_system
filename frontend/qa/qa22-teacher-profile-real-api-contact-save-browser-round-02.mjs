import { createHmac, randomUUID } from "node:crypto"

const task = await taskSpace("QA-22 TEACHER real API profile contact save")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const email = "qa22.teacher.contact@example.org"
const phone = "13900139111"
const secret = "stage-4-integration-secret-at-least-32-bytes"
const now = Math.floor(Date.now() / 1000)
const header = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url")
const claims = Buffer.from(JSON.stringify({
  sub: "3", username: "teacher", role: "TEACHER", version: 0, studentId: null,
  jti: randomUUID(), iat: now, exp: now + 3600,
})).toString("base64url")
const unsigned = `${header}.${claims}`
const token = `${unsigned}.${createHmac("sha256", secret).update(unsigned).digest("base64url")}`

await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.goto("http://127.0.0.1:5215/")
await page.evaluate(accessToken => {
  localStorage.setItem("token", accessToken)
  localStorage.setItem("user", JSON.stringify({ id: "3", username: "teacher", realName: "teacher", role: "TEACHER", mustChangePassword: false }))
}, token)
await page.reload()
await page.waitForSelector("loc=role:button[name='teacher']", { state: "visible", timeout: 15000 })
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 15000 })
await page.waitForFunction(() => Boolean(document.querySelector('input[aria-label="用户名"]')?.value), undefined, { timeout: 10000 })
const before = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  heading: document.querySelector("h1")?.innerText,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
}))
if (before.role !== "TEACHER" || before.heading !== "个人中心" || before.email || before.phone) {
  throw new Error(`Unexpected initial teacher profile values: ${JSON.stringify(before)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-realapi-contact-before-2026-12-14.png` })

await page.evaluate(() => {
  window.__qaContactRequests = []
  const originalOpen = XMLHttpRequest.prototype.open
  const originalSend = XMLHttpRequest.prototype.send
  XMLHttpRequest.prototype.open = function(method, url, ...rest) {
    this.__qaRequest = { method, url }
    return originalOpen.call(this, method, url, ...rest)
  }
  XMLHttpRequest.prototype.send = function(body) {
    const request = this.__qaRequest || {}
    if (String(request.url).includes("/me/contact")) {
      window.__qaContactRequests.push(request)
      this.addEventListener("loadend", () => { request.status = this.status })
    }
    return originalSend.call(this, body)
  }
})

await page.fill('input[aria-label="邮箱"]', email)
await page.fill('input[aria-label="手机号"]', phone)
await page.click("loc=role:button[name='保存联系方式']")
await page.waitForFunction(() => window.__qaContactRequests?.some(request => request.status === 200), undefined, { timeout: 15000 })
const saved = await page.evaluate(() => ({
  request: window.__qaContactRequests?.find(request => request.status === 200) || null,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (saved.request?.status !== 200 || !String(saved.request.url).includes("/me/contact") ||
    saved.email !== email || saved.phone !== phone || saved.role !== "TEACHER") {
  throw new Error(`Real API contact-save response mismatch: ${JSON.stringify(saved)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-realapi-contact-saved-2026-12-14.png` })

await page.reload()
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 15000 })
await page.waitForFunction(() => document.querySelector('input[aria-label="邮箱"]')?.value === "qa22.teacher.contact@example.org", undefined, { timeout: 15000 })
const persisted = await page.evaluate(() => ({
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (persisted.email !== email || persisted.phone !== phone || persisted.role !== "TEACHER") {
  throw new Error(`Contact values did not reload from the real profile API: ${JSON.stringify(persisted)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-profile-realapi-contact-persisted-2026-12-14.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, saved, persisted, viewport: await page.evaluate(() => ({ width: innerWidth, height: innerHeight })) }, null, 2))
