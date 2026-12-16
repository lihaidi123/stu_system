const task = await taskSpace("QA-22 ADMIN-only navigation hidden for non-admins")
const page = task.page("p1")
const evidenceDir = "D:/ProjectsX/stu_system/docs/evidence/stage5/role-state"
const roles = [
  ["TEACHER", 9902, "qa-teacher-trend"],
  ["COUNSELOR", 9903, "qa-counselor-trend"],
  ["STUDENT", 9904, "qa-student-trend"],
]
const results = []

for (const [role, id, username] of roles) {
  await page.goto("http://127.0.0.1:5198/")
  await page.evaluate(({ role, id, username }) => {
    localStorage.setItem("token", `synthetic-${role}`)
    localStorage.setItem("user", JSON.stringify({ id, username, realName: `合成${role}`, role, mustChangePassword: false }))
    localStorage.setItem(`ai-summary-enabled:${id}`, "false")
  }, { role, id, username })
  await page.reload()
  await page.waitForSelector(".new-nav-item", { state: "visible", timeout: 10000 })
  await page.waitForSelector("loc=role:button[name='AI 助手']", { state: "visible", timeout: 10000 })
  const navigation = await page.evaluate(() => ({
    role: JSON.parse(localStorage.getItem("user") || "null")?.role,
    labels: [...document.querySelectorAll(".new-nav-item")].map(node => node.innerText.trim()),
    accountHeadings: [...document.querySelectorAll("h1,h2,h3")].map(node => node.innerText).filter(text => /账户管理|教学资料|账户目录|新增教学资料/.test(text)),
    accountActions: [...document.querySelectorAll("button")].map(node => node.innerText.trim()).filter(text => /创建教职工账户|新增教学资料|下载模板|批量生成学生账户/.test(text)),
  }))
  if (navigation.role !== role || navigation.labels.some(label => ["账户", "教学资料"].includes(label)) || navigation.accountHeadings.length || navigation.accountActions.length) {
    throw new Error(`${role} sees ADMIN-only management UI: ${JSON.stringify(navigation)}`)
  }
  await page.screenshot({ path: `${evidenceDir}/qa22-${role.toLowerCase()}-admin-only-management-hidden-2026-12-13.png` })
  results.push(navigation)
}
console.log(JSON.stringify({ taskSpaceId: task.spaceId, results }, null, 2))
