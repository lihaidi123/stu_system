import { createHmac, randomUUID } from "node:crypto"

const task = await taskSpace("QA-22 STUDENT real API profile contact format errors")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const email = "qa22-student-format@example.org"
const phone = "13900139355"
const secret = "stage-4-integration-secret-at-least-32-bytes"
const now = Math.floor(Date.now() / 1000)
const header = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url")
const payload = Buffer.from(JSON.stringify({ sub: "4", username: "student", role: "STUDENT", version: 0, studentId: 1,
  jti: randomUUID(), iat: now, exp: now + 3600 })).toString("base64url")
const unsigned = `${header}.${payload}`
const token = `${unsigned}.${createHmac("sha256", secret).update(unsigned).digest("base64url")}`

await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })
await page.goto("http://127.0.0.1:5219/")
await page.evaluate(accessToken => {
  localStorage.setItem("token", accessToken)
  localStorage.setItem("user", JSON.stringify({ id: "4", username: "student", realName: "student", role: "STUDENT", mustChangePassword: false }))
}, token)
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
if (before.role !== "STUDENT" || before.email || before.phone) throw new Error(`Unexpected format-test baseline: ${JSON.stringify(before)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-realapi-contact-format-before-2026-12-14.png` })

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

await page.fill('input[aria-label="邮箱"]', "not-an-email")
await page.click("loc=role:button[name='保存联系方式']")
await page.waitForFunction(() => window.__qaContactRequests?.some(request => request.code === "INVALID_EMAIL"), undefined, { timeout: 15000 })
const badEmail = await page.evaluate(() => ({
  request: window.__qaContactRequests.find(request => request.code === "INVALID_EMAIL"),
  toast: [...document.querySelectorAll(".toast-error")].map(node => node.innerText),
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (badEmail.request?.status !== 400 || badEmail.email !== "not-an-email" || badEmail.phone !== "" || badEmail.role !== "STUDENT" ||
    !badEmail.toast.some(text => text.includes("邮箱格式无效"))) throw new Error(`Invalid email rejection mismatch: ${JSON.stringify(badEmail)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-realapi-invalid-email-2026-12-14.png` })

await page.fill('input[aria-label="邮箱"]', email)
await page.fill('input[aria-label="手机号"]', "12345")
await page.click("loc=role:button[name='保存联系方式']")
await page.waitForFunction(() => window.__qaContactRequests?.some(request => request.code === "INVALID_PHONE"), undefined, { timeout: 15000 })
const badPhone = await page.evaluate(() => ({
  request: [...window.__qaContactRequests].reverse().find(request => request.code === "INVALID_PHONE"),
  toast: [...document.querySelectorAll(".toast-error")].map(node => node.innerText),
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (badPhone.request?.status !== 400 || badPhone.email !== email || badPhone.phone !== "12345" || badPhone.role !== "STUDENT" ||
    !badPhone.toast.some(text => text.includes("手机号格式无效"))) throw new Error(`Invalid phone rejection mismatch: ${JSON.stringify(badPhone)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-realapi-invalid-phone-2026-12-14.png` })

await page.fill('input[aria-label="手机号"]', phone)
await page.click("loc=role:button[name='保存联系方式']")
await page.waitForFunction(() => [...window.__qaContactRequests].reverse().some(request => request.status === 200), undefined, { timeout: 15000 })
const saved = await page.evaluate(() => ({
  request: [...window.__qaContactRequests].reverse().find(request => request.status === 200),
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (saved.email !== email || saved.phone !== phone || saved.role !== "STUDENT") throw new Error(`Corrected contact save mismatch: ${JSON.stringify(saved)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-realapi-format-corrected-2026-12-14.png` })

await page.reload()
await page.waitForSelector("css=button.account-profile", { state: "visible", timeout: 15000 })
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 15000 })
await page.waitForFunction(() => document.querySelector('input[aria-label="邮箱"]')?.value === "qa22-student-format@example.org", undefined, { timeout: 15000 })
const persisted = await page.evaluate(() => ({
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (persisted.email !== email || persisted.phone !== phone || persisted.role !== "STUDENT") throw new Error(`Corrected contact values did not persist: ${JSON.stringify(persisted)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-student-profile-realapi-format-persisted-2026-12-14.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, badEmail, badPhone, saved, persisted, viewport: await page.evaluate(() => ({ width: innerWidth, height: innerHeight })) }, null, 2))
