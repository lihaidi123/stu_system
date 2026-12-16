import { createHmac, randomUUID } from "node:crypto"

const task = await taskSpace("QA-22 TEACHER real API grade import rejection")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const workbookPath = "D:/ProjectsX/stu_system/target/browser-acceptance-fixtures/qa22-real-grade-import-rejected.xlsx"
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
await page.goto("http://127.0.0.1:5214/")
await page.evaluate(accessToken => {
  localStorage.setItem("token", accessToken)
  localStorage.setItem("user", JSON.stringify({ id: "3", username: "teacher", realName: "Stage 4 Test teacher", role: "TEACHER", mustChangePassword: false }))
}, token)
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩录入']", { state: "visible", timeout: 15000 })
await page.click("loc=role:button[name='成绩录入']")
await page.waitForSelector(".grade-file-panel", { state: "visible", timeout: 15000 })
await page.waitForFunction(() => !document.querySelector(".grade-loading-state[role='status']"), undefined, { timeout: 15000 })

const before = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  rows: [...document.querySelectorAll(".table-panel .el-table__body tbody tr")].map(row => row.innerText).filter(Boolean),
  empty: document.body.innerText.includes("没有符合条件的成绩"),
}))
if (before.role !== "TEACHER" || before.rows.length !== 0) throw new Error(`Unexpected real-API teacher baseline: ${JSON.stringify(before)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-import-realapi-before-2026-12-14.png` })

await page.setInputFiles("input[type=file]", [workbookPath])
await page.waitForFunction(() => document.querySelector(".file-row")?.innerText.includes("qa22-real-grade-import-rejected.xlsx"), undefined, { timeout: 5000 })
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-import-realapi-selected-2026-12-14.png` })
await page.click("loc=role:button[name='导入成绩']")
await page.waitForFunction(() => document.querySelector(".import-error")?.innerText.includes("第3行"), undefined, { timeout: 20000 })

const rejected = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  error: document.querySelector(".import-error")?.innerText,
  errorRole: document.querySelector(".import-error")?.getAttribute("role"),
  selectedFile: document.querySelector(".file-row")?.innerText,
  retryDisabled: [...document.querySelectorAll(".grade-file-panel button")].find(button => button.innerText.includes("导入成绩"))?.disabled,
  rows: [...document.querySelectorAll(".table-panel .el-table__body tbody tr")].map(row => row.innerText).filter(Boolean),
  pageError: document.querySelector(".page-load-error")?.innerText || "",
}))
if (rejected.role !== "TEACHER" || !rejected.error.includes("第3行") || rejected.errorRole !== "alert" ||
    !rejected.selectedFile.includes("qa22-real-grade-import-rejected.xlsx") || rejected.retryDisabled ||
    rejected.rows.length !== 0 || rejected.pageError) {
  throw new Error(`Real API rejection was not surfaced with an unchanged UI state: ${JSON.stringify(rejected)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-grade-import-realapi-rejected-2026-12-14.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, before, rejected, viewport: await page.evaluate(() => ({ width: innerWidth, height: innerHeight })) }, null, 2))
