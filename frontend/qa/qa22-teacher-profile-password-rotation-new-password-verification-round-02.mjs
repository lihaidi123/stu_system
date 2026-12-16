import { createHmac, randomUUID } from "node:crypto"

const spaces = await listTaskSpaces()
const entry = spaces.find(item => item.name === "QA-22 TEACHER real API password rotation")
if (!entry) throw new Error("Expected password rotation TaskSpace is missing")
const task = await taskSpace(entry.id)
const page = task.page("p1")
const secret = "stage-4-integration-secret-at-least-32-bytes"
const newPassword = "BrowserRotation!456"
const now = Math.floor(Date.now() / 1000)
const header = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url")
const claims = Buffer.from(JSON.stringify({ sub: "7", username: "teacher-new", role: "TEACHER", version: 3, studentId: null,
  jti: randomUUID(), iat: now, exp: now + 3600 })).toString("base64url")
const unsigned = `${header}.${claims}`
const bearer = `${unsigned}.${createHmac("sha256", secret).update(unsigned).digest("base64url")}`
const response = await page.fetch("/api/v1/me/password-verifications", {
  method: "POST",
  headers: { "content-type": "application/json", Authorization: `Bearer ${bearer}` },
  body: JSON.stringify({ password: newPassword }),
})
let payload = {}
try { payload = JSON.parse(response.body || "{}") } catch { /* Keep report secret-free. */ }
if (response.status !== 200 || payload.data?.verified !== true) {
  throw new Error(`New credential verification failed: ${response.status} ${payload.code || ""}`)
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, newPasswordMatchesCurrentCredential: true, status: response.status }))
