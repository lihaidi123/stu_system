const task = await taskSpace(22)
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"

await page.goto("http://127.0.0.1:5199/")
await page.evaluate(() => {
  localStorage.setItem("token", "synthetic-COUNSELOR")
  localStorage.setItem("user", JSON.stringify({
    id: "synthetic-counselor", username: "synthetic-counselor", realName: "Synthetic COUNSELOR",
    role: "COUNSELOR", mustChangePassword: false,
  }))
})
await page.reload()
await page.waitForSelector("loc=role:button[name='AI 助手']", { state: "visible", timeout: 10000 })
await fetch("http://127.0.0.1:8188/qa/fail-next-conversation-list", { method: "POST" })
await page.click("loc=role:button[name='AI 助手']")
await page.waitForSelector(".assistant-session-error[role='alert']", { state: "visible", timeout: 8000 })
const failure = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  alert: document.querySelector(".assistant-session-error")?.innerText || "",
  emptyStateVisible: Boolean(document.querySelector(".assistant-session-list .el-empty")),
  sessions: document.querySelectorAll(".assistant-session-row").length,
}))
if (failure.role !== "COUNSELOR" || !failure.alert.includes("Synthetic 会话列表暂时无法读取") || failure.emptyStateVisible || failure.sessions !== 0) {
  throw new Error(`Session-list 503 was not represented as a persistent error: ${JSON.stringify(failure)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-ai-session-list-failure-2026-12-12.png` })

await page.focus("body")
await page.keyboard.press("Control+Home")
let reachedRetry = false
for (let index = 0; index < 70; index += 1) {
  await page.keyboard.press("Tab")
  reachedRetry = await page.evaluate(() => Boolean(
    document.activeElement.closest(".assistant-session-error") &&
    document.activeElement.innerText.trim() === "重试",
  ))
  if (reachedRetry) break
}
const focus = await page.evaluate(() => ({
  text: document.activeElement.innerText.trim(),
  inError: Boolean(document.activeElement.closest(".assistant-session-error")),
  focusVisible: document.activeElement.matches(":focus-visible"),
  outline: getComputedStyle(document.activeElement).outline,
  outlineOffset: getComputedStyle(document.activeElement).outlineOffset,
}))
if (!reachedRetry || !focus.inError || !focus.focusVisible || focus.text !== "重试" || !focus.outline.includes("solid")) throw new Error(`AI session retry focus is not visible: ${JSON.stringify(focus)}`)
await fetch("http://127.0.0.1:8188/qa/delay-next-conversation-list", {
  method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ delayMs: 1200 }),
})
await page.keyboard.press("Enter")
await page.waitForSelector(".assistant-session-loading[role='status']", { state: "visible", timeout: 5000 })
const retryLoading = await page.evaluate(() => ({
  status: document.querySelector(".assistant-session-loading")?.innerText || "",
  alertVisible: Boolean(document.querySelector(".assistant-session-error[role='alert']")),
  emptyStateVisible: Boolean(document.querySelector(".assistant-session-list .el-empty")),
}))
if (!retryLoading.status.includes("正在读取会话") || retryLoading.alertVisible || retryLoading.emptyStateVisible) {
  throw new Error(`Retry loading state mismatch: ${JSON.stringify(retryLoading)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-ai-session-list-retry-loading-2026-12-12.png` })
await page.waitForSelector(".assistant-session-row", { state: "visible", timeout: 8000 })
await page.waitForSelector(".assistant-chart-history-placeholder", { state: "visible", timeout: 8000 })
const recovered = await page.evaluate(() => ({
  session: document.querySelector(".assistant-session-row")?.innerText || "",
  statusVisible: Boolean(document.querySelector(".assistant-session-loading[role='status']")),
  alertVisible: Boolean(document.querySelector(".assistant-session-error[role='alert']")),
  emptyStateVisible: Boolean(document.querySelector(".assistant-session-list .el-empty")),
}))
if (!recovered.session.includes("Synthetic 图表验收") || recovered.statusVisible || recovered.alertVisible || recovered.emptyStateVisible) {
  throw new Error(`Session-list retry did not recover: ${JSON.stringify(recovered)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-ai-session-list-recovered-2026-12-12.png` })
const summary = await fetch("http://127.0.0.1:8188/qa/summary").then(response => response.json())
console.log(JSON.stringify({ taskSpaceId: task.spaceId, failure, focus, retryLoading, recovered, summary }, null, 2))
