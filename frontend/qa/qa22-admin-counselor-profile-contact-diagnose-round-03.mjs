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
console.log(await page.fetch("/api/v1/me/profile", { headers: { Authorization: `Bearer ${token}` } }))
console.log(await page.evaluate(() => ({ body: document.body.innerText, storage: localStorage.getItem("user") })))
