import { createHmac, randomUUID } from "node:crypto"
const spaces = await listTaskSpaces()
const entry = spaces.find(item => item.name === "QA-22 ADMIN COUNSELOR real API contact collision")
const task = await taskSpace(entry.id)
const page = task.page("p1")
const now = Math.floor(Date.now() / 1000)
const header = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url")
const payload = Buffer.from(JSON.stringify({ sub: "1", username: "admin", role: "ADMIN", version: 0, studentId: null, jti: randomUUID(), iat: now, exp: now + 3600 })).toString("base64url")
const unsigned = `${header}.${payload}`
const token = `${unsigned}.${createHmac("sha256", "stage-4-integration-secret-at-least-32-bytes").update(unsigned).digest("base64url")}`
await page.goto("http://127.0.0.1:5216/")
console.log("before", await page.evaluate(() => ({ body: document.body.innerText.slice(0,100), token: Boolean(localStorage.getItem("token")) })))
await page.evaluate(accessToken => {
  localStorage.setItem("token", accessToken)
  localStorage.setItem("user", JSON.stringify({ id: "1", username: "admin", realName: "admin", role: "ADMIN", mustChangePassword: false }))
}, token)
console.log("set", await page.evaluate(() => ({ token: Boolean(localStorage.getItem("token")), user: localStorage.getItem("user") })))
await page.reload()
await page.waitForTimeout(500)
console.log("after", await page.evaluate(() => ({
  body: document.body.innerText.slice(0,500), token: Boolean(localStorage.getItem("token")), user: localStorage.getItem("user"),
})))
