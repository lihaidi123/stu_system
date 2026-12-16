import { createHmac, randomUUID } from "node:crypto"

const task = await taskSpace("QA-22 STUDENT real API profile contact")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const secret = "stage-4-integration-secret-at-least-32-bytes"
const makeStudentToken = () => {
  const now = Math.floor(Date.now() / 1000)
  const header = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url")
  const payload = Buffer.from(JSON.stringify({ sub: "4", username: "student", role: "STUDENT", version: 0, studentId: 1,
    jti: randomUUID(), iat: now, exp: now + 3600 })).toString("base64url")
  const unsigned = `${header}.${payload}`
  return `${unsigned}.${createHmac("sha256", secret).update(unsigned).digest("base64url")}`
}
const collided = { email: "qa22-student-attempt@example.org", phone: "13900139311" }
const corrected = { email: "qa22-student-phone-contact@example.org", phone: "13900139312" }

await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.goto("http://127.0.0.1:5218/")
await page.evaluate(token => {
  localStorage.setItem("token", token)
  localStorage.setItem("user", JSON.stringify({ id: "4", username: "student", realName: "student", role: "STUDENT", mustChangePassword: false }))
}, makeStudentToken())
await page.reload()
await page.waitForSelector("css=button.account-profile", { state: "visible", timeout: 15000 })
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 15000 })
await page.waitForFunction(() => Boolean(document.querySelector('input[aria-label="用户名"]')?.value), undefined, { timeout: 10000 })
const before = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
}))
if (before.role !== "STUDENT" || before.email || before.phone) throw new Error(`Unexpected STUDENT profile baseline: ${JSON.stringify(before)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-realapi-contact-before-2026-12-14.png` })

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
      this.addEventListener("loadend", () => {
        request.status = this.status
        try { request.code = JSON.parse(this.responseText).code || null } catch { request.code = null }
      })
    }
    return originalSend.call(this, body)
  }
})
await page.fill('input[aria-label="邮箱"]', collided.email)
await page.fill('input[aria-label="手机号"]', collided.phone)
await page.click("loc=role:button[name='保存联系方式']")
await page.waitForFunction(() => window.__qaContactRequests?.some(request => request.status === 409), undefined, { timeout: 15000 })
await page.waitForFunction(() => [...document.querySelectorAll(".toast-error")].some(node => node.innerText.includes("手机号已被")), undefined, { timeout: 5000 })
const collision = await page.evaluate(() => ({
  request: window.__qaContactRequests.find(item => item.status === 409),
  toast: [...document.querySelectorAll(".toast-error")].map(node => node.innerText),
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (collision.request?.code !== "PHONE_TAKEN" || !collision.toast.some(text => text.includes("手机号已被")) ||
    collision.email !== collided.email || collision.phone !== collided.phone || collision.role !== "STUDENT") {
  throw new Error(`STUDENT duplicate-contact rejection mismatch: ${JSON.stringify(collision)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-realapi-contact-phone-collision-2026-12-14.png` })

await page.evaluate(() => { window.__qaContactRequests = [] })
await page.fill('input[aria-label="邮箱"]', corrected.email)
await page.fill('input[aria-label="手机号"]', corrected.phone)
await page.click("loc=role:button[name='保存联系方式']")
await page.waitForFunction(() => window.__qaContactRequests?.some(request => request.status === 200), undefined, { timeout: 15000 })
const saved = await page.evaluate(() => ({
  request: window.__qaContactRequests.find(item => item.status === 200),
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (saved.email !== corrected.email || saved.phone !== corrected.phone || saved.role !== "STUDENT") {
  throw new Error(`STUDENT corrected contact save mismatch: ${JSON.stringify(saved)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-realapi-phone-saved-2026-12-14.png` })

await page.reload()
await page.waitForSelector("css=button.account-profile", { state: "visible", timeout: 15000 })
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 15000 })
await page.waitForFunction(() => document.querySelector('input[aria-label="邮箱"]')?.value === "qa22-student-phone-contact@example.org", undefined, { timeout: 15000 })
const persisted = await page.evaluate(() => ({
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (persisted.email !== corrected.email || persisted.phone !== corrected.phone || persisted.role !== "STUDENT") {
  throw new Error(`STUDENT contact did not reload from API: ${JSON.stringify(persisted)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-realapi-phone-persisted-2026-12-14.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, collision, saved, persisted, viewport: await page.evaluate(() => ({ width: innerWidth, height: innerHeight })) }, null, 2))
