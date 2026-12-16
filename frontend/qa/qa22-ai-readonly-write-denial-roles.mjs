const task = await taskSpace("QA-22 AI read-only role write controls")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const roles = [
  ["COUNSELOR", 4, "辅导员仅限负责班级"],
  ["STUDENT", 3, "学生仅查询本人"],
]
const results = []

for (const [role, menuIndex, expectedScope] of roles) {
  await page.goto("http://127.0.0.1:5199/")
  await page.evaluate(role => {
    const username = `synthetic-${role.toLowerCase()}`
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id: username, username, realName: `Synthetic ${role}`, role, mustChangePassword: false }))
  }, role)
  await page.reload()
  await page.waitForSelector("button.new-nav-item", { state: "visible", timeout: 10000 })
  await page.click(`button.new-nav-item:nth-child(${menuIndex})`)
  await page.waitForSelector(".assistant-permission", { state: "visible", timeout: 10000 })
  await page.waitForSelector(".assistant-session-row", { state: "visible", timeout: 10000 })
  const state = await page.evaluate(expectedScope => {
    const permission = document.querySelector(".assistant-permission")?.innerText || ""
    const draftActions = [...document.querySelectorAll("button")].filter(button => /检查并确认|执行变更|保存补充信息/.test(button.innerText))
    return {
      role: JSON.parse(localStorage.getItem("user") || "null")?.role,
      permission,
      scopePresent: permission.includes(expectedScope),
      readonlyTextPresent: permission.includes("AI 助手只能查询；当前角色不能准备成绩变更。密码验证不会扩大权限。"),
      draftCards: document.querySelectorAll(".assistant-write-draft").length,
      draftActions: draftActions.map(button => button.innerText.trim()),
      composer: Boolean(document.querySelector(".assistant-composer")),
      viewport: { width: innerWidth, height: innerHeight },
    }
  }, expectedScope)
  if (state.role !== role || !state.scopePresent || !state.readonlyTextPresent || state.draftCards || state.draftActions.length || !state.composer) {
    throw new Error(`${role} AI read-only controls mismatch: ${JSON.stringify(state)}`)
  }
  await page.screenshot({ path: `${evidenceDir}/qa22-${role.toLowerCase()}-ai-write-denial-ui-2026-12-13.png` })
  results.push(state)
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
