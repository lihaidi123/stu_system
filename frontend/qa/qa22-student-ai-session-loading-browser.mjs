const task = await taskSpace("QA-22 STUDENT AI session-list delayed loading")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5199/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-STUDENT")
  localStorage.setItem("user", JSON.stringify({
    id: "synthetic-student", username: "synthetic-student", realName: "Synthetic STUDENT",
    role: "STUDENT", mustChangePassword: false,
  }))
  localStorage.setItem("ai-summary-enabled:synthetic-student", "false")
})
await page.reload()
await page.waitForSelector("button.new-nav-item", { state: "visible", timeout: 10000 })
await page.waitForSelector("loc=role:button[name='AI 助手']", { state: "visible", timeout: 10000 })

const delaySetup = await fetch("http://127.0.0.1:8188/qa/delay-next-conversation-list", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ delayMs: 2500 }),
}).then(response => response.json())
if (delaySetup.delayMs !== 2500) throw new Error(`Fixture delay was not armed: ${JSON.stringify(delaySetup)}`)

await page.click("loc=role:button[name='AI 助手']")
await page.waitForSelector(".assistant-session-loading[role='status']", { state: "visible", timeout: 5000 })
const loading = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  status: document.querySelector(".assistant-session-loading")?.innerText || "",
  sessionRows: document.querySelectorAll(".assistant-session-row").length,
  emptyStateVisible: Boolean(document.querySelector(".assistant-session-list .el-empty")),
  permission: document.querySelector(".assistant-permission")?.innerText || "",
  viewport: { width: innerWidth, height: innerHeight },
  documentWidth: document.documentElement.scrollWidth,
}))
const fixtureDuring = await fetch("http://127.0.0.1:8188/qa/summary").then(response => response.json())
if (loading.role !== "STUDENT" || !loading.status.includes("正在读取会话") || loading.sessionRows !== 0 || loading.emptyStateVisible ||
    fixtureDuring.lastConversationListDelayMs !== 2500) {
  throw new Error(`STUDENT AI pending state mismatch: ${JSON.stringify({ loading, fixtureDuring })}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-student-ai-sessions-loading-2026-12-12.png` })

await page.waitForSelector(".assistant-session-row", { state: "visible", timeout: 8000 })
await page.waitForSelector(".assistant-chart-history-placeholder", { state: "visible", timeout: 8000 })
const recovered = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  session: document.querySelector(".assistant-session-row")?.innerText || "",
  sessionRows: document.querySelectorAll(".assistant-session-row").length,
  statusVisible: Boolean(document.querySelector(".assistant-session-loading[role='status']")),
  emptyStateVisible: Boolean(document.querySelector(".assistant-session-list .el-empty")),
  permission: document.querySelector(".assistant-permission")?.innerText || "",
  viewport: { width: innerWidth, height: innerHeight },
  documentWidth: document.documentElement.scrollWidth,
}))
if (recovered.role !== "STUDENT" || !recovered.session.includes("Synthetic 图表验收") || recovered.sessionRows !== 1 ||
    recovered.statusVisible || recovered.emptyStateVisible || !recovered.permission.includes("学生仅查询本人")) {
  throw new Error(`STUDENT AI list recovery mismatch: ${JSON.stringify(recovered)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-student-ai-sessions-recovered-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, loading, recovered }, null, 2))
