import { createHmac, randomUUID } from "node:crypto"

const task = await taskSpace("QA-22 ADMIN COUNSELOR real API contact collision")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const secret = "stage-4-integration-secret-at-least-32-bytes"
const makeToken = (id, username, role) => {
  const now = Math.floor(Date.now() / 1000)
  const header = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url")
  const claims = Buffer.from(JSON.stringify({ sub: String(id), username, role, version: 0, studentId: null,
    jti: randomUUID(), iat: now, exp: now + 3600 })).toString("base64url")
  const unsigned = `${header}.${claims}`
  return `${unsigned}.${createHmac("sha256", secret).update(unsigned).digest("base64url")}`
}
const users = [
  { id: "1", username: "admin", role: "ADMIN", email: "qa22-admin-owner@example.org", phone: "13900139201" },
  { id: "5", username: "profile-counselor", role: "COUNSELOR", email: "qa22-admin-owner@example.org", phone: "13900139201" },
]

await page.cdp("Emulation.setDeviceMetricsOverride", { width: 1348, height: 663, deviceScaleFactor: 1, mobile: false })

async function openProfile(user) {
  await page.goto("http://127.0.0.1:5216/")
  const token = makeToken(user.id, user.username, user.role)
  await page.evaluate(({ token, user }) => {
    localStorage.setItem("token", token)
    localStorage.setItem("user", JSON.stringify({ id: user.id, username: user.username, realName: user.username, role: user.role, mustChangePassword: false }))
  }, { token, user })
  await page.reload()
  await page.waitForSelector("css=button.account-profile", { state: "visible", timeout: 15000 })
  await page.click("css=button.account-profile")
  await page.waitForSelector(".profile-layout", { state: "visible", timeout: 15000 })
  await page.waitForFunction(() => Boolean(document.querySelector('input[aria-label="用户名"]')?.value), undefined, { timeout: 10000 })
}

async function captureContactRequests() {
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
}

await openProfile(users[0])
const adminInitial = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
}))
if (adminInitial.role !== "ADMIN" || adminInitial.email || adminInitial.phone) throw new Error(`Unexpected ADMIN contact baseline: ${JSON.stringify(adminInitial)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-profile-realapi-contact-before-2026-12-14.png` })
await captureContactRequests()
await page.fill('input[aria-label="邮箱"]', users[0].email)
await page.fill('input[aria-label="手机号"]', users[0].phone)
await page.click("loc=role:button[name='保存联系方式']")
await page.waitForFunction(() => window.__qaContactRequests?.some(request => request.status === 200), undefined, { timeout: 15000 })
const adminSaved = await page.evaluate(() => ({
  request: window.__qaContactRequests.find(item => item.status === 200),
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
}))
if (adminSaved.email !== users[0].email || adminSaved.phone !== users[0].phone) throw new Error(`ADMIN contact save UI mismatch: ${JSON.stringify(adminSaved)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-profile-realapi-contact-saved-2026-12-14.png` })

await openProfile(users[1])
const counselorInitial = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
}))
if (counselorInitial.role !== "COUNSELOR" || counselorInitial.email || counselorInitial.phone) {
  throw new Error(`Unexpected COUNSELOR contact baseline: ${JSON.stringify(counselorInitial)}`)
}
await captureContactRequests()
await page.fill('input[aria-label="邮箱"]', users[1].email)
await page.fill('input[aria-label="手机号"]', users[1].phone)
await page.click("loc=role:button[name='保存联系方式']")
await page.waitForFunction(() => window.__qaContactRequests?.some(request => request.status === 409), undefined, { timeout: 15000 })
await page.waitForFunction(() => [...document.querySelectorAll(".toast-error")].some(node => node.innerText.includes("邮箱已被")), undefined, { timeout: 5000 })
const collision = await page.evaluate(() => ({
  request: window.__qaContactRequests.find(item => item.status === 409),
  toast: [...document.querySelectorAll(".toast-error")].map(node => node.innerText),
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (collision.request?.code !== "EMAIL_TAKEN" || !collision.toast.some(text => text.includes("邮箱已被")) ||
    collision.email !== users[1].email || collision.phone !== users[1].phone || collision.role !== "COUNSELOR") {
  throw new Error(`COUNSELOR duplicate-contact rejection UI mismatch: ${JSON.stringify(collision)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-realapi-contact-email-collision-2026-12-14.png` })

const corrected = { email: "qa22-counselor-contact@example.org", phone: "13900139202" }
await captureContactRequests()
await page.fill('input[aria-label="邮箱"]', corrected.email)
await page.fill('input[aria-label="手机号"]', corrected.phone)
await page.click("loc=role:button[name='保存联系方式']")
await page.waitForFunction(() => window.__qaContactRequests?.some(request => request.status === 200), undefined, { timeout: 15000 })
const counselorSaved = await page.evaluate(() => ({
  request: window.__qaContactRequests.find(item => item.status === 200),
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (counselorSaved.email !== corrected.email || counselorSaved.phone !== corrected.phone || counselorSaved.role !== "COUNSELOR") {
  throw new Error(`COUNSELOR corrected contact save UI mismatch: ${JSON.stringify(counselorSaved)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-realapi-contact-saved-2026-12-14.png` })

await page.reload()
await page.waitForSelector("loc=role:button[name='profile-counselor']", { state: "visible", timeout: 15000 })
await page.click("css=button.account-profile")
await page.waitForSelector(".profile-layout", { state: "visible", timeout: 15000 })
await page.waitForFunction(() => document.querySelector('input[aria-label="邮箱"]')?.value === "qa22-counselor-contact@example.org", undefined, { timeout: 15000 })
const counselorPersisted = await page.evaluate(() => ({
  email: document.querySelector('input[aria-label="邮箱"]')?.value,
  phone: document.querySelector('input[aria-label="手机号"]')?.value,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (counselorPersisted.email !== corrected.email || counselorPersisted.phone !== corrected.phone || counselorPersisted.role !== "COUNSELOR") {
  throw new Error(`COUNSELOR contact did not reload from API: ${JSON.stringify(counselorPersisted)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-profile-realapi-contact-persisted-2026-12-14.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, adminInitial, adminSaved, counselorInitial, collision, counselorSaved, counselorPersisted, viewport: await page.evaluate(() => ({ width: innerWidth, height: innerHeight })) }, null, 2))
