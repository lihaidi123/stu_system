const existing = (await listTaskSpaces()).find(space => space.id === 21 && space.ownership === "agent")
const task = existing ? await taskSpace(existing.id) : await taskSpace("QA-22 COUNSELOR AI session-list failure recovery")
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
await page.waitForSelector(".el-message", { state: "visible", timeout: 8000 })
await page.waitForFunction(() => Boolean(document.querySelector(".assistant-session-list .el-empty")), undefined, { timeout: 8000 })
const red = await page.evaluate(() => ({
  role: JSON.parse(localStorage.getItem("user") || "null")?.role,
  messages: [...document.querySelectorAll(".el-message__content")].map(node => node.innerText),
  emptyText: document.querySelector(".assistant-session-list .el-empty")?.innerText || "",
  sessionRows: document.querySelectorAll(".assistant-session-row").length,
}))
if (red.role !== "COUNSELOR" || !red.emptyText.includes("暂无会话") || red.sessionRows !== 0 ||
    !red.messages.some(message => message.includes("Synthetic 会话列表暂时无法读取"))) {
  throw new Error(`Expected current failure/empty-state conflation was not reproduced: ${JSON.stringify(red)}`)
}
await page.screenshot({ path: `${evidenceDir}/qa22-counselor-ai-session-list-failure-before-fix-2026-12-12.png` })
console.log(JSON.stringify({ taskSpaceId: task.spaceId, red }, null, 2))
