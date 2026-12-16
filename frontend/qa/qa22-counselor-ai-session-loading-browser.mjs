const task = await taskSpace(18)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5199/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-COUNSELOR")
  localStorage.setItem("user", JSON.stringify({
    id: "synthetic-counselor", username: "synthetic-counselor", realName: "Synthetic COUNSELOR",
    role: "COUNSELOR", mustChangePassword: false,
  }))
  localStorage.setItem("ai-summary-enabled:synthetic-counselor", "false")
})
await page.reload()
await page.waitForSelector("button.new-nav-item", { state: "visible", timeout: 10000 })
await page.waitForSelector("loc=role:button[name='AI 助手']", { state: "visible", timeout: 10000 })

const delaySetup = await fetch("http://127.0.0.1:8188/qa/delay-next-conversation-list", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ delayMs: 3000 }),
}).then(response => response.json())
if (delaySetup.delayMs !== 3000) throw new Error(`AI fixture did not arm delay: ${JSON.stringify(delaySetup)}`)

await page.click("loc=role:button[name='AI 助手']")
await page.waitForSelector(".assistant-session-list", { state: "visible", timeout: 5000 })
await page.waitForFunction(() => !document.querySelector(".assistant-session-row") && !document.querySelector(".assistant-session-list .el-empty"), undefined, { timeout: 1500 })
const loading = await page.evaluate(() => {
  const list = document.querySelector(".assistant-session-list")
  return {
    role: JSON.parse(localStorage.getItem("user") || "null")?.role,
    listText: list?.innerText || "",
    sessionRows: list?.querySelectorAll(".assistant-session-row").length || 0,
    emptyStateVisible: Boolean(list?.querySelector(".el-empty")),
    statusText: list?.querySelector(".assistant-session-loading[role='status']")?.innerText || "",
    statusVisible: Boolean(list?.querySelector(".assistant-session-loading[role='status']")?.getBoundingClientRect().height),
    busyClass: list?.className || "",
    loadingNodes: [...(list?.querySelectorAll('[class*="loading"], [aria-busy="true"]') || [])].map(node => ({
      className: node.className,
      ariaBusy: node.getAttribute("aria-busy"),
      visible: node.getBoundingClientRect().width > 0 && node.getBoundingClientRect().height > 0,
    })),
    viewport: { width: innerWidth, height: innerHeight },
    documentWidth: document.documentElement.scrollWidth,
  }
})
const fixtureDuring = await fetch("http://127.0.0.1:8188/qa/summary").then(response => response.json())
if (loading.role !== "COUNSELOR" || loading.sessionRows !== 0 || loading.emptyStateVisible || !loading.statusText.includes("正在读取会话") || !loading.statusVisible || fixtureDuring.lastConversationListDelayMs !== 3000) {
  throw new Error(`COUNSELOR AI session pending state mismatch: ${JSON.stringify({ loading, fixtureDuring })}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-ai-sessions-loading-2026-12-12.png` })

await page.waitForSelector(".assistant-session-row", { state: "visible", timeout: 8000 })
await page.waitForSelector(".assistant-chart-history-placeholder", { state: "visible", timeout: 8000 })
const recovered = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  session: document.querySelector(".assistant-session-row")?.innerText || "",
  sessionRows: document.querySelectorAll(".assistant-session-row").length,
  statusVisible: Boolean(document.querySelector(".assistant-session-loading[role='status']")),
  emptyStateVisible: Boolean(document.querySelector(".assistant-session-list .el-empty")),
  placeholder: document.querySelector(".assistant-chart-history-placeholder")?.innerText || "",
  viewport: { width: innerWidth, height: innerHeight },
  documentWidth: document.documentElement.scrollWidth,
}))
if (recovered.role !== "COUNSELOR" || !recovered.session.includes("Synthetic 图表验收") || recovered.sessionRows !== 1 || recovered.emptyStateVisible || recovered.statusVisible || !recovered.placeholder) {
  throw new Error(`COUNSELOR AI session list did not recover: ${JSON.stringify(recovered)}`)
}
const fixtureAfter = await fetch("http://127.0.0.1:8188/qa/summary").then(response => response.json())
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-ai-sessions-recovered-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, loading, fixtureDuring, recovered, fixtureAfter }, null, 2))
