const task = await taskSpace("QA22 synthetic TEACHER AI delayed loading")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

const [viteReady, fixtureReady] = await Promise.all([
  fetch("http://127.0.0.1:5199/").then(response => response.ok).catch(() => false),
  fetch("http://127.0.0.1:8188/qa/summary").then(response => response.ok).catch(() => false),
])
if (!viteReady || !fixtureReady) {
  throw new Error(`Synthetic QA services unavailable (vite=${viteReady}, fixture=${fixtureReady}). Start task-owned services before retrying.`)
}

await page.goto("http://127.0.0.1:5199/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-TEACHER")
  localStorage.setItem("user", JSON.stringify({
    id: "synthetic-teacher", username: "synthetic-teacher", realName: "Synthetic TEACHER",
    role: "TEACHER", mustChangePassword: false,
  }))
  localStorage.setItem("ai-summary-enabled:synthetic-teacher", "false")
})
await page.reload()
await page.waitForSelector("button.new-nav-item", { state: "visible", timeout: 10000 })
await page.waitForSelector("loc=role:button[name='AI 助手']", { state: "visible", timeout: 10000 })

const setup = await fetch("http://127.0.0.1:8188/qa/delay-next-conversation-list", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ delayMs: 2500 }),
}).then(response => response.json())
if (setup.delayMs !== 2500) throw new Error(`Unable to arm session-list delay: ${JSON.stringify(setup)}`)

await page.click("loc=role:button[name='AI 助手']")
await page.waitForSelector(".assistant-session-loading[role='status']", { state: "visible", timeout: 5000 })
const loading = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  status: document.querySelector(".assistant-session-loading")?.innerText || "",
  live: document.querySelector(".assistant-session-loading")?.getAttribute("aria-live"),
  rows: document.querySelectorAll(".assistant-session-row").length,
  empty: Boolean(document.querySelector(".assistant-session-list .el-empty")),
  permission: document.querySelector(".assistant-permission")?.innerText || "",
  viewport: { width: innerWidth, height: innerHeight },
  documentWidth: document.documentElement.scrollWidth,
}))
if (loading.role !== "TEACHER" || !loading.status.includes("正在读取会话") || loading.live !== "polite" ||
    loading.rows !== 0 || loading.empty || !loading.permission.includes("教师仅限授权班级与课程的交集")) {
  throw new Error(`TEACHER AI pending-state mismatch: ${JSON.stringify(loading)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-ai-sessions-loading-2026-12-14.png` })

await page.waitForSelector(".assistant-session-row", { state: "visible", timeout: 8000 })
const recovered = await page.evaluate(() => ({
  rows: document.querySelectorAll(".assistant-session-row").length,
  session: document.querySelector(".assistant-session-row")?.innerText || "",
  loading: Boolean(document.querySelector(".assistant-session-loading")),
  empty: Boolean(document.querySelector(".assistant-session-list .el-empty")),
  permission: document.querySelector(".assistant-permission")?.innerText || "",
  viewport: { width: innerWidth, height: innerHeight },
  documentWidth: document.documentElement.scrollWidth,
}))
if (recovered.rows !== 1 || !recovered.session.includes("Synthetic 图表验收") || recovered.loading || recovered.empty ||
    !recovered.permission.includes("教师仅限授权班级与课程的交集")) {
  throw new Error(`TEACHER AI recovery-state mismatch: ${JSON.stringify(recovered)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-teacher-ai-sessions-recovered-2026-12-14.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, loading, recovered }, null, 2))
await task.finish({ keep: [] })
