const task = await taskSpace(13)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const workbookPath = "D:/ProjectsX/stu_system/target/browser-acceptance-fixtures/stage4-browser-grades.xlsx"

await page.goto("http://127.0.0.1:5198/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-ADMIN")
  localStorage.setItem("user", JSON.stringify({ id: 9901, username: "qa-admin-trend", realName: "合成管理员", role: "ADMIN", mustChangePassword: false }))
  localStorage.setItem("ai-summary-enabled:9901", "false")
})
await page.reload()
await page.waitForSelector("loc=role:button[name='成绩管理']", { state: "visible", timeout: 10000 })
await page.click("loc=role:button[name='成绩管理']")
await page.waitForFunction(() => [...document.querySelectorAll(".grade-record-table tbody tr")].filter(row => row.innerText.trim()).length === 1, undefined, { timeout: 10000 })
await page.setInputFiles("input[type=file]", [workbookPath])
await page.waitForFunction(() => document.querySelector(".file-row")?.innerText.includes("stage4-browser-grades.xlsx"), undefined, { timeout: 5000 })
const selected = await page.evaluate(() => ({
  filename: document.querySelector(".file-row")?.innerText,
  importDisabled: [...document.querySelectorAll(".grade-file-panel button")].find(button => button.innerText.includes("导入成绩"))?.disabled,
}))
if (!selected.filename.includes("stage4-browser-grades.xlsx") || selected.importDisabled) throw new Error(`Grade import file was not selected: ${JSON.stringify(selected)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-import-selected-2026-12-13.png` })

const successArmed = await page.fetch("/api/v1/__qa/grade-import-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "success" }),
})
if (!successArmed.ok) throw new Error("Could not arm synthetic grade-import success")
await page.click("loc=role:button[name='导入成绩']")
await page.waitForSelector(".import-result", { state: "visible", timeout: 10000 })
await page.waitForFunction(() => [...document.querySelectorAll(".grade-record-table tbody tr")].filter(row => row.innerText.includes("88.25")).length === 1, undefined, { timeout: 10000 })
const imported = await page.evaluate(() => ({
  report: document.querySelector(".import-result")?.innerText,
  row: [...document.querySelectorAll(".grade-record-table tbody tr")].find(row => row.innerText.includes("88.25"))?.innerText,
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
}))
if (!imported.report?.includes("新增 1") || !imported.row || imported.role !== "ADMIN") throw new Error(`Synthetic grade-import success mismatch: ${JSON.stringify(imported)}`)
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-import-success-2026-12-13.png` })

const expiredArmed = await page.fetch("/api/v1/__qa/grade-import-scenario", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ scenario: "expired" }),
})
if (!expiredArmed.ok) throw new Error("Could not arm synthetic grade-import 401")
await page.click("loc=role:button[name='导入成绩']")
await page.waitForSelector('input[aria-label="用户名或学号 / 工号"]', { state: "visible", timeout: 10000 })
await page.waitForFunction(() => document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0, undefined, { timeout: 10000 })
const expired = await page.evaluate(() => ({
  message: document.querySelector('[role="alert"]')?.innerText || "",
  identifier: document.querySelector('input[aria-label="用户名或学号 / 工号"]')?.value,
  password: document.querySelector('input[aria-label="密码"]')?.value,
  answer: document.querySelector('input[aria-label="验证码"]')?.value,
  token: localStorage.getItem("token"),
  user: localStorage.getItem("user"),
  captchaLoaded: document.querySelector('img[alt="登录验证码图片"]')?.naturalWidth > 0,
  viewport: { width: innerWidth, height: innerHeight },
}))
if (expired.message !== "登录已过期，请重新登录" || expired.identifier !== "qa-admin-trend" || expired.password !== "" ||
    expired.answer !== "" || expired.token || expired.user || !expired.captchaLoaded) {
  throw new Error(`ADMIN grade-import 401 recovery mismatch: ${JSON.stringify(expired)}`)
}
await page.evaluate(() => {
  const image = document.querySelector('img[alt="登录验证码图片"]')
  if (image) image.style.filter = "blur(8px)"
})
await page.screenshot({ path: `${evidenceDir}/qa22-admin-grade-import-session-expired-2026-12-13.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, selected, imported, expired }, null, 2))
